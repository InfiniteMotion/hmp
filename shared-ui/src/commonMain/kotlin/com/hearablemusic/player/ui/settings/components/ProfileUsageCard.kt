package com.hearablemusic.player.ui.settings.components

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.components.Avatar
import com.hearablemusic.player.ui.common.components.base.HMPCard
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps

/**
 * 用户页「头像 + 昵称 + 收听数据」合成卡。
 *
 * 左列**固定宽度**放身份与全部文字（头像/昵称、标题/窗口、时长、播放与跳过汇总），
 * 点击进个人设置；右列只放热力图，点击进使用数据页。
 *
 * 右侧热力图按可用宽度决定显示最近多少周：宽屏多显示、窄屏少显示，正好铺满不留白
 * （格子尺寸固定时，列数由宽度反推；超出宽度的更早周次裁掉）。
 */
@Composable
fun ProfileUsageCard(
    avatarUri: String?,
    userName: String?,
    headline: String,
    rangeLabel: String,
    minutesLabel: String,
    totalMinutes: String,
    playCountLabel: String,
    playCount: String,
    skipCountLabel: String,
    skipCount: String,
    heatmapGrid: HeatmapGrid,
    onProfileClick: () -> Unit,
    onUsageClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pPanel = proportional?.em(ProportionalSteps.PANEL) ?: metrics.panel
    val typo = LocalHmpTypo.current

    HMPCard(modifier = modifier, contentPadding = Modifier.padding(pCozy)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // ── 左：固定宽度的身份 + 文字信息 ──
            Column(
                modifier = Modifier
                    .width(pPanel)
                    .clickable(onClick = onProfileClick),
            ) {
                // 头像与昵称横排（比竖排更省高度）
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(aSize = pBar.value.toInt(), imageUri = avatarUri)
                    Spacer(Modifier.width(pCompact))
                    if (userName != null) {
                        Text(
                            text = userName,
                            style = typo.title,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(Modifier.height(pCompact))

                // 标题 + 窗口
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = headline,
                        style = typo.subtitle,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(pCompact))
                    // 窗口值：说清是哪个范围，避免"总听歌时长"被误读为全时段。
                    Text(
                        text = rangeLabel,
                        style = typo.caption,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }

                Spacer(Modifier.height(pMicro))

                // 大数字 + 单位（基线对齐）
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = totalMinutes,
                        style = typo.displayL,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Spacer(Modifier.width(pMicro))
                    Text(
                        text = minutesLabel,
                        style = typo.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.alignByBaseline(),
                    )
                }

                // 播放 / 跳过 汇总
                Text(
                    text = "$playCountLabel $playCount · $skipCountLabel $skipCount",
                    style = typo.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(pCozy))

            // ── 右：热力图，按可用宽度决定显示周数 ──
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onUsageClick),
            ) {
                // 图表内部左右各留 pCozy，先扣掉再算能放几列。
                val gap = pMicro
                val cell = CELL_DP.dp
                val inner = maxWidth - pCozy * 2
                // 总宽 = 星期标签列 + 间隔 + N 格 + (N-1) 间隔 → N = (可用 - 格) / (格 + 间隔)
                val maxWeeks = ((inner - cell) / (cell + gap))
                    .toInt()
                    .coerceAtLeast(1)
                ListeningChart(grid = heatmapGrid.copy(rows = heatmapGrid.rows.takeLast(maxWeeks)))
            }
        }
    }
}
