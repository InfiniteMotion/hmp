package smoke.nav3

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/**
 * 风险 3 验证样例 —— 严格照 HMP 的真实用法（shared-ui/src/commonMain/.../AppRoot.kt:400）。
 *
 * 覆盖 HMP 实测用到的全部 6 个 nav3 符号：
 *   NavKey（35 处）/ NavBackStack（31 处）/ NavDisplay（2 处）/
 *   rememberSaveableStateHolderNavEntryDecorator（2 处）/ entryProvider（2 处）/
 *   rememberNavBackStack（1 处）
 * 外加 lifecycle-viewmodel-navigation3 的 rememberViewModelStoreNavEntryDecorator。
 */

@Serializable
data class HomeKey(val id: Long = 0) : NavKey

@Serializable
data class DetailKey(val id: Long) : NavKey

/** 照 HmpNavBackStack.kt:26 的 HMP_NAV_KEY_SERIALIZERS 形态。 */
private val SMOKE_NAV_KEY_SERIALIZERS = SerializersModule {
    polymorphic(baseClass = NavKey::class) {
        subclass(serializer = HomeKey.serializer())
        subclass(serializer = DetailKey.serializer())
    }
}

/** 覆盖 HMP 31 处 `navController: NavBackStack<NavKey>` 的参数形态。 */
fun consumeBackStack(navController: NavBackStack<NavKey>) {
    navController.removeLastOrNull()
}

@Composable
fun SmokeNavHost() {
    // 照 HmpNavBackStack.kt:70-76 的真实形态：HMP 走的正是带 SavedStateConfiguration 的重载
    // （无 configuration 的 vararg 重载是 Android 专属反射实现，非 Android 平台不能用）。
    val configuration = remember {
        SavedStateConfiguration {
            serializersModule = SMOKE_NAV_KEY_SERIALIZERS
        }
    }
    val navController = rememberNavBackStack(configuration, HomeKey())

    NavDisplay(
        backStack = navController,
        onBack = { navController.removeLastOrNull() },
        modifier = Modifier.fillMaxSize(),
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        transitionSpec = {
            fadeIn() + scaleIn(initialScale = 0.95f) togetherWith fadeOut()
        },
        entryProvider = entryProvider {
            entry<HomeKey> { /* home content */ }
            entry<DetailKey> { /* detail content */ }
        },
    )
}
