package com.hmp.domain.agent.runtime

import com.hmp.data.database.TokenLedgerDao
import com.hmp.data.database.TokenLedgerEntry
import com.hmp.domain.agent.port.LlmEvent
import com.hmp.domain.agent.port.LlmMessage
import com.hmp.domain.agent.port.TimeProvider
import com.hmp.domain.agent.quota.QuotaDecision
import com.hmp.domain.agent.quota.TokenQuotaGate
import com.hmp.domain.setting.model.AiEndpointConfig
import com.hmp.log.HmpLog
import com.hmp.log.LogTag
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 进程级单一计量口（F12-T1）。
 *
 * **一次 LLM 调用写两处**，对应两个不同的问题（进程内日累加器已删除，配额由闸门从账本回填）：
 *
 * | 出口 | 形态 | 回答什么 |
 * |---|---|---|
 * | [TokenLedgerDao] | 每次调用一行明细 | "谁（agent / 端点 / 模型）在什么时候花了多少" |
 * | 调用方自行更新 budget | 单值（最近一次 prompt）| "这次请求塞得进吗" |
 * | [com.hmp.domain.agent.quota.TokenQuotaGate] | 单值（免费总额 / 自定义日限额）| "还能不能继续调" |
 *
 * **为什么不让 budget 自己记账**：budget 是 per-Agent 实例、随 Agent start 构造。
 * 改为**调用方上报、meter 只聚合**，避免引入"注册表 / 反查实例"这类易错耦合
 * （`design/agent-token.md` §3）。
 *
 * **实测优先、估算兜底**：端点返回 usage 时记真值（`measured=true`）；不返回时回落估算并
 * **打标 `measured=false`** —— 看板必须能区分两者，否则又回到"用假数字骗自己"。
 */
internal class TokenMeter(
    private val ledgerDao: TokenLedgerDao? = null,
    private val timeProvider: TimeProvider,
    /** 配额闸门：准入在 [checkQuota]，结算在 [record]。null = 不设限（测试 / 未装配）。 */
    private val quotaGate: TokenQuotaGate? = null,
    /** 本次记的是哪套凭据（FREE / CUSTOM / PAID）—— 账本的 access_mode 列，配额分账依据。 */
    private val accessModeProvider: suspend () -> String = { TokenQuotaGate.MODE_FREE },
) {

    /** 发请求前的准入判定。null gate = 永远放行。 */
    suspend fun checkQuota(agentId: String): QuotaDecision = quotaGate?.check(agentId) ?: QuotaDecision.Allowed

    /**
     * 账本落库失败时的有界重试队列（P3-2，2026-11-14）。
     *
     * 只覆盖**进程内瞬时失败**（DB 忙 / 短暂 IO 错误）：下一次记账成功时会顺带补写。
     * 进程被杀仍会丢队列 —— 要彻底解决需要第二个持久化介质，属于另一个量级的改造。
     */
    private val pendingLedger = ArrayDeque<TokenLedgerEntry>()
    private val ledgerMutex = Mutex()

    /**
     * 记一次 LLM 调用。
     *
     * @param usage 端点返回的真实用量；null 表示没拿到
     * @param messages 本次请求的完整消息（估算兜底用）
     * @param outputText 本次输出文本（估算兜底用）
     * @param failed 调用是否失败。**无 usage 的失败调用不记账**（见下）
     * @return 落库的明细行；未记账时返回 null
     */
    suspend fun record(
        agentId: String,
        config: AiEndpointConfig?,
        usage: LlmEvent.Usage?,
        messages: List<LlmMessage> = emptyList(),
        outputText: String = "",
        failed: Boolean = false,
        taskId: String? = null,
    ): TokenLedgerEntry? {
        val measured = usage != null
        val accessMode = accessModeProvider()
        val entry = if (measured) {
            TokenLedgerEntry(
                createdAt = timeProvider(),
                agentId = agentId,
                endpointHost = hostOf(config?.endpoint),
                model = config?.selectedModel.orEmpty().take(64),
                promptTokens = usage.promptTokens,
                completionTokens = usage.completionTokens,
                cachedTokens = usage.cachedTokens,
                measured = true,
                accessMode = accessMode,
                taskId = taskId,
            )
        } else {
            // 拿不到 usage：失败调用没有消费凭据，记估算只会污染账本 → 不记
            if (failed) return null
            val estimated = estimateTokens(messages, outputText)
            TokenLedgerEntry(
                createdAt = timeProvider(),
                agentId = agentId,
                endpointHost = hostOf(config?.endpoint),
                model = config?.selectedModel.orEmpty().take(64),
                promptTokens = estimated,
                completionTokens = 0,
                cachedTokens = 0,
                measured = false,
                accessMode = accessMode,
                taskId = taskId,
            )
        }

        // ② 明细账本（分账 / 分时的唯一事实来源）
        //    先落库、再记内存配额：反过来会在"落库失败"时让重启后的账本回填少算这次用量。
        //    落库失败不致命：计量是诊断能力，不得拖垮对话/电台；本次进程仍按已用量拦截。
        //    瞬时失败进入有界队列，下一次成功记账时顺带补写（P3-2）。
        val ledgerWritten = ledgerDao?.let { dao ->
            runCatching { persistLedger(dao, entry) }
                .onFailure { e ->
                    HmpLog.w(LogTag.AgentContext, e) { "📐 [TokenMeter] ledger insert failed (non-fatal)" }
                }
                .getOrDefault(false)
        } ?: true

        // ① 配额分桶（免费总额 / 自定义日限额的输入）—— 与账本同源，重启从账本回填
        quotaGate?.record(agentId, (entry.promptTokens + entry.completionTokens).toLong())
        if (!ledgerWritten) {
            HmpLog.w(LogTag.AgentContext) { "📐 [TokenMeter] quota recorded in-memory only (ledger write failed)" }
        }

        HmpLog.d(LogTag.AgentContext) {
            "📐 [TokenMeter] agent=$agentId measured=$measured prompt=${entry.promptTokens} " +
                "completion=${entry.completionTokens} model=${entry.model}"
        }
        return entry
    }

    /**
     * 写一条账本；失败则入有界队列，下一次成功写入时按顺序补写。
     * @return 本次 entry 是否已落库（入队但未落库仍返回 false）。
     */
    private suspend fun persistLedger(dao: TokenLedgerDao, entry: TokenLedgerEntry): Boolean = ledgerMutex.withLock {
        val currentWritten = runCatching { dao.insert(entry) }.isSuccess
        if (!currentWritten) {
            if (pendingLedger.size >= MAX_PENDING_LEDGER) pendingLedger.removeFirst()
            pendingLedger.addLast(entry)
            return@withLock false
        }
        // 本次成功 → 尝试补写积压；遇到第一条失败就停，保持顺序且避免 DB 故障时反复打。
        val iterator = pendingLedger.iterator()
        while (iterator.hasNext()) {
            val pending = iterator.next()
            if (runCatching { dao.insert(pending) }.isSuccess) iterator.remove() else break
        }
        true
    }

    /**
     * 估算兜底（`measured=false`）。
     *
     * 口径与改造前的 `ReActLoop.estimateTokens` 一致（`length × 0.7`，保底 200）。
     * **已知偏差**（这是它降级为兜底、而真值走 usage 的原因）：
     * - 对英文/混合文本**高估约 2.8 倍**（英语约 4 字符/token）；
     * - **不计工具 schema**（27 个声明每次全量发出）。
     * 即同一次调用里**高估与低估同时存在** → 别指望靠调系数修准，只能靠真值。
     */
    fun estimateTokens(messages: List<LlmMessage>, outputText: String = ""): Int {
        var total = 0.0
        messages.forEach { msg ->
            total += (msg.content?.length ?: 0) * 0.7
            msg.toolCalls?.forEach { tc -> total += tc.argumentsJson.length * 0.7 }
        }
        total += outputText.length * 0.7
        return total.toInt().coerceAtLeast(MIN_ESTIMATE_TOKENS)
    }

    /**
     * 从端点 URL 取**主机名**。
     *
     * ⚠️ 只存 host 是硬约束（`design/agent-token.md` §3.1）：完整 URL 可能含路径令牌，
     * 而"分端点"这个维度用 host 已经足够。同时剥掉 userinfo（`user:pass@host`）防凭证入账。
     */
    private fun hostOf(endpoint: String?): String {
        val raw = endpoint?.trim().orEmpty()
        if (raw.isEmpty()) return UNKNOWN_HOST
        val noScheme = raw.substringAfter("://", raw)
        val noUserInfo = noScheme.substringAfterLast('@', noScheme)
        return noUserInfo
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .ifBlank { UNKNOWN_HOST }
            .take(64)
    }

    companion object {
        /** 估算保底值（防止极端场景把一次调用记成 0） */
        const val MIN_ESTIMATE_TOKENS: Int = 200

        /** 账本失败重试队列上限：只兜瞬时故障，不无限占内存。 */
        private const val MAX_PENDING_LEDGER: Int = 50

        /** 拿不到端点时的主机名占位 */
        const val UNKNOWN_HOST: String = "unknown"

        /** Agent 身份常量（账本的 `agent_id` 维度；与 `SharedModules` 的 transport 命名对齐） */
        const val AGENT_MASTER: String = "master"
        const val AGENT_RADIO: String = "radio"
        const val AGENT_ENRICH: String = "enrich"
        const val AGENT_HELLO: String = "hello"
        const val AGENT_PROFILE: String = "profile"
    }
}
