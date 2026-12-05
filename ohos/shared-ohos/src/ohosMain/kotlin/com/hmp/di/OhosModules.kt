package com.hmp.di

import com.hmp.data.database.AgentAuditLogDao
import com.hmp.data.database.AgentMessageDao
import com.hmp.data.database.AgentTaskDao
import com.hmp.data.database.AppDatabase
import com.hmp.data.database.ForgottenDeliveryDao
import com.hmp.data.database.HelloCardCacheDao
import com.hmp.data.database.HelloReportNarrativeDao
import com.hmp.data.database.ListeningDurationDao
import com.hmp.data.database.MusicAllDao
import com.hmp.data.database.MusicDao
import com.hmp.data.database.MusicExtraDao
import com.hmp.data.database.MusicLabelDao
import com.hmp.data.database.PlaybackHistoryDao
import com.hmp.data.database.PlaylistDao
import com.hmp.data.database.PlaylistItemDao
import com.hmp.data.database.RoomAgentMessageStore
import com.hmp.data.database.RoomAuditLogAdapter
import com.hmp.data.database.TokenLedgerDao
import com.hmp.data.database.UserInfoDao
import com.hmp.data.database.UserProfileEvidenceDao
import com.hmp.data.database.UserProfileNarrativeDao
import com.hmp.data.database.UserProfilePortraitDao
import com.hmp.data.database.getDatabaseBuilder
import com.hmp.data.database.getRoomDatabase
import com.hmp.data.di.sharedModule
import com.hmp.data.network.BuiltInApiKeyProvider
import com.hmp.data.repository.BackupFileRepositoryImpl
import com.hmp.data.repository.MusicRepositoryImpl
import com.hmp.data.repository.PlaylistRepositoryImpl
import com.hmp.data.repository.SettingsRepositoryImpl
import com.hmp.data.util.DataStoreFactory
import com.hmp.domain.agent.port.AgentMessageStore
import com.hmp.domain.agent.port.AuditLogPort
import com.hmp.domain.backup.BackupFileRepository
import com.hmp.domain.music.MusicRepository
import com.hmp.domain.playlist.PlaylistRepository
import com.hmp.domain.setting.SettingsRepository
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * ohos 平台模块（对标 `IosModules.kt`，Koin 装配第 4 份，R47 风险 +1）。
 *
 * 与 iOS 版的差异只有一处：**不注册 `AgentKeepAlivePort`** ——
 * `sharedModule` 里 Master 的 `keepAlivePort = getOrNull()`，Desktop 就是这么走的（null，静默跳过）。
 * ohos 的后台任务（`backgroundTasks` 长时任务 / 连续任务）是 Phase 3+ 课题，
 * 在那之前不做假实现（Android 曾有一份零调用假扫描的前车之鉴，见 `ScannedMusicFile` 注释）。
 */
val ohosPlatformModule = module {
    single { DataStoreFactory.create() }

    single<AppDatabase> { getRoomDatabase(getDatabaseBuilder()) }

    single<MusicDao> { get<AppDatabase>().musicDao() }
    single<MusicExtraDao> { get<AppDatabase>().musicExtraDao() }
    single<UserInfoDao> { get<AppDatabase>().userInfoDao() }
    single<MusicAllDao> { get<AppDatabase>().musicAllDao() }
    single<MusicLabelDao> { get<AppDatabase>().musicLabelDao() }
    single<PlaylistDao> { get<AppDatabase>().playlistDao() }
    single<PlaylistItemDao> { get<AppDatabase>().playlistItemDao() }
    single<PlaybackHistoryDao> { get<AppDatabase>().playbackHistoryDao() }
    single<ListeningDurationDao> { get<AppDatabase>().listeningDurationDao() }
    single<AgentTaskDao> { get<AppDatabase>().agentTaskDao() }
    single<AgentAuditLogDao> { get<AppDatabase>().agentAuditLogDao() }
    single<AgentMessageDao> { get<AppDatabase>().agentMessageDao() }
    single<HelloCardCacheDao> { get<AppDatabase>().helloCardCacheDao() }
    single<HelloReportNarrativeDao> { get<AppDatabase>().helloReportNarrativeDao() }
    single<UserProfileEvidenceDao> { get<AppDatabase>().userProfileEvidenceDao() }
    single<UserProfilePortraitDao> { get<AppDatabase>().userProfilePortraitDao() }
    single<UserProfileNarrativeDao> { get<AppDatabase>().userProfileNarrativeDao() }
    single<ForgottenDeliveryDao> { get<AppDatabase>().forgottenDeliveryDao() }
    single<TokenLedgerDao> { get<AppDatabase>().tokenLedgerDao() }
    single<AuditLogPort> { RoomAuditLogAdapter(get<AgentAuditLogDao>()) }
    single<AgentMessageStore> { RoomAgentMessageStore(get<AgentMessageDao>()) }

    single { BuiltInApiKeyProvider() } // ohos：占位符，后续可通过配置注入
    singleOf(::SettingsRepositoryImpl) bind SettingsRepository::class
    singleOf(::PlaylistRepositoryImpl) bind PlaylistRepository::class
    singleOf(::MusicRepositoryImpl) bind MusicRepository::class
    singleOf(::BackupFileRepositoryImpl) bind BackupFileRepository::class
}

/**
 * 幂等启动：Koin 的 `startKoin` 二次调用会抛；而 ArkTS 侧（Ability `onCreate`）可能重入。
 *
 * Koin 4 已删 `GlobalContext` —— Koin 实例由本模块持有并返回，
 * `HmpStart` 等调用方经它解析（不要各自 `startKoin`）。
 */
private var koinInstance: org.koin.core.Koin? = null

fun initKoinOhos(vararg additionalModules: Module): org.koin.core.Koin {
    if (koinInstance == null) {
        koinInstance = startKoin {
            modules(sharedModule, ohosPlatformModule, *additionalModules)
        }.koin
    }
    return requireNotNull(koinInstance)
}
