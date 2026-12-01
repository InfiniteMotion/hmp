package com.hearablemusic.player.ui.agent.chat

import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.agent_chat_error_failed
import com.hearablemusic.player.ui.generated.resources.agent_chat_radio_night_summary
import com.hearablemusic.player.ui.generated.resources.agent_chat_radio_seed_summary
import com.hmp.data.util.currentHour
import com.hmp.domain.agent.config.EngineDefaults
import com.hmp.domain.agent.persona.DefaultCompanionProfiles
import com.hmp.domain.agent.port.AgentMessageStore
import com.hmp.domain.agent.port.AuditLogPort
import com.hmp.domain.agent.port.ConfirmGate
import com.hmp.domain.agent.port.ConfirmOutcome
import com.hmp.domain.agent.port.ConfirmRequest
import com.hmp.domain.agent.port.LlmMessage
import com.hmp.domain.agent.port.NowPlayingContextProvider
import com.hmp.domain.agent.profile.UserMemory
import com.hmp.domain.agent.runtime.ContextAssembler
import com.hmp.domain.agent.runtime.LibraryOverview
import com.hmp.domain.agent.runtime.MasterAgent
import com.hmp.domain.agent.runtime.RunContextInput
import com.hmp.domain.agent.runtime.TerminationReason
import com.hmp.domain.agent.runtime.ToolExecutionRecord
import com.hmp.domain.agent.runtime.sub.radio.RadioState
import com.hmp.domain.agent.tool.spec.ToolNames
import com.hmp.domain.music.MusicRepository
import com.hmp.domain.music.MusicSortKey
import com.hmp.domain.music.SortDirection
import com.hmp.domain.setting.model.AiEndpointConfig
import com.hmp.log.HmpLog
import com.hmp.log.LogTag
import com.hmp.platform.Synchronized
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import org.jetbrains.compose.resources.getString

/**
 * 对话页 UI 面向 Agent 的接缝事件（真实网关经 MasterChatGateway → MasterAgent 产出；单测注入 Fake 网关）。
 */
sealed interface ChatAgentEvent {
    /** 引擎请求确认：携带本轮全部待确认项，UI 据此渲染确认卡并令 [ConfirmBridge.submit] 恢复引擎。 */
    data class NeedConfirm(val turnId: String, val requests: List<ConfirmRequest>) : ChatAgentEvent

    /** 单条工具执行回执（写审计成功后送达）。 */
    data class ToolExecuted(val record: ToolExecutionRecord) : ChatAgentEvent

    /** 单轮结束：最终答复文本 + 全量执行记录 + 终止原因。 */
    data class Finished(
        val text: String,
        val toolCalls: List<ToolExecutionRecord>,
        val terminatedBy: TerminationReason,
    ) : ChatAgentEvent

    /** 电台启动：携带 songlist 曲目 + 种子标签摘要（M6-T1）。 */
    data class RadioStarted(
        val songs: List<com.hmp.domain.music.MusicInfo>,
        val seedLabels: List<String>,
        val summary: String,
    ) : ChatAgentEvent

    /** 电台状态变更（续歌/停止/耗尽）。 */
    data class RadioStateChanged(
        val isPlaying: Boolean,
        val trackCount: Int,
    ) : ChatAgentEvent

    data class Failed(val message: String) : ChatAgentEvent
}

/**
 * 确认桥：引擎侧 suspend ConfirmGate 与 UI 之间的握手。
 *
 * 引擎在 [ConfirmGate.request] 中挂起等待用户勾选；本桥经 [onRequest] 向 UI 抛
 * [ChatAgentEvent.NeedConfirm]，UI 勾选后调 [submit] 用批准列表恢复引擎。
 *
 * `pending` 与取号器会被**引擎生产协程**（awaitApprovals）和 **VM/UI 协程**（submit）
 * 同时访问，统一走仓库既有的 `@Synchronized` 桥接串行化；`CompletableDeferred` 本身
 * 负责恢复语义，锁只保护 map 与计数器。
 */
class ConfirmBridge {
    private val pending = LinkedHashMap<String, CompletableDeferred<List<ConfirmOutcome>>>()
    private var counter = 0

    /** 向 UI 请求确认的回调（由网关在 flow 生产者上下文中注入，可 emit）。 */
    var onRequest: (suspend (String, List<ConfirmRequest>) -> Unit)? = null

    @Synchronized
    private fun nextTurnId(): String = "confirm_${counter++}"

    @Synchronized
    private fun register(turnId: String, deferred: CompletableDeferred<List<ConfirmOutcome>>) {
        pending[turnId] = deferred
    }

    @Synchronized
    private fun takePending(turnId: String): CompletableDeferred<List<ConfirmOutcome>>? = pending.remove(turnId)

    /** 引擎侧：登记一批待确认项并挂起，直到 [submit] 提供同序决策列表。 */
    suspend fun awaitApprovals(requests: List<ConfirmRequest>): List<ConfirmOutcome> {
        val turnId = nextTurnId()
        val deferred = CompletableDeferred<List<ConfirmOutcome>>()
        register(turnId, deferred)
        HmpLog.i(LogTag.AgentGateway) { "🌉 confirm await: turn=$turnId items=${requests.size} waiting..." }
        onRequest?.invoke(turnId, requests)
        // 2026-11-13：等待上限。超时不静默挂起，也不假装"用户拒绝"——
        // 返回 Timeout，由 ReActLoop 回传模型并结束本轮。
        val decided = kotlinx.coroutines.withTimeoutOrNull(CONFIRM_TIMEOUT_MS) { deferred.await() }
        if (decided == null) {
            takePending(turnId) // 清理：此后再点提交也不会唤醒已超时的一轮
            HmpLog.w(LogTag.AgentGateway) { "🌉 confirm timeout: turn=$turnId items=${requests.size} → timeout" }
            return List(requests.size) { ConfirmOutcome.Timeout }
        }
        return decided
    }

    /**
     * UI 侧：提交决策列表，恢复对应 [turnId] 的挂起。
     * @return true 该批次仍待确认（成功投递）；false 该批次已关闭（竞态/已取消）。
     */
    fun submit(turnId: String, outcomes: List<ConfirmOutcome>): Boolean = takePending(turnId)?.let {
        HmpLog.i(LogTag.AgentGateway) { "🌉 confirm submit: turn=$turnId outcomes=$outcomes" }
        it.complete(outcomes)
    } ?: false.also { HmpLog.w(LogTag.AgentGateway) { "🌉 confirm submit: turn=$turnId 已关闭/取消" } }

    companion object {
        /**
         * 确认等待上限：超时按 Timeout 处理并结束本轮（2026-11-13）。
         *
         * **有意不做设置项** —— 它是兜底不是常用旋钮；用户频繁被超时，多半是不在
         * 对话页、根本没看到确认卡，该修的是跨页可见性而不是把等待调长。
         * 理由与边界见 `docs/7_6/progress.md` §2.20。
         */
        const val CONFIRM_TIMEOUT_MS: Long = 60_000L
    }
}

/** 对话引擎接缝（M5-T1）：把一次用户输入换算为面向 UI 的事件流。 */
interface ChatAgentGateway {
    fun run(
        input: String,
        config: AiEndpointConfig,
        bridge: ConfirmBridge,
        ctx: RunContextInput = RunContextInput(),
    ): Flow<ChatAgentEvent>

    /**
     * 启动 AI 电台（M6-T1）。
     * 返回 songlist 曲目列表，ChatViewModel 据此渲染 SONGLIST 气泡。
     * 内部经 MasterAgent.startRadio() → RadioSubAgent 三轮协作管道。
     */
    suspend fun startRadio(seed: String? = null): ChatAgentEvent.RadioStarted?

    /** 停电台 */
    suspend fun stopRadio()

    /** 查询电台状态（供 UI 轮询徽标态） */
    fun queryRadioState(): Pair<Boolean, Int>
}

// ═══════════════════════════════════════════════════════════════════════
// T 阶段整合：MasterChatGateway —— 薄壳，对话能力由 MasterAgent 直接提供
// 不创建 ToolRegistry / PolicyGuard / Transport / ContextBudget 等
// —— 全从注入的 masterAgent 拿；SubAgent 生命周期走内建意图路由
// ═══════════════════════════════════════════════════════════════════════

/**
 * 唯一网关：对话能力由 MasterAgent.handleUserMessage() 提供。
 *
 * Gateway 只做 UI 侧的上下文组装（首轮/跨轮记忆合并）+ ConfirmGate 桥接 +
 * AgentResult → ChatAgentEvent 的转换（如电台启动后查 MusicInfo 渲染 songlist bubble）。
 *
 * SubAgent 生命周期管理（enrich / radio 的启停）由 LLM 调用能力控制工具完成；
 * Gateway 从工具回执里识别电台启动，补一条 songlist 事件。
 */
class MasterChatGateway(
    private val masterAgent: MasterAgent,
    private val auditLog: AuditLogPort,
    private val nowPlayingProvider: NowPlayingContextProvider,
    private val musicRepository: MusicRepository,
    private val agentMessageStore: AgentMessageStore,
    /**
     * 用户认识模块（`agent-profile.md` v3.6）。**归属 MasterAgent**：
     * 从 `masterAgent.userMemory` 取同一份（不再单独注册 Koin 单例）。
     * 首轮上下文块本来就由 Gateway 组装（persona / 曲库概况 / 认识进度都在这条路上），
     * 画像没有理由走另一条路。null 表示装配方未给齐 DAO（测试路径），画像相关步骤静默跳过。
     */
    private val userMemory: UserMemory?,
) : ChatAgentGateway {

    /**
     * 重上下文的会话级缓存（2026-11-14）。
     * 只缓存 persona / 曲库概况 / 认识进度 / 画像；nowPlaying 与时段每轮重算。
     */
    private var cachedBaseCtx: RunContextInput? = null
    private var cachedBaseSessionId: String? = null
    private var cachedBaseAtMs: Long = 0L

    override fun run(
        input: String,
        config: AiEndpointConfig,
        bridge: ConfirmBridge,
        ctx: RunContextInput,
    ): Flow<ChatAgentEvent> = kotlinx.coroutines.flow.flow {
        bridge.onRequest = { turnId, requests -> emit(ChatAgentEvent.NeedConfirm(turnId, requests)) }

        val confirmGate = ConfirmGate { requests -> bridge.awaitApprovals(requests) }
        try {
            val effectiveCtx = mergeFirstTurnContext(ctx, input)
            val result = masterAgent.handleUserMessage(input, config, effectiveCtx, confirmGate)

            // ── Master 内建意图路由命中（SubAgent 生命周期管理）──
            // 只有电台启动需要 Gateway 额外组装 RadioStarted event（查 MusicInfo 渲染 songlist bubble）；
            // 其余内建意图的文案已由 Master 生成，直接渲染即可。
            //
            // ⚠️ 分支按「**是否需要 Gateway 加工**」划分，而不是逐一列举意图标识：
            // 2026-11-11：内建意图短路已删除。电台启动由 LLM 调用 radio_start 工具完成，
            // Gateway 从工具回执里识别，再补一条 songlist 事件（模型文本仍作为主回复）。
            val radioStarted = result.toolCalls.any {
                it.toolName == ToolNames.RADIO_START && it.outcome == "success"
            }
            if (radioStarted) {
                val playlist = masterAgent.queryRadioPlaylist()
                if (playlist != null && playlist.isNotEmpty()) {
                    val ids = playlist.map { it.musicId }
                    val musicInfos = runCatching {
                        musicRepository.getAllMusicInfoAsList(MusicSortKey.ID, SortDirection.ASC)
                            .filter { it.music.id in ids }
                    }.getOrDefault(emptyList())
                    HmpLog.i(LogTag.AgentGateway) { "🌉 run: radio_start tracks=${playlist.size}→resolved=${musicInfos.size}" }
                    emit(
                        ChatAgentEvent.RadioStarted(
                            songs = musicInfos,
                            seedLabels = playlist.map { it.why },
                            summary = result.text,
                        ),
                    )
                } else {
                    HmpLog.w(LogTag.AgentGateway) { "🌉 run: radio_start success but playlist empty" }
                }
            }
            result.toolCalls.forEach { emit(ChatAgentEvent.ToolExecuted(it)) }
            emit(ChatAgentEvent.Finished(result.text, result.toolCalls, result.terminatedBy))
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (e: Exception) {
            emit(ChatAgentEvent.Failed(e.message ?: getString(Res.string.agent_chat_error_failed)))
        }
    }

    private suspend fun mergeFirstTurnContext(ctx: RunContextInput, input: String): RunContextInput {
        // 2026-11-14：重上下文按会话缓存。此前「首轮上下文」每条消息都重建一次
        // （全库统计 + ensureProfileReadyForFirstTurn 的全库载入），与命名不符且是每轮延迟来源。
        val sid = runCatching { agentMessageStore.currentOrNewSessionId() }.getOrNull()
        val nowMs = com.hmp.data.database.currentTimeMillis()
        val cached = cachedBaseCtx?.takeIf {
            sid != null && sid == cachedBaseSessionId && nowMs - cachedBaseAtMs < BASE_CONTEXT_TTL_MS
        }
        val base = cached ?: buildBaseContext().also {
            cachedBaseCtx = it
            cachedBaseSessionId = sid
            cachedBaseAtMs = nowMs
        }
        // 轻量字段每轮刷新（当前曲目 / 时段会变），重字段沿用缓存。
        val nowPlaying = nowPlayingProvider.getNowPlaying()
        val nowPlayingText = ctx.nowPlayingText ?: ContextAssembler.buildNowPlaying(
            currentTitle = nowPlaying.currentMusicInfo?.music?.title,
            currentArtist = nowPlaying.currentMusicInfo?.music?.artist,
            isPlaying = nowPlaying.isPlaying,
            currentPositionMs = nowPlaying.currentPositionMs,
            durationMs = nowPlaying.durationMs,
        )
        return base.copy(
            personaText = ctx.personaText ?: base.personaText,
            recognitionText = ctx.recognitionText ?: base.recognitionText,
            libraryOverviewText = ctx.libraryOverviewText ?: base.libraryOverviewText,
            userProfileText = ctx.userProfileText ?: base.userProfileText,
            nowPlayingText = nowPlayingText,
            timeOfDayText = ctx.timeOfDayText ?: ContextAssembler.buildTimeOfDay(currentHour()),
            history = ctx.history.ifEmpty { buildHistory(input) },
        )
    }

    private suspend fun buildHistory(input: String): List<LlmMessage> {
        // F12-T4：加载窗口与 AgentContextBudget.recentMessagesToKeep 收敛为同一常量（6）。
        // 预算侧 buildMessages 只 takeLast(HISTORY_KEEP_COUNT)，此处多加载的条目会被立刻裁掉，
        // 统一为同一值既消除魔数、也避免无谓的 DB 加载。
        val sid = agentMessageStore.currentOrNewSessionId()
        // 多取一条：tool_summary 单独提出来放最前，不占 6 条对话窗口（R3 后半）。
        val recent = agentMessageStore.loadSession(sid, EngineDefaults.HISTORY_KEEP_COUNT + 1)
        val mapped = com.hmp.domain.agent.port.buildHistoryMessages(recent, EngineDefaults.HISTORY_KEEP_COUNT)
        val deduped = if (mapped.lastOrNull()?.role == "user" && mapped.lastOrNull()?.content == input) mapped.dropLast(1) else mapped
        HmpLog.i(LogTag.AgentGateway) { "🌉 history loaded: ${deduped.size} 条（含去重 ${mapped.size - deduped.size}）" }
        return deduped
    }

    /** 重上下文：画像 / 曲库概况 / 认识进度 / persona。只在会话首次或缓存过期时构建。 */
    private suspend fun buildBaseContext(): RunContextInput {
        val total = musicRepository.getMusicCount().first()
        val known = musicRepository.getMusicWithExtraCount().first()
        val recognitionText = ContextAssembler.buildRecognitionProgress(known, total)
        val overviewText = ContextAssembler.buildLibraryOverview(buildLibraryOverview())
        // 对话开始时顺手推进行为画像 —— 契约 §4.2 说"定时聚合"，本项目没有常驻调度器，
        // 改成"低频闸门 + 事件触发"（间隔 20h，见 ProfileConfig）；这里是最自然的事件点。
        // F9-T1: 统一走 MasterAgent 入口（ensureProfileReadyForFirstTurn → refreshFromLibrary → refreshBehavior → maybeRegenerateNarrative）。
        masterAgent.ensureProfileReadyForFirstTurn()
        // 画像块：没有任何可说的时返回 null → 首轮块整块省略（冷启动不留空壳，剧本 P1）
        val userProfileText = userMemory?.renderForContext()
        HmpLog.i(LogTag.AgentGateway) {
            "🌉 base ctx rebuilt: persona=${DefaultCompanionProfiles.DEFAULT.personaName} recognized=$known/$total " +
                "portrait=${if (userProfileText != null) "yes" else "no"}"
        }
        return RunContextInput(
            personaText = DefaultCompanionProfiles.DEFAULT.personaPrompt,
            recognitionText = recognitionText,
            libraryOverviewText = overviewText,
            userProfileText = userProfileText,
        )
    }

    private suspend fun buildLibraryOverview(): LibraryOverview {
        val total = musicRepository.getMusicCount().first()
        val analytics = musicRepository.getUserUsageAnalytics()
        return LibraryOverview(
            totalCount = total,
            topGenres = analytics.topGenres.map { it.labelDisplayName to it.count },
            topPlayedSongs = analytics.topPlayedSongs.map { it.title to it.artist },
        )
    }

    // ── Radio 电台（M6-T1） ────────────────────────────────────────

    override suspend fun startRadio(seed: String?): ChatAgentEvent.RadioStarted? {
        val tracks = masterAgent.startRadio(seed)
        if (tracks.isEmpty()) {
            HmpLog.w(LogTag.AgentGateway) { "🌉 startRadio: empty result" }
            return null
        }
        // 把 RadioTrack.musicId 批量查 MusicInfo
        val ids = tracks.map { it.musicId }
        val musicInfos = runCatching {
            musicRepository.getAllMusicInfoAsList(MusicSortKey.ID, SortDirection.ASC)
                .filter { it.music.id in ids }
        }.getOrDefault(emptyList())

        // 种子标签（从 MasterAgent 或 RadioSubAgent 拿——暂用 playlist 的 why 字段提取）
        val summary = if (!seed.isNullOrBlank()) {
            getString(Res.string.agent_chat_radio_seed_summary, seed, tracks.size)
        } else {
            getString(Res.string.agent_chat_radio_night_summary, tracks.size)
        }

        HmpLog.i(LogTag.AgentGateway) { "🌉 startRadio: ${tracks.size} tracks → ${musicInfos.size} resolved" }
        return ChatAgentEvent.RadioStarted(
            songs = musicInfos,
            seedLabels = tracks.map { it.why }, // why 暂当 labels 用（简单）
            summary = summary,
        )
    }

    override suspend fun stopRadio() {
        masterAgent.stopRadio()
        HmpLog.i(LogTag.AgentGateway) { "🌉 stopRadio: done" }
    }

    override fun queryRadioState(): Pair<Boolean, Int> {
        val state = masterAgent.queryRadioState()
        val playlist = masterAgent.queryRadioPlaylist()
        return (state is RadioState.PLAYING) to playlist?.size.orZero()
    }

    private fun Int?.orZero() = this ?: 0

    private companion object {
        /** 重上下文缓存 TTL：曲库/画像在 10 分钟内可能变化，过期后重建。 */
        const val BASE_CONTEXT_TTL_MS: Long = 10 * 60 * 1000L
    }
}
