package com.hearablemusic.player.ui.common.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.design.metrics.LayoutConstraints

/**
 * 窗口宽度尺寸分类，断点与 Material3 WindowSizeClass 规范一致。
 */
@Immutable
enum class WindowWidthSizeClass {
    /** < 600dp — 手机竖屏 */
    Compact,

    /** 600–840dp — 手机横屏、小平板竖屏 */
    Medium,

    /** >= 840dp — 平板横屏、桌面端 */
    Expanded,
}

@Immutable
enum class WindowHeightSizeClass {
    /** < 480dp */
    Compact,

    /** 480–900dp */
    Medium,

    /** >= 900dp */
    Expanded,
}

@Immutable
data class AppWindowSizeInfo(
    val widthSizeClass: WindowWidthSizeClass,
    val heightSizeClass: WindowHeightSizeClass,
    val widthDp: Float,
    val heightDp: Float,
) {
    val isCompact: Boolean get() = widthSizeClass == WindowWidthSizeClass.Compact
    val isMedium: Boolean get() = widthSizeClass == WindowWidthSizeClass.Medium
    val isExpanded: Boolean get() = widthSizeClass == WindowWidthSizeClass.Expanded

    /** 横屏：宽度大于高度 */
    val isLandscape: Boolean get() = widthDp > heightDp

    /** 仅手机横屏（横屏+紧凑高度）使用融合侧边栏，节省垂直空间 */
    val useFusionSidebar: Boolean get() = isLandscape && heightSizeClass == WindowHeightSizeClass.Compact

    /** 手机横屏布局（播放页等需要特殊处理的场景） */
    val isPhoneLandscape: Boolean get() = useFusionSidebar
}

val LocalWindowSizeInfo = staticCompositionLocalOf<AppWindowSizeInfo> {
    error("AppWindowSizeInfo not provided")
}

/**
 * 平台壳层悬浮标题栏的顶部让位高度（5d：Desktop 自绘标题栏叠加在 AppRoot 之上，
 * 内容需为其让位；Android 由系统状态栏承担该职责，默认 0）。
 * 由各平台壳在 AppRoot 外层 provides（Desktop: 40dp / Android: 不提供）。
 */
val LocalTitleBarInset = staticCompositionLocalOf { 0.dp }

/**
 * 系统状态栏顶部让位高度（7.7 Gallery 自定制顶栏引入）。
 *
 * AppRoot 不再对整页套 `statusBarsPadding()`（那会把玻璃顶栏挡在状态栏下方），
 * 改为把状态栏高度 provide 出来，由需要延伸到状态栏的页面顶栏自己消费：
 * - 自定制顶栏（Gallery）：用 [LocalTopInset] 让内容不被状态栏图标压住，同时玻璃画进状态栏区；
 * - 页面自绘顶栏：由页面自己消费（内容铺满，需要顶栏让位）。
 * Android 为状态栏实际高度；Desktop 无状态栏，默认 0（其悬浮标题栏走 [LocalTitleBarInset]）。
 */
val LocalTopInset = staticCompositionLocalOf { 0.dp }

@Composable
fun rememberAppWindowSizeInfo(): AppWindowSizeInfo {
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val widthDp = with(density) { windowInfo.containerSize.width.toDp() }
    val heightDp = with(density) { windowInfo.containerSize.height.toDp() }
    return remember(widthDp, heightDp) {
        AppWindowSizeInfo(
            widthSizeClass = when {
                widthDp >= LayoutConstraints.WidthBreakpointExpanded -> WindowWidthSizeClass.Expanded
                widthDp >= LayoutConstraints.WidthBreakpointMedium -> WindowWidthSizeClass.Medium
                else -> WindowWidthSizeClass.Compact
            },
            heightSizeClass = when {
                heightDp >= LayoutConstraints.HeightBreakpointExpanded -> WindowHeightSizeClass.Expanded
                heightDp >= LayoutConstraints.HeightBreakpointMedium -> WindowHeightSizeClass.Medium
                else -> WindowHeightSizeClass.Compact
            },
            widthDp = widthDp.value,
            heightDp = heightDp.value,
        )
    }
}
