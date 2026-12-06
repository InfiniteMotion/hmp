package hmp.native

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.napi.JsEnv
import androidx.compose.ui.window.ComposeArkUIViewController
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import cnames.structs.napi_env__
import cnames.structs.napi_value__
import com.hearablemusic.player.ui.AppRoot
import com.hearablemusic.player.ui.common.design.theme.HearableMusicPlayerTheme
import com.hearablemusic.player.ui.common.util.LocalAppViewModelStoreOwner
import com.hearablemusic.player.ui.di.installKoinOhosWithSharedUi
import com.hearablemusic.player.ui.di.ohosUiModule
import com.hearablemusic.player.ui.platform.PlatformServices
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.initMainHandler

/** 对标 iOS `IosAppViewModelStoreOwner`：AppRoot 里 activityViewModel() 需要它。 */
class OhosAppViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()
}

/**
 * shared-ui 在鸿蒙的上屏入口（对标 iOS IosAppRootShell / Android setContent）。
 *
 * 顺序：initMainHandler → JsEnv.init → Koin 装配 → 提供 ViewModelStoreOwner + 主题 → AppRoot。
 * 官方 ovCompose-sample 的 androidx_compose_ui_arkui_init 在 napi_init.cpp 的 Init 里调。
 */
@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
@CName("hmpComposeDemo")
fun hmpComposeDemo(env: CPointer<napi_env__>): CPointer<napi_value__> {
    initMainHandler(env)
    JsEnv.init(env)

    val koin = installKoinOhosWithSharedUi()
    if (koin.getOrNull<PlatformServices>() == null) {
        koin.loadModules(listOf(ohosUiModule))
    }
    requireNotNull(koin.getOrNull<PlatformServices>()) { "ohosUiModule not loaded" }

    return ComposeArkUIViewController(env) {
        val storeOwner = remember { OhosAppViewModelStoreOwner() }
        CompositionLocalProvider(LocalAppViewModelStoreOwner provides storeOwner) {
            HearableMusicPlayerTheme(darkTheme = false) {
                AppRoot(darkTheme = false)
            }
        }
    }
}
