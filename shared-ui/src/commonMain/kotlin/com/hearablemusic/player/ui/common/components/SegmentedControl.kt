package com.hearablemusic.player.ui.common.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color.Companion.Transparent
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.components.base.HMPCard
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.design.typography.medium
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps

// ==================== 增强版 Segmented Control 组件 ====================

/**
 * 增强版 Segmented Control 组件
 * 支持图标显示，Material Design 3 风格
 */
@Composable
fun SegmentedControl(
    modifier: Modifier,
    options: List<SegmentedOption>,
    selectedOption: String,
    onOptionSelected: (String) -> Unit,
    showIcons: Boolean = false,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val typo = LocalHmpTypo.current
    HMPCard(
        modifier = modifier.height(pBar),
        shape = RoundedCornerShape(pBase),
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        contentPadding = Modifier.padding(pMicro),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(pHair),
        ) {
            options.forEach { option ->
                val isSelected = option.id == selectedOption
                Surface(
                    modifier = Modifier
                        .height(pBar)
                        .weight(1f),
                    shape = RoundedCornerShape(pBase),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                    } else {
                        Transparent
                    },
                    onClick = { onOptionSelected(option.id) },
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = pCompact),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showIcons && option.icon != null) {
                            Icon(
                                painter = option.icon,
                                contentDescription = null,
                                modifier = Modifier.size(pCozy),
                                tint = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Spacer(Modifier.width(pMicro))
                        }
                        Text(
                            text = option.label,
                            style = typo.body.medium(),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// ==================== 竖排样式 Segmented Control 组件 ====================

/**
 * 竖排样式的 Segmented Control 组件
 * 支持垂直排列选项，Material Design 3 风格
 */
@Composable
fun VerticalSegmentedControl(
    modifier: Modifier,
    options: List<SegmentedOption>,
    selectedOption: String,
    onOptionSelected: (String) -> Unit,
    itemHeight: Int = 44, // 每个选项的高度
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val typo = LocalHmpTypo.current
    HMPCard(
        modifier = modifier,
        shape = RoundedCornerShape(pBase),
        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        contentPadding = Modifier.padding(pMicro),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(pHair),
        ) {
            options.forEach { option ->
                val isSelected = option.id == selectedOption
                Surface(
                    modifier = Modifier
                        .height(itemHeight.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(pBase),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                    } else {
                        Transparent
                    },
                    onClick = { onOptionSelected(option.id) },
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = pBase),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        option.icon?.let {
                            Icon(
                                painter = it,
                                contentDescription = null,
                                modifier = Modifier.size(pCozy),
                                tint = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Spacer(Modifier.width(pMicro))
                        }
                        // 竖排同样渲染 label：此前只画图标，读屏与视觉都拿不到选项名。
                        Text(
                            text = option.label,
                            style = typo.caption,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

data class SegmentedOption(
    val id: String,
    val label: String,
    val icon: Painter? = null,
)
