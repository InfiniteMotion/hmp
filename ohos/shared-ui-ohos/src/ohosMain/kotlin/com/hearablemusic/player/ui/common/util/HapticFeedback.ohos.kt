package com.hearablemusic.player.ui.common.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.hearablemusic.player.ui.platform.HapticEffect
import com.hearablemusic.player.ui.platform.HapticService

/**
 * ohos actual：触觉走 NDK `OH_Vibrator_PlayVibration`（见 [OhosHaptics]），
 * 需 `ohos.permission.VIBRATE`（module.json5 已声明）。
 *
 * 时长按语义取近似值 —— ohos 没有 Android 的 HapticFeedbackConstants 档位。
 */
private object OhosHapticFeedbackHelper : HapticFeedbackHelper {
    override fun performLightClick() = OhosHaptics.vibrate(10)
    override fun performClick() = OhosHaptics.vibrate(20)
    override fun performLongPress() = OhosHaptics.vibrate(40)
    override fun performContextClick() = OhosHaptics.vibrate(20)
    override fun performKeyboardPress() = OhosHaptics.vibrate(12)
    override fun performConfirm() = OhosHaptics.vibrate(30)
    override fun performReject() = OhosHaptics.vibrate(60)
    override fun performDragStart() = OhosHaptics.vibrate(18)
    override fun performGestureStart() = OhosHaptics.vibrate(15)
    override fun performGestureEnd() = OhosHaptics.vibrate(12)
}

@Composable
actual fun rememberHapticFeedback(): HapticFeedbackHelper = remember { OhosHapticFeedbackHelper }

/** PlatformServices.haptic 共用的实现实例（与 Compose 入口同物件）。 */
object OhosHapticServiceInstance : HapticService {
    override fun perform(effect: HapticEffect) = OhosHaptics.vibrate(OhosHaptics.durationOf(effect))
}

@Composable
actual fun rememberPlatformHaptics(): HapticService = remember { OhosHapticServiceInstance }
