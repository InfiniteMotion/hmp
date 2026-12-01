package com.hearablemusic.player.ui.player.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import com.hmp.domain.lyrics.CharTiming
import com.hmp.domain.lyrics.KaraokePositionInterpolator
import com.hmp.domain.lyrics.expandCharTimings
import kotlinx.coroutines.isActive

/**
 * 卡拉 OK 逐字歌词文本 v3（「静谧辉光」）：
 *
 * 逐字符渲染：每个字符是独立节点（[FlowRow] 自动换行），
 * - 每字符节点内两层：底层 [unsungColor] 全文，上层 [sungColor] 文本按该字符
 *   自己的时间片段从左到右裁剪（逐字点亮，位置由 [expandCharTimings] 与文本对齐）；
 * - 逐字效果**只涂色、不放大**；当前行的整行放大由调用方在行容器上统一处理，
 *   这里不参与尺寸变化，避免逐字放大与行级放大叠加；
 * - 位置为可变 state，仅在 drawWithContent 绘制阶段读取，不逐帧重组。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KaraokeLyricText(
    text: String,
    currentPosition: Long,
    isPlaying: Boolean,
    charTimings: List<CharTiming>,
    lineStartMs: Long,
    lineEndMs: Long,
    sungColor: Color,
    unsungColor: Color,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    textAlign: TextAlign,
    modifier: Modifier = Modifier,
) {
    // 播放位置（逐帧外推，绘制阶段读取）
    val positionMs = remember(charTimings, lineStartMs, lineEndMs) {
        mutableLongStateOf(currentPosition)
    }

    // 主循环：位置外推。每次采样 / 播放状态 / 行变化时重置外推基准。
    LaunchedEffect(charTimings, lineStartMs, lineEndMs, currentPosition, isPlaying) {
        var lastPosition = currentPosition
        positionMs.longValue = lastPosition
        var lastNanos = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { now ->
                if (isPlaying) {
                    lastPosition = KaraokePositionInterpolator.interpolatePosition(
                        lastPositionMs = lastPosition,
                        lastTimestampNanos = lastNanos,
                        nowNanos = now,
                        isPlaying = true,
                    )
                }
                lastNanos = now
                positionMs.longValue = lastPosition
            }
        }
    }

    // 逐字符时间展开（与文本对齐；空白字符为 null）
    val expanded = remember(text, charTimings) {
        expandCharTimings(text, charTimings)
    }

    val arrangement = when (textAlign) {
        TextAlign.Start -> Arrangement.Start
        TextAlign.Center -> Arrangement.Center
        TextAlign.End -> Arrangement.End
        else -> Arrangement.Start
    }

    Box(modifier = modifier) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = arrangement,
            verticalArrangement = Arrangement.Center,
        ) {
            expanded.forEachIndexed { i, timing ->
                val char = text[i].toString()
                // 逐字只涂色：字符节点不再做放大/边距，整行放大由行容器统一处理
                Box {
                    Text(
                        text = char,
                        color = unsungColor,
                        fontSize = fontSize,
                        fontWeight = fontWeight,
                    )
                    if (timing != null) {
                        val start = timing.startMs
                        val end = timing.endMs.coerceAtLeast(start + 1)
                        Text(
                            text = char,
                            color = sungColor,
                            fontSize = fontSize,
                            fontWeight = fontWeight,
                            modifier = Modifier.drawWithContent {
                                val pos = positionMs.longValue
                                val t = when {
                                    pos <= start -> 0f
                                    pos >= end -> 1f
                                    else -> (pos - start).toFloat() / (end - start)
                                }
                                clipRect(right = size.width * t) {
                                    this@drawWithContent.drawContent()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
