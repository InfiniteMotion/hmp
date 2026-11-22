package com.hearablemusic.player.ui.common.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged

/** 顶栏离焦模糊半径（dp）。 */
internal const val HEADER_BLUR_RADIUS_DP = 12f

/**
 * 顶栏离焦：在 [height] 高度内渲染列表的「模糊副本」，与主列表联动滚动。
 *
 * 做法是双列表 —— 主列表照常滚动，这里另起一个**只读 LazyColumn**，通过 [scrollToItem]
 * 跟随主列表的 `firstVisibleItemIndex/firstVisibleItemScrollOffset`：
 * - 任意 item 类型都能用，不需要重复写渲染逻辑；
 * - 位置天然精确（同一套 contentPadding / spacing）；
 * - 不需要操心底边界的索引切换。
 *
 * 模糊半径是常量（`BlurEffect` 的 sigma 无法逐行变化）。尝试过的「沿高度渐变」方案
 * （多层叠加 + alpha 遮罩 / 分档叠化）都会引入可见性变化或分档接缝，故保持单层均匀模糊。
 *
 * 关键点：
 * - 副本 `userScrollEnabled = false`，且外层拦截触摸，不参与交互；
 * - `TileMode.Decal`：透明内容模糊后边界外取样为透明，否则文字周围会浮出色块；
 * - 主列表需在顶栏区域**不绘制清晰内容**（`clipRect`），否则半透明的雾会透出清晰的字。
 *
 * @param mainState 主列表的滚动状态
 * @param content 列表项定义（与主列表用同一份，保证高度一致）
 */
@Composable
fun HeaderBlurWindow(
    mainState: LazyListState,
    height: Dp,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: LazyListScope.() -> Unit,
) {
    val density = LocalDensity.current
    val radiusPx = with(density) { HEADER_BLUR_RADIUS_DP.dp.toPx() }
    val heightPx = with(density) { height.toPx() }
    val mirrorState = rememberLazyListState()

    // 联动：主列表每次滚动都把镜像跳到同一位置。镜像内容是糊的，一帧延迟不可见。
    LaunchedEffect(mainState) {
        snapshotFlow {
            mainState.firstVisibleItemIndex to mainState.firstVisibleItemScrollOffset
        }
            .distinctUntilChanged()
            .collect { (index, offset) -> mirrorState.scrollToItem(index, offset) }
    }

    // 注意：镜像**必须**限制在顶栏高度内。
    // LazyColumn 即使 userScrollEnabled = false 也会参与 hit test，若铺满整屏会吃掉列表的滚动手势。
    // 代价是：列表若用 contentPadding.top 让位（顶栏高度），首项会落在这个窄容器之外，顶栏区看不到内容。
    // 需要「顶栏区可见」的场景改用显式 headerBlur（页面自己保证 contentPadding 与镜像容器一致）。
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .drawWithContent {
                clipRect(right = size.width, bottom = size.height) {
                    this@drawWithContent.drawContent()
                }
            }
            // 只读镜像，不接收触摸（顶栏区域的事件归顶栏自己处理）。
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            },
    ) {
        LazyColumn(
            state = mirrorState,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    renderEffect = BlurEffect(radiusPx, radiusPx, TileMode.Decal)
                },
            contentPadding = contentPadding,
            verticalArrangement = verticalArrangement,
            userScrollEnabled = false,
            content = content,
        )
    }
}
