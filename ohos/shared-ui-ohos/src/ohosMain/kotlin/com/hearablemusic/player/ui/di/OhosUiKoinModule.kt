package com.hearablemusic.player.ui.di

import com.hearablemusic.player.ui.platform.AlbumArtPixelsLoader
import com.hearablemusic.player.ui.platform.OhosAlbumArtPixelsLoader
import com.hearablemusic.player.ui.platform.OhosPlaybackController
import com.hearablemusic.player.ui.platform.OhosPlatformServices
import com.hearablemusic.player.ui.platform.PlatformServices
import com.hearablemusic.player.ui.platform.PlaybackController
import com.hmp.di.initKoinOhos
import org.koin.dsl.module

/**
 * Phase 4：ohos UI 装配（对标 [iosUiModule] / [desktopUiModule]）。
 *
 * 跨端 ViewModel 注册全在 commonMain 的 [uiViewModelModule]（单一真源），
 * 本模块只有三件平台绑定：
 * - `PlaybackController` → 空桩单例（Phase 5 接 ArkTS AVPlayer 桥）
 * - `AlbumArtPixelsLoader` → skiko 实现
 * - `PlatformServices` → 闭包桥聚合实现
 */
val ohosUiModule = module {
    includes(uiViewModelModule)

    single<PlaybackController> { OhosPlaybackController }
    single<AlbumArtPixelsLoader> { OhosAlbumArtPixelsLoader() }
    single<PlatformServices> { OhosPlatformServices() }
}

/** ohos 壳一次性装配入口：shared（业务 + 平台）+ shared-ui 的全部 Koin 模块。 */
fun installKoinOhosWithSharedUi() = initKoinOhos(ohosUiModule)
