package com.hearablemusic.player.ui.common.pages.base

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps

/**
 * 可滚动二级页：替代 `SubScreen { Column(verticalScroll) { ... } }` 的写法。
 *
 * 为顶栏离焦准备 **LazyColumn** 容器（`HeaderBlurWindow` 依赖 `LazyListState`）：
 * 整页内容作为一个 item，滚动行为与原来的 `verticalScroll` 等价，但可以接入镜像联动。
 *
 * 使用上的两点差异：
 * 1. 内容里不能再用 `Modifier.weight()`（LazyColumn 的 item 是纵向自适应高度）；
 * 2. 内容会被组合两次（主列表一份、顶栏镜像一份）。设置类页面通常是「读状态 + 回调」，
 *    副本不接收交互，状态分叉不可见；有局部 `remember` 交互态的内容不适合用本组件。
 */
@Composable
fun ScrollableSubScreen(
    onBackClick: () -> Unit,
    title: String? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    /** 只作用于主列表容器的 modifier（如 `hazeSource`）——镜像那份不会带上，避免重复绑定。 */
    contentContainerModifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    // 底部留白与 Gallery/Playlist 列表同口径 em(ROW)：随窗口档缩放，避免大屏下固定
    // 80dp 契约值显得偏小。比例作用域为空时回退到壳层契约。
    val proportional = LocalProportionalScope.current
    val listBottom = proportional?.em(ProportionalSteps.ROW) ?: LocalSubScreenBottomInset.current

    SubScreen(
        onBackClick = onBackClick,
        title = title,
        trailingContent = trailingContent,
        contentOverlapsHeader = true,
        headerBlur = SubScreenHeaderBlur(
            state = listState,
            padding = { headerHeight ->
                PaddingValues(top = headerHeight, bottom = listBottom)
            },
            content = {
                item(key = "content") { content() }
            },
        ),
    ) {
        val headerHeight = LocalSubScreenHeaderHeight.current
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(contentContainerModifier)
                // 顶栏区域不画清晰内容：该区域由模糊镜像替代。
                .drawWithContent {
                    clipRect(top = with(density) { headerHeight.toPx() }) {
                        this@drawWithContent.drawContent()
                    }
                },
            contentPadding = PaddingValues(top = headerHeight, bottom = listBottom),
        ) {
            item(key = "content") { content() }
        }
    }
}
