package com.hearablemusic.player.ui.settings.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.components.Avatar
import com.hearablemusic.player.ui.common.components.base.HMPCard
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.HmpTypo
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps

/**
 * 用户页「头像 + 收听数据」卡。
 *
 * 昵称在 User 页标题栏；整卡只有一处点击：进使用数据页。
 * 左列**固定宽度**放头像、时长主数字、播放与跳过两栏，右列放热力图。
 *
 * 右侧热力图按可用宽度决定显示最近多少周：宽屏多显示、窄屏少显示，正好铺满不留白
 * （格子尺寸固定时，列数由宽度反推；超出宽度的更早周次裁掉）。
 */
@Composable
fun ProfileUsageCard(
    avatarUri: String?,
    totalMinutes: String,
    playCount: String,
    skipCount: String,
    heatmapGrid: HeatmapGrid,
    onUsageClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pPanel = proportional?.em(ProportionalSteps.PANEL) ?: metrics.panel
    val typo = LocalHmpTypo.current
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val hairline = metrics.stroke.hairline

    HMPCard(
        modifier = modifier.clickable(onClick = onUsageClick),
        contentPadding = Modifier.padding(pCozy),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // ── 左：头像 + 三项统计（昵称在 User 页标题栏）──
            Column(
                modifier = Modifier.width(pPanel),
            ) {
                // 头像单独一行，居中
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Avatar(aSize = AVATAR_SIZE_DP, imageUri = avatarUri)
                }

                Spacer(Modifier.height(pCompact))

                // 总时长 / 播放 / 跳过 三栏并排：标签在上、数值在下
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            drawLine(
                                color = outlineVariant,
                                strokeWidth = hairline.toPx(),
                                start = Offset(0f, 0f),
                                end = Offset(size.width, 0f),
                            )
                        }
                        .padding(top = pMicro),
                ) {
                    StatCell(
                        label = LABEL_TOTAL,
                        value = totalMinutes,
                        modifier = Modifier.weight(1f),
                        typo = typo,
                    )
                    StatCell(
                        label = LABEL_PLAYS,
                        value = playCount,
                        modifier = Modifier.weight(1f),
                        typo = typo,
                    )
                    StatCell(
                        label = LABEL_SKIPS,
                        value = skipCount,
                        modifier = Modifier.weight(1f),
                        typo = typo,
                    )
                }
            }

            Spacer(Modifier.width(pCozy))

            // ── 右：热力图（只显示最近若干周，概览用；完整历史在使用数据页）──
            BoxWithConstraints(modifier = Modifier.weight(1f)) {
                // 竖排星期（7 行高恒定），按可用宽度决定显示多少周：宽屏多显示、窄屏少显示，
                // 格子保持正方形基础尺寸，靠列数铺满宽度，不会把卡片撑高。
                val gap = pMicro
                val cell = CELL_DP.dp
                val inner = maxWidth - pCozy * 2 - cell
                // 总宽 = 星期标签列 + N 格 + N 个间隔 → N = (可用 - 标签列) / (格 + 间隔)
                val visibleWeeks = (inner / (cell + gap)).toInt().coerceAtLeast(1)
                val recent = heatmapGrid.copy(rows = heatmapGrid.rows.takeLast(visibleWeeks))
                ListeningChart(grid = recent)
            }
        }
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    typo: HmpTypo,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = typo.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = value,
            style = typo.body,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

/** 统计缩写标签：英文短词比中文全词更窄，三栏在 120dp 列里能对齐。 */
private const val LABEL_TOTAL = "TOTAL"
private const val LABEL_PLAYS = "PLAYS"
private const val LABEL_SKIPS = "SKIPS"

/** 卡片头像边长（dp 数值）：固定尺寸，不随窗口档位放大。 */
private const val AVATAR_SIZE_DP = 100
