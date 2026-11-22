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
    Box(
        modifier = Modifier
            .clip(resolvedShape)
            .then(modifier)
            .border(metrics.stroke.thin, borderColor, resolvedShape)
            .background(containerColor, resolvedShape),
    ) {
        Column(
            modifier = Modifier
                .then(resolvedPadding),
            content = content,
        )
    }
}
