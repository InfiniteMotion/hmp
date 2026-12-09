package com.hearablemusic.player.ui.common.util

import com.hearablemusic.player.ui.platform.HapticEffect
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.readValue
import platform.SensorServiceKit.Vibrator.OH_Vibrator_PlayVibration
import platform.SensorServiceKit.Vibrator.VIBRATOR_USAGE_TOUCH
import platform.SensorServiceKit.Vibrator.Vibrator_Attribute

/**
 * ohos 触觉：K/N 直连 NDK `OH_Vibrator_PlayVibration`（平台 klib 免 def，`platform.SensorServiceKit.Vibrator`）。
 *
 * - `Vibrator_Attribute` 是**按值形参**：`alloc<T>()` 在本工具链返回 T 本体（Phase 2 坑 2），
 *   但按值传参要的是 `CValue<T>` → 用 `readValue()` 转换（Phase 3 坑 3 的反向形态）。
 * - `vibratorId = 0` = 默认振动器；`usage = VIBRATOR_USAGE_TOUCH` 声明为触摸反馈场景。
 * - 需要 `ohos.permission.VIBRATE`（已在 `module.json5` 声明）；无权限时返回 201，
 *   这里只吞掉不抛 —— 触觉失败不该影响交互。
 */
@OptIn(ExperimentalForeignApi::class)
internal object OhosHaptics {

    fun vibrate(durationMs: Int) = memScoped {
        val attr = alloc<Vibrator_Attribute>()
        attr.vibratorId = 0
        attr.usage = VIBRATOR_USAGE_TOUCH
        runCatching { OH_Vibrator_PlayVibration(durationMs, attr.readValue()) }
        Unit
    }

    /** [HapticEffect] → 振动时长（ms）。ohos 无 Android 的 HapticFeedbackConstants 档位，按语义取近似值。 */
    fun durationOf(effect: HapticEffect): Int = when (effect) {
        HapticEffect.TICK -> 10
        HapticEffect.VIRTUAL_KEY -> 15
        HapticEffect.LONG_PRESS -> 40
        HapticEffect.CONTEXT_CLICK -> 20
        HapticEffect.KEYBOARD_PRESS -> 12
        HapticEffect.CONFIRM -> 30
        HapticEffect.REJECT -> 60
        HapticEffect.DRAG_START -> 18
    }
}
