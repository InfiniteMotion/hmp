package com.hmp.domain.agent.infra

/**
 * 会话序号生成器（M4-T3 的收窄版，2026-11-14）。
 *
 * 原实现还承载「会话消息历史」与「挂起确认」，但生产写入点为零：
 * - 消息历史由 `agent_message` 表 + [com.hmp.domain.agent.port.AgentMessageStore] 承担；
 * - 挂起确认由 `ConfirmBridge` / 对话内联确认卡承担。
 *
 * 生产唯一消费点是 `MasterAgent.handleUserMessage` 取本轮 taskId，因此只保留 id 自增。
 * 若未来真要把「跨轮消息缓存」放回内存，请先确认它不是 `agent_message` 的第二真源。
 *
 * **线程约束**：非线程安全；当前仅 `MasterAgent.handleUserMessage` 单协程调用。
 */
class SessionStore {

    private var currentId: Long? = null

    /** 当前会话是否活跃（有 id 即活跃）。 */
    fun isActive(): Boolean = currentId != null

    /** 开启新会话并返回自增 id（从 1 起）。 */
    fun startNewSession(): Long {
        currentId = (currentId ?: 0L) + 1L
        return currentId!!
    }

    fun currentSessionId(): Long? = currentId

    fun clear() {
        currentId = null
    }
}
