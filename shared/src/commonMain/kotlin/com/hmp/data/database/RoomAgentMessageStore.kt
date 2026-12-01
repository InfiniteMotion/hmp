package com.hmp.data.database

import com.hmp.domain.agent.port.AgentMessageStore
import com.hmp.domain.agent.port.StoredAgentMessage

/**
 * R-T5 会话消息持久化实现：把 [StoredAgentMessage] 落到 Room 的 agent_message 表。
 * 时间戳取自平台 currentTimeMillis；session_id 按消息归属推导（无独立会话表）。
 */
class RoomAgentMessageStore(
    private val dao: AgentMessageDao,
) : AgentMessageStore {

    override suspend fun currentOrNewSessionId(): String {
        val latest = dao.getSessions().firstOrNull()
        return latest ?: "session_${currentTimeMillis()}"
    }

    override suspend fun append(message: StoredAgentMessage) {
        dao.insert(
            AgentMessage(
                sessionId = message.sessionId,
                role = message.role,
                // R7：Agent 自由文本也进历史，超长内容入库前截断，避免成为后续所有轮的载荷。
                content = message.content?.let {
                    com.hmp.domain.agent.port.PromptSafety.clamp(it, MAX_MESSAGE_CHARS)
                },
                renderHint = message.renderHint,
                createdAt = message.createdAt,
            ),
        )
    }

    override suspend fun loadSession(sessionId: String, limit: Int): List<StoredAgentMessage> = dao.getLatestBySession(sessionId, limit.coerceAtLeast(0))
        .asReversed()
        .map {
            StoredAgentMessage(
                sessionId = it.sessionId,
                role = it.role,
                content = it.content,
                renderHint = it.renderHint,
                createdAt = it.createdAt,
            )
        }

    /** 保留窗口清理（2026-11-14）：由 MasterAgent.initialize() 在启动时调用。 */
    override suspend fun pruneBefore(cutoffMillis: Long): Int = dao.deleteOlderThan(cutoffMillis)

    private companion object {
        /** 单条聊天消息入库上限（R7）：长回答仍保留主体，不让一条消息吃掉后续所有上下文。 */
        const val MAX_MESSAGE_CHARS = 8_000
    }
}
