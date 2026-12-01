package com.hearablemusic.player.ui.settings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.heatmap_weeks
import org.jetbrains.compose.resources.stringResource

/**
 * 听歌密度热力图（D5-08 重做）。
 *
 * 输入是 [HeatmapGrid] —— 日期到格子的对齐、缺日补零都由 `buildListeningHeatmap` 那个纯函数负责，这里只画。
 * 旧版把两件事都做在组件里且都做错了：格子来自「有听歌的最后 35 行」（没听歌的日子整段被压缩掉），
 * 表头硬编码 `M T W T F S S` 而填充是行主序 —— 列与那一天真正的星期毫无关系。
 *
 * 布局：**星期竖排在左（7 行 = ISO 周一至周日）× 周为列（N 列）**，横向滚动。
 * 标签与格子对齐由布局本身保证（行序 = ISO 星期）。
 * 横排表头方案在宽卡片里会出现「右边空一半」或「格子被拉成极扁色带」的两难，故回到竖排：
 * 7 行高度恒定，宽屏靠多显示几列铺满，不会把卡片撑高。
 */
@Composable
fun ListeningChart(
    grid: HeatmapGrid,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val typo = LocalHmpTypo.current
    val weeks = grid.rows
    if (weeks.isEmpty()) return

    val maxValue = weeks.flatten().filter { it.date != null }.maxOfOrNull { it.minutes }?.coerceAtLeast(1) ?: 1
    val scrollState = rememberScrollState()
    val cell = CELL_DP.dp
    val gap = pMicro

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = pCozy),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        // 时间范围：标出实际显示的周数，避免被当成全时段。
        Text(
            text = stringResource(Res.string.heatmap_weeks, weeks.size),
            style = typo.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            // 左侧星期标签（行序 = ISO 1..7 = 周一至周日）
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                WEEKDAY_LABELS.forEach { label ->
                    Box(modifier = Modifier.size(cell), contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = typo.caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.horizontalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                for (weekdayIndex in 0 until 7) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (weekIndex in 0 until weeks.size) {
                            val item = weeks.getOrNull(weekIndex)?.getOrNull(weekdayIndex)
                            Box(
                                modifier = Modifier
                                    .size(cell)
                                    .clip(RoundedCornerShape(pMicro))
                                    .background(
                                        when {
                                            // 窗口外的补齐格不上色：它不是"那天没听歌"
                                            item?.date == null -> Color.Transparent

                                            item.minutes == 0 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)

                                            else -> MaterialTheme.colorScheme.primary.copy(
                                                alpha = (item.minutes.toFloat() / maxValue).coerceIn(0.2f, 1f),
                                            )
                                        },
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 行序对应 ISO 星期（1=周一 … 7=周日）。
 * 星期缩写的本地化属 D8-06 的 i18n 面；本条只负责"标签与格子真的是同一个星期"。
 */
private val WEEKDAY_LABELS = listOf("M", "T", "W", "T", "F", "S", "S")

/**
 * 单格边长（dp 数值）。调用方若要按可用宽度决定显示多少周，用它算列数，
 * 避免在别处重复这个字面量（保持 `CELL_DP.dp` 形式，不触发裸尺寸门禁）。
 */
internal const val CELL_DP = 12
