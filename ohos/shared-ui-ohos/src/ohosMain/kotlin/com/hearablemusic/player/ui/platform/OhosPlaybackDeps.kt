package com.hearablemusic.player.ui.platform

import com.hmp.domain.playlist.usecase.ManagePlaylistUseCase
import com.hmp.domain.setting.SettingsRepository
import com.hmp.domain.setting.usecase.CurrentPlaybackUseCase
import org.koin.core.Koin
import kotlin.concurrent.Volatile

/**
 * [OhosPlaybackController] 的 domain 依赖注入点。
 *
 * 控制器是 `object`（Koin `single { OhosPlaybackController }`），拿不到构造注入；
 * iOS 的对标物是 [IosPlaybackCommands]（Kotlin → Swift 引擎的命令桥），方向相反 ——
 * ohos 引擎就在 Kotlin 侧，缺的只是 domain 依赖，所以用「启动时注入」而不是桥。
 *
 * 由 [com.hearablemusic.player.ui.di.installKoinOhosWithSharedUi] 在 Koin 就绪后调用。
 *
 * ⚠ 注入会解析 Repository → 触发 `OhosAppPaths.require()`（沙箱目录必须已由 `hmpStart` 传入）。
 * 因此**必须在 `hmpStart` 之后**调用；早调用会失败（返回 false，不抛），由调用方在
 * `hmpStart` 完成后重试。
 */
object OhosPlaybackDeps {

    @Volatile
    var settingsRepository: SettingsRepository? = null
        private set

    @Volatile
    var managePlaylistUseCase: ManagePlaylistUseCase? = null
        private set

    @Volatile
    var currentPlaybackUseCase: CurrentPlaybackUseCase? = null
        private set

    /** 依赖是否已就绪；未就绪时控制器的收藏 / 标签 / 歌词退化为「不落库」的空实现。 */
    @Volatile
    var installed: Boolean = false
        private set

    /**
     * 幂等注入。全部解析成功才置 `installed`；任一失败返回 false（不抛），
     * 下次调用可重试 —— 启动顺序错了也不会崩，只是功能暂时不可用。
     */
    fun install(koin: Koin): Boolean {
        if (installed) return true
        return runCatching {
            val settings = koin.getOrNull<SettingsRepository>()
            val manage = koin.getOrNull<ManagePlaylistUseCase>()
            val current = koin.getOrNull<CurrentPlaybackUseCase>()
            if (settings == null || manage == null || current == null) return@runCatching false
            settingsRepository = settings
            managePlaylistUseCase = manage
            currentPlaybackUseCase = current
            installed = true
            true
        }.getOrDefault(false)
    }
}
