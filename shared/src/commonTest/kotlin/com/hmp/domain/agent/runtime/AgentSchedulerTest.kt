package com.hmp.domain.agent.runtime

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Scheduler 已收窄为注册表（2026-11-14 移除电量 / WiFi 自动仲裁）：
 * 用例只剩注册语义 —— 注册即 RUNNING、注销即 UNREGISTERED、COW 快照并发安全。
 * 电量 / WiFi 相关的判定用例随 `SystemConditions` 一起删除。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AgentSchedulerTest {

    private fun reg(p: AgentPriority, id: String) = AgentRegistration(agentId = id, priority = p)

    @Test
    fun `Master 永远 RUNNING`() = runTest {
        val s = AgentScheduler(UnconfinedTestDispatcher(testScheduler))
        assertEquals(AgentRunState.RUNNING, s.registerAgent(reg(AgentPriority.MASTER, "m")))
    }

    @Test
    fun `Hello 永远 RUNNING`() = runTest {
        val s = AgentScheduler(UnconfinedTestDispatcher(testScheduler))
        assertEquals(AgentRunState.RUNNING, s.registerAgent(reg(AgentPriority.HELLO, "h")))
    }

    @Test
    fun `RADIO 与 ENRICH 注册即 RUNNING 不再有电量与 WiFi 门槛`() = runTest {
        val s = AgentScheduler(UnconfinedTestDispatcher(testScheduler))
        assertEquals(AgentRunState.RUNNING, s.registerAgent(reg(AgentPriority.RADIO, "r")))
        assertEquals(AgentRunState.RUNNING, s.registerAgent(reg(AgentPriority.ENRICH, "e")))
    }

    @Test
    fun `unregister 后状态 UNREGISTERED`() = runTest {
        val s = AgentScheduler(UnconfinedTestDispatcher(testScheduler))
        s.registerAgent(reg(AgentPriority.MASTER, "m"))
        s.unregisterAgent("m")
        assertEquals(AgentRunState.UNREGISTERED, s.getState("m"))
    }

    @Test
    fun `registeredAgentIds 返回已注册集合`() = runTest {
        val s = AgentScheduler(UnconfinedTestDispatcher(testScheduler))
        s.registerAgent(reg(AgentPriority.MASTER, "a"))
        s.registerAgent(reg(AgentPriority.HELLO, "b"))
        assertTrue(s.registeredAgentIds().containsAll(listOf("a", "b")))
    }

    /** R4 判据：读写并发不能抛 CME，也不能读到半张表。 */
    @Test
    fun `并发注册注销与遍历不抛 CME`() = runTest {
        val s = AgentScheduler(UnconfinedTestDispatcher(testScheduler))

        // 真实线程，50 个写协程同时注册/注销；读协程持续遍历同一张表。
        val writers = (1..50).map { i ->
            launch(Dispatchers.Default) {
                repeat(20) {
                    s.registerAgent(reg(AgentPriority.MASTER, "k$i"))
                    s.registeredAgentIds().forEach { requireNotNull(it) }
                    s.getState("k$i")
                    s.unregisterAgent("k$i")
                }
            }
        }
        val reader = launch(Dispatchers.Default) {
            repeat(3000) {
                s.registeredAgentIds().forEach { requireNotNull(it) }
                s.getState("k1")
            }
        }
        writers.joinAll()
        reader.join()

        assertTrue(s.registeredAgentIds().isEmpty(), "所有 key 都已移除，注册表必须回到空")
    }

    @Test
    fun `注册 RUNNING Agent 触发 onResume`() = runTest {
        var resumed = false
        // 必须注入测试调度器：scheduler 内部 scope 若跑在 Dispatchers.Default 上，
        // 这里的 onResume 由真实线程池执行，`yield()` 只让出虚拟调度队列，
        // 无法确定它已完成 —— 这是该用例历史 flaky 的根因（全量并行时偶发）。
        val s = AgentScheduler(UnconfinedTestDispatcher(testScheduler))
        s.registerAgent(AgentRegistration(agentId = "m", priority = AgentPriority.MASTER, onResume = { resumed = true }))
        assertTrue(resumed, "RUNNING 注册应触发 onResume 回调")
    }
}
