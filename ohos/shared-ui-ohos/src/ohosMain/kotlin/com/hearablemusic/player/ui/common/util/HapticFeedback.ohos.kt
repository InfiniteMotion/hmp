package com.hearablemusic.player.ui.common.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.hearablemusic.player.ui.platform.HapticEffect
import com.hearablemusic.player.ui.platform.HapticService

/** Phase 4 actual：ohos 侧触觉由 ArkTS 壳提供（Phase 5 接 @ohos.vibrator），本阶段空实现。 */
private object OhosHapticFeedbackHelper : HapticFeedbackHelper {
    override fun performLightClick() {}
    override fun performClick() {}
    override fun performLongPress() {}
    override fun performContextClick() {}
    override fun performKeyboardPress() {}
    override fun performConfirm() {}
    override fun performReject() {}
    override fun performDragStart() {}
    override fun performGestureStart() {}
    override fun performGestureEnd() {}
}

@Composable
actual fun rememberHapticFeedback(): HapticFeedbackHelper = remember { OhosHapticFeedbackHelper }

/** PlatformServices.haptic 共用的空实现实例（与 Compose 入口同物件）。 */
object OhosHapticServiceInstance : HapticService {
    override fun perform(effect: HapticEffect) {}
}

@Composable
actual fun rememberPlatformHaptics(): HapticService = remember { OhosHapticServiceInstance }
