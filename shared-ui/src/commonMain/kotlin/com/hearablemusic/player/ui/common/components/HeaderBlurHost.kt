package com.hearablemusic.player.ui.common.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp

/**
 * 列表向「顶栏离焦」宿主注册的绑定：镜像需要的滚动状态 + item 定义（与主列表同一份）。
 */
class HeaderBlurBinding(
    val state: LazyListState,
    /** 用顶栏高度算出列表的 contentPadding（注册方拿不到顶栏高度，故延迟求值）。 */
    val padding: (headerHeight: Dp) -> PaddingValues,
    val verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    val content: LazyListScope.() -> Unit,
)

/**
 * 顶栏离焦宿主：由能画 overlay 顶栏的页面容器（[com.hearablemusic.player.ui.common.pages.base.SubScreen] 等）
 * 提供，列表组件检测到后自行注册绑定。
 *
 * 好处是列表组件不需要每个调用点都手写 `headerBlurHeight` / `SubScreenHeaderBlur`：
 * 谁持有列表，谁注册；宿主负责渲染镜像。
 */
class HeaderBlurHost {
    var binding by mutableStateOf<HeaderBlurBinding?>(null)
        internal set

    /** 注册绑定；传 null 表示注销。 */
    fun register(binding: HeaderBlurBinding?) {
        this.binding = binding
    }
}

/** 为 null 表示当前不在支持离焦的容器内（如自绘顶栏的 Tab 页）。 */
val LocalHeaderBlurHost = compositionLocalOf<HeaderBlurHost?> { null }
