package com.hearablemusic.player.ui.di

import com.hearablemusic.player.ui.platform.AlbumArtPixelsLoader
import com.hearablemusic.player.ui.platform.OhosAlbumArtPixelsLoader
import com.hearablemusic.player.ui.platform.OhosPlatformServices
import com.hearablemusic.player.ui.platform.OhosPlaybackController
import com.hearablemusic.player.ui.platform.OhosPlaybackDeps
import com.hearablemusic.player.ui.platform.PlatformServices
import com.hearablemusic.player.ui.platform.PlaybackController
import com.hmp.di.initKoinOhos
import org.koin.core.Koin
import org.koin.dsl.module

/**
 * Phase 4：ohos UI 装配（对标 [iosUiModule] / [desktopUiModule]）。
 *
 * 跨端 ViewModel 注册全在 commonMain 的 [uiViewModelModule]（单一真源），
 * 本模块只有三件平台绑定：
 * - `PlaybackController` → K/N 直连 NDK AVPlayer + AVSession 的真实现
 * - `AlbumArtPixelsLoader` → skiko 实现
 * - `PlatformServices` → 闭包桥聚合实现（请求队列）
 */
val ohosUiModule = module {
    includes(uiViewModelModule)

    single<PlaybackController> { OhosPlaybackController }
    single<AlbumArtPixelsLoader> { OhosAlbumArtPixelsLoader() }
    single<PlatformServices> { OhosPlatformServices() }
}

/**
 * ohos 壳一次性装配入口：shared（业务 + 平台）+ shared-ui 的全部 Koin 模块。
 *
 * - `initKoinOhos` 幂等：若 `hmpStart` 已先启动（不带 UI 模块），这里补挂一次。
 * - [OhosPlaybackDeps.install] 给 `OhosPlaybackController` 注入 domain 依赖（收藏 / 标签 /
 *   歌词落库）。**必须在 `hmpStart` 之后调**（解析 Repository 会触发 `OhosAppPaths.require()`）。
 */
fun installKoinOhosWithSharedUi(): Koin {
    val koin = initKoinOhos(ohosUiModule)
    if (koin.getOrNull<PlatformServices>() == null) {
        koin.loadModules(listOf(ohosUiModule))
    }
    OhosPlaybackDeps.install(koin)
    return koin
}
