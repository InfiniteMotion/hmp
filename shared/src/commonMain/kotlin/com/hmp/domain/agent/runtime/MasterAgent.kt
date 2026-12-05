package com.hmp.domain.agent.runtime

import com.hmp.domain.agent.enrich.EnrichTask
import com.hmp.domain.agent.health.AgentHealth
import com.hmp.domain.agent.health.AgentHealthChecker
import com.hmp.domain.agent.health.AgentHealthGate
import com.hmp.domain.agent.health.LlmHealth
import com.hmp.domain.agent.infra.PresenceBus
import com.hmp.domain.agent.infra.PresenceEvent
import com.hmp.domain.agent.infra.SessionStore
import com.hmp.domain.agent.persona.DefaultCompanionProfiles
import com.hmp.domain.agent.policy.AgentPolicy
import com.hmp.domain.agent.policy.AgentPolicyConfig
import com.hmp.domain.agent.policy.PolicyGuard
import com.hmp.domain.agent.policy.TrustLedger
import com.hmp.domain.agent.policy.TrustLevel
import com.hmp.domain.agent.port.AgentKeepAlivePort
import com.hmp.domain.agent.port.AuditLogPort
import com.hmp.domain.agent.port.Capability
import com.hmp.domain.agent.port.CapabilitySnapshot
import com.hmp.domain.agent.port.ConfirmGate
import com.hmp.domain.agent.port.KeepAliveReason
import com.hmp.domain.agent.port.LibraryMutatedNotifier
import com.hmp.domain.agent.port.LlmMessage
import com.hmp.domain.agent.port.LlmTransport
import com.hmp.domain.agent.port.PlaybackObservationBus
import com.hmp.domain.agent.port.toSnapshot
import com.hmp.domain.agent.runtime.i18n.resolvePrompt
import com.hmp.domain.agent.runtime.sub.enrich.EnrichSubAgent
import com.hmp.domain.agent.runtime.sub.hello.HelloSubAgent
import com.hmp.domain.agent.runtime.sub.radio.RadioSubAgent
import com.hmp.domain.agent.runtime.sub.radio.RadioTrigger
import com.hmp.domain.agent.runtime.sub.shared.SubAgent
import com.hmp.domain.agent.tool.bindCapabilityControlTools
import com.hmp.domain.agent.tool.bindCapabilityTools
import com.hmp.domain.agent.tool.spec.ToolRegistry
import com.hmp.domain.music.MusicRepository
import com.hmp.domain.setting.model.AiEndpointConfig
import com.hmp.log.HmpLog
import com.hmp.log.LogTag
import com.hmp.platform.Volatile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Master Agent —— 唯一大脑（设计铁则 F1）。
 *
 * 职责：
 * ① **对话能力**（面向用户）：handleUserMessage() —— 原 AgentOrchestrator.run() 循环，
 *    多轮 LLM 对话 + tool_result 回传 + PolicyGuard 许可门 + ConfirmGate 批量确认 + 审计。
 *    ToolRegistry 全 32 工具（27 基础 + 5 enrich_* ← chatTransport/chatToolRegistry 注入时自动生效）。
 * ② **后台管理**（面向 SubAgent）：startEnrich/stopEnrich/pauseEnrich/resumeEnrich/rescanEnrich ——
 *    Master 只管外部生命周期，SubAgent 自管内部循环（Enrich 拉活/处理/验收/重试、Radio 生成 playlist/续歌）。
 *    AgentScheduler 注册 + SubAgent 注册表。
 * ③ **全局基础设施**：AgentScheduler（priority 仲裁 pause/resume）+ TokenQuotaGate（免费/自定义配额）。
 *
 * 与原 AgentOrchestrator 的关系：
 * AgentOrchestrator.run() 的循环逻辑**完整搬进** handleUserMessage()，AgentOrchestrator 类保留作为
 * 兼容薄壳（内部委托给 MasterAgent），现有 ChatAgentGateway 测试零修改。
 */
private val EMPTY_TOKEN_USAGE = kotlinx.coroutines.flow.MutableStateFlow(TokenSnapshot(used = 0L, quota = 0L))

/**
 * Enrich 的出厂默认策略：静默 + 13 个只读/写标签工具的直接放行白名单。
 *
 * 只在「从未持久化过 enrich 配置」时生效（首次启动 / settingsRepo 为 null）。
 * 2026-11-14 从 `init` 块里的 `?:` 分支搬出来 —— 那里原本夹在 `runBlocking` 中间。
 */
private val DEFAULT_ENRICH_POLICY: AgentPolicyConfig = AgentPolicyConfig(
    trustLevel = com.hmp.domain.agent.policy.TrustLevel.SILENT,
    alwaysAllow = mutableSetOf(
        "library_search", "library_similar", "library_stats", "library_recent_history",
        "library_tags", "library_songs_by_tag", "library_songs_by_artist", "library_songs_by_album",
        "library_artists", "library_albums",
        "song_tags_get", "song_tag_user_add", "song_tag_user_remove",
    ),
)

class MasterAgent internal constructor(
    /** 时间来源（毫秒） */
    private val timeProvider: () -> Long,
    /** 配额闸门（免费总额 / 自定义日限额）：停止信号与看板读它；null = 不设限（测试/老装配）。 */
    internal val quotaGate: com.hmp.domain.agent.quota.TokenQuotaGate? = null,
    /**
     * F12-T1：唯一记账口。一次 LLM 调用写三处 —— 当日累加（tokenCounter）·
     * 窗口占用（各 AgentContextBudget 自行更新）· 明细账本（token_ledger）。
     * null = 不记账（老装配 / 测试）。
     */
    private val tokenMeter: TokenMeter? = null,
    /** 音乐库仓库（富化健康度查询 + enrich 批次派发） */
    private val musicRepository: MusicRepository? = null,

    // ── 对话能力依赖（T 阶段整合，默认 null 表示不启用对话） ──
    /** 对话 LLM 传输实例（热更新：startHello 后用户改配置要能生效） */
    private var chatTransport: LlmTransport? = null,
    /** 对话工具注册表（完整 32 工具：27 基础 + 5 enrich_* 专属） */
    private val chatToolRegistry: ToolRegistry? = null,
    /** 对话许可护栏（PolicyGuard + TrustLedger） */
    private val chatPolicyGuard: PolicyGuard? = null,
    /** 审计日志端口 */
    private val chatAuditLog: AuditLogPort? = null,
    /** 会话存储 */
    private val chatSessionStore: SessionStore? = null,
    /** 会话消息持久化（R3 后半：落工具执行摘要，供下一轮历史读回；null 则跳过） */
    private val agentMessageStore: com.hmp.domain.agent.port.AgentMessageStore? = null,
    /** 存在感总线 */
    private val chatPresenceBus: PresenceBus? = null,
    /** 观测面总线：转给电台，用于编排动作期间静默（避免自己的操作被当成用户行为） */
    private val observationBus: PlaybackObservationBus? = null,
    /**
     * 保活端口（F11-L1）—— agent 运行时向平台声明"我需要留在后台"。
     * null（测试 / Desktop / 未接线）→ 全部调用静默跳过。见 `design/agent-lifecycle.md`。
     */
    private val keepAlivePort: AgentKeepAlivePort? = null,
    // ── Enrich 后台能力依赖（默认 null；startEnrich 时可单独传入覆盖） ──
    /** EnrichSubAgent 的独立 LLM 传输实例（方案 B：每 Agent 一 Transport） */
    private val enrichTransport: LlmTransport? = null,
    // ── Per-Agent LLM Endpoint Config（独立端点：每 Agent 可不同 model/key） ──
    /** 全局默认 LLM 端点（向后兼容：不传 per-Agent config 时全部用它） */
    private val defaultLlmConfig: AiEndpointConfig? = null,
    /** 主对话端点（2026-11-14：配置页允许为 master 单独配置，此前只保存不生效） */
    private var masterConfig: AiEndpointConfig? = defaultLlmConfig,
    /** Enrich 端点 */
    private var enrichConfig: AiEndpointConfig? = defaultLlmConfig,
    /** Hello 端点 */
    private var helloConfig: AiEndpointConfig? = defaultLlmConfig,
    /** Radio 端点 */
    private var radioConfig: AiEndpointConfig? = defaultLlmConfig,

    // ── Radio 电台能力依赖（M6-T1；默认 null，startRadio 时需要非 null） ──
    /** RadioSubAgent 的独立 LLM 传输实例（方案 B：每 Agent 一 Transport） */
    private val radioTransport: LlmTransport? = null,
    /** 播放控制端口（电台续歌 SILENT） */
    private val playbackPort: com.hmp.domain.agent.port.PlaybackCommandPort? = null,
    /** 当前播放上下文提供者（电台种子自动提取） */
    private val nowPlayingProvider: com.hmp.domain.agent.port.NowPlayingContextProvider? = null,

    // ── Hello 门面副驾驶能力依赖 ──
    /** HelloSubAgent 的独立 LLM 传输实例（方案 B：每 Agent 一 Transport） */
    private val helloTransport: LlmTransport? = null,

    // ── Agent 配置持久化（可选；null 则 config 只在 MasterAgent 实例存活期间有效） ──
    /** AgentPolicyConfig DataStore 读写（per-Agent 信任档位 + 永远允许白名单） */
    private val settingsRepo: com.hmp.domain.setting.SettingsRepository? = null,

    // ── W0: HelloSubAgent 持久化 DAO（可选；null 降级内存卡池 + 内存报告叙事） ──
    private val helloCardCacheDao: com.hmp.data.database.HelloCardCacheDao? = null,
    private val helloReportNarrativeDao: com.hmp.data.database.HelloReportNarrativeDao? = null,

    // ── 用户认识模块（画像）—— Master 的常驻子系统（契约 v3.6 §4.6）──
    /**
     * v3.6 起画像**归属 Master**：不再单独注册 Koin 单例、不再以"可空引用"挂靠，
     * 三个 DAO 由装配方注入、实例在这里构建，经 [userMemory] 对外暴露。
     * 依赖不齐（musicRepository 或 DAO 缺位，测试/旧装配路径）则为 null ——
     * 所有画像链路对 null 静默跳过，画像失败永不拖垮 Master。
     */
    private val userProfileEvidenceDao: com.hmp.data.database.UserProfileEvidenceDao? = null,
    private val userProfilePortraitDao: com.hmp.data.database.UserProfilePortraitDao? = null,
    private val userProfileNarrativeDao: com.hmp.data.database.UserProfileNarrativeDao? = null,
    /** 画像一次刷写的事务入口（D5-12）；缺省为空 = 画像仍可跑，只是没有原子性。 */
    private val profileTransactionRunner: com.hmp.domain.backup.TransactionRunner? = null,
) : LibraryMutatedNotifier {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // 健康门控（2026-11-11）：Master 无条件创建，但后台服务要先过自检；
    // 配置 / 曲库变化时重检（见 updateAiConfig / onLibraryMutated）。
    private val healthChecker = AgentHealthChecker(
        settingsRepository = settingsRepo,
        quotaGate = quotaGate,
        musicRepository = musicRepository,
        timeProvider = timeProvider,
        enrichEnabledProvider = { enrichPolicyConfig.enabled },
    )
    private val healthGate = AgentHealthGate(healthChecker) { health -> applyHealth(health) }

    /**
     * 用户认识模块（画像）—— Master 的**常驻子系统**（契约 v3.6 §4.6）。
     *
     * 规则与存储全在 [UserMemory]；Master 只负责两条 LLM 链路（叙事重生成、
     * 对话抽取）的发起与 system prompt 注入的搬运。UI / 工具 / Gateway 统一从
     * 这里取（`masterAgent.userMemory`），不再有第二条注入路径。
     */
    val userMemory: com.hmp.domain.agent.profile.UserMemory? = run {
        val repo = musicRepository
        val evidence = userProfileEvidenceDao
        val portrait = userProfilePortraitDao
        if (repo != null && evidence != null && portrait != null) {
            com.hmp.domain.agent.profile.UserMemory(
                musicRepository = repo,
                evidenceDao = evidence,
                portraitDao = portrait,
                narrativeDao = userProfileNarrativeDao,
                auditLog = chatAuditLog,
                timeProvider = timeProvider,
                transactionRunner = profileTransactionRunner,
            )
        } else {
            null
        }
    }

    // ═══ M6-T2/M6-T3：Radio 事件监听状态 ═══

    /**
     * 队列见底阈值：低于此值触发补歌。
     *
     * 见 `docs/archive/7_x/7_2/design/agent-radio.md` §7.5（D2）—— 补歌是**保底出声**，不走模型判断：
     * 无端点时直接本地补，有端点时第 3 步接入 judge 后先问风格、失败退回本地。
     * 当前决策内核尚未落地，因此这里只有本地补歌一条路径。
     */
    private val queueLowThreshold = 2

    // ═══ F11：运行时保活诉求（agent 活跃 → 平台保持进程存活）═══

    /**
     * 电台保活诉求是否已声明。**幂等守卫**——只在真变化时通知端口，
     * 避免电台每次队列刷新都打一次平台调用。
     */
    @Volatile private var radioKeepAliveActive = false

    /**
     * 声明 / 撤销电台保活诉求（F11-L1）。
     *
     * 电台会话活跃 = 进程必须留在后台（含"等模型出队列"的无音频窗口）。
     * 端口为 null 时静默跳过，异常不外抛（保活失败不该拖垮电台）。
     */
    private fun updateRadioKeepAlive(active: Boolean) {
        if (radioKeepAliveActive == active) return
        radioKeepAliveActive = active
        runCatching { keepAlivePort?.setKeepAlive(KeepAliveReason.RADIO_ACTIVE, active) }
            .onFailure { e -> HmpLog.w(LogTag.AgentMaster, e) { "🤖 keepAlive port failed (non-fatal)" } }
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] radio keep-alive=$active" }
    }

    /** 标记 Radio 事件监听是否已启动（避免多次 startRadio 重复 launch） */
    @Volatile private var radioListenersStarted: Boolean = false

    /** 观测面 trackSettled listener 协程引用（stopRadio 时 cancel） */
    private var radioSettledListenerJob: kotlinx.coroutines.Job? = null

    /** 观测面 pauseEvents listener 协程引用（stopRadio 时 cancel） */
    private var radioPauseListenerJob: kotlinx.coroutines.Job? = null

    /** trackChangeEvents (DjBlank) listener 协程引用（stopRadio 时 cancel） */
    private var radioTrackChangeListenerJob: kotlinx.coroutines.Job? = null

    /** radio 运行时，RadioSubAgent.radioState 的值会被转发到这里。固定实例（UI 层 remember 缓存的是同一个）。 */
    private val _radioState = MutableStateFlow<com.hmp.domain.agent.runtime.sub.radio.RadioState?>(null)
    val radioState: StateFlow<com.hmp.domain.agent.runtime.sub.radio.RadioState?> = _radioState

    /**
     * 电台卡片状态（C1：卡片是 agent 唯一的存在面）。固定信息与动态信息已由 RadioSubAgent 分开。
     *
     * 之前 RadioCard 去 HelloSubAgent 的 cards 里找 RADIO_STATUS，而那张卡早已拆到 UI 层、
     * 且只在 HelloSlideCards 里本地构建，从来没进过 cards 流 —— 那两行是死代码。
     */
    private val _radioCardState = MutableStateFlow(com.hmp.domain.agent.runtime.sub.radio.RadioCardState(null, 0, null, null))
    val radioCardState: StateFlow<com.hmp.domain.agent.runtime.sub.radio.RadioCardState> = _radioCardState

    /** 卡片状态转发协程（stopRadio 时 cancel）。 */
    private var radioCardStateForwarderJob: kotlinx.coroutines.Job? = null

    /**
     * 电台镜像队列的固定转发流。RadioSubAgent 每次开播都新建实例，UI 层 remember 缓存的
     * 必须是这个固定 StateFlow——直接透传子代理的 playlist 会缓存到旧实例/空流，
     * LLM 返回落 seedWhy/whys 后卡片永远收不到（真机已踩）。
     */
    private val _radioPlaylist = MutableStateFlow<List<com.hmp.domain.agent.runtime.sub.shared.RadioTrack>>(emptyList())
    val radioPlaylist: StateFlow<List<com.hmp.domain.agent.runtime.sub.shared.RadioTrack>> = _radioPlaylist

    /** 镜像队列转发协程（stopRadio 时 cancel）。 */
    private var radioPlaylistForwarderJob: kotlinx.coroutines.Job? = null

    /**
     * 电台短时消息的**固定转发流**。与 [_radioPlaylist] 同一教训：RadioSubAgent 每档重建，
     * UI 缓存子代理的 `messageFlow` 会在首帧/换代后拿到空流，短时消息永不显示。
     */
    private val _radioMessage =
        MutableStateFlow<com.hmp.domain.agent.runtime.sub.radio.RadioMessage?>(null)
    val radioMessage: StateFlow<com.hmp.domain.agent.runtime.sub.radio.RadioMessage?> = _radioMessage

    /** 短时消息转发协程（stopRadio 时 cancel）。 */
    private var radioMessageForwarderJob: kotlinx.coroutines.Job? = null

    /**
     * G6：每日推荐 / 私人推荐列表的**固定转发流**。
     *
     * HelloSubAgent 是 Koin 初始化时异步 startHello 出来的，UI 首帧拿子代理的流可能为 null；
     * 且 stopHello/重建会换新实例。所以 UI 必须记住这个固定 StateFlow，而不是透传子代理的流
     * ——与 `_radioPlaylist` 同一教训（直接透传会缓存到空流/旧实例）。
     */
    private val _dailyRecommendList =
        MutableStateFlow<com.hmp.domain.agent.card.RecommendListPayload?>(null)
    val dailyRecommendList: StateFlow<com.hmp.domain.agent.card.RecommendListPayload?> = _dailyRecommendList
    private val _privateRecommendList =
        MutableStateFlow<com.hmp.domain.agent.card.RecommendListPayload?>(null)
    val privateRecommendList: StateFlow<com.hmp.domain.agent.card.RecommendListPayload?> = _privateRecommendList

    /** 推荐列表转发协程（stopHello 时 cancel）。 */
    private var recommendListForwarderJob: kotlinx.coroutines.Job? = null

    /**
     * Hello 卡片流的**固定转发流**。HelloSubAgent 由 Master 初始化时异步启动、stop/重建会换实例，
     * UI 首帧直接透传 `helloAgent.cards` 会缓存到空流/旧实例（同 [_radioPlaylist] 的教训）。
     */
    private val _helloCards =
        MutableStateFlow<List<com.hmp.domain.agent.card.SlideCard>>(emptyList())
    val helloCards: StateFlow<List<com.hmp.domain.agent.card.SlideCard>> = _helloCards

    /** Hello 卡片转发协程（stopHello 时 cancel）。 */
    private var helloCardsForwarderJob: kotlinx.coroutines.Job? = null

    /**
     * Enrich 进度的**固定转发流**。EnrichSubAgent 按需创建/重建，UI 不能缓存子代理的
     * `progressState`（否则 ENRICH 卡冻结在首帧的 IDLE/旧实例）。
     */
    private val _enrichProgress =
        MutableStateFlow(com.hmp.domain.agent.runtime.sub.enrich.EnrichProgress.IDLE)
    val enrichProgress: StateFlow<com.hmp.domain.agent.runtime.sub.enrich.EnrichProgress> = _enrichProgress

    /** Enrich 进度转发协程（stopEnrich 时 cancel）。 */
    private var enrichProgressForwarderJob: kotlinx.coroutines.Job? = null

    /** Enrich 的 Scheduler 门闩（单例：随实例创建一次，跨运行复用）。 */
    private var enrichStopSignal: com.hmp.domain.agent.runtime.SchedulerStopSignal? = null

    /** 应用销毁中：runLoop 完成回调不做业务分派（此时 scope 正在被 cancel）。 */
    @Volatile
    private var shuttingDown = false

    /**
     * 上一段电台对话（**进程内，不落盘**）。
     *
     * 电台子代理每次开电台都新建实例，所以这份快照只能放在这里。
     * 命中复用条件时直接续上对话，省掉曲库视图那次最贵的上下文组装。
     * 仅内存、且情境换代（时段变化）或超过 REUSE_BACKSTOP_MS 兜底作废 —— 不违反 C2（不写长期偏好）。
     */
    private var retainedRadio: com.hmp.domain.agent.runtime.sub.radio.RadioConversation? = null

    /** 转发协程——把 RadioSubAgent.radioState → _radioState。stopRadio 时 cancel。 */
    private var radioStateForwarderJob: kotlinx.coroutines.Job? = null

    /** 全局唯一调度器（F3） */
    internal val scheduler = AgentScheduler()

    /**
     * 看板用：今日 Token 用量快照（门面）。
     *
     * **F13**：UI 只需要「用了多少 / 配额多少」这个**数据形状**，不需要引擎计数器本身。
     * 暴露这一条即可把 `tokenCounter`（及 [GlobalTokenCounter]）收敛为 internal。
     */
    val tokenUsage: kotlinx.coroutines.flow.StateFlow<TokenSnapshot>
        get() = quotaGate?.usage ?: EMPTY_TOKEN_USAGE

    // ═══ per-Agent 持久化配置（AgentPolicyConfig v0→v1：从 2 字段扩展到 6 字段）═══
    // 2026-11-14：**构造期零 IO**。原先 init 块里用 5 个串行 runBlocking 读 DataStore，
    // 而 MasterAgent 首次注入点是首页 HomeViewModel —— 等于冷启动进首页就阻塞主线程 5 次读盘。
    // 现在字段直接给出厂默认值，真值由 initialize() 在 lifecycleScope 的后台协程里加载
    // （见 loadPolicyConfigs）。initialize() 之前读到的就是下面这些默认值，
    // UI 配置页远晚于此，不受影响。
    //
    // @Volatile：setter 由 UI 线程写、getAgentPolicyConfig 由引擎协程读，单例化后字段活到进程结束。

    /** Master 对话 Agent 的完整配置（trustLevel + alwaysAllow + temperature + runtimeParams + promptOverrides + preferredLang + enabled） */
    @Volatile
    private var masterPolicyConfig: AgentPolicyConfig = AgentPolicyConfig()

    /** Enrich 后台 Agent 的完整配置 */
    @Volatile
    private var enrichPolicyConfig: AgentPolicyConfig = DEFAULT_ENRICH_POLICY

    /** Radio SubAgent 的完整配置（v1 新增） */
    @Volatile
    private var radioPolicyConfig: AgentPolicyConfig = AgentPolicyConfig()

    /** Hello SubAgent 的完整配置（v1 新增） */
    @Volatile
    private var helloPolicyConfig: AgentPolicyConfig = AgentPolicyConfig()

    /** 全局 Agent 配置（人格选择 / 配额 / 语言 / 语音开关） */
    @Volatile
    private var globalAgentConfig: GlobalAgentConfig = GlobalAgentConfig()

    // ── 对话级后台副作用（单飞）──
    // 连发多条消息时，画像叙事重生成 / 偏好抽取不应并发抢配额；
    // 它们属于「这一轮对话」，但挂在长寿命 scope 上，所以要有人看着。
    private var narrativeRegenJob: kotlinx.coroutines.Job? = null
    private var dialogueExtractionJob: kotlinx.coroutines.Job? = null

    // ── 持久化辅助方法 ─
    // 改一次立存（2026-11-11）：alwaysAllow / trustLevel / 手动调档都在变更点调用本方法，
    // 不再等对话正常结束；写盘前取快照，避免把仍在被修改的活引用交给异步协程。
    private fun persistMasterPolicyAsync() {
        val repo = settingsRepo ?: return
        val snapshot = masterPolicyConfig.snapshot()
        scope.launch { repo.saveAgentPolicyConfig("master", snapshot) }
    }
    private fun persistEnrichPolicyAsync() {
        val repo = settingsRepo ?: return
        val snapshot = enrichPolicyConfig.snapshot()
        scope.launch { repo.saveAgentPolicyConfig("enrich", snapshot) }
    }
    private suspend fun persistEnrichPolicy() {
        settingsRepo?.saveAgentPolicyConfig("enrich", enrichPolicyConfig.snapshot())
    }

    // ── 公开 getter（供 UI 层读配置）──
    fun getGlobalAgentConfig(): GlobalAgentConfig = globalAgentConfig
    fun getAgentPolicyConfig(role: String): AgentPolicyConfig = when (role) {
        "master" -> masterPolicyConfig
        "enrich" -> enrichPolicyConfig
        "radio" -> radioPolicyConfig
        "hello" -> helloPolicyConfig
        else -> AgentPolicyConfig()
    }

    // ── 公开 setter（供 UI 层写配置回 DataStore）──

    /** 把修改后的 AgentPolicyConfig 写回 DataStore + 更新 MasterAgent 内部持有引用。 */
    suspend fun saveAgentPolicyConfig(role: String, config: AgentPolicyConfig) {
        when (role) {
            "master" -> masterPolicyConfig = config
            "enrich" -> enrichPolicyConfig = config
            "radio" -> radioPolicyConfig = config
            "hello" -> helloPolicyConfig = config
        }
        settingsRepo?.saveAgentPolicyConfig(role, config)
    }

    /** 更新 globalAgentConfig 并写回 DataStore。 */
    suspend fun saveGlobalAgentConfig(config: GlobalAgentConfig) {
        // 内存引用同步更新（避免下次 init 前 getter 仍返回旧值）
        globalAgentConfig = config
        // 记忆开关实时生效：关闭时立即清空已存记忆、打开时恢复读取
        userMemory?.memoryEnabled = config.memoryEnabled
        if (!config.memoryEnabled) userMemory?.clear()
        settingsRepo?.saveGlobalAgentConfig(config)
    }

    /** SubAgent 注册表（F1：Master 持有，子Agent 不能自注册）。
     *
     * 预留键位：
     * - "enrich" → EnrichSubAgent（自循环 Worker）
     * - "radio"  → RadioSubAgent（自循环 Worker，M6）
     */

    /**
     * 子 Agent 注册表（D6-04）。写路径只能走 [installSubAgent] / [clearSubAgents]
     * （内部由 [SubAgentRegistry] 串行化 + 快照替换）；读侧拿到的是不可变快照，
     * 任意线程并发读都安全，也不会 `ConcurrentModificationException`。
     *
     * 单例（2026-11-13）：实例只装不卸，`clearSubAgents()` 仅进程销毁时调用。
     */
    private val subAgentRegistry = SubAgentRegistry()
    private val _subAgents: Map<String, com.hmp.domain.agent.runtime.sub.shared.SubAgent>
        get() = subAgentRegistry.entries
    internal val subAgents: Map<String, com.hmp.domain.agent.runtime.sub.shared.SubAgent> get() = _subAgents

    /**
     * 所有能力的**只读快照**（2026-11-13，C 类收口）—— 不再交 `Capability` / `SubAgent` 实例。
     * Tool 层（`capability_status`）用它做一次性查询。
     */
    fun capabilitySnapshots(): Map<String, CapabilitySnapshot> = _subAgents.values
        .filterIsInstance<Capability>()
        .associate { it.capabilityName to it.stateFlow.value.toSnapshot(it.capabilityName) }

    /** 单个能力的**快照流**（给 UI 订阅）；实例与可写入口都不外泄。 */
    fun capabilityState(name: String): Flow<CapabilitySnapshot>? = (_subAgents[name] as? Capability)
        ?.stateFlow
        ?.map { it.toSnapshot(name) }

    // ── SubAgent 生命周期保护 ──

    /** startEnrich/stopEnrich 的 Mutex——防止并发创建多个 EnrichSubAgent */
    private val enrichLifecycleMutex = Mutex()

    /** Enrich runLoop 协程 Job 跟踪——旧实例完全退出后才能启动新的 */
    private var enrichRunLoopJob: kotlinx.coroutines.Job? = null

    /** Hello 生命周期保护（同上） */
    private val helloLifecycleMutex = Mutex()
    private var helloRunLoopJob: kotlinx.coroutines.Job? = null

    /** Hello 的 Scheduler 门闩（单例：随实例创建一次，跨运行复用）。 */
    private var helloStopSignal: com.hmp.domain.agent.runtime.SchedulerStopSignal? = null

    /** Radio 生命周期保护（同上） */
    private val radioLifecycleMutex = Mutex()
    private var radioRunLoopJob: kotlinx.coroutines.Job? = null

    /** Radio 的 Scheduler 门闩（单例：随实例创建一次，跨运行复用）。 */
    private var radioStopSignal: com.hmp.domain.agent.runtime.SchedulerStopSignal? = null

    // ── 子 Agent 注册表的写路径（D6-04）──
    private suspend fun installSubAgent(key: String, agent: com.hmp.domain.agent.runtime.sub.shared.SubAgent) = subAgentRegistry.put(key, agent)

    private suspend fun clearSubAgents() = subAgentRegistry.clear()

    // ===== 生命周期 =====

    /** 内部生命周期作用域——供同一模块内的装配代码（`SharedModules` 的 `.also`）launch 协程用。
     *  shutdown() 时会 cancel 此 scope，防止热监听协程泄漏。
     *
     *  F13：装配已归属 `:shared`，故本属性收为 internal（UI 不再需要引擎生命周期作用域）。 */
    internal val lifecycleScope: kotlinx.coroutines.CoroutineScope =
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default + kotlinx.coroutines.SupervisorJob())

    /**
     * 库变更通知（契约 §4.1.4 事件驱动，v3.6 收口）。
     *
     * UI 层（`LibraryScanUseCase` / 曲库屏级 VM）只发「库变了」这个**命令**，不直接触碰 [userMemory] 的
     * 内部方法 —— 统一走 [ensureProfileReady] 让 Master 协调完整的画像重建链路
     * （曲库侧写 → 行为侧写 → 叙事过期检查）。fire-and-forget：画像失败不影响库操作本身。
     */
    override fun onLibraryMutated() {
        scope.launch {
            ensureProfileReady(forceBehavior = true, source = "library_mutated")
            // 曲库变了（可能是首次扫描完成）→ 重检，满足条件就把富化 / 画像拉起来。
            healthGate.evaluate()
        }
    }

    /**
     * 应用回到前台（含冷启动后首次进入）：重跑一次健康自检。
     *
     * 冷启动的 `initialize()` 已经 evaluate 过一次；这里补的是「App 不重启、跨天导致
     * 每日限额重置」这类**既没有配置变化、也没有曲库变化**的状态变化。否则额度回来了，
     * 四个入口虽能立刻放行，之前被门控跳过的 Hello / 富化 / 画像仍不会自己补起来。
     *
     * fire-and-forget；`applyHealth` 与三个 `start*` 全部幂等，重复回前台只会多一次自检。
     */
    fun onAppForeground() {
        scope.launch { healthGate.evaluate() }
    }

    /**
     * R3 后半：把本轮已执行工具折成一条提示落库，供下一轮 `buildHistory()` 读回。
     *
     * 用 `renderHint = tool_summary` 标记（B 方案：不扩 role 契约、不存完整 tool 轮次），
     * UI 渲染历史时过滤掉，只给模型看。取消路径由 `ReActLoop` 的 `finally` +
     * `NonCancellable` 保证必达。
     */
    private suspend fun persistToolRunSummary(tools: List<com.hmp.domain.agent.runtime.ToolExecutionRecord>) {
        val store = agentMessageStore ?: return
        val summary = com.hmp.domain.agent.runtime.buildToolRunSummary(tools) ?: return
        val sessionId = runCatching { store.currentOrNewSessionId() }.getOrNull() ?: return
        runCatching {
            store.append(
                com.hmp.domain.agent.port.StoredAgentMessage(
                    sessionId = sessionId,
                    role = "agent",
                    content = summary,
                    renderHint = com.hmp.domain.agent.port.TOOL_SUMMARY_RENDER_HINT,
                    createdAt = timeProvider(),
                ),
            )
        }.onFailure { e ->
            HmpLog.w(LogTag.AgentMaster, e) { "🤖 [Master] persistToolRunSummary failed (non-fatal)" }
        }
    }

    /**
     * 对话首轮上下文组装时的画像预刷新（F9-T1）。
     *
     * ChatAgentGateway.buildFirstTurnContext() 需要**同步**拿到最新画像（先刷新再读），
     * 所以这个入口是 suspend 阻塞版本，不是 fire-and-forget。
     * 内部走 [ensureProfileReady] 完整链路，但**不传 forceBehavior**（20h 闸门自然起作用，
     * 避免每次对话都重跑行为建模）。
     */
    suspend fun ensureProfileReadyForFirstTurn() {
        ensureProfileReady(source = "first_turn")
    }

    /**
     * 画像链路统一入口（F9-T1 冷启动收口）。
     *
     * 任何需要"确保画像就绪"的场景（库变更 / 对话结束 / 应用启动）都走这里，
     * 外部不直接调 [UserMemory] 的 refresh* 方法。
     *
     * 内部协调顺序：
     * 1. refreshFromLibrary   —— 曲库侧写（幂等：没变化零写）
     * 2. refreshBehavior      —— 行为侧写（默认 20h 闸门；force=true 可破）
     * 3. maybeRegenerateNarrative —— 叙事过期检查（有 AI endpoint + factsHash 变了才跑）
     */
    private suspend fun ensureProfileReady(forceBehavior: Boolean = false, source: String = "unknown") {
        val profile = userMemory ?: run {
            HmpLog.w(LogTag.AgentMaster) { "🤖 ensureProfileReady($source): userMemory null, skip" }
            return
        }
        runCatching {
            val libCount = profile.refreshFromLibrary()
            val behCount = profile.refreshBehavior(force = forceBehavior)
            HmpLog.i(LogTag.AgentMaster) { "🤖 ensureProfileReady($source): lib=$libCount, beh=$behCount, forceBeh=$forceBehavior" }
            // 有侧写数据才检查叙事（没有就不浪费 AI 调用）
            if (profile.currentPortraits().isNotEmpty()) {
                maybeRegenerateNarrativeSync()
            }
        }.onFailure { e ->
            HmpLog.w(LogTag.AgentMaster, e) { "🤖 ensureProfileReady($source) failed (non-fatal)" }
        }
    }

    /**
     * 加载 5 份 per-Agent 策略配置与全局配置（2026-11-14 从 `init` 块的 5 个 `runBlocking` 搬来）。
     *
     * 全是 DataStore 读，**必须在后台协程执行** —— `initialize()` 由全局装配在
     * `master.lifecycleScope.launch` 里调用，满足这个前提（见 `SharedModules`）。
     * `settingsRepo` 为 null（测试装配）时保持出厂默认值不变。
     */
    private suspend fun loadPolicyConfigs() {
        val repo = settingsRepo ?: run {
            HmpLog.w(LogTag.AgentMaster) { "🤖 [Master] settingsRepo null → policy configs stay at factory defaults" }
            return
        }
        masterPolicyConfig = repo.getAgentPolicyConfig("master")
        enrichPolicyConfig = repo.getAgentPolicyConfig("enrich")
        radioPolicyConfig = repo.getAgentPolicyConfig("radio")
        helloPolicyConfig = repo.getAgentPolicyConfig("hello")
        globalAgentConfig = repo.getGlobalAgentConfig()
    }

    /**
     * Master 初始化（应用启动时调用）：
     * ① 启动 Scheduler 仲裁循环
     * ② 注册自己（priority=1，永不暂停）
     * ③ 检测富化健康度 → 决定是否创建 Enrich
     */
    internal suspend fun initialize() {
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] initialize start" }

        // 配额先回填：UI 的置灰/余量依赖它，别等第一次 LLM 调用才发现用量是 0
        runCatching { quotaGate?.snapshot() }

        // 2026-11-14：policy / global 配置在这里加载（原 init 块的 5 次 runBlocking）。
        // 必须在下面的健康检查之前 —— 它要读 enrichEnabled / memoryEnabled 等字段。
        loadPolicyConfigs()

        // 保留窗口清理（2026-11-14）：聊天记录 / 审计 / 报告叙事三表原本只增不减。
        // 放在启动后台协程里，失败不影响启动。
        runCatching {
            val now = timeProvider()
            val messages = agentMessageStore?.pruneBefore(now - AGENT_MESSAGE_RETENTION_MS) ?: 0
            val audits = chatAuditLog?.pruneBefore(now - AGENT_AUDIT_RETENTION_MS) ?: 0
            val narratives = helloReportNarrativeDao?.deleteOlderThan(now - HELLO_NARRATIVE_RETENTION_MS) ?: 0
            if (messages + audits + narratives > 0) {
                HmpLog.i(LogTag.AgentMaster) {
                    "🤖 [Master] retention pruned: messages=$messages audits=$audits narratives=$narratives"
                }
            }
        }.onFailure { e -> HmpLog.w(LogTag.AgentMaster, e) { "🤖 [Master] retention prune failed (non-fatal)" } }

        // ── 加载 Per-Agent LLM Endpoint Config（null = 跟随全局） ──
        settingsRepo?.let { repo ->
            val globalConfig = repo.getActiveAiConfig()
            masterConfig = repo.getAgentEndpointConfig("master")?.takeIf { it.isConfigured } ?: globalConfig
            enrichConfig = repo.getAgentEndpointConfig("enrich")?.takeIf { it.isConfigured } ?: globalConfig
            radioConfig = repo.getAgentEndpointConfig("radio")?.takeIf { it.isConfigured } ?: globalConfig
            helloConfig = repo.getAgentEndpointConfig("hello")?.takeIf { it.isConfigured } ?: globalConfig
            HmpLog.i(LogTag.AgentMaster) {
                "🤖 [Master] per-Agent config loaded: master=${masterConfig != null}, " +
                    "enrich=${enrichConfig != null}, radio=${radioConfig != null}, hello=${helloConfig != null}"
            }
        } ?: run {
            HmpLog.w(LogTag.AgentMaster) { "🤖 [Master] settingsRepo null → all per-Agent configs stay null (defer to SubAgent defaults)" }
        }

        // 记忆开关：启动时同步给 UserMemory（关闭则不自动建模/读取）
        userMemory?.memoryEnabled = globalAgentConfig.memoryEnabled

        // F9-A0：绑定 CapabilityStatusTool 到 ToolRegistry
        // 使用 chatToolRegistry 字段（Koin 构造时注入），避免在 Koin .also 块里再 get() 引发循环
        chatToolRegistry?.bindCapabilityTools { capabilitySnapshots() }
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] CapabilityStatusTool bound (capabilities=${capabilitySnapshots().keys})" }

        // 2026-11-11：能力控制工具 —— builtinIntents 删除后，电台 / 富化的启停只能经 LLM 工具完成。
        chatToolRegistry?.bindCapabilityControlTools(
            radioStart = { seed ->
                val tracks = runCatching { startRadio(seed, RadioTrigger.CHAT_INPUT) }.getOrNull()
                if (tracks.isNullOrEmpty()) "电台没有启动成功（队列为空）。" else "电台已开始，共 ${tracks.size} 首。"
            },
            radioStop = {
                stopRadio()
                "电台已停止。"
            },
            radioResume = {
                resumeRadio()
                "电台继续播放了。"
            },
            enrichStart = { target ->
                startEnrich(target)
                "富化已启动。"
            },
            enrichStop = {
                stopEnrich()
                "富化已停止。"
            },
            enrichPause = {
                pauseEnrich()
                "富化已暂停。"
            },
            enrichResume = {
                resumeEnrich()
                "富化已恢复。"
            },
            enrichRescan = { target ->
                rescanEnrich(target)
                "正在重新扫描未覆盖的歌曲。"
            },
        )
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] CapabilityControlTools bound (radio/enrich)" }

        // ① 注册自己（2026-11-14：Scheduler 已收窄为注册表，不再有仲裁循环）
        scheduler.registerAgent(
            AgentRegistration(
                agentId = "master",
                priority = AgentPriority.MASTER,
                onResume = { /* Master 永不暂停 */ },
            ),
        )
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] registered with Scheduler priority=1" }

        // ③ 健康门控：先自检，再决定要不要拉起后台服务。
        // 不通过（没配置、额度耗尽、空库）就不启；等配置 / 曲库变化时重检。
        healthGate.evaluate()
    }

    /**
     * 统一入口门槛（2026-11-12）：四个入口读**同一份**健康检查结果。
     *
     * 之前 `llmReady()` 只看配置是否完整，而 `applyHealth()` 看的是 canEnrich
     * （配置 + 额度 + 曲库 + 用户开关）—— 两套条件导致空库 / 额度耗尽时，
     * UI 直调与工具调用仍能绕过门控把 Enrich 拉起来。现在起点都收敛到 [AgentHealth]。
     *
     * 用 inspect()（只读、不加锁、不触发 applyHealth）而不是 evaluate()：
     * 后者会回调 applyHealth → start* → 本方法，加锁会自锁、触发回调会递归。
     */
    private suspend fun health(): AgentHealth = healthGate.inspect()

    /**
     * 健康检查结果 → 实际动作。全部幂等（`start*` 自己会判断是否已在跑），
     * 所以「启动时」与「状态变化后重检」可以走同一条路径。
     */
    private suspend fun applyHealth(health: AgentHealth) {
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] health: ${health.summary()}" }

        // Hello 是 LLM agent：没有可用模型就不启动，避免只做模板渲染还占调度位。
        // 没启动时页面仍有卡 —— HelloCardsViewModel 从 hello_card_cache 读今日已生成的卡。
        if (health.canHello) {
            runCatching { startHello() }
                .onFailure { e -> HmpLog.w(LogTag.AgentMaster, e) { "🤖 [Master] startHello failed (non-fatal)" } }
        } else {
            HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] skip hello (llm=${health.llm}, library=${health.library})" }
        }

        // 富化：需要 LLM + 有歌。
        if (health.canEnrich) {
            runCatching { startEnrich(null) }
                .onFailure { e -> HmpLog.w(LogTag.AgentMaster, e) { "🤖 [Master] startEnrich failed (non-fatal)" } }
        } else {
            HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] skip enrich (llm=${health.llm}, library=${health.library})" }
        }

        // 画像：只看记忆开关（2026-11-14 决策 B）。
        // 本地侧写（曲库形态 / 行为）全是 LibraryModeler / BehaviorModeler 的计算，零 LLM；
        // 只有叙事段需要模型，而 maybeRegenerateNarrativeSync 自己会检查 transport 与 isConfigured。
        // 此前这里要求 canChat（= 必须有 LLM），导致不填 Key 的用户永远没有人格卡 —— 门槛装反了。
        if (health.memoryEnabled) {
            scope.launch { ensureProfileReady(source = "health_gate") }
        }
    }

    /** 应用销毁时调用，清理所有 SubAgent（suspend 版本——内部调 scheduler/SubAgent.shutdown 需协程） */
    internal suspend fun shutdown() {
        shuttingDown = true
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] shutdown" }
        _subAgents.values.forEach { it.shutdown() }
        cancelAllRunLoopJobs()
        clearSubAgents()
        lifecycleScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        cancelMasterScope()
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] shutdown complete" }
    }

    /**
     * 应用生命周期绑定用的非 suspend 清理。
     * 各平台终止入口（Android onTerminate / Desktop close / iOS deinit）可直接调，
     * JVM shutdown hook 里用 runBlocking 包一下也可以。
     * 核心逻辑就是 cancel 所有 runLoop Job —— runLoop 里的 while(isActive) 会自然退出。
     */
    fun close() {
        shuttingDown = true
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] close (non-suspend)" }
        cancelAllRunLoopJobs()
        // close() 不是 suspend：单次引用替换即可，读侧拿到的是新快照
        subAgentRegistry.clearNow()
        lifecycleScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        cancelMasterScope()
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] close complete" }
    }

    /**
     * D6-02：主作用域里的 7 个转发/监听协程（radioStateForwarder、radioPlaylistForwarder、
     * radioSettled/Pause/TrackChangeListener、recommendListForwarder …）全是 `scope.launch`，
     * 只 cancel `lifecycleScope` 动不到它们。平台若直接 terminate → `close()`（没走 stopRadio），
     * 这些协程会继续观察 StateFlow、占 CPU 与电量，移动端还可能拖住进程退出。
     *
     * `scope` 到这里已是终态（close/shutdown 之后 Master 不再复用），整域取消。
     */
    private fun cancelMasterScope() {
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    /** 供 D6-02 判据：主作用域里还活着的子协程数 —— [close] / [shutdown] 之后必须为 0。 */
    internal fun activeScopeChildren(): Int = scope.coroutineContext[kotlinx.coroutines.Job]?.children?.count { it.isActive } ?: 0

    private fun cancelAllRunLoopJobs() {
        enrichRunLoopJob?.cancel()
        enrichRunLoopJob = null
        radioRunLoopJob?.cancel()
        radioRunLoopJob = null
        helloRunLoopJob?.cancel()
        helloRunLoopJob = null
    }

    // ===== Enrich 管理（F1：Master 唯一决策） =====

    /**
     * 创建并启动 EnrichSubAgent（F1：只有 Master 能下令）。
     *
     * EnrichSubAgent 是自循环 Worker——内部拉活/处理/验收/重试全自己管，
     * Master 只负责外部生命周期：创建/注册 Scheduler/启动 runLoop。
     *
     * 完整链路：
     * 1. 创建 AgentContextBudget（窗口全 Agent 统一 64K，见 EngineDefaults.AGENT_CONTEXT_WINDOW）+ SchedulerStopSignal
     * 2. 实例化 EnrichSubAgent → 放进 _subAgents["enrich"]
     * 3. 注册 Scheduler priority=3
     * 4. scope.launch { enrichAgent.runLoop() } —— 只启动一个协程
     *
     * 幂等：如果已有 inactive 实例，先 stopEnrich() 清理再重建。
     *
     * @param task 任务单（含 targetCoverage / maxBatchSize）
     */
    internal suspend fun startEnrich(task: EnrichTask, enrichTransport: LlmTransport? = null) {
        enrichLifecycleMutex.withLock {
            // 单例（2026-11-13）：实例只创建一次，此后「开始」只重置运行态。
            // 暂停中 Job 仍活着，同样视为在跑 —— 不会把暂停撤销、也不会清零进度。
            if (enrichRunLoopJob?.isActive == true) {
                HmpLog.w(LogTag.AgentMaster) { "🤖 [Master] Enrich already running, skip start" }
                return
            }

            // 兜底：策略开关已并入 AgentHealth.canEnrich，这里防的是直接调 internal 装配口。
            if (!enrichPolicyConfig.enabled) {
                HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] Enrich 已关闭，跳过启动" }
                return
            }

            val repo = musicRepository
            val registry = chatToolRegistry
            if (repo == null || registry == null) {
                HmpLog.e(LogTag.AgentMaster) { "🤖 [Master] Cannot start Enrich: musicRepository=${repo != null} chatToolRegistry=${registry != null}" }
                return
            }

            // 优先用 startEnrich() 传入参数，否则用构造函数的 enrichTransport（独立 Agent Transport）
            val effectiveEnrichTransport = enrichTransport ?: this.enrichTransport
            if (effectiveEnrichTransport == null) {
                HmpLog.e(LogTag.AgentMaster) { "🤖 [Master] No LlmTransport for Enrich — enrichTransport not injected in MasterAgent ctor" }
                return
            }

            // 先摘引用：上一个 Job 的完成回调据此作废，不会把本轮的注册项清掉。
            enrichRunLoopJob = null

            // prompt 每次重建：它按目标覆盖率拼装，复用旧的不生效（F5：Master 注入）。
            val systemPrompt = com.hmp.domain.agent.runtime.sub.enrich.EnrichPrompts.buildSystemPrompt(
                targetCoverage = task.targetCoverage,
                preferredLang = enrichPolicyConfig.preferredLang,
                globalReplyLanguage = globalAgentConfig.replyLanguage,
                userOverrides = enrichPolicyConfig.promptOverrides,
            )

            val enrichAgent = ensureEnrichInstanceLocked(repo, registry, effectiveEnrichTransport)
            enrichAgent.beginRun(
                targetCoverage = task.targetCoverage,
                systemPrompt = systemPrompt,
                config = enrichConfig,
            )

            // 注册到 Scheduler（priority=3）；stop / 自然结束都会注销，这里是干净重注册。
            scheduler.registerAgent(
                AgentRegistration(
                    agentId = "enrich",
                    priority = AgentPriority.ENRICH,
                    onResume = {
                        enrichStopSignal?.onSchedulerResumed()
                        enrichAgent.markSchedulerResumed()
                    },
                ),
            )

            // 启动 runLoop（跟踪 Job——同一时刻只允许一个在跑）
            val job = scope.launch { enrichAgent.runLoop() }
            enrichRunLoopJob = job
            // 自然结束（达标 / 额度软停止 / 异常）由 Master 收口：清账 + 审计，不重开。
            job.invokeOnCompletion { onEnrichRunFinished(job, enrichAgent) }

            HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] Enrich run started (singleton, target=${task.targetCoverage}, config=${enrichConfig != null})" }
        }
    }

    /**
     * 首次创建 Enrich 实例（单例）：实例、`AgentContextBudget`（长期记忆）、stopSignal、
     * 进度转发协程都只建一次。调用方必须持有 [enrichLifecycleMutex]。
     */
    private suspend fun ensureEnrichInstanceLocked(
        repo: MusicRepository,
        registry: ToolRegistry,
        transport: LlmTransport,
    ): com.hmp.domain.agent.runtime.sub.enrich.EnrichSubAgent {
        (_subAgents["enrich"] as? com.hmp.domain.agent.runtime.sub.enrich.EnrichSubAgent)?.let { return it }

        // 独立 AgentContextBudget + 独立 LlmTransport —— 富化管道完全内化（F2）。
        val contextBudget = AgentContextBudget(agentId = "enrich", llmClient = transport, tokenMeter = tokenMeter)
        val stopSignal = SchedulerStopSignal(quotaGate, "enrich").also { enrichStopSignal = it }
        val toolView = ToolRegistryView.enrich(registry)
        val enrichAgent = com.hmp.domain.agent.runtime.sub.enrich.EnrichSubAgent(
            agentId = "enrich",
            contextBudget = contextBudget,
            toolRegistryView = toolView,
            systemPrompt = "", // 每轮由 beginRun 按目标覆盖率注入
            musicRepository = repo,
            presenceBus = chatPresenceBus,
            enrichConfig = enrichConfig,
            targetCoverage = enrichPolicyConfig.resolvedFor("enrich").runtimeParams.targetCoverage,
            stopSignal = stopSignal,
            // T5：免费/付费（内置 Key）走单首省 token；自定义端点保留完整批量流程
            accessModeProvider = {
                settingsRepo?.getAiAccessMode() ?: com.hmp.domain.setting.model.AiAccessMode.CUSTOM
            },
            // 提示词流程三态开关：实例常驻，闭包实时读最新策略配置（下轮启动生效）。
            promptModeProvider = {
                com.hmp.domain.agent.runtime.sub.enrich.EnrichPromptMode.fromStored(
                    enrichPolicyConfig.resolvedFor("enrich").runtimeParams.enrichPromptMode,
                )
            },
        )
        installSubAgent("enrich", enrichAgent)

        // 实例常驻 → 进度转发只起一次、不再随启停取消（UI 缓存固定 _enrichProgress，不缓存实例）。
        enrichProgressForwarderJob?.cancel()
        enrichProgressForwarderJob = scope.launch {
            enrichAgent.progressState.collect { _enrichProgress.value = it }
        }
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] EnrichSubAgent created (singleton)" }
        return enrichAgent
    }

    /** Master 下令销毁 Enrich（F1：只有 Master 能下令） */
    suspend fun stopEnrich() {
        enrichLifecycleMutex.withLock { stopEnrichLocked() }
    }

    /** 收摊本体。**调用方必须已持有 [enrichLifecycleMutex]**（Mutex 不可重入，锁内调 `stopEnrich()` 会自锁） */
    private suspend fun stopEnrichLocked() {
        // 先摘掉引用：旧 Job 的完成回调据此自我作废，不会与本次清理重复。
        val oldJob = enrichRunLoopJob
        enrichRunLoopJob = null
        // 再取消并 join：让 runLoop 的 finally 发布「已停止」终态。
        oldJob?.let { old ->
            old.cancel()
            old.join()
        }

        if (_subAgents["enrich"] != null) {
            scheduler.unregisterAgent("enrich")
            HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] Enrich stopped (instance kept)" }
        }

        // 单例（2026-11-13）：不 shutdown、不 uninstall、不停转发协程 ——
        // 实例与进度流常驻，监控页仍能看到「已停止」的那一帧；下次 startEnrich 原地重新开始。
    }

    /**
     * Enrich 一次运行自然结束后，Master 终于「消费」这个终态：清账 + 审计，不重开。
     *
     * 不重开的理由：达标无需重跑；额度耗尽由「回到前台重检」在恢复后补启；
     * 网络超时等可恢复错误早已在 runLoop 内部退避重试，能到 FAILED 的多是真异常。
     *
     * 身份校验：主动停止 / 重开会先把 `enrichRunLoopJob` 置空，旧 Job 的回调据此作废；
     * 销毁期 `shuttingDown` 直接跳过。回调不能 suspend，故清账放进 scope.launch。
     */
    private fun onEnrichRunFinished(
        job: kotlinx.coroutines.Job,
        agent: com.hmp.domain.agent.runtime.sub.enrich.EnrichSubAgent,
    ) {
        if (shuttingDown) return
        if (enrichRunLoopJob !== job || _subAgents["enrich"] !== agent) return
        val progress = agent.getProgress()
        scope.launch {
            enrichLifecycleMutex.withLock {
                // 拿到锁后再验一次：期间可能已被主动停止或重建。
                if (shuttingDown || enrichRunLoopJob !== job || _subAgents["enrich"] !== agent) return@withLock
                releaseEnrichAfterRunLocked(progress)
            }
        }
    }

    /** 自然结束后的收口。保留只读实例与最后一帧进度，让监控页随时能看到终态。 */
    private suspend fun releaseEnrichAfterRunLocked(
        progress: com.hmp.domain.agent.runtime.sub.enrich.EnrichProgress,
    ) {
        // 单例（2026-11-13）：只注销调度、保留实例与转发协程 ——
        // 终态由 progressState 持续可读，监控页能显示「完成 / 额度已用完」，下次开工原地重来。
        enrichRunLoopJob = null
        scheduler.unregisterAgent("enrich")
        _enrichProgress.value = progress
        val outcome = progress.outcome
        HmpLog.i(LogTag.AgentMaster) {
            "🤖 [Master] Enrich run finished (outcome=$outcome processed=${progress.processed} " +
                "success=${progress.success} failed=${progress.failed})"
        }
        chatAuditLog?.record(
            com.hmp.domain.agent.port.AuditEntry(
                tool = "enrich.run",
                outcome = when (outcome) {
                    com.hmp.domain.agent.runtime.sub.enrich.EnrichOutcome.COMPLETED -> "success"
                    com.hmp.domain.agent.runtime.sub.enrich.EnrichOutcome.QUOTA_EXHAUSTED -> "budget_exhausted"
                    com.hmp.domain.agent.runtime.sub.enrich.EnrichOutcome.CANCELLED -> "cancelled"
                    com.hmp.domain.agent.runtime.sub.enrich.EnrichOutcome.FAILED -> "failed"
                    null -> "success"
                },
                reason = "outcome=$outcome processed=${progress.processed} " +
                    "success=${progress.success} failed=${progress.failed}",
            ),
        )
    }

    // ===== Radio 电台管理（M6-T1 · F1：Master 唯一决策） =====

    /**
     * 上一次 [startRadio] 的失败原因（2026-11-14 决策 B：三态反馈）。
     *
     * 只在 `startRadio` 返回空列表时有意义；成功启动或尚未调用时为 null。
     * 配额耗尽不在这里 —— 那条由 UI 从 `quotaGate.exhausted` 实时判定
     * （见 `HomeViewModel.uiState.radioQuotaExhausted`），因为它是持续状态而非单次事件。
     */
    @Volatile
    private var lastRadioStartFailure: String? = null

    /**
     * 电台启动失败原因，供 UI 在拿到空队列时展示。
     *
     * @return null 表示本次没有配置性失败（可能只是曲库为空，也可能是成功）
     */
    fun radioStartFailureReason(): String? = lastRadioStartFailure

    /** UI 统一兜底文案：空队列但没记下具体原因时（通常是曲库为空）。 */
    fun radioStartFailureMessage(): String = lastRadioStartFailure ?: "（电台暂时没有可播的歌）"

    /**
     * 创建并启动 RadioSubAgent（F1：只有 Master 能调）。
     *
     * 链路（照着 startEnrich 模式）：
     * 1. 创建 AgentContextBudget + ToolRegistryView.radio()
     * 2. 实例化 RadioSubAgent → 放进 _subAgents["radio"]
     * 3. 注册 Scheduler priority=2（桥接 StopSignal）
     * 4. 启动 radioAgent.runLoop()
     * 5. 立即调 startRadio(seed) 跑第一轮协作 → 返回本地保底队列
     *
     * @param seed 用户种子（null = 自动从 nowPlaying 提取）
     * @return 本地保底队列（立即返回，零等待开听）；Radio 未创建成功时返回 emptyList()
     */
    suspend fun startRadio(
        seed: String? = null,
        trigger: RadioTrigger = RadioTrigger.HOME_CLICK,
        chatContext: String? = null,
    ): List<com.hmp.domain.agent.runtime.sub.shared.RadioTrack> {
        lastRadioStartFailure = null
        val snapshot = health()
        // 2026-11-14 决策 B：电台保留「无 AI 的纯本地档」。
        // 入口只在「用户关闭电台」与「依赖缺失」时拦截（下面两处）；
        // LLM 未配置 / radio 桶耗尽不再拦 —— RadioSubAgent 一进来就先跑本地保底
        // （buildLocalFallback + pushLocalQueueForInstantPlay，零阻塞必返回），
        // 只有 radioConfig != null 时才追加模型换队列（见其 :436 / :964 的守卫）。
        if (!snapshot.canRadio) {
            HmpLog.i(LogTag.AgentMaster) {
                "🤖 [Master] radio 无 AI 能力（${snapshot.summary()}）→ 本次只走本地队列"
            }
        }
        return radioLifecycleMutex.withLock {
            // 单例（2026-11-13）：实例只创建一次；「开台」复用实例、只重置运行态。
            val existing = _subAgents["radio"] as? com.hmp.domain.agent.runtime.sub.radio.RadioSubAgent
            if (radioRunLoopJob?.isActive == true && existing != null) {
                HmpLog.w(LogTag.AgentMaster) { "🤖 [Master] Radio already running, delegating to existing" }
                return@withLock existing.startRadio(seed, trigger, chatContext)
            }
            // 上一轮还没走完关台收口（Job 尚在 / 固定流还没清）→ 先收干净再原地重开。
            // 已干净结束的不要重复收口：会把刚导出的对话又覆盖掉。
            if (radioRunLoopJob != null || _radioState.value != null) stopRadioLocked()

            if (!radioPolicyConfig.enabled) {
                HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] Radio 已关闭，跳过启动" }
                lastRadioStartFailure = "（电台已在设置里关闭）"
                return emptyList()
            }

            val repo = musicRepository
            val registry = chatToolRegistry
            val playback = playbackPort
            val nowPlaying = nowPlayingProvider
            if (repo == null || registry == null || playback == null || nowPlaying == null) {
                HmpLog.e(LogTag.AgentMaster) { "🤖 [Master] Cannot start Radio: deps missing repo=${repo != null} registry=${registry != null} playback=${playback != null} nowPlaying=${nowPlaying != null}" }
                lastRadioStartFailure = "（电台暂时不可用：内部依赖缺失）"
                return emptyList()
            }

            // ① 独立 AgentContextBudget + 独立 LlmTransport（F2）
            val effectiveRadioTransport = radioTransport
            if (effectiveRadioTransport == null) {
                HmpLog.e(LogTag.AgentMaster) { "🤖 [Master] No LlmTransport for Radio — radioTransport not injected in MasterAgent ctor" }
                lastRadioStartFailure = "（电台暂时不可用：模型通道未装配）"
                return emptyList()
            }
            radioRunLoopJob = null
            val radioAgent = ensureRadioInstanceLocked(repo, registry, playback, nowPlaying, effectiveRadioTransport)

            // ② 每次运行的可变参数：端点配置 / 目标曲数 / 注入的上一段对话 / 画像简报 / prompt / 温度
            radioAgent.beginRun(
                config = radioConfig,
                targetCount = radioPolicyConfig.resolvedFor("radio").runtimeParams.targetCount,
                retained = retainedRadio,
                memoryBriefing = userMemory?.radioBriefing(),
                preferredLang = radioPolicyConfig.preferredLang,
                globalReplyLanguage = globalAgentConfig.replyLanguage,
                promptOverrides = radioPolicyConfig.promptOverrides.toMap(),
                temperature = radioPolicyConfig.resolvedFor("radio").temperature,
            )

            // ③ 注册到 Scheduler（priority=2，比 Master 低、比 Enrich 高）
            scheduler.registerAgent(
                AgentRegistration(
                    agentId = "radio",
                    priority = AgentPriority.RADIO,
                    onResume = { radioStopSignal?.onSchedulerResumed() },
                ),
            )

            // ⑥ 启动 runLoop（跟踪 Job）
            val job = scope.launch { radioAgent.runLoop() }
            radioRunLoopJob = job
            // 自然结束（额度软停止 / 异常）也要走完整的关电台收口，不重开。
            job.invokeOnCompletion { onRadioRunFinished(job, radioAgent) }

            // ⑥-2 启动 Radio 事件监听协程（M6-T2 skip 感知 + M6-T3 DjBlank → 门面问候）
            setupRadioEventListeners()

            // ⑥-3 转发 RadioSubAgent.radioState → 固定的 _radioState（UI 层 remember 缓存这个固定实例）
            radioStateForwarderJob?.cancel()
            radioStateForwarderJob = scope.launch {
                radioAgent.radioState.collect { _radioState.value = it }
            }

            // ⑥-4 转发卡片状态 → RadioCard（固定信息 + 动态信息，见 RadioCardState）
            radioCardStateForwarderJob?.cancel()
            radioCardStateForwarderJob = scope.launch {
                radioAgent.cardState.collect { _radioCardState.value = it }
            }

            // ⑥-5 转发镜像队列 → 固定 _radioPlaylist。LLM 返回后 seedWhy/whys 落镜像
            //     只动 playlist，radioState/currentMusic 都不变——UI 的 RADIO_STATUS 卡
            //     以此流作为重建 key，否则按语停留在本地占位快照直到切歌
            radioPlaylistForwarderJob?.cancel()
            radioPlaylistForwarderJob = scope.launch {
                radioAgent.playlist.collect { _radioPlaylist.value = it }
            }

            // ⑥-6 转发短时消息 → 固定 _radioMessage（同 ⑥-5 的固定实例理由）
            radioMessageForwarderJob?.cancel()
            radioMessageForwarderJob = scope.launch {
                radioAgent.messageFlow.collect { _radioMessage.value = it }
            }

            // ⑦ 立即调 startRadio → 本地保底队列（同步返回给 ChatAgentGateway 渲染 songlist 卡）
            //    **开播整段跑在 Master 自己的 scope 里**：真机踩过 —— RadioCard 用
            //    rememberCoroutineScope.launch 调进来，用户切页导致组合树销毁，
            //    开播协程（正在等 LLM，实测 10~36s）被 "rememberCoroutineScope left the
            //    composition" 取消 → startSession 永远没执行 → session=null，
            //    电台"开着"但决策内核已死，之后的观测全部无人消费。
            //    async 在 Master scope、await 在调用方：UI 消失只是拿不到返回值，
            //    节目照常开播。await 撞上调用方取消时抛 CE，由调用方协程自行收场。
            val tracks = scope.async { radioAgent.startRadio(seed, trigger, chatContext) }.await()
            // F11-L1：电台会话已活跃 → 声明保活（含等模型的无音频窗口）
            updateRadioKeepAlive(true)
            HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] Radio run started (singleton, tracks=${tracks.size})" }
            return tracks
        }
    }

    /**
     * 首次创建 Radio 实例（单例）：实例、contextBudget、stopSignal 只建一次。
     * 调用方必须持有 [radioLifecycleMutex]。
     */
    private suspend fun ensureRadioInstanceLocked(
        repo: MusicRepository,
        registry: ToolRegistry,
        playback: com.hmp.domain.agent.port.PlaybackCommandPort,
        nowPlaying: com.hmp.domain.agent.port.NowPlayingContextProvider,
        transport: LlmTransport,
    ): com.hmp.domain.agent.runtime.sub.radio.RadioSubAgent {
        (_subAgents["radio"] as? com.hmp.domain.agent.runtime.sub.radio.RadioSubAgent)?.let { return it }

        val contextBudget = AgentContextBudget(agentId = "radio", llmClient = transport, tokenMeter = tokenMeter)
        val stopSignal = SchedulerStopSignal(quotaGate, "radio").also { radioStopSignal = it }
        val radioAgent = com.hmp.domain.agent.runtime.sub.radio.RadioSubAgent(
            agentId = "radio",
            contextBudget = contextBudget,
            // 权限过滤视图：Radio 可碰所有工具（MASTER 级，因为电台是 Master 发起的）
            toolRegistryView = ToolRegistryView.radio(registry),
            musicRepository = repo,
            playbackPort = playback,
            nowPlayingProvider = nowPlaying,
            presenceBus = chatPresenceBus,
            auditLog = chatAuditLog,
            observationBus = observationBus,
            // 注：原 onUserTookOver（暂停后用户播放 → 退电台）已废除 ——
            // 用户的播放控制不退出电台，见 RadioSubAgent.onPause / agent-radio.md C3
            radioConfig = radioConfig,
            targetCount = radioPolicyConfig.resolvedFor("radio").runtimeParams.targetCount,
            defaultTemperature = radioPolicyConfig.resolvedFor("radio").temperature,
            stopSignal = stopSignal,
            // 画像简报（v3.8）：时段/口味/听法/探索的摘录，供选种与编排参考
            memoryBriefing = userMemory?.radioBriefing(),
            // F9-T2：prompt 多语言 + 用户覆盖
            promptPreferredLang = radioPolicyConfig.preferredLang,
            globalReplyLanguage = globalAgentConfig.replyLanguage,
            promptOverrides = radioPolicyConfig.promptOverrides.toMap(),
        )
        installSubAgent("radio", radioAgent)
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] RadioSubAgent created (singleton)" }
        return radioAgent
    }

    /** Master 下令停电台（用户点电台开关 / 明确说"停电台"）—— **唯一终态入口** */
    suspend fun stopRadio() = stopRadioInternal()

    /**
     * 收摊（**唯一终态路径**：手动关闭电台）。
     *
     * 2026-09-19 修订：原 `pausePlayback` 参数的第二态（"只退电台、不动播放"）曾服务于
     * "用户接管"路径；该路径已废除（**用户的播放控制不退出电台**，见 `agent-radio.md` C3）。
     * 故移除参数，收摊时**一律暂停播放**（只暂停、不清空播放队列 —— 关闭电台 ≠ 清空播放列表）。
     */
    private suspend fun stopRadioInternal() {
        // ⓪ **先暂停，再收尾** —— 必须在拿锁之前。
        //    startRadio 持有同一把 radioLifecycleMutex，而它要等模型返回（实测可达几十秒）。
        //    暂停若排在锁内，用户点停止后会一直等到模型回来才有反应，看起来就像"停不掉"。
        if (_radioState.value != null) {
            muteObservation()
            playbackPort?.execute(
                com.hmp.domain.agent.port.PlaybackCommand.PAUSE,
                com.hmp.domain.agent.port.CommandSource.AGENT_INTERNAL,
            )
        }

        radioLifecycleMutex.withLock { stopRadioLocked() }
    }

    /** 收摊本体。**调用方必须已持有 [radioLifecycleMutex]**（Mutex 不可重入，锁内调 `stopRadio()` 会自锁） */
    private suspend fun stopRadioLocked() {
        // 先摘掉引用：旧 Job 的完成回调据此自我作废，避免重复收口、
        // 或在新实例注册完之后把新实例的注册项清掉（与前两个 SubAgent 同形）。
        val oldJob = radioRunLoopJob
        radioRunLoopJob = null
        // ① 先 cancel 信号采集协程（防止电台已关但信号还在往决策环投递）
        radioSettledListenerJob?.cancel()
        radioSettledListenerJob = null
        radioPauseListenerJob?.cancel()
        radioPauseListenerJob = null
        radioTrackChangeListenerJob?.cancel()
        radioTrackChangeListenerJob = null
        radioListenersStarted = false // 重置守卫，下次 startRadio 会重新注册
        // ② 停 SubAgent
        _subAgents["radio"]?.let { radio ->
            // 关闭电台只暂停、不清播放列表，所以对话往往还有效 —— 存下来供下次复用
            retainedRadio = (radio as? com.hmp.domain.agent.runtime.sub.radio.RadioSubAgent)?.exportConversation()
            (radio as? com.hmp.domain.agent.runtime.sub.radio.RadioSubAgent)?.stopRadio()
            scheduler.unregisterAgent("radio")
            // 单例（2026-11-13）：不 shutdown / 不 uninstall —— 实例常驻，下次原地重开。
            HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] Radio stopped (instance kept)" }
        }
        // F11-L1：电台会话已结束 → 撤销保活诉求
        updateRadioKeepAlive(false)
        // ③ 播放已在 ⓪ 暂停（只暂停、不清空播放队列 —— 关闭电台不等于清空播放列表）。
        //    这里再补一次：若 ⓪ 时状态还没就绪（极端时序），确保最终是暂停态。
        muteObservation()
        playbackPort?.execute(com.hmp.domain.agent.port.PlaybackCommand.PAUSE, com.hmp.domain.agent.port.CommandSource.AGENT_INTERNAL)
        oldJob?.let { old ->
            old.cancel()
            old.join() // 等旧决策环真正退出，重建时不会两代并存
        }
        // ④ 停转发协程 + 清固定 _radioState（UI 层据此隐藏 RADIO_STATUS 卡）
        radioStateForwarderJob?.cancel()
        radioStateForwarderJob = null
        radioCardStateForwarderJob?.cancel()
        radioCardStateForwarderJob = null
        radioPlaylistForwarderJob?.cancel()
        radioPlaylistForwarderJob = null
        radioMessageForwarderJob?.cancel()
        radioMessageForwarderJob = null
        _radioCardState.value = com.hmp.domain.agent.runtime.sub.radio.RadioCardState(null, 0, null, null)
        _radioPlaylist.value = emptyList()
        _radioMessage.value = null
        _radioState.value = null
    }

    /** 编排动作前静默观测，避免自己的播放指令被当成用户行为。 */
    private fun muteObservation() {
        observationBus?.muteFor(com.hmp.domain.agent.runtime.sub.radio.ORCHESTRATION_MUTE_MS)
    }

    /**
     * Master 下令暂停电台：播放引擎 PAUSE → SubAgent 内部状态切 PAUSED（runLoop + playlist 保留）。
     *
     * D6-03：必须持 [radioLifecycleMutex] —— 否则与 [stopRadioLocked]（同一把锁、会 remove + shutdown）
     * 并发时，这里拿到的可能是正在销毁的实例，PAUSE 落在半销毁状态上。
     */
    internal suspend fun pauseRadio() = radioLifecycleMutex.withLock {
        val radio = _subAgents["radio"] as? com.hmp.domain.agent.runtime.sub.radio.RadioSubAgent ?: run {
            HmpLog.w(LogTag.AgentMaster) { "🤖 [Master] pauseRadio: no radio agent" }
            return@withLock
        }
        // 先停播放引擎（RadioSubAgent 已剥离播放控制）
        muteObservation()
        playbackPort?.execute(com.hmp.domain.agent.port.PlaybackCommand.PAUSE, com.hmp.domain.agent.port.CommandSource.AGENT_INTERNAL)
        radio.pauseRadio()
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] Radio paused" }
    }

    /** Master 下令恢复电台：先启播放引擎 → SubAgent 内部状态切 PLAYING（同样持 [radioLifecycleMutex]，见 D6-03） */
    internal suspend fun resumeRadio() = radioLifecycleMutex.withLock {
        val radio = _subAgents["radio"] as? com.hmp.domain.agent.runtime.sub.radio.RadioSubAgent ?: run {
            HmpLog.w(LogTag.AgentMaster) { "🤖 [Master] resumeRadio: no radio agent" }
            return@withLock
        }
        // 先启播放引擎（RadioSubAgent 已剥离播放控制）
        // 必须静默：否则这次 PLAY 会被观测面当成"用户在电台暂停期间自己点了播放"→ 立刻退出电台
        muteObservation()
        playbackPort?.execute(com.hmp.domain.agent.port.PlaybackCommand.PLAY, com.hmp.domain.agent.port.CommandSource.AGENT_INTERNAL)
        radio.resumeRadio()
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] Radio resumed" }
    }

    // ===== Hello 门面副驾驶管理（W0 · F1：Master 唯一决策） =====

    /**
     * 创建并启动 HelloSubAgent（F1：只有 Master 能调）。
     *
     * Hello 是唯一 Master 默认启动的 SubAgent——initialize() 末尾自动调。
     *
     * 链路（照着 startRadio 模式，简化版）：
     * 1. 创建 AgentContextBudget + ToolRegistryView.empty()（Hello 不调工具）
     * 2. 实例化 HelloSubAgent → 放进 _subAgents["hello"]
     * 3. 注册 Scheduler priority=HELLO(4)（永不暂停）
     * 4. 启动 helloAgent.runLoop()
     *
     * H1 骨架：先跑非 LLM 版本（enableLlm=false）。H3 再补 LLM 生成。
     */
    internal suspend fun startHello(): HelloSubAgent? {
        val snapshot = health()
        if (!snapshot.canHello) {
            HmpLog.w(LogTag.AgentMaster) { "🤖 [Master] skip startHello: ${snapshot.summary()}" }
            return null
        }
        return helloLifecycleMutex.withLock {
            // 单例（2026-11-13）：实例只创建一次，此后「开始」只重置运行态。
            if (helloRunLoopJob?.isActive == true) {
                HmpLog.w(LogTag.AgentMaster) { "🤖 [Master] Hello already running, skip start" }
                return@withLock _subAgents["hello"] as? HelloSubAgent
            }

            if (!helloPolicyConfig.enabled) {
                HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] Hello 已关闭，跳过启动" }
                return@withLock null
            }

            // ② 前置依赖 null check —— Hello 没有 Repository/播放上下文就跑不起来
            val repo = musicRepository ?: run {
                HmpLog.w(LogTag.AgentMaster) { "🤖 [Master] musicRepository null, skip startHello" }
                return@withLock null
            }

            // 先摘引用：上一轮 Job 的完成回调据此作废，不会把本轮注册项清掉。
            helloRunLoopJob = null
            val helloAgent = ensureHelloInstanceLocked(repo)

            // ③ 每次运行的可变参数：模型配置 / 画像简报 / 语言 / prompt 覆盖 / 温度。
            helloAgent.beginRun(
                enableLlm = helloTransport != null && helloConfig?.isConfigured == true,
                config = helloConfig,
                memoryBriefing = userMemory?.helloBriefing(),
                preferredLang = helloPolicyConfig.preferredLang,
                globalReplyLanguage = globalAgentConfig.replyLanguage,
                promptOverrides = helloPolicyConfig.promptOverrides.toMap(),
                temperature = helloPolicyConfig.temperature,
            )

            // ⑤ 注册 Scheduler（priority=HELLO=4，永不暂停）
            scheduler.registerAgent(
                AgentRegistration(
                    agentId = "hello",
                    priority = AgentPriority.HELLO,
                    onResume = { helloStopSignal?.onSchedulerResumed() },
                ),
            )

            // ④ 启动 runLoop（跟踪 Job）
            val job = scope.launch { helloAgent.runLoop() }
            helloRunLoopJob = job
            // 自然结束（额度软停止 / 异常）由 Master 收口：清账 + 审计，不重开。
            job.invokeOnCompletion { onHelloRunFinished(job, helloAgent) }

            HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] Hello run started (singleton, llm=${helloTransport != null})" }
            helloAgent
        }
    }

    /**
     * 首次创建 Hello 实例（单例）：实例、contextBudget、stopSignal 与两个转发协程都只建一次。
     * 调用方必须持有 [helloLifecycleMutex]。
     */
    private suspend fun ensureHelloInstanceLocked(repo: MusicRepository): HelloSubAgent {
        (_subAgents["hello"] as? HelloSubAgent)?.let { return it }

        val stopSignal = SchedulerStopSignal(quotaGate, "hello").also { helloStopSignal = it }
        val helloAgent = HelloSubAgent(
            agentId = "hello",
            contextBudget = AgentContextBudget(
                agentId = "hello",
                llmClient = helloTransport,
                tokenMeter = tokenMeter,
            ),
            toolRegistryView = ToolRegistryView.empty(chatToolRegistry),
            cardCacheDao = helloCardCacheDao,
            narrativeDao = helloReportNarrativeDao,
            musicRepository = repo,
            presenceBus = chatPresenceBus,
            nowPlayingProvider = nowPlayingProvider,
            stopSignal = stopSignal,
            helloConfig = helloConfig,
            enableLlm = helloTransport != null && helloConfig?.isConfigured == true,
            radioPlaylistProvider = { queryRadioPlaylist() },
            // 画像简报（v3.8）：曲库/口味/探索的摘录，供推荐与 DISCOVER 参考
            memoryBriefing = userMemory?.helloBriefing(),
            // UserMemory 引用（F9-T1）：报告叙事生成时按需取最新侧写
            userMemory = userMemory,
            // F9-T2：prompt 多语言 + 用户覆盖
            promptPreferredLang = helloPolicyConfig.preferredLang,
            globalReplyLanguage = globalAgentConfig.replyLanguage,
            promptOverrides = helloPolicyConfig.promptOverrides.toMap(),
            llmTemperature = helloPolicyConfig.temperature, // null = 回落 typeTemperature 按卡型兜底
        )
        installSubAgent("hello", helloAgent)

        // 实例常驻 → 转发协程只起一次；UI 缓存固定 StateFlow，不缓存子代理实例。
        recommendListForwarderJob?.cancel()
        recommendListForwarderJob = scope.launch {
            launch { helloAgent.dailyRecommendList.collect { _dailyRecommendList.value = it } }
            launch { helloAgent.privateRecommendList.collect { _privateRecommendList.value = it } }
        }
        helloCardsForwarderJob?.cancel()
        helloCardsForwarderJob = scope.launch {
            helloAgent.cards.collect { _helloCards.value = it }
        }

        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] HelloSubAgent created (singleton)" }
        return helloAgent
    }

    /** Master 下令销毁 Hello */
    internal suspend fun stopHello() {
        helloLifecycleMutex.withLock { stopHelloLocked() }
    }

    /** 收摊本体。**调用方必须已持有 [helloLifecycleMutex]**（Mutex 不可重入，锁内调 `stopHello()` 会自锁） */
    private suspend fun stopHelloLocked() {
        // 先摘掉引用：旧 Job 的完成回调据此自我作废，避免与本次清理重复、
        // 或在新实例注册完之后把新实例的注册项清掉（与 Enrich 同一套防护）。
        val oldJob = helloRunLoopJob
        helloRunLoopJob = null
        oldJob?.let { old ->
            old.cancel()
            old.join() // 等 runLoop 的 finally 发布「已停止」终态
        }
        if (_subAgents["hello"] != null) {
            scheduler.unregisterAgent("hello")
            HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] Hello stopped (instance kept)" }
        }
        // 单例（2026-11-13）：不 shutdown / 不 uninstall / 不停转发协程 ——
        // 卡片与推荐列表在数据层，实例与流常驻；下次 startHello 原地重新开始。
    }

    /**
     * Hello 一次运行自然结束后，Master 消费终态：清账 + 审计，**不重开**。
     *
     * 不重开：额度耗尽由 §2.11 的分桶门控 + §2.9 的回前台重检在恢复后补启；
     * 能到 FAILED 的多是真异常。身份校验与 Enrich 同形。
     */
    private fun onHelloRunFinished(
        job: kotlinx.coroutines.Job,
        agent: com.hmp.domain.agent.runtime.sub.hello.HelloSubAgent,
    ) {
        if (shuttingDown) return
        if (helloRunLoopJob !== job || _subAgents["hello"] !== agent) return
        val outcome = agent.terminalOutcome()
        scope.launch {
            helloLifecycleMutex.withLock {
                if (shuttingDown || helloRunLoopJob !== job || _subAgents["hello"] !== agent) return@withLock
                releaseHelloAfterRunLocked(outcome)
            }
        }
    }

    /** 自然结束后的收口。`finish()` 已停掉内部两个常驻协程，这里只停 Master 侧活动资源。 */
    private suspend fun releaseHelloAfterRunLocked(
        outcome: com.hmp.domain.agent.runtime.sub.hello.HelloOutcome?,
    ) {
        helloRunLoopJob = null
        scheduler.unregisterAgent("hello")
        // 单例（2026-11-13）：实例与转发协程常驻，终态由状态流持续可读；
        // 卡片 / 推荐列表在数据层，下次 startHello 原地重来，不需要重建实例。
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] Hello run finished (outcome=$outcome)" }
        chatAuditLog?.record(
            com.hmp.domain.agent.port.AuditEntry(
                tool = "hello.run",
                outcome = when (outcome) {
                    com.hmp.domain.agent.runtime.sub.hello.HelloOutcome.QUOTA_EXHAUSTED -> "budget_exhausted"
                    com.hmp.domain.agent.runtime.sub.hello.HelloOutcome.CANCELLED -> "cancelled"
                    com.hmp.domain.agent.runtime.sub.hello.HelloOutcome.FAILED -> "failed"
                    null -> "success"
                },
                reason = "outcome=$outcome",
            ),
        )
    }

    /**
     * 电台 runLoop 自然结束后，Master 消费终态：记审计 + 复用 `stopRadioLocked()` 收口，**不重开**。
     *
     * 与 Enrich / Hello 不同：Radio 的关台收口本来就是完整业务动作（导出对话续接、
     * 停会话 Channel、暂停播放、撤销保活、清四个转发流），所以这里不另写一套清账。
     * 不重开：额度耗尽由 §2.11 的 radio 分桶门控拦住，恢复后由用户重新开台；
     * `FAILED` 多为真异常，自动重试会掩盖问题。
     */
    private fun onRadioRunFinished(
        job: kotlinx.coroutines.Job,
        agent: com.hmp.domain.agent.runtime.sub.radio.RadioSubAgent,
    ) {
        if (shuttingDown) return
        if (radioRunLoopJob !== job || _subAgents["radio"] !== agent) return
        val outcome = agent.terminalOutcome()
        scope.launch {
            radioLifecycleMutex.withLock {
                if (shuttingDown || radioRunLoopJob !== job || _subAgents["radio"] !== agent) return@withLock
                chatAuditLog?.record(
                    com.hmp.domain.agent.port.AuditEntry(
                        tool = "radio.run",
                        outcome = when (outcome) {
                            com.hmp.domain.agent.runtime.sub.radio.RadioOutcome.QUOTA_EXHAUSTED -> "budget_exhausted"
                            com.hmp.domain.agent.runtime.sub.radio.RadioOutcome.CANCELLED -> "cancelled"
                            com.hmp.domain.agent.runtime.sub.radio.RadioOutcome.FAILED -> "failed"
                            null -> "success"
                        },
                        reason = "outcome=$outcome",
                    ),
                )
                HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] Radio run finished (outcome=$outcome) → full stop" }
                stopRadioLocked()
            }
        }
    }

    // ═══ 热更新 AI 配置 ═══

    /**
     * 热更新 AI 配置——用户在设置页改完 API Key/端点后调此方法。
     * 从 SettingsRepository 读 per-Agent config（null = 跟随全局），推给各 SubAgent。
     *
     * 2026-11-14：主对话的 per-Agent 端点也在这里加载。此前注释称「由 ChatViewModel 每轮现读」，
     * 但配置页允许为 master 单独保存端点，那个值从未被消费。
     */
    suspend fun updateAiConfig() {
        val globalConfig = settingsRepo?.getActiveAiConfig()
        // 读 per-Agent 覆盖（null = 跟随全局）
        val perAgent = mapOf(
            "master" to settingsRepo?.getAgentEndpointConfig("master"),
            "enrich" to settingsRepo?.getAgentEndpointConfig("enrich"),
            "radio" to settingsRepo?.getAgentEndpointConfig("radio"),
            "hello" to settingsRepo?.getAgentEndpointConfig("hello"),
        )
        masterConfig = perAgent["master"]?.takeIf { it.isConfigured } ?: globalConfig
        enrichConfig = perAgent["enrich"]?.takeIf { it.isConfigured } ?: globalConfig
        radioConfig = perAgent["radio"]?.takeIf { it.isConfigured } ?: globalConfig
        helloConfig = perAgent["hello"]?.takeIf { it.isConfigured } ?: globalConfig

        HmpLog.i(LogTag.AgentMaster) {
            "🤖 [Master] updateAiConfig: master=${masterConfig != null}, " +
                "enrich=${enrichConfig != null}, radio=${radioConfig != null}, hello=${helloConfig != null}"
        }

        // 推给所有已启动的 SubAgent
        (_subAgents["hello"] as? HelloSubAgent)?.updateAiConfig(
            enableLlm = helloTransport != null && helloConfig?.isConfigured == true,
            helloConfig = helloConfig,
        )
        (_subAgents["enrich"] as? com.hmp.domain.agent.runtime.sub.enrich.EnrichSubAgent)?.updateAiConfig(enrichConfig)
        (_subAgents["radio"] as? com.hmp.domain.agent.runtime.sub.radio.RadioSubAgent)?.updateAiConfig(radioConfig)

        // 配置变了 → 重检：从「未配置」变成「已配置」时，把此前跳过的服务补起来。
        scope.launch { healthGate.evaluate() }
    }

    // ═══════════════════════════════════════════════════════════════
    // M6-T2 跳过感知重排 + M6-T3 DJ 衔接预生成
    // ═══════════════════════════════════════════════════════════════

    /**
     * 启动 Radio 事件采集协程。
     *
     * **当前是过渡形态**：决策内核（`docs/archive/7_x/7_2/design/agent-radio.md` §7）尚未落地，
     * 观测面（`TrackSettled` 事件流）也还没接，因此这里只保留两件不依赖判断的事：
     *
     * 1. 切歌 → 通知 Hello 门面 + 累计电台已播曲目（供 `remainingHint` 算队列余量）
     * 2. 队列见底 → 本地补歌（§7.5 D2 的「无 judge」分支，保底出声）
     *
     * 跳过事件暂时只记日志 —— 它需要「已播比例」才有判断价值，
     * 而现有 `skipEvents` 只有曲名（见 spec §2.1.1），等观测面落地后再接。
     *
     * 幂等（radioListenersStarted 守卫），避免多次 startRadio 重复 launch。
     */
    private fun setupRadioEventListeners() {
        if (radioListenersStarted) return
        radioListenersStarted = true

        val port = playbackPort
        val presence = chatPresenceBus
        if (port == null || presence == null) return

        // ── 观测面 ①：一首歌的结算（**带播放进度**）→ 决策内核 ──
        radioSettledListenerJob = scope.launch {
            HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] trackSettled → 电台决策内核（追踪看 RadioTrace）" }
            port.trackSettled.collect { event ->
                // collect（不用 collectLatest，结算事件不能丢）
                (_subAgents["radio"] as? RadioSubAgent)?.onTrackSettled(event)
            }
        }

        // ── 观测面 ②：暂停 / 继续（不触发判断，只进上下文） ──
        radioPauseListenerJob = scope.launch {
            HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] pauseEvents → 电台决策内核（仅入上下文）" }
            port.pauseEvents.collect { event ->
                (_subAgents["radio"] as? RadioSubAgent)?.onPause(event)
            }
        }

        // ── 切歌：门面通知 + 累计已播 + 队列见底提醒 ──
        radioTrackChangeListenerJob = scope.launch {
            HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] trackChangeEvents → 门面 + 队列见底提醒" }
            port.trackChangeEvents.collectLatest { newTitle ->
                presence.emit(PresenceEvent.DjBlank) // Hello 门面消费（保持原语义）
                val radio = _subAgents["radio"] as? RadioSubAgent
                radio?.onTrackPlayed(newTitle)

                // 队列见底 = "现在值得看一眼"，交给决策内核（§7.5 D2：有端点问模型，没有就本地补）
                val remaining = radio?.remainingHint() ?: return@collectLatest
                if (remaining <= queueLowThreshold) radio?.onQueueLow(remaining)
            }
        }
    }

    /** 查询电台状态（供 MasterChatGateway/ChatViewModel 轮询） */
    // 单例后实例常驻：查询按「本次运行是否在跑」返回 null，保持原来「关台即无状态」的语义。
    fun queryRadioState(): com.hmp.domain.agent.runtime.sub.radio.RadioState? = activeRadioInstance()?.queryState()

    fun queryRadioPlaylist(): List<com.hmp.domain.agent.runtime.sub.shared.RadioTrack>? = activeRadioInstance()?.queryPlaylist()

    private fun activeRadioInstance(): com.hmp.domain.agent.runtime.sub.radio.RadioSubAgent? = if (radioRunLoopJob?.isActive == true) {
        _subAgents["radio"] as? com.hmp.domain.agent.runtime.sub.radio.RadioSubAgent
    } else {
        null
    }

    /**
     * 电台镜像队列的响应式流——LLM 返回后 seedWhy/whys 落镜像只更新这个 Flow，
     * 不伴随 radioState 或 currentMusic 变化；UI 层必须 collect 它才能在
     * 模型回复到达时重建 RADIO_STATUS 卡（否则种子按语/下一首按语会一直停留在
     * 本地占位快照，直到切歌）。
     *
     * 注意：返回的是 Master 层固定转发流 [_radioPlaylist]，**不是**子代理的 playlist——
     * RadioSubAgent 每次开播都新建，透传会被 UI 的 remember 缓存成死流。
     */
    fun radioPlaylistFlow(): kotlinx.coroutines.flow.StateFlow<List<com.hmp.domain.agent.runtime.sub.shared.RadioTrack>> = _radioPlaylist

    /** 电台主题（用户 seed 或自动提取的风格关键词，null=自动电台） */
    fun queryRadioStationTheme(): String? = (_subAgents["radio"] as? com.hmp.domain.agent.runtime.sub.radio.RadioSubAgent)?.stationTheme

    /** 电台短时消息流——固定转发自当前子代理；emit 后 4s 自动消失，渲染在 RADIO_STATUS 卡右侧。 */
    fun radioMessageFlow(): kotlinx.coroutines.flow.StateFlow<com.hmp.domain.agent.runtime.sub.radio.RadioMessage?> = radioMessage

    // Hello 卡片流（只读门面）已改为类字段 `helloCards`（固定转发流，见上方 _helloCards）。
    // 为什么不让 UI 直接拿 [helloAgent]：那会把 `HelloSubAgent` 这个实现类型暴露给 UI ——
    // UI 只需要"看到卡片"，不需要"操作 Hello"（F13 抽门面范式）。

    /** Hello 实例本身 —— **引擎内部用**（报告叙事段、卡片快照）。UI 走 [helloCards]。 */
    internal fun helloAgent(): HelloSubAgent? = _subAgents["hello"] as? HelloSubAgent

    // G6 的 dailyRecommendList / privateRecommendList 已改为类字段（固定转发流，见上方 _dailyRecommendList），
    // 不再是返回 nullable 的函数——UI 首帧即可拿到稳定 StateFlow。

    /** Enrich 进度 StateFlow（UI 层 EnrichTracking 卡用）。固定转发流，无 Enrich 时为 IDLE。 */
    fun enrichProgressState(): kotlinx.coroutines.flow.StateFlow<com.hmp.domain.agent.runtime.sub.enrich.EnrichProgress> = enrichProgress

    /** UI 层轮询播放快照（ANCHOR 卡直接读）*/
    suspend fun queryNowPlayingContext(): com.hmp.domain.agent.port.NowPlayingContext? = nowPlayingProvider?.runCatching { getNowPlaying() }?.getOrNull()

    /** Hello 当前卡片列表快照（同步返回，测试/日志用） */
    internal fun queryHelloCards(): List<com.hmp.domain.agent.card.SlideCard>? = helloAgent()?.cards?.value

    // ═══ W0 报告叙事段对外接口（P5 收听报告页调用） ═══

    /** P5 🔄 重新生成按钮调——Hello 还没启动返回 null */
    internal suspend fun regenerateReportNarrative(
        timeRange: com.hmp.domain.agent.card.NarrativeTimeRange,
    ): com.hmp.data.database.HelloReportNarrativeEntity? {
        val hello = helloAgent() ?: return null
        return runCatching { hello.regenerateReportNarrative(timeRange) }.getOrNull()
    }

    /** P5 页面加载时读 DAO——零阻塞；直接查 Master 自持有的 DAO，不依赖 HelloSubAgent 是否启动 */
    suspend fun getReportNarrative(
        timeRange: com.hmp.domain.agent.card.NarrativeTimeRange,
    ): com.hmp.data.database.HelloReportNarrativeEntity? {
        val dao = helloReportNarrativeDao ?: return null
        return runCatching { dao.getLatest(timeRange.name) }.getOrNull()
    }

    // ═══ SubAgent 状态查询 & 原生生命周期方法 ═══

    /** 当前 SubAgent 状态查询（同步返回）。 */
    internal fun querySubAgents(): Map<String, String> = _subAgents.mapValues { (_, agent) -> agent.state().name } +
        mapOf(
            "scheduler_state" to scheduler.registeredAgentIds().joinToString(","),
            "token_usage" to "${quotaGate?.usage?.value?.used ?: 0L}/${quotaGate?.usage?.value?.quota ?: 0L}",
        )

    /** 重新扫描未覆盖歌曲并重置覆盖率目标。 */
    internal suspend fun rescanEnrich(newTarget: Float?) {
        val enrich = _subAgents["enrich"] as? com.hmp.domain.agent.runtime.sub.enrich.EnrichSubAgent
        // 只要 runLoop 还活着（含暂停）就只改目标：走 startEnrich 会被幂等判据挡掉，新目标就丢了。
        if (enrich == null || enrichRunLoopJob?.isActive != true) {
            // 没在跑 → 直接 startEnrich
            startEnrich(newTarget)
            return
        }
        // 已在跑 / 暂停中 → 更新 EnrichSubAgent 内部 targetCoverage（runLoop 下轮生效）
        enrich.updateTarget(newTarget ?: 0.9f)
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] enrich rescan triggered, new target=${newTarget ?: 0.9f}" }
    }

    /** 启动富化流程（指定目标覆盖率，默认 0.9）。 */
    suspend fun startEnrich(targetCoverage: Float?) {
        val snapshot = health()
        if (!snapshot.canEnrich) {
            HmpLog.w(LogTag.AgentMaster) { "🤖 [Master] skip startEnrich: ${snapshot.summary()}" }
            return
        }
        val task = EnrichTask(targetCoverage = targetCoverage ?: enrichPolicyConfig.resolvedFor("enrich").runtimeParams.targetCoverage)
        startEnrich(task)
    }

    /** 暂停富化进程（Scheduler pause，进程保活但不处理新批次）。 */
    suspend fun pauseEnrich() {
        _subAgents["enrich"]?.pause()
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] enrich paused" }
    }

    /** 恢复富化进程。 */
    suspend fun resumeEnrich() {
        _subAgents["enrich"]?.resume()
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] enrich resumed" }
    }

    /** 「能力未就绪」的统一返回：不抛异常，把原因原样交给 UI 展示。 */
    private fun unavailable(text: String) = AgentResult(
        text = text,
        stepsUsed = 0,
        toolCalls = emptyList(),
        terminatedBy = TerminationReason.FAILED,
    )
    // ═══════════════════════════════════════════════════════════════════════
    // ① 对话能力（Master 作为唯一大脑的对话接口）
    //
    // 原 AgentOrchestrator.run() 循环逻辑完整搬入——多轮 tool_result 回传、
    // PolicyGuard 许可门、ConfirmGate 批量确认、审计、配额前置拦截。
    // ToolRegistry 自动带 enrich_* 工具（因为 chatDeps.masterAgentFacade = this）。
    // GlobalTokenCounter 统一统计对话 + 后台。
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Master 对话入口（原 AgentOrchestrator.run() 循环）。
     *
     * 对话依赖未注入时返回 FAILED AgentResult（不抛异常），方便 UI 层展示。
     */
    suspend fun handleUserMessage(
        userMessage: String,
        config: AiEndpointConfig,
        ctx: RunContextInput = RunContextInput(),
        confirmGate: ConfirmGate? = null,
    ): AgentResult {
        if (!masterPolicyConfig.enabled) {
            return unavailable("（MasterAgent 已关闭：在 Agent 设置中重新启用）")
        }
        val snapshot = health()
        if (!snapshot.canChat) {
            // 可能是总池打满，也可能只是 master 分桶打满（其它 agent 还能跑）。
            val quotaGone = snapshot.llm is LlmHealth.QuotaExhausted || "master" in snapshot.exhaustedBuckets
            return unavailable(
                when {
                    quotaGone -> "（AI 额度已用完：请等待额度重置，或在设置里调整限额）"
                    snapshot.llm is LlmHealth.NotConfigured -> "（还没有可用的 AI 配置：请在设置里填写 API Key）"
                    else -> "（AI 能力暂不可用，请稍后再试）"
                },
            )
        }
        val transport = chatTransport
            ?: return unavailable("（对话能力未启用：chatTransport 未注入）")
        val registry = chatToolRegistry
            ?: return unavailable("（对话能力未启用：chatToolRegistry 未注入）")
        val policyGuard = chatPolicyGuard
            ?: return unavailable("（对话能力未启用：chatPolicyGuard 未注入）")
        // per-Agent master 端点优先（2026-11-14）：配置页保存的端点/Key/模型此前从未被消费。
        // masterConfig 由 initialize() / updateAiConfig() 维护；尚未加载时现读一次，
        // 避免「冷启动第一句对话」撞上初始化窗口而误报未配置。
        val effectiveConfig = masterConfig?.takeIf { it.isConfigured }
            ?: runCatching { settingsRepo?.getAgentEndpointConfig("master") }.getOrNull()?.takeIf { it.isConfigured }
            ?: config
        val taskId = chatSessionStore?.apply { startNewSession() }?.currentSessionId()
        val systemPrompt = buildChatSystemPrompt(ctx)

        // 画像叙事的维护（契约 v3.5 §7.4）：侧写指纹与落库叙事不一致即过期，
        // 异步重生成（不阻塞本轮对话；本轮用旧叙事或无叙事，下一轮换新）。
        // F9-T1: 无参版本，内部从 settingsRepo.getActiveAiConfig() 取 config。
        maybeRegenerateNarrative()

        // R9：用户输入不进 INFO（release 可见），只记长度
        HmpLog.i(LogTag.AgentMaster) { "🤖 handleUserMessage start (task=$taskId): inputLen=${userMessage.length} history=${ctx.history.size}" }

        // ═══ per-Agent AgentPolicy：复用 MasterAgent 实例字段 masterPolicyConfig ═══
        // TrustLedger 每次新建但持有同一个 config 引用 → 用户确认累积的信任跨对话保留
        val trustLedger = TrustLedger(masterPolicyConfig, onChange = { persistMasterPolicyAsync() })
        val agentPolicy = AgentPolicy.master(
            config = masterPolicyConfig,
            trustLedger = trustLedger,
            confirmGate = confirmGate,
        )

        // ReActLoop 组合了 LlmCallExecutor + ToolCallExecutor + 熔断——
        // 循环编排从 MasterAgent 剥离为可复用组件（未来 Radio 第 3 轮 diff 仲裁也用）
        val loop = ReActLoop(
            // 主对话温度此前写死 0.7（ReActLoop 默认值），配置页保存的 master 温度无人消费。
            temperature = masterPolicyConfig.resolvedFor("master").temperature,
            policyGuard = policyGuard,
            auditLog = chatAuditLog,
            presenceBus = chatPresenceBus,
            stopSignal = AlwaysRunningStopSignal(), // Master 永不暂停
            agentId = TokenMeter.AGENT_MASTER,
            tokenMeter = tokenMeter,
        )
        val result = loop.run(
            agentPolicy = agentPolicy,
            transport = transport,
            config = effectiveConfig,
            systemPrompt = systemPrompt,
            inputMessages = listOf(LlmMessage(role = "user", content = userMessage)),
            history = ctx.history,
            registry = registry,
            taskId = taskId,
            // 用户勾「总是允许」时立即落盘，不依赖循环正常结束（取消 / 异常也不丢）。
            // 2026-11-14：ReActLoop 改为整份替换 AgentPolicy.config，回调把新实例带出来 ——
            // 必须同步回 masterPolicyConfig，否则落盘的还是旧白名单。
            onAlwaysAllowChanged = { newConfig ->
                masterPolicyConfig = newConfig
                persistMasterPolicyAsync()
            },
            onRunFinished = { tools -> persistToolRunSummary(tools) },
        )
        // 对话结束 → 抽取音乐偏好写 T2_DIALOGUE（契约 §10.1「会话事件」行）。
        // 异步、非致命：抽取失败不影响本次对话结果；线索闸门不过则零 LLM 成本。
        // 取消（用户放弃本轮）时不执行这一行 —— 有意省掉一次模型调用，不是漏写。
        maybeExtractDialogue(userMessage, transport, effectiveConfig, taskId?.toString())
        return result
    }

    /**
     * 画像叙事的过期检查与重生成 —— **suspend 核心**（契约 v3.5 §7.4）。
     *
     * MasterAgent 是这条维护链的发起方（它持有 transport 与 config）；画像内容的
     * 生成闸门与落库都在 [com.hmp.domain.agent.profile.UserMemory]。
     *
     * 闸门：profile.factsFingerprint 没变（叙事已经是最新）→ 直接 return，零 LLM 成本。
     * 失败：runCatching 吞掉，静默保留旧叙事（宁旧勿假）。
     *
     * 注意：是 **suspend 函数**，不自己 scope.launch —— 调用方已经在协程里时可以直接调，
     * 避免双重 launch（见 fire-and-forget 版本 [maybeRegenerateNarrative]）。
     */
    private suspend fun maybeRegenerateNarrativeSync() {
        val profile = userMemory ?: return
        val transport = chatTransport ?: return
        runCatching {
            val settings = settingsRepo ?: return@runCatching
            // 与对话一致：master 有 per-Agent 端点时，画像叙事也用它（2026-11-14）。
            val config = masterConfig?.takeIf { it.isConfigured } ?: settings.getActiveAiConfig()
            if (!config.isConfigured) return@runCatching
            val fingerprint = profile.factsFingerprint()
            val state = profile.narrativeState()
            if (state != null && state.factsHash == fingerprint) return@runCatching
            val facts = profile.factsRenderForNarrative() ?: return@runCatching
            val reply = LlmCallExecutor.call(
                transport = transport,
                config = config,
                messages = com.hmp.domain.agent.profile.ProfileNarrative.buildMessages(facts),
                tools = null,
                temperature = 0.4f,
                agentId = TokenMeter.AGENT_PROFILE,
                meter = tokenMeter,
            )
            if (!reply.failed) {
                profile.updateNarrative(reply.text, fingerprint)
                HmpLog.i(LogTag.AgentMaster) { "🤖 profile narrative regenerated (fingerprint updated)" }
            }
        }.onFailure { e ->
            HmpLog.w(LogTag.AgentMaster, e) { "🤖 narrative regeneration failed (non-fatal, keep old)" }
        }
    }

    /**
     * 画像叙事的 fire-and-forget 包装（给 handleUserMessage 末尾这种"不想阻塞对话"的场景用）。
     * 内部直接 [scope.launch] 一层，核心逻辑走 [maybeRegenerateNarrativeSync]。
     */
    private fun maybeRegenerateNarrative() {
        if (narrativeRegenJob?.isActive == true) return
        narrativeRegenJob = scope.launch { maybeRegenerateNarrativeSync() }
    }

    /** 对话结束后的偏好抽取（T0b）。全部 runCatching —— 画像失败不得拖垮对话。 */
    private fun maybeExtractDialogue(userMessage: String, transport: LlmTransport, config: AiEndpointConfig, sessionId: String?) {
        val profile = userMemory ?: return
        if (!com.hmp.domain.agent.profile.DialogueExtractor.shouldExtract(userMessage)) return
        if (dialogueExtractionJob?.isActive == true) {
            HmpLog.d(LogTag.AgentMaster) { "🤖 [Master] dialogue extraction busy, skip (session=$sessionId)" }
            return
        }
        HmpLog.i(LogTag.AgentMaster) { "🤖 [Master] dialogue extraction start (session=$sessionId)" }
        dialogueExtractionJob = scope.launch {
            runCatching {
                val reply = LlmCallExecutor.call(
                    transport = transport,
                    config = config,
                    messages = com.hmp.domain.agent.profile.DialogueExtractor.buildMessages(userMessage),
                    tools = null,
                    temperature = 0.2f,
                    agentId = TokenMeter.AGENT_PROFILE,
                    meter = tokenMeter,
                )
                if (!reply.failed) {
                    val extractions = com.hmp.domain.agent.profile.DialogueExtractor.parse(reply.text)
                    if (extractions.isNotEmpty()) {
                        profile.ingestDialogueEvidence(extractions, sessionId)
                        HmpLog.i(LogTag.AgentMaster) { "🤖 dialogue extraction: ${extractions.size} item(s) written" }
                    }
                }
            }.onFailure { e ->
                HmpLog.w(LogTag.AgentMaster, e) { "🤖 dialogue extraction failed (non-fatal)" }
            }
        }
    }

    // ═══ F9-T2 设置页公开接口 ═══════════════════════════════════════════
    //
    // 设计原则：
    // - 信任档位的 UI 操作必须修改 MasterAgent 内部持有的同一个 AgentPolicyConfig
    //   对象，否则下次 handleUserMessage 时 TrustLedger 读到的还是旧值
    // - 记忆相关操作委托给 userMemory（已 nullable 暴露）

    /** 读 Master Agent 当前信任档位（UI 展示用） */
    internal fun getMasterTrustLevel(): Int = masterPolicyConfig.trustLevel

    /**
     * 设置 Master Agent 信任档位（UI 手动调整用）。
     * 同时更新内部 config + 持久化到 DataStore，保证内外同步。
     */
    internal fun setMasterTrustLevel(target: Int) {
        val newLevel = target.coerceIn(TrustLevel.SUGGEST, TrustLevel.SILENT)
        if (masterPolicyConfig.trustLevel != newLevel) {
            masterPolicyConfig.trustLevel = newLevel
            persistMasterPolicyAsync()
            HmpLog.i(LogTag.AgentMaster) { "🤖 trustLevel set to $newLevel by settings UI" }
        }
    }

    /** 重置 Master Agent 的 alwaysAllow 工具白名单（设置页「清除所有总是允许」按钮） */
    internal fun resetMasterAlwaysAllow() {
        if (masterPolicyConfig.alwaysAllow.isNotEmpty()) {
            masterPolicyConfig.alwaysAllow.clear()
            persistMasterPolicyAsync()
            HmpLog.i(LogTag.AgentMaster) { "🤖 alwaysAllow reset by settings UI" }
        }
    }

    /** 当前 alwaysAllow 白名单快照（UI 显示用） */
    internal fun getMasterAlwaysAllow(): Set<String> = masterPolicyConfig.alwaysAllow.toSet()

    /**
     * 清除全部画像（设置页「关闭个性化」按钮）。
     * userMemory 可能为 null（DAO 未注入），此时静默跳过。
     */
    suspend fun clearAllMemory() {
        userMemory?.clear()
    }

    /**
     * 否决一条侧写（设置页「我不喜欢这样被理解」）。
     * @return true 成功，false 侧写类型 ID 无效或 userMemory 未注入
     */
    suspend fun forgetPortrait(typeId: String): Boolean {
        val mem = userMemory ?: return false
        return mem.forgetPortrait(typeId, sessionId = "settings")
    }

    /** 手动记录一条用户显式偏好（设置页「补充偏好」） */
    internal suspend fun notePreference(predicate: String, value: String): Boolean {
        val mem = userMemory ?: return false
        return mem.noteStatedPreference(predicate, value, sessionId = "settings")
    }

    // ═══ End F9-T2 ════════════════════════════════════════════════════

    /** SystemPrompt 组装（原 AgentOrchestrator.buildSystemPrompt + 旧 ContextBudget.assemble） */
    private fun buildChatSystemPrompt(ctx: RunContextInput): String {
        // 1. 从 L10N_PROMPTS + 用户覆盖解析基础 prompt
        val basePrompt = resolvePrompt(
            key = "chat.system",
            preferredLang = masterPolicyConfig.preferredLang,
            globalReplyLanguage = globalAgentConfig.replyLanguage,
            userOverrides = masterPolicyConfig.promptOverrides,
        )

        // 2. 组装动态区块（独立字符串，用于占位符替换）
        val personaBlock = buildString {
            append(ctx.personaText ?: DefaultCompanionProfiles.DEFAULT.personaPrompt)
            ctx.userTitle?.takeIf { it.isNotBlank() }?.let {
                append("\n称呼为「").append(com.hmp.domain.agent.port.PromptSafety.inline(it)).append("」。")
            }
            ctx.userProfileText?.takeIf { it.isNotBlank() }?.let {
                append("\n\n").append(com.hmp.domain.agent.port.PromptSafety.block(it.trim(), "user_profile"))
            }
            ctx.recognitionText?.takeIf { it.isNotBlank() }?.let {
                append("\n\n").append(com.hmp.domain.agent.port.PromptSafety.block(it.trim(), "recognition"))
            }
            ctx.timeOfDayText?.takeIf { it.isNotBlank() }?.let { append("\n\n当前时段：$it") }
        }.trim()
        // R7：曲库概况 / 当前曲目 / 任务状态都可能内联曲名（用户可控），统一加不可信定界。
        val libraryOverview = ctx.libraryOverviewText?.trim().orEmpty()
            .takeIf { it.isNotBlank() }?.let {
                com.hmp.domain.agent.port.PromptSafety.block(it, "library_overview")
            }.orEmpty()
        val nowPlaying = ctx.nowPlayingText?.trim().orEmpty()
            .takeIf { it.isNotBlank() }?.let {
                com.hmp.domain.agent.port.PromptSafety.block(it, "now_playing")
            }.orEmpty()
        val taskStatus = ctx.taskState?.trim().orEmpty()
            .takeIf { it.isNotBlank() }?.let {
                com.hmp.domain.agent.port.PromptSafety.block(it, "task_status")
            }.orEmpty()

        // 3. 替换占位符
        return basePrompt
            .replace("{{persona_block}}", personaBlock)
            .replace("{{library_overview}}", libraryOverview)
            .replace("{{now_playing}}", nowPlaying)
            .replace("{{task_status}}", taskStatus)
            .trim()
    }
}

/** 聊天记录保留窗口（2026-11-14）：90 天足够回看，也避免 agent_message 无限增长。 */
private const val AGENT_MESSAGE_RETENTION_MS: Long = 90L * 24 * 60 * 60 * 1000

/** 审计日志保留窗口：90 天。 */
private const val AGENT_AUDIT_RETENTION_MS: Long = 90L * 24 * 60 * 60 * 1000

/** Hello 报告叙事保留窗口：一年。 */
private const val HELLO_NARRATIVE_RETENTION_MS: Long = 365L * 24 * 60 * 60 * 1000
