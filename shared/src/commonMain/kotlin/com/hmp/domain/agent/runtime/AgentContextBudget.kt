package com.hmp.domain.agent.runtime

import com.hmp.domain.agent.config.EngineDefaults
import com.hmp.domain.agent.port.LlmEvent
import com.hmp.domain.agent.port.LlmMessage
import com.hmp.domain.agent.port.LlmToolSpec
import com.hmp.domain.agent.port.LlmTransport
import com.hmp.domain.setting.model.AiEndpointConfig
import com.hmp.log.HmpLog
import com.hmp.log.LogTag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

/**
 * 每个 Agent 独立的 LLM 上下文窗口管理器（设计铁则 F2）。
 *
 * - 管**自己的**历史与窗口占用；不涉及全局日配额（那是 `GlobalTokenCounter`）
 * - 不涉及运行仲裁（那是 `AgentScheduler`）
 *
 * ## F12 起的两个关键改动
 *
 * **① 窗口是固定假设，不是实测值**（T3）：`maxContextTokens` 默认取
 * [EngineDefaults.AGENT_CONTEXT_WINDOW]（64K），**不按 Agent 分档、不探测端点**。
 *
 * **② 「常驻裁剪」与「超窗降级」是两件事**（T4）：
 * - **常驻裁剪** = `buildMessages` 只发最近 [recentMessagesToKeep] 条 → 每轮都跑，
 *   **决定基线大小**，是主机制；
 * - **超窗降级** = 仅当估算 prompt 逼近窗口时触发 → **安全网**。
 *
 * 改造前把后者挂在"窗口使用率的百分比"上，而基线天然接近不了上限，
 * 于是压缩分支几乎永不执行（"压缩空转"）。现在降级**只由前置守卫触发**。
 *
 * ## 前置守卫（消除静默故障）
 *
 * 组装完 messages（含 system + tools）后**先估算**：
 * 超 `窗口 × 安全系数` → 先按内部固定策略降级（裁历史 + 回注摘要）；
 * 仍超 → **拒绝发出**并返回带 [OVER_WINDOW_PREFIX] 的 Failed。
 * **不发出必失败的请求** —— 且失败原因与"模型判定 none"**可区分**。
 */
class AgentContextBudget internal constructor(
    /** Agent 唯一标识（master / radio / enrich / hello） */
    val agentId: String,
    /** 上下文窗口假设值（默认全部 Agent 统一 64K；见 [EngineDefaults.AGENT_CONTEXT_WINDOW]） */
    val maxContextTokens: Int = EngineDefaults.AGENT_CONTEXT_WINDOW,
    /** 绑定的独立 LlmTransport 实例（与其他 Agent 物理隔离；暴露供 LlmCallExecutor 复用）。
     *  HelloSubAgent 等不调 LLM 的 Agent 可传 null。 */
    val llmClient: LlmTransport?,
    /** F12-T1：唯一记账口。null = 不记账（测试 / 未接线场景）。 */
    internal val tokenMeter: TokenMeter? = null,
    /** 前置守卫的安全系数（prompt 估算超过 `窗口 × 此值` 即降级/拒绝） */
    private val windowSafetyFactor: Float = EngineDefaults.CONTEXT_WINDOW_SAFETY_FACTOR,
    /** 常驻裁剪保留的最近消息条数 */
    private val recentMessagesToKeep: Int = EngineDefaults.HISTORY_KEEP_COUNT,
) {
    private val history = mutableListOf<LlmMessage>()

    /**
     * 压缩后**回注**的摘要。
     *
     * 单独存而不是塞进 `history`：`buildMessages` 用 `takeLast(n)` 裁剪，
     * 放在历史头部的摘要会被立刻裁掉 —— 那就等于"有损丢弃"而非压缩。
     * 这里把它作为 system 之后的固定一条，**每轮都发**。
     */
    private var historySummary: String? = null

    /**
     * 本次批次内累计压缩次数（2026-11-14）。
     *
     * 此前 `historySummary` 每次压缩都**追加一行**，summary 会随压缩次数线性膨胀，
     * 而它被塞进每一次请求的 system 段 —— 等于压缩动作本身在吃窗口。
     * 现在只保留一份覆盖式摘要 + 这个计数。
     */
    private var compressCount: Int = 0

    // 说明：不同 Agent 之间的 LLM 调用是并发的（Enrich 跑的时候 Radio 也可以生成推荐），
    // 只防止**同一个 Agent 多实例并发**（由 MasterAgent 层的 lifecycleMutex + Job join 保证）。
    // rate limit 是 per-key per-minute 的，Agent 间并发不会打爆；多实例才会光速重试耗尽配额。

    /** 当前可用于 prompt 的 token 预算（前置守卫上限）。 */
    fun promptBudgetTokens(): Int = (maxContextTokens * windowSafetyFactor).toInt()

    /** 历史消息条数（诊断用）。 */
    fun historySize(): Int = history.size

    /** 向上下文追加消息（仅入历史；压缩已改由前置守卫触发，不再按百分比自动压）。 */
    fun appendMessages(messages: List<LlmMessage>) {
        history.addAll(messages)
    }

    /**
     * 执行一次 LLM 调用（完整走 AgentContextBudget）：
     * 组装 → **前置守卫**（必要时降级，仍超则拒绝）→ 流式调用 → 计量收口。
     */
    suspend fun callLlm(
        config: AiEndpointConfig,
        systemPrompt: String,
        newMessages: List<LlmMessage>,
        tools: List<LlmToolSpec>? = null,
        temperature: Float = 0.3f,
    ): Flow<LlmEvent> {
        // 配额准入（2026-11-14，第三轮审查 P2-1）：Enrich / Hello 只走这条路径，
        // 此前只有循环边界的软停止，桶额度可按单次调用超支。四条 LLM 路径统一在发请求前判一次。
        if (tokenMeter?.checkQuota(agentId) is com.hmp.domain.agent.quota.QuotaDecision.Denied) {
            HmpLog.w(LogTag.AgentContext) { "📐 [$agentId] quota denied → 本次请求不发出" }
            return flowOf(LlmEvent.Failed(QUOTA_EXHAUSTED_MESSAGE))
        }
        appendMessages(newMessages)
        var keep = recentMessagesToKeep
        var messages = buildMessages(systemPrompt, keep)

        // ── 前置守卫：不发出必失败的请求 ──
        // 2026-11-14：降级必须真正缩小「本次发送窗口」。旧实现压缩到同一个 keep，
        // 而 buildMessages 本来就只发最近 keep 条 —— 压缩后 prompt 反而多一条摘要。
        val cap = promptBudgetTokens()
        if (PromptWindowGuard.estimate(messages, tools) > cap) {
            while (keep > 1) {
                keep = (keep / 2).coerceAtLeast(1)
                compressHistory(keep)
                messages = buildMessages(systemPrompt, keep)
                if (PromptWindowGuard.estimate(messages, tools) <= cap) break
            }
        }
        val estimated = PromptWindowGuard.estimate(messages, tools)
        if (estimated > cap) {
            val reason = overWindowMessage(estimated, cap)
            HmpLog.w(LogTag.AgentContext) { "📐 $reason" }
            return flowOf(LlmEvent.Failed(reason))
        }

        val client = llmClient
            ?: error("AgentContextBudget[$agentId] llmClient is null, cannot call LLM")
        val upstream = client.streamChat(
            config = config,
            messages = messages,
            tools = tools,
            temperature = temperature,
        )
        return flow {
            var usage: LlmEvent.Usage? = null
            var failed = false
            val out = StringBuilder()
            upstream.collect { event ->
                when (event) {
                    is LlmEvent.Usage -> usage = event
                    is LlmEvent.Failed -> failed = true
                    is LlmEvent.TextDelta -> out.append(event.text)
                    else -> Unit
                }
                emit(event)
            }
            // 计量收口：真值优先，估算兜底并打标（measured=true/false）
            tokenMeter?.record(
                agentId = agentId,
                config = config,
                usage = usage,
                messages = messages,
                outputText = out.toString(),
                failed = failed,
            )
        }
    }

    /**
     * 非流式便捷调用：收集流式输出拼接成完整文本。
     *
     * 适用于一次性 JSON 生成、富化管道等不需要流式打字机效果的场景。
     * 返回 null 表示 LLM 调用失败（网络、超时、HTTP 错误、**超窗**）。
     */
    suspend fun callLlmText(
        config: AiEndpointConfig,
        systemPrompt: String,
        newMessages: List<LlmMessage>,
        tools: List<LlmToolSpec>? = null,
        temperature: Float = 0.3f,
    ): String? {
        val flow = callLlm(config, systemPrompt, newMessages, tools, temperature)
        val textBuffer = StringBuilder()
        var failedMessage: String? = null
        // 不串行化：不同 Agent 之间并发调用 LLM，只靠 MasterAgent 层的单实例保护防多实例
        flow.collect { event ->
            when (event) {
                is LlmEvent.TextDelta -> textBuffer.append(event.text)

                is LlmEvent.Failed -> failedMessage = event.message

                is LlmEvent.Usage -> Unit

                // 计量已在 callLlm 收口
                is LlmEvent.Completed -> Unit

                is LlmEvent.ToolCall -> Unit // 非流式场景忽略 tool calls
            }
        }
        return if (failedMessage != null) {
            HmpLog.e(LogTag.AgentContext) {
                if (isOverWindowFailure(failedMessage)) {
                    "📐 $failedMessage"
                } else {
                    "📐 [$agentId] callLlmText failed: $failedMessage"
                }
            }
            null
        } else {
            textBuffer.toString()
        }
    }

    /**
     * 一次性调用：**不读历史、不进历史**（供彼此独立的裁决 / 抽取类调用），
     * 但 [agentId] 与 [tokenMeter] 由本 budget **自动带上** —— 调用点无法再漏传，
     * 从根上堵掉"新增一处调用、忘传 meter、于是静默不计账"这类问题。
     *
     * 与 [callLlm] 的区别：不做窗口前置守卫、不 append 历史。
     * 与 [callLlmText] 的区别：返回完整结果（含 toolCalls / failedMessage），而不是只取文本。
     *
     * @return null 表示本 Agent 未绑定 transport（未接线）。
     *
     * 可见性为 `internal`：返回类型 [CollectedLlmResult] 是引擎内部形状，
     * 不该出现在本类（public 类）的公开面上。
     */
    internal suspend fun callOnce(
        config: AiEndpointConfig,
        messages: List<LlmMessage>,
        tools: List<LlmToolSpec>? = null,
        temperature: Float = 0.3f,
        taskId: String? = null,
    ): CollectedLlmResult? {
        val client = llmClient ?: return null
        return LlmCallExecutor.call(
            transport = client,
            config = config,
            messages = messages,
            tools = tools,
            temperature = temperature,
            agentId = agentId,
            meter = tokenMeter,
            taskId = taskId,
        )
    }

    /**
     * 构建 LLM 调用的完整 messages 列表：`system` + （压缩摘要）+ 常驻裁剪后的历史。
     * 新消息已在 `callLlm` 里进了 history，这里直接从历史构建——避免重复。
     *
     * @param keep 本次发送的最近消息条数。守卫降级时会把它临时调小（见 [callLlm]）。
     */
    fun buildMessages(systemPrompt: String, keep: Int = recentMessagesToKeep): List<LlmMessage> {
        val result = mutableListOf<LlmMessage>()
        result.add(LlmMessage(role = "system", content = com.hmp.domain.agent.port.PromptSafety.ensurePolicy(systemPrompt)))
        historySummary?.let { result.add(LlmMessage(role = "system", content = it)) }
        result.addAll(history.takeLast(keep.coerceAtLeast(1)))
        return result
    }

    /** 释放 LLM 客户端（SubAgent shutdown 时调用） */
    fun releaseLlmClient() {
        // LlmTransport 无关闭接口（纯接口 + Flow），此处清理历史即可
        clearHistory()
    }

    /** 清空历史（新会话 / 批次间防串味） */
    fun clearHistory() {
        history.clear()
        historySummary = null
        compressCount = 0
    }

    /**
     * 历史压缩（降级动作之一）：丢弃早期消息，并把**摘要回注**（[historySummary]）。
     *
     * @param keep 压缩后保留的最近条数。守卫会把本次发送窗口逐级减半，
     *   所以这里必须按传入值裁，而不是固定裁到 [recentMessagesToKeep]。
     */
    private fun compressHistory(keep: Int = recentMessagesToKeep): String? {
        val keepFrom = (history.size - keep).coerceAtLeast(0)
        if (keepFrom <= 0) return null
        val discardedCount = keepFrom
        // 一次裁掉前缀：subList().clear() 是 O(n)。
        // 原实现是 `repeat(discardedCount) { history.removeAt(0) }` —— ArrayList 每次搬移剩余元素，
        // 500 条裁到 6 条约 12 万次元素移动，纯属白费。
        history.subList(0, keepFrom).clear()

        compressCount++
        // 覆盖式摘要：只写当前状态，不叠加历史行（见 compressCount 的 KDoc）。
        val summary = "[历史压缩] 本批次第 $compressCount 次，丢弃 $discardedCount 条早期消息，" +
            "当前保留最近 ${history.size} 条"
        historySummary = summary
        HmpLog.i(LogTag.AgentContext) {
            "📐 [$agentId] $summary (窗口假设 $maxContextTokens，估算占用 ${PromptWindowGuard.estimate(buildMessages(""), null)})"
        }
        return summary
    }

    /** 超窗失败的统一措辞 —— 让日志/错误能一眼区分"超窗"与"模型判定 none"。 */
    private fun overWindowMessage(need: Int, cap: Int): String = "$OVER_WINDOW_PREFIX agent=$agentId 需 $need > 有效上限 $cap" +
        "（窗口假设 $maxContextTokens × 安全系数 $windowSafetyFactor）→ 已拒绝并降级；" +
        "该模型窗口可能 <${maxContextTokens / 1000}K，本应用不支持"

    companion object {
        /** 超窗失败消息前缀（调用方据此区分"超窗"与其它失败）。 */
        const val OVER_WINDOW_PREFIX: String = "[超窗]"

        /** 判断一次失败是否由"超窗前置拒绝"造成。 */
        fun isOverWindowFailure(message: String?): Boolean = message?.startsWith(OVER_WINDOW_PREFIX) == true
    }
}
