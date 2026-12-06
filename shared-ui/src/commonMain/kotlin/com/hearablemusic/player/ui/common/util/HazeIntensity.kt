package com.hearablemusic.player.ui.common.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.design.colors.ColorTokens
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials

const val DEFAULT_HAZE_INTENSITY: Float = 0.6f
const val HAZE_MODE_CUSTOM = "custom"
const val HAZE_MODE_PRESET = "preset"
const val DEFAULT_HAZE_MODE = HAZE_MODE_CUSTOM
const val DEFAULT_HAZE_MATERIAL_PRESET = "regular"
const val DEFAULT_HAZE_BLUR_RADIUS: Float = 20f
const val DEFAULT_HAZE_NOISE_FACTOR: Float = 0.15f
const val DEFAULT_HAZE_TINT_ALPHA: Float = 0.22f

enum class HazeMaterialPreset(val value: String, val intensity: Float) {
    ULTRA_THIN("ultra_thin", 0.08f),
    THIN("thin", 0.25f),
    REGULAR("regular", 0.50f),
    THICK("thick", 0.75f),
    ULTRA_THICK("ultra_thick", 1.0f),
}

fun hazeMaterialPresetFromValue(value: String): HazeMaterialPreset = HazeMaterialPreset.entries.firstOrNull { it.value == value } ?: HazeMaterialPreset.REGULAR

data class HazeRenderSettings(
    val mode: String = DEFAULT_HAZE_MODE,
    val preset: String = DEFAULT_HAZE_MATERIAL_PRESET,
    val intensity: Float = DEFAULT_HAZE_INTENSITY,
    val blurRadius: Float = DEFAULT_HAZE_BLUR_RADIUS,
    val noiseFactor: Float = DEFAULT_HAZE_NOISE_FACTOR,
    val tintAlpha: Float = DEFAULT_HAZE_TINT_ALPHA,
)

val LocalHazeRenderSettings = staticCompositionLocalOf { HazeRenderSettings() }

/** AppRoot 的背景采样源。屏内自持的弹窗读取它来保留毛玻璃；未提供时为 null（走不透明回退）。 */
val LocalAppHazeState = staticCompositionLocalOf<HazeState?> { null }

/**
 * 平台是否支持 Skia runtime shader（haze 毛玻璃依赖 `RuntimeEffect.makeForShader`）。
 *
 * - Android / iOS / Desktop：true
 * - HarmonyOS：false —— fusionrenderer 后端把绘制代理给 OH_Drawing，不带 SkSL 编译器，
 *   `SkRuntimeEffect::MakeForShader` 返回 null，haze 未判空会直接空指针崩溃。
 *
 * 为 false 时 AppRoot 不创建 HazeState（保持 null），各页已就绪的 `hazeState == null` 分支
 * 自动退化为不透明卡片底 + 细描边，即 HMPCard 的观感。
 */
expect val hazeBlurSupported: Boolean

/**
 * 当前明暗模式，由 AppRoot 下发。
 * 中性染色不读 `colorScheme.surface`——播放态它被封彩色覆盖，取色偏差会污染大面积玻璃底色；
 * 这里只用一个稳定的明暗标志去选固定白/深灰。
 */
val LocalHazeDarkTheme = staticCompositionLocalOf { false }

@Composable
fun ProvideHazeRenderSettings(
    settings: HazeRenderSettings,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalHazeRenderSettings provides settings, content = content)
}

fun normalizeHazeIntensity(intensity: Float): Float = intensity.coerceIn(0f, 1f)

private fun resolveEffectiveIntensity(settings: HazeRenderSettings): Float {
    if (settings.mode == HAZE_MODE_PRESET) {
        return hazeMaterialPresetFromValue(settings.preset).intensity
    }
    return normalizeHazeIntensity(settings.intensity)
}

/**
 * 毛玻璃的中性染色色值：亮色=白、暗色=深灰，均取预置 surface 的固定值，
 * 与播放态被动态取色覆盖的 `colorScheme.surface` 解耦。封彩色仍只来自 hazeSource 的模糊采样。
 */
@Composable
fun hazeNeutralColor(): Color = if (LocalHazeDarkTheme.current) {
    ColorTokens.DarkSurface
} else {
    ColorTokens.LightSurface
}

/**
 * 毛玻璃容器底色的透明度。
 *
 * 容器底色统一由 [hazeContainerColor] 提供（中性色 + 该 alpha）。
 * 想再回到「纯模糊、零染色」，把这里改为返回 `0f` 即可，21 处调用点无需改动。
 */
@Composable
fun hazeTintAlpha(): Float {
    val settings = LocalHazeRenderSettings.current
    if (settings.mode == HAZE_MODE_CUSTOM) {
        return settings.tintAlpha.coerceIn(0f, 1f)
    }
    val normalized = resolveEffectiveIntensity(settings)
    return 0.08f + normalized * 0.24f
}

/** 毛玻璃容器底色：固定中性色 + 染色强度。所有玻璃容器统一走这里，不再各自读 surface。 */
@Composable
fun hazeContainerColor(): Color = hazeNeutralColor().copy(alpha = hazeTintAlpha())

@Composable
@OptIn(ExperimentalHazeMaterialsApi::class)
fun hazeStyleForIntensity(): HazeStyle {
    val settings = LocalHazeRenderSettings.current
    // 材质档位仍决定 blur/noise 基线；tint/背景色一律用中性色，不混入动态封彩色。
    val neutral = hazeNeutralColor()
    val tint = HazeTint(neutral.copy(alpha = hazeTintAlpha()))
    val material = when (resolveEffectiveIntensity(settings)) {
        in 0f..0.15f -> HazeMaterials.ultraThin()
        in 0.15f..0.4f -> HazeMaterials.thin()
        in 0.4f..0.65f -> HazeMaterials.regular()
        in 0.65f..0.9f -> HazeMaterials.thick()
        else -> HazeMaterials.ultraThick()
    }
    return material.copy(
        backgroundColor = neutral,
        tints = listOf(tint),
        fallbackTint = tint,
        blurRadius = if (settings.mode == HAZE_MODE_CUSTOM) {
            settings.blurRadius.coerceAtLeast(0f).dp
        } else {
            material.blurRadius
        },
        noiseFactor = if (settings.mode == HAZE_MODE_CUSTOM) {
            settings.noiseFactor.coerceIn(0f, 1f)
        } else {
            material.noiseFactor
        },
    )
}
