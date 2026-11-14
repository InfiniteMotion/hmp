package com.hmp.domain.agent.runtime

import com.hmp.log.HmpLog
import com.hmp.log.LogTag
import com.hmp.platform.Synchronized
import com.hmp.platform.Volatile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Agent 优先级：数值越小优先级越高。仅作注册语义与监控展示，不再参与自动仲裁。
 */
internal enum class AgentPriority(val value: Int) {
    MASTER(1),
    RADIO(2),
    ENRICH(3),
    HELLO(4),
}

/** Agent 注册请求（Scheduler.registerAgent 的参数） */
internal data class AgentRegistration(
    val agentId: String,
    val priority: AgentPriority,
    /** 注册成功时触发：告知子 Agent「调度器认为你可以运行了」。 */
    val onResume: suspend () -> Unit = {},
)

/** Agent 当前运行状态 */
enum class AgentRunState { RUNNING, PAUSED, UNREGISTERED }

/**
 * Agent 注册表（原「调度仲裁器」，2026-11-14 移除电量 / WiFi 自动仲裁后收窄为此）。
 *
 * 现在它只做三件事：
 * 1. 记录哪些 Agent 已注册（[registeredAgentIds]，审计与监控用）
 * 2. 注册成功即 [AgentRunState.RUNNING]，并触发 [AgentRegistration.onResume] 让子 Agent 知道可以跑
 * 3. 注销与状态查询
 *
 * **为什么没有自动 pause**：电量 / WiFi 的自动暂停策略已按产品决议整体移除
 * （不关心电量与联网，`SystemConditions` 一并删除）。[AgentRunState.PAUSED]
 * 现在只表达「用户手动暂停」（子 Agent 的 `pause()` → `StopSignal.onSchedulerPaused()`），
 * 不再由本类产生。
 *
 * 与 AgentContextBudget 的区别：
 * - 本类管「Agent 是否已注册并允许运行」
 * - AgentContextBudget 管「Agent 的 LLM 窗口会不会爆」（上下文管理）
 */
internal class AgentScheduler(
    /**
     * 内部协程调度器。生产用 [Dispatchers.Default]；
     * 测试必须注入 `UnconfinedTestDispatcher(testScheduler)` —— 否则 `onResume` 跑在
     * 真实线程池上，`runTest` 里无论 `yield()` 多少次都无法确定它已完成（历史 flaky 根因）。
     */
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    /**
     * R4：注册项与运行状态都是 **@Volatile 的不可变快照**。写侧在 @Synchronized 里
     * 整份替换（copy-on-write，与已修好的 SubAgentRegistry 同形），读侧只读快照零锁。
     */
    @Volatile
    private var agentSnapshot: Map<String, AgentRegistration> = emptyMap()

    @Volatile
    private var stateSnapshot: Map<String, AgentRunState> = emptyMap()

    /** 注册 Agent；返回当前初始状态（恒为 RUNNING） */
    @Synchronized
    fun registerAgent(registration: AgentRegistration): AgentRunState {
        agentSnapshot = agentSnapshot + (registration.agentId to registration)
        stateSnapshot = stateSnapshot + (registration.agentId to AgentRunState.RUNNING)
        scope.launch { runCatching { registration.onResume() } }
        HmpLog.i(LogTag.AgentScheduler) { "⏱️ [Scheduler] registered ${registration.agentId} priority=${registration.priority}" }
        return AgentRunState.RUNNING
    }

    /** 注销 Agent（应用销毁或 Master 下令销毁子 Agent） */
    @Synchronized
    fun unregisterAgent(agentId: String) {
        agentSnapshot = agentSnapshot - agentId
        stateSnapshot = stateSnapshot - agentId
        HmpLog.i(LogTag.AgentScheduler) { "⏱️ [Scheduler] unregistered $agentId" }
    }

    /** 查询 Agent 当前状态 */
    fun getState(agentId: String): AgentRunState = stateSnapshot[agentId] ?: AgentRunState.UNREGISTERED

    /** 获取所有已注册 Agent ID */
    fun registeredAgentIds(): List<String> = agentSnapshot.keys.toList()
}
