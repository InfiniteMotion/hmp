package com.hmp.domain.agent.runtime

import com.hmp.data.database.TokenAggregateRow
import com.hmp.data.database.TokenLedgerDao
import com.hmp.data.database.TokenLedgerEntry
import com.hmp.data.database.TokenTimeBucket
import com.hmp.domain.agent.port.LlmEvent
import com.hmp.domain.agent.port.LlmMessage
import com.hmp.domain.agent.port.LlmToolSpec
import com.hmp.domain.agent.port.LlmTransport
import com.hmp.domain.agent.port.PromptSafety
import com.hmp.domain.agent.quota.TokenQuotaGate
import com.hmp.domain.setting.model.AiEndpointConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * 第三轮审查的判据：
 * - P2-1：Enrich / Hello 走的 `callLlm` 必须在发请求前过配额闸门；
 * - P2-2：超窗降级必须真正缩小本次发送窗口，而不是裁到同一个 keep。
 */
class AgentContextBudgetTest {

    private class RecordingTransport : LlmTransport {
        var sent: List<LlmMessage>? = null
        var calls = 0

        override suspend fun streamChat(
            config: AiEndpointConfig,
            messages: List<LlmMessage>,
            tools: List<LlmToolSpec>?,
            temperature: Float,
        ): Flow<LlmEvent> {
            sent = messages
            calls++
            return flowOf(LlmEvent.Completed)
        }
    }

    private fun budget(
        transport: LlmTransport,
        meter: TokenMeter? = null,
        maxContextTokens: Int = 64_000,
    ) = AgentContextBudget(
        agentId = "enrich",
        maxContextTokens = maxContextTokens,
        llmClient = transport,
        tokenMeter = meter,
    )

    @Test
    fun `buildMessages 为 system prompt 追加安全策略`() {
        val budget = budget(RecordingTransport())
        val system = requireNotNull(budget.buildMessages("sys").first().content)

        assertTrue(system.contains(PromptSafety.POLICY), "所有 LLM 路径都要带上 R7 安全策略")
    }

    @Test
    fun `超窗时压缩必须缩小实际发送的消息数`() = runTest {
        val transport = RecordingTransport()
        val budget = budget(transport, maxContextTokens = 700)
        // 6 条 × 200 字符 ≈ 840 token；窗口 × 0.9 = 630 → 必然触发降级
        budget.appendMessages((1..5).map { LlmMessage(role = "user", content = "x".repeat(200)) })

        budget.callLlm(
            config = AiEndpointConfig(),
            systemPrompt = "sys",
            newMessages = listOf(LlmMessage(role = "user", content = "y".repeat(200))),
        ).toList()

        val sent = requireNotNull(transport.sent)
        assertTrue(sent.size <= 5, "压缩后应只剩 system + 摘要 + 3 条，实际 ${sent.size}")
        assertEquals("system", sent.first().role)
        assertTrue(budget.historySize() <= 3, "历史也应被裁到实际发送的窗口，实际 ${budget.historySize()}")
    }

    @Test
    fun `配额耗尽时 callLlm 不发出请求`() = runTest {
        val transport = RecordingTransport()
        val gate = TokenQuotaGate(
            ledgerDao = exhaustedEnrichDao(),
            settingsRepository = null,
            timeProvider = { 0L },
        )
        val meter = TokenMeter(ledgerDao = null, timeProvider = { 0L }, quotaGate = gate)
        val budget = budget(transport, meter = meter)

        val events = budget.callLlm(
            config = AiEndpointConfig(),
            systemPrompt = "sys",
            newMessages = listOf(LlmMessage(role = "user", content = "hi")),
        ).toList()

        assertEquals(0, transport.calls, "配额拒绝时不得发请求")
        assertIs<LlmEvent.Failed>(events.single())
        assertEquals(QUOTA_EXHAUSTED_MESSAGE, (events.single() as LlmEvent.Failed).message)
    }

    /** 免费模式下 enrich 桶已用满（25M）。 */
    private fun exhaustedEnrichDao(): TokenLedgerDao = object : TokenLedgerDao {
        override suspend fun insert(entry: TokenLedgerEntry): Long = 0L
        override suspend fun count(): Long = 1L
        override suspend fun earliestMs(): Long? = 0L
        override suspend fun sumByAgent(sinceMs: Long): List<TokenAggregateRow> = rows()
        override suspend fun sumByAgentForMode(sinceMs: Long, mode: String): List<TokenAggregateRow> = rows()
        override suspend fun sumByEndpoint(sinceMs: Long): List<TokenAggregateRow> = emptyList()
        override suspend fun sumByHour(sinceMs: Long): List<TokenTimeBucket> = emptyList()
        override suspend fun sumByDay(sinceMs: Long): List<TokenTimeBucket> = emptyList()
        override suspend fun sumByHourForAgent(sinceMs: Long, agentId: String): List<TokenTimeBucket> = emptyList()
        override suspend fun sumTotal(): Long = 25_000_000L
        override suspend fun sumTotalSince(sinceMs: Long): Long = sumTotal()
        override suspend fun deleteAll() {}

        private fun rows() = listOf(
            TokenAggregateRow(
                label = "enrich",
                promptTokens = 25_000_000L,
                completionTokens = 0L,
                totalTokens = 25_000_000L,
                estimatedRows = 0L,
                calls = 1L,
            ),
        )
    }
}
