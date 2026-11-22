package com.hearablemusic.player.ui.library.pages

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color.Companion.Transparent
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.hearablemusic.player.ui.common.components.base.TitleWidget
import com.hearablemusic.player.ui.common.design.metrics.LayoutConstraints
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.design.typography.medium
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.LocalWindowSizeInfo
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.pages.base.SubScreen
import com.hearablemusic.player.ui.common.util.DEFAULT_HAZE_BLUR_RADIUS
import com.hearablemusic.player.ui.common.util.DEFAULT_HAZE_MATERIAL_PRESET
import com.hearablemusic.player.ui.common.util.DEFAULT_HAZE_MODE
import com.hearablemusic.player.ui.common.util.DEFAULT_HAZE_NOISE_FACTOR
import com.hearablemusic.player.ui.common.util.DEFAULT_HAZE_TINT_ALPHA
import com.hearablemusic.player.ui.common.util.HAZE_MODE_CUSTOM
import com.hearablemusic.player.ui.common.util.HAZE_MODE_PRESET
import com.hearablemusic.player.ui.common.util.HazeMaterialPreset
import com.hearablemusic.player.ui.common.util.activityViewModel
import com.hearablemusic.player.ui.common.util.hazeMaterialPresetFromValue
import com.hearablemusic.player.ui.common.util.hazeStyleForIntensity
import com.hearablemusic.player.ui.common.util.hazeTintAlpha
import com.hearablemusic.player.ui.common.util.rememberHapticFeedback
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.haze_blur_radius_label
import com.hearablemusic.player.ui.generated.resources.haze_custom_params_title
import com.hearablemusic.player.ui.generated.resources.haze_intensity_desc
import com.hearablemusic.player.ui.generated.resources.haze_intensity_preview_subtitle
import com.hearablemusic.player.ui.generated.resources.haze_intensity_preview_title
import com.hearablemusic.player.ui.generated.resources.haze_intensity_title
import com.hearablemusic.player.ui.generated.resources.haze_intensity_value
import com.hearablemusic.player.ui.generated.resources.haze_mode_custom_desc
import com.hearablemusic.player.ui.generated.resources.haze_mode_custom_title
import com.hearablemusic.player.ui.generated.resources.haze_mode_preset_desc
import com.hearablemusic.player.ui.generated.resources.haze_mode_preset_title
import com.hearablemusic.player.ui.generated.resources.haze_noise_factor_label
import com.hearablemusic.player.ui.generated.resources.haze_preset_list_title
import com.hearablemusic.player.ui.generated.resources.haze_preset_regular
import com.hearablemusic.player.ui.generated.resources.haze_preset_thick
import com.hearablemusic.player.ui.generated.resources.haze_preset_thin
import com.hearablemusic.player.ui.generated.resources.haze_preset_ultra_thick
import com.hearablemusic.player.ui.generated.resources.haze_preset_ultra_thin
import com.hearablemusic.player.ui.generated.resources.haze_tint_alpha_label
import com.hearablemusic.player.ui.generated.resources.set_background_style
import com.hearablemusic.player.ui.generated.resources.set_theme_mode
import com.hearablemusic.player.ui.generated.resources.style_blur
import com.hearablemusic.player.ui.generated.resources.style_blur_desc
import com.hearablemusic.player.ui.generated.resources.style_fluid
import com.hearablemusic.player.ui.generated.resources.style_fluid_desc
import com.hearablemusic.player.ui.generated.resources.style_spots
import com.hearablemusic.player.ui.generated.resources.style_spots_desc
import com.hearablemusic.player.ui.generated.resources.theme_auto
import com.hearablemusic.player.ui.generated.resources.theme_customization
import com.hearablemusic.player.ui.generated.resources.theme_dark
import com.hearablemusic.player.ui.generated.resources.theme_light
import com.hearablemusic.player.ui.settings.viewmodel.SettingsViewModel
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.rememberHazeState
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * 7.5 P1：原 `CustomScreenContent` 14 参数转发层已合并回唯一 Screen 入口。
 * 7 个外观设置值来自被多屏共享的 `SettingsViewModel`，按 UdfConventions §2 属跨屏配置投影白名单。
 */
@Composable
fun CustomScreen(
    settingsViewModel: SettingsViewModel = activityViewModel(),
    navController: NavBackStack<NavKey>,
) {
    val customMode by settingsViewModel.customMode.collectAsState("default")
    val backgroundStyle by settingsViewModel.backgroundStyle.collectAsState("FLUID")
    val hazeMode by settingsViewModel.hazeMode.collectAsState(DEFAULT_HAZE_MODE)
    val hazeMaterialPreset by settingsViewModel.hazeMaterialPreset.collectAsState(DEFAULT_HAZE_MATERIAL_PRESET)
    val hazeBlurRadius by settingsViewModel.hazeBlurRadius.collectAsState(DEFAULT_HAZE_BLUR_RADIUS)
    val hazeNoiseFactor by settingsViewModel.hazeNoiseFactor.collectAsState(DEFAULT_HAZE_NOISE_FACTOR)
    val hazeTintAlpha by settingsViewModel.hazeTintAlpha.collectAsState(DEFAULT_HAZE_TINT_ALPHA)

    val onBackClick: () -> Unit = { navController.removeLastOrNull() }
    val setCustomMode = settingsViewModel::saveCustomMode
    val setBackgroundStyle = settingsViewModel::saveBackgroundStyle
    val setHazeMode = settingsViewModel::saveHazeMode
    val applyHazeMaterialPreset = settingsViewModel::applyHazeMaterialPreset
    val setHazeBlurRadius = settingsViewModel::saveHazeBlurRadius
    val setHazeNoiseFactor = settingsViewModel::saveHazeNoiseFactor
    val setHazeTintAlpha = settingsViewModel::saveHazeTintAlpha

    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pRow = proportional?.em(ProportionalSteps.ROW) ?: metrics.row
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    SubScreen(
        onBackClick = onBackClick,
        title = stringResource(Res.string.theme_customization),
    ) {
        val isLandscape = LocalWindowSizeInfo.current.isLandscape
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState())
                .fillMaxWidth()
                .padding(pSection),
            verticalArrangement = Arrangement.spacedBy(pSection),
        ) {
            if (isLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(pSection),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(pSection)) {
                        SetThemeMode(customMode = customMode, setCustomMode = setCustomMode)
                        SetBackgroundStyle(backgroundStyle = backgroundStyle, setBackgroundStyle = setBackgroundStyle)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(pSection)) {
                        SetHazeIntensity(
                            hazeMode = hazeMode, hazeMaterialPreset = hazeMaterialPreset,
                            hazeBlurRadius = hazeBlurRadius, hazeNoiseFactor = hazeNoiseFactor,
                            hazeTintAlpha = hazeTintAlpha, setHazeMode = setHazeMode,
                            applyHazeMaterialPreset = applyHazeMaterialPreset,
                            setHazeBlurRadius = setHazeBlurRadius, setHazeNoiseFactor = setHazeNoiseFactor,
                            setHazeTintAlpha = setHazeTintAlpha,
                        )
                    }
                }
            } else {
                SetThemeMode(customMode = customMode, setCustomMode = setCustomMode)
                SetBackgroundStyle(backgroundStyle = backgroundStyle, setBackgroundStyle = setBackgroundStyle)
                SetHazeIntensity(hazeMode = hazeMode, hazeMaterialPreset = hazeMaterialPreset, hazeBlurRadius = hazeBlurRadius, hazeNoiseFactor = hazeNoiseFactor, hazeTintAlpha = hazeTintAlpha, setHazeMode = setHazeMode, applyHazeMaterialPreset = applyHazeMaterialPreset, setHazeBlurRadius = setHazeBlurRadius, setHazeNoiseFactor = setHazeNoiseFactor, setHazeTintAlpha = setHazeTintAlpha)
            }
            Spacer(modifier = Modifier.height(pRow))
        }
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun SetHazeIntensity(
    hazeMode: String,
    hazeMaterialPreset: String,
    hazeBlurRadius: Float,
    hazeNoiseFactor: Float,
    hazeTintAlpha: Float,
    setHazeMode: (String) -> Unit,
    applyHazeMaterialPreset: (String, Float) -> Unit,
    setHazeBlurRadius: (Float) -> Unit,
    setHazeNoiseFactor: (Float) -> Unit,
    setHazeTintAlpha: (Float) -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val hazeState = rememberHazeState()
    val typo = LocalHmpTypo.current
    val selectedPreset = hazeMaterialPresetFromValue(hazeMaterialPreset)
    val activeIntensity = selectedPreset.intensity
    val percent = (activeIntensity * 100).toInt()
    val haptic = rememberHapticFeedback()

    TitleWidget(title = stringResource(Res.string.haze_intensity_title)) {
        val isLandscape = LocalWindowSizeInfo.current.isLandscape
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = pCozy, vertical = pCompact),
            verticalArrangement = Arrangement.spacedBy(pCompact),
        ) {
            Text(
                text = stringResource(Res.string.haze_intensity_desc),
                style = typo.footnote,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HazeSelectionOption(
                title = stringResource(Res.string.haze_mode_preset_title),
                description = stringResource(Res.string.haze_mode_preset_desc),
                isSelected = hazeMode == HAZE_MODE_PRESET,
                onClick = {
                    applyHazeMaterialPreset(selectedPreset.value, selectedPreset.intensity)
                    haptic.performClick()
                },
            )

            HazeSelectionOption(
                title = stringResource(Res.string.haze_mode_custom_title),
                description = stringResource(Res.string.haze_mode_custom_desc),
                isSelected = hazeMode == HAZE_MODE_CUSTOM,
                onClick = {
                    setHazeMode(HAZE_MODE_CUSTOM)
                    haptic.performClick()
                },
            )

            if (hazeMode == HAZE_MODE_PRESET) {
                Text(
                    text = stringResource(Res.string.haze_preset_list_title),
                    style = typo.body.medium(),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Column(verticalArrangement = Arrangement.spacedBy(pCompact)) {
                    HazeMaterialPreset.entries.forEach { preset ->
                        HazeSelectionOption(
                            title = stringResource(preset.labelResId()),
                            description = null,
                            isSelected = preset == selectedPreset,
                            onClick = {
                                applyHazeMaterialPreset(preset.value, preset.intensity)
                                haptic.performClick()
                            },
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(Res.string.haze_custom_params_title),
                    style = typo.body.medium(),
                    color = MaterialTheme.colorScheme.onSurface,
                )

                // 拖动只更新草稿，松手才落库：每帧调 saveHaze* 会持续写 DataStore。
                // key 用外部值：预设切换等外部改写会同步进草稿，拖动期间外部值不变，不会被打断。
                var blurSliderValue by remember(hazeBlurRadius) { mutableFloatStateOf(hazeBlurRadius) }
                Text(
                    text = stringResource(Res.string.haze_blur_radius_label, blurSliderValue),
                    style = typo.body,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Slider(
                    value = blurSliderValue,
                    onValueChange = { blurSliderValue = it },
                    onValueChangeFinished = { setHazeBlurRadius(blurSliderValue) },
                    valueRange = 0f..60f,
                )

                var noiseSliderValue by remember(hazeNoiseFactor) { mutableFloatStateOf(hazeNoiseFactor) }
                val noisePercent = (noiseSliderValue * 100).toInt()
                Text(
                    text = stringResource(Res.string.haze_noise_factor_label, noisePercent),
                    style = typo.body,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Slider(
                    value = noiseSliderValue,
                    onValueChange = { noiseSliderValue = it },
                    onValueChangeFinished = { setHazeNoiseFactor(noiseSliderValue) },
                    valueRange = 0f..1f,
                )

                var tintSliderValue by remember(hazeTintAlpha) { mutableFloatStateOf(hazeTintAlpha) }
                val tintPercent = (tintSliderValue * 100).toInt()
                Text(
                    text = stringResource(Res.string.haze_tint_alpha_label, tintPercent),
                    style = typo.body,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Slider(
                    value = tintSliderValue,
                    onValueChange = { tintSliderValue = it },
                    onValueChangeFinished = { setHazeTintAlpha(tintSliderValue) },
                    valueRange = 0f..1f,
                )
            }

            if (hazeMode == HAZE_MODE_PRESET) {
                Text(
                    text = stringResource(Res.string.haze_intensity_value, percent),
                    style = typo.body.medium(),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(LayoutConstraints.ListMaxHeight)
                    .clip(RoundedCornerShape(pCozy))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f),
                            ),
                        ),
                    )
                    .hazeSource(state = hazeState),
                contentAlignment = Alignment.Center,
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = pBase)
                        .clip(RoundedCornerShape(pCozy))
                        .hazeEffect(
                            state = hazeState,
                            style = hazeStyleForIntensity(),
                        ),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = hazeTintAlpha()),
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = pBase, vertical = pBase),
                    ) {
                        Text(
                            text = stringResource(Res.string.haze_intensity_preview_title),
                            style = typo.body.medium(),
                        )
                        Text(
                            text = stringResource(Res.string.haze_intensity_preview_subtitle),
                            style = typo.footnote,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HazeSelectionOption(
    title: String,
    description: String?,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val typo = LocalHmpTypo.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(pBase),
        colors = CardDefaults.cardColors(
            containerColor = Transparent,
        ),
        border = if (isSelected) BorderStroke(metrics.stroke.thin, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(pBase),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = isSelected,
                onClick = null,
            )
            Spacer(modifier = Modifier.width(pBase))
            Column {
                Text(
                    text = title,
                    style = typo.body,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!description.isNullOrBlank()) {
                    Text(
                        text = description,
                        style = typo.footnote,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun HazeMaterialPreset.labelResId(): StringResource = when (this) {
    HazeMaterialPreset.ULTRA_THIN -> Res.string.haze_preset_ultra_thin
    HazeMaterialPreset.THIN -> Res.string.haze_preset_thin
    HazeMaterialPreset.REGULAR -> Res.string.haze_preset_regular
    HazeMaterialPreset.THICK -> Res.string.haze_preset_thick
    HazeMaterialPreset.ULTRA_THICK -> Res.string.haze_preset_ultra_thick
}

@Composable
fun SetThemeMode(
    customMode: String,
    setCustomMode: (String) -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    TitleWidget(
        title = stringResource(Res.string.set_theme_mode),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(pCozy),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val haptic = rememberHapticFeedback()
            ThemeModeButton(
                text = stringResource(Res.string.theme_light),
                isSelected = customMode == "light",
                onClick = {
                    setCustomMode("light")
                    haptic.performClick()
                },
            )
            ThemeModeButton(
                text = stringResource(Res.string.theme_dark),
                isSelected = customMode == "dark",
                onClick = {
                    setCustomMode("dark")
                    haptic.performClick()
                },
            )
            ThemeModeButton(
                text = stringResource(Res.string.theme_auto),
                isSelected = customMode == "default",
                onClick = {
                    setCustomMode("default")
                    haptic.performClick()
                },
            )
        }
    }
}

@Composable
fun ThemeModeButton(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pRow = proportional?.em(ProportionalSteps.ROW) ?: metrics.row
    val typo = LocalHmpTypo.current
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(pRow),
        colors = ButtonDefaults.buttonColors(
            containerColor = Transparent,
        ),
        border = if (isSelected) BorderStroke(pHair, color = MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .width(pRow),
    ) {
        Text(
            text = text,
            style = typo.body,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun SetBackgroundStyle(
    backgroundStyle: String,
    setBackgroundStyle: (String) -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    TitleWidget(
        title = stringResource(Res.string.set_background_style),
    ) {
        val isLandscape = LocalWindowSizeInfo.current.isLandscape
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = pCozy, vertical = pCompact),
            verticalArrangement = Arrangement.spacedBy(pCompact),
        ) {
            val haptic = rememberHapticFeedback()

            BackgroundStyleOption(
                title = stringResource(Res.string.style_fluid),
                description = stringResource(Res.string.style_fluid_desc),
                isSelected = backgroundStyle == "FLUID",
                onClick = {
                    setBackgroundStyle("FLUID")
                    haptic.performClick()
                },
            )

            BackgroundStyleOption(
                title = stringResource(Res.string.style_spots),
                description = stringResource(Res.string.style_spots_desc),
                isSelected = backgroundStyle == "SPOTS",
                onClick = {
                    setBackgroundStyle("SPOTS")
                    haptic.performClick()
                },
            )

            BackgroundStyleOption(
                title = stringResource(Res.string.style_blur),
                description = stringResource(Res.string.style_blur_desc),
                isSelected = backgroundStyle == "BLUR",
                onClick = {
                    setBackgroundStyle("BLUR")
                    haptic.performClick()
                },
            )
        }
    }
}

@Composable
fun BackgroundStyleOption(
    title: String,
    description: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val typo = LocalHmpTypo.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(pBase),
        colors = CardDefaults.cardColors(
            containerColor = Transparent,
        ),
        border = if (isSelected) BorderStroke(metrics.stroke.thin, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(pCozy),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = isSelected,
                onClick = null, // Handled by Card clickable
            )
            Spacer(modifier = Modifier.width(pCozy))
            Column {
                Text(
                    text = title,
                    style = typo.subtitle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = typo.footnote,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
