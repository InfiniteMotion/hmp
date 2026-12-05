package com.hmp.data.di

import com.hmp.data.database.RoomTransactionRunner
import com.hmp.data.database.currentTimeMillis
import com.hmp.data.network.OpenAiCompatibleAdapter
import com.hmp.data.network.OpenAiLlmTransport
import com.hmp.data.network.createHttpClient
import com.hmp.data.network.createJson
import com.hmp.data.util.PlatformSecureSecrets
import com.hmp.data.util.SecureSecrets
import com.hmp.domain.agent.port.LibraryMutatedNotifier
import com.hmp.domain.agent.port.LlmTransport
import com.hmp.domain.agent.port.PlaybackObservationBus
import com.hmp.domain.agent.port.TimeProvider
import com.hmp.domain.agent.quota.TokenQuotaGate
import com.hmp.domain.agent.runtime.MasterAgent
import com.hmp.domain.agent.runtime.TokenMeter
import com.hmp.domain.backup.TransactionRunner
import com.hmp.domain.backup.usecase.DeleteBackupUseCase
import com.hmp.domain.backup.usecase.ExportUserDataBackupUseCase
import com.hmp.domain.backup.usecase.GetBackupsUseCase
import com.hmp.domain.backup.usecase.ImportUserDataBackupUseCase
import com.hmp.domain.music.usecase.EditMusicTagsUseCase
import com.hmp.domain.music.usecase.GetAllMusicUseCase
import com.hmp.domain.music.usecase.GetDailyMusicRecommendationUseCase
import com.hmp.domain.music.usecase.GetDeletedMusicIdsGroupedByFolderUseCase
import com.hmp.domain.music.usecase.LibraryScanUseCase
import com.hmp.domain.music.usecase.LoadMusicFromDeviceUseCase
import com.hmp.domain.music.usecase.MusicLabelUseCase
import com.hmp.domain.music.usecase.RemoveFromLibraryUseCase
import com.hmp.domain.music.usecase.RestoreToLibraryUseCase
import com.hmp.domain.music.usecase.SearchMusicUseCase
import com.hmp.domain.music.usecase.SyncMusicFromDeviceIncrementalUseCase
import com.hmp.domain.playlist.usecase.ManagePlaylistUseCase
import com.hmp.domain.setting.SettingsRepository
import com.hmp.domain.setting.usecase.CurrentPlaybackUseCase
import com.hmp.domain.setting.usecase.GetUserUsageDataUseCase
import com.hmp.domain.setting.usecase.LyricsSettingsUseCase
import com.hmp.domain.setting.usecase.PlaybackHistoryUseCase
import com.hmp.domain.setting.usecase.TimerUseCase
import com.hmp.domain.setting.usecase.UserSettingsUseCase
import com.hmp.log.HmpLog
import com.hmp.log.LogTag
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.koin.core.module.dsl.singleOf
import org.koin.core.qualifier.named
import org.koin.dsl.module

/** Agent 身份标识——按身份创建独立 Transport 实例（共享同一个 HttpClient 连接池） */
const val AGENT_CHAT = "chat"
const val AGENT_ENRICH = "enrich"
const val AGENT_HELLO = "hello"
const val AGENT_RADIO = "radio"

/**
 * 跨平台共享 Koin 模块 — 包含所有平台通用的依赖。
 * 平台特定模块（Database、Repository）在 androidMain/iosMain 分别提供。
 *
 * LLM 传输层设计（方案 B）：
 *  1 个 HttpClient（共享连接池，默认 16 连接，四 Agent 并发足够）
 *  → 4 个独立 OpenAiCompatibleAdapter 实例
 *  → 4 个命名 OpenAiLlmTransport 实例（每个 Agent 一个）
 *  好处：Agent 间逻辑隔离（独立 AgentContextBudget / 独立 error 路径），
 *  物理上共用连接池不浪费资源。
 */
val sharedModule = module {
    single { createJson() }

    // 密钥读写门面（D7-01）：commonMain 的 object，三端共用同一实现。
    // 必须显式注册 —— SettingsRepositoryImpl 的构造参数带默认值，但 Koin singleOf
    // 仍会尝试从图解析它，缺注册 = 启动期 NoDefinitionFoundException
    // （图校验测试把默认值参数当可缺省，拦不住，AGENTS.md 已知地雷 4）。
    single<SecureSecrets> { PlatformSecureSecrets }

    // 观测面总线：三端播放控制器往里报事实（TrackSettled / Pause），agent 侧订阅。
    // 必须单例 —— 控制器与 MasterAgent 看到的是同一个实例，否则事件收不到。
    // 控制器侧拿 Sink（只写），agent 侧拿 Bus（订阅 Flow）。
    singleOf(::PlaybackObservationBus)

    // 统一时钟（T1 配额门面 / 计量 / 计数器共用）：图校验要能静态看见它，别再用内联 lambda。
    single<TimeProvider> { { currentTimeMillis() } }

    // ── F12-T1：Token 计量基础设施 ──
    // 唯一记账口：一次 LLM 调用写三处 —— 当日累加（GlobalTokenCounter）·
    // 窗口占用（各 AgentContextBudget 自行更新）· 明细账本（token_ledger）。
    // ledgerDao 由平台模块提供（Room），跨模块解析。
    // 配额闸门：免费体验 10M 总额 + 四桶硬顶（4M/2.5M/2.5M/1M）；自定义模式按用户日限额。
    // 状态从账本回填，不依赖进程内计数 —— 重启不会把已用额度清零。
    single {
        TokenQuotaGate(
            ledgerDao = get(),
            settingsRepository = get(),
            timeProvider = get(),
            // 2026-11-14：日限额按**本地**日界切，不再用 UTC 取模（北京时间 08:00 才重置）。
            localDayStart = { com.hmp.data.util.localDayStartMs(it) },
        )
    }

    single {
        val settings = get<SettingsRepository>()
        TokenMeter(
            ledgerDao = get(),
            timeProvider = get(),
            quotaGate = get(),
            accessModeProvider = { settings.getAiAccessMode().name },
        )
    }

    // 用户认识模块（画像）自 v3.6 起**归属 MasterAgent**（`masterAgent.userMemory`）：
    // 不再单独注册 Koin 单例 —— 装配方只需注入三个 DAO，Master 负责构建与暴露。
    // 注入路径由三条收敛为一条：`masterAgent.userMemory`。

    // ① 1 个 HttpClient 实例 + 1 个 Adapter（所有 Agent 共享底层连接池和 Adapter）
    single { createHttpClient(get()) }
    single { OpenAiCompatibleAdapter(get(), get()) }

    // ② 4 个独立 Transport 实例，每个 Agent 一个（共享同一个 HttpClient + Adapter）
    single<LlmTransport>(named(AGENT_CHAT)) { OpenAiLlmTransport(adapter = get(), json = get()) }
    single<LlmTransport>(named(AGENT_ENRICH)) { OpenAiLlmTransport(adapter = get(), json = get()) }
    single<LlmTransport>(named(AGENT_HELLO)) { OpenAiLlmTransport(adapter = get(), json = get()) }
    single<LlmTransport>(named(AGENT_RADIO)) { OpenAiLlmTransport(adapter = get(), json = get()) }

    // 保留无命名 LlmTransport 供遗留代码兜底（逐步迁移中）
    single<LlmTransport> { get(named(AGENT_CHAT)) }

    // ══ Agent 运行时装配（F13：装配归属领域模块，UI 不再 new 领域对象）══
    //
    // 搬迁自 shared-ui 的 chatGatewayModule。理由：UI 模块 new 领域对象并注入
    // GlobalTokenCounter / TokenMeter 等引擎内部件，是「引擎内部件被迫 public」
    // 的主因（F13 阶段 1 实测：20 个类型因此收不了口）。
    //
    // 仍由 shared-ui 注册、本装配通过**端口接口**解析的 bean（Koin 惰性求值，
    // 与模块加载顺序无关）：
    //   PlaybackCommandPort / NowPlayingContextProvider / AiExtraEnrichPort 的适配器实现，
    //   以及 ToolRegistry / PolicyGuard / SessionStore / PresenceBus。
    single {
        val settingsRepo = get<SettingsRepository>()
        // 2026-11-14：**构造期不做 IO**。原先这里 runBlocking 读一次 getActiveAiConfig()，
        // 而 MasterAgent 的首次注入点是首页 HomeViewModel —— 冷启动进首页就在主线程读盘。
        // 首个配置改由 MasterAgent.initialize()（已在 lifecycleScope 后台协程里）加载：
        // 它读全局 + 三个 per-Agent 覆盖并写回 enrichConfig / radioConfig / helloConfig。
        // 因此这里传 null：initialize 跑完前视为「未配置」，富化不会被拉起（窗口仅一次调度）。
        val enrichConfig: com.hmp.domain.setting.model.AiEndpointConfig? = null
        // 方案 B：4 个独立 Transport 实例（共享同一个 HttpClient 连接池）
        val chatTransport = get<LlmTransport>(named(AGENT_CHAT))
        val enrichTransport = get<LlmTransport>(named(AGENT_ENRICH))
        val helloTransport = get<LlmTransport>(named(AGENT_HELLO))
        val radioTransport = get<LlmTransport>(named(AGENT_RADIO))
        MasterAgent(
            timeProvider = { currentTimeMillis() },
            // F12-T1：注入共享单例，确保计量与配额熔断读同一份计数（meter 同 bean）
            quotaGate = get(),
            tokenMeter = get(),
            musicRepository = get(),
            // 对话依赖
            chatTransport = chatTransport,
            chatToolRegistry = get(),
            chatPolicyGuard = get(),
            chatAuditLog = get(),
            chatSessionStore = get(),
            agentMessageStore = get(),
            chatPresenceBus = get(),
            observationBus = get(),
            // F11-L1/L2：agent 保活端口（Android 有实现；iOS/Desktop 未提供 → null，静默跳过）
            keepAlivePort = getOrNull(),
            // Enrich 后台依赖（独立 Transport）
            enrichTransport = enrichTransport,
            enrichConfig = enrichConfig,
            // Radio 电台依赖（独立 Transport）
            radioTransport = radioTransport,
            playbackPort = get(),
            nowPlayingProvider = get(),
            // Hello 门面依赖（独立 Transport）
            helloTransport = helloTransport,
            // W0: HelloSubAgent 持久化 DAO（启用则卡片池 + 报告叙事段落 Room；不注入自动降级内存）
            helloCardCacheDao = get(),
            helloReportNarrativeDao = get(),
            // Agent 配置持久化（trustLevel + alwaysAllow DataStore 读写）
            settingsRepo = settingsRepo,
            // 用户认识模块（画像）—— v3.6 起归属 Master：传三 DAO 由其内部装配
            userProfileEvidenceDao = get(),
            userProfilePortraitDao = get(),
            userProfileNarrativeDao = get(),
            // 画像刷写的事务入口（D5-12）：证据写与侧写重算同成同败
            profileTransactionRunner = get(),
        ).also { master ->
            // F9-A0: bindCapabilityTools 已移到 MasterAgent.initialize() 里
            // （避免在 Koin single 创建过程中再 get<ToolRegistry>() 引发循环依赖）
            master.lifecycleScope.launch {
                runCatching { master.initialize() }
                    .onFailure { e -> HmpLog.w(LogTag.AgentMaster, e) { "🤖 initialize failed | non-fatal | reason=${e.message}" } }
            }
            // AI 配置热监听：**生效配置真变**时才推给 MasterAgent（只在真变时重载）。
            //
            // ⚠️ 必须 `distinctUntilChanged()`：两个上游都派生自全局单例 `dataStore.data`，
            // 任何无关写入都会让它重发 —— 例如播放进度持久化（`saveCurrentPosition`，数秒一次）。
            master.lifecycleScope.launch {
                kotlinx.coroutines.flow.combine(
                    settingsRepo.aiAccessMode.distinctUntilChanged(),
                    settingsRepo.customAiConfig.distinctUntilChanged(),
                ) { _, _ ->
                    runCatching { settingsRepo.getActiveAiConfig() }.getOrNull()
                }
                    .distinctUntilChanged()
                    .collect { activeConfig ->
                        master.updateAiConfig()
                        HmpLog.i(LogTag.AgentMaster) {
                            "🤖 AI config changed → reloaded (endpoint=${activeConfig?.endpoint?.take(40) ?: "(none)"}, model=${activeConfig?.selectedModel ?: "-"})"
                        }
                    }
            }
        }
    }

    // 一-2 / D2-03 前置端口：UI 只发「库变了」这一个命令，依赖接口而不是 MasterAgent 具体类
    // （挂住具体类会让曲库/歌单的屏级 VM 在测试里构造不出来）
    single<LibraryMutatedNotifier> { get<MasterAgent>() }

    // Use Cases
    // 一-2 / D7-02：跨仓库写的事务入口（AppDatabase 三端都注册为 single，实现只在数据层一份）
    single<TransactionRunner> { RoomTransactionRunner(get()) }

    single { GetAllMusicUseCase(get()) }
    single { SearchMusicUseCase(get()) }
    single { LoadMusicFromDeviceUseCase(get()) }
    single { SyncMusicFromDeviceIncrementalUseCase(get()) }
    single { RemoveFromLibraryUseCase(get()) }
    single { RestoreToLibraryUseCase(get()) }
    single { GetDeletedMusicIdsGroupedByFolderUseCase(get()) }
    // 7.5 VM 拆分：扫描的增量/全量分流只有这一处（引导页与设置页共用）
    single { LibraryScanUseCase(get(), get(), get(), get()) }
    single { MusicLabelUseCase(get(), get()) }
    single { EditMusicTagsUseCase(get()) }
    single { GetDailyMusicRecommendationUseCase(get(), get()) }
    single { ManagePlaylistUseCase(get(), get(), get()) }
    single { UserSettingsUseCase(get()) }
    single { LyricsSettingsUseCase(get()) }
    single { CurrentPlaybackUseCase(get(), get(), get()) }
    single { PlaybackHistoryUseCase(get()) }
    single { GetUserUsageDataUseCase(get()) }
    single { TimerUseCase(get()) }
    single { ExportUserDataBackupUseCase(get(), get(), get(), get()) }
    single { ImportUserDataBackupUseCase(get(), get(), get(), get(), get(), get()) }
    single { GetBackupsUseCase(get()) }
    single { DeleteBackupUseCase(get()) }
}
