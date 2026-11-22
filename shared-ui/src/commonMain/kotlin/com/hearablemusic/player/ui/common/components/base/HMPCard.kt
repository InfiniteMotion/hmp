package com.hearablemusic.player.ui.common.components.base

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.hearablemusic.player.ui.common.design.metrics.HMPMetricTokens
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.util.hazeStyleForIntensity
import com.hearablemusic.player.ui.common.util.hazeTintAlpha
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect

/**
 * 应用标准卡片容器。
 *
 * 默认值：surfaceContainer 15% 底色 + outlineVariant 50% 细描边 + cozy 档圆角。
 * 允许传 shape / borderColor / containerColor 覆盖默认。
 *
 * clip(shape) 在最外层 —— 确保所有子内容（包括调用方 modifier 里 clickable 产生的
 * 按压指示 / ripple）都被圆角正确裁切。调用方无论传 clickable / padding / size 都安全。
 */
@Composable
fun HMPCard(
    modifier: Modifier = Modifier,
    /** `null` = 用默认：比例作用域内取 `em(COZY)` 圆角，否则沿用旧 `metrics.cozy`。 */
    shape: Shape? = null,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.15f),
    /** `null` = 用默认：比例作用域内取 `em(COZY)` 内边距，否则沿用旧 `Compact.cozy`。 */
    contentPadding: Modifier? = null,
    /**
     * 毛玻璃采样源。传 `LocalAppHazeState.current` 时本卡走毛玻璃（与底栏同一套
     * `hazeStyleForIntensity()` / `hazeTintAlpha()`），底色改用半透明 surface；
     * 默认 `null` 保持原有纯色底，其它页面零影响。规范 §7.1 默认「内容区卡片不用玻璃」，
     * 由调用方按统一视觉决策逐处开启。
     */
    hazeState: HazeState? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    val proportional = LocalProportionalScope.current
    val resolvedShape = shape
        ?: proportional?.let { RoundedCornerShape(it.em(ProportionalSteps.COZY)) }
        ?: RoundedCornerShape(metrics.cozy)
    val resolvedPadding = contentPadding
        ?: proportional?.let { Modifier.padding(it.em(ProportionalSteps.COZY)) }
        ?: Modifier.padding(HMPMetricTokens.Compact.cozy)
    val resolvedContainerColor = if (hazeState != null) {
        MaterialTheme.colorScheme.surface.copy(alpha = hazeTintAlpha())
    } else {
        containerColor
    }
    Box(
        modifier = Modifier
            .clip(resolvedShape)
            .then(modifier)
            .then(
                if (hazeState != null) {
                    Modifier.hazeEffect(
                        state = hazeState,
                        style = hazeStyleForIntensity(),
                    )
                } else {
                    Modifier
                },
            )
            .border(metrics.stroke.thin, borderColor, resolvedShape)
            .background(resolvedContainerColor, resolvedShape),
    ) {
        Column(
            modifier = Modifier
                .then(resolvedPadding),
            content = content,
        )
    }
}
