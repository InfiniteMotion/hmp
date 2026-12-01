package com.hearablemusic.player.ui.common.pages.base

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.components.HeaderBlurHost
import com.hearablemusic.player.ui.common.components.HeaderBlurWindow
import com.hearablemusic.player.ui.common.components.LocalHeaderBlurHost
import com.hearablemusic.player.ui.common.components.base.BackButton
import com.hearablemusic.player.ui.common.design.animation.HmpMotion
import com.hearablemusic.player.ui.common.design.metrics.LayoutConstraints
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.layout.LocalShellInsets
import com.hearablemusic.player.ui.common.layout.ProportionalBox
import com.hearablemusic.player.ui.common.layout.ProportionalSteps

/**
 * 标题栏高度（含状态栏让位）。仅在 [SubScreen] 的 `contentOverlapsHeader = true` 时提供，
 * 供页面设置 `contentPadding.top` / 顶栏镜像高度。
 */
val LocalSubScreenHeaderHeight = staticCompositionLocalOf { 0.dp }

/**
 * 二级页底部让位（Dp）。由 [SubScreen] 按壳层契约 provide，供页内滚动列表写进自己的
 * `contentPadding.bottom`——让位属于「列表滚到底的空白」，不是页面容器的 padding：
 * 后者会压缩整个视口，让底栏区域永远看不到内容；前者保留全屏视口，滚到底时才露出空白。
 *
 * Tab 主页不在 [SubScreen] 内，读不到本契约（默认 0.dp），因此共用 MusicList 时不会重复让位。
 */
val LocalSubScreenBottomInset = staticCompositionLocalOf { 0.dp }

/**
 * 标题栏离焦配置：主列表状态 + 项定义（两者会被顶栏镜像复用）。
 *
 * 要求页面内容用 `LazyColumn` 且 `contentOverlapsHeader = true`；
 * 主列表自身需用 `clipTop = LocalSubScreenHeaderHeight.current` 裁掉顶栏区域的清晰内容。
 */
class SubScreenHeaderBlur(
    val state: LazyListState,
    /**
     * 用顶栏高度算出列表的 contentPadding（页面拿不到顶栏高度，故延迟求值）。
     * composable：在 [SubScreen] 内部调用，可读取 [LocalSubScreenHeaderHeight] /
     * [LocalSubScreenBottomInset] 等宿主提供的契约值，保证主列表与镜像取到同一份。
     */
    val padding: @Composable (headerHeight: Dp) -> PaddingValues,
    val verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    val content: LazyListScope.() -> Unit,
)

/**
 * 二级页基类：透明标题栏 overlay 在内容之上。
 *
 * @param contentOverlapsHeader `true` 时内容铺满整屏（页面用 [LocalSubScreenHeaderHeight]
 *   自行让位），配合 [headerBlur] 做顶栏离焦；`false`（默认）时基类自动在内容顶部让位。
 * @param headerBlur 顶栏离焦：内部渲染只读镜像列表并模糊，主列表需自行裁掉顶栏区域。
 */
@Composable
fun SubScreen(
    onBackClick: () -> Unit,
    title: String? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    contentOverlapsHeader: Boolean = false,
    headerBlur: SubScreenHeaderBlur? = null,
    /** 顶栏扩展区（渲染在标题行下方，计入顶栏高度），用于把常驻的筛选栏并入顶栏。 */
    headerExtra: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val typo = LocalHmpTypo.current
    var visible by rememberSaveable { mutableStateOf(false) }

    val currentContent by rememberUpdatedState(content)
    val currentTitle by rememberUpdatedState(title)

    // 启动动画
    LaunchedEffect(Unit) {
        visible = true
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(
            animationSpec = HmpMotion.enter(),
        ),
        exit = fadeOut(
            animationSpec = HmpMotion.exit(),
        ),
    ) {
        // 7.7 比例布局：pageScope 供标题栏，内容层再建 contentScope（内容区已扣掉标题栏，基准更准）。
        // 内层必须 scaleTypography = false，否则字阶被缩两次。
        ProportionalBox(modifier = Modifier.fillMaxSize()) { pageScope ->
            val hPadding = pageScope.w(SUBSCREEN_H_PADDING)
            val headerGap = pageScope.em(ProportionalSteps.COZY)
            val headerRowHeight = pageScope.em(ProportionalSteps.BLOCK)
            // 标题栏总高：状态栏让位 + 间距 + 按钮行（BackButton 即 em(BLOCK)）
            // + 扩展区实测高度 + 底部呼吸间距（列表首项不贴着标题/扩展栏）。
            val density = LocalDensity.current
            val baseHeaderHeight = LocalShellInsets.current.topInset + headerGap + headerRowHeight
            val headerBottomGap = pageScope.em(ProportionalSteps.COMPACT)
            var headerExtraPx by remember { mutableIntStateOf(0) }
            val headerHeight = baseHeaderHeight + with(density) { headerExtraPx.toDp() } + headerBottomGap
            // 离焦宿主：内容里的列表组件检测到后自行注册镜像绑定（免去每页手写 headerBlur）。
            val blurHost = remember { HeaderBlurHost() }

            // 横向仍让位系统导航栏（横屏手势区在两侧）；纵向底部让位交给页内滚动列表
            // 写进自己的 contentPadding.bottom（见 LocalSubScreenBottomInset），不再压容器。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)),
            ) {
                // 底部让位随契约下发：页内 LazyColumn / MusicList 读到后填进 contentPadding.bottom。
                // 放在最外层 provider，确保主列表与顶栏镜像读到同一个值。
                CompositionLocalProvider(
                    LocalSubScreenBottomInset provides LocalShellInsets.current.bottomInset,
                ) {
                    // ── 内容层 ──
                    Box(
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        val contentBody: @Composable () -> Unit = {
                            ProportionalBox(
                                modifier = Modifier.fillMaxSize(),
                                scaleTypography = false,
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.Top,
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    currentContent()
                                }
                            }
                        }

                        if (contentOverlapsHeader) {
                            // 铺满：页面用 LocalSubScreenHeaderHeight 自行让位，内容可滚入栏下。
                            CompositionLocalProvider(
                                LocalSubScreenHeaderHeight provides headerHeight,
                                LocalHeaderBlurHost provides blurHost,
                            ) {
                                contentBody()
                            }
                        } else {
                            // 让位：内容从标题栏下方开始（既有页面零改动）。
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = headerHeight),
                            ) {
                                contentBody()
                            }
                        }
                    }

                    // ── 顶栏离焦：显式传入优先，否则用列表自行注册的绑定 ──
                    val explicitBlur = headerBlur
                    val autoBinding = blurHost.binding
                    when {
                        explicitBlur != null -> HeaderBlurWindow(
                            mainState = explicitBlur.state,
                            height = headerHeight,
                            contentPadding = explicitBlur.padding(headerHeight),
                            verticalArrangement = explicitBlur.verticalArrangement,
                            modifier = Modifier.align(Alignment.TopCenter),
                            content = explicitBlur.content,
                        )

                        autoBinding != null -> HeaderBlurWindow(
                            mainState = autoBinding.state,
                            height = headerHeight,
                            contentPadding = autoBinding.padding(headerHeight),
                            verticalArrangement = autoBinding.verticalArrangement,
                            modifier = Modifier.align(Alignment.TopCenter),
                            content = autoBinding.content,
                        )
                    }

                    // ── 标题栏（overlay；纯透明容器，离焦由内容层/镜像完成）──
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(headerHeight),
                    ) {
                        Spacer(Modifier.height(LocalShellInsets.current.topInset + headerGap))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = hPadding, end = hPadding)
                                .height(headerRowHeight),
                        ) {
                            // 返回按钮
                            Box(modifier = Modifier.align(Alignment.CenterStart)) {
                                BackButton(onClick = onBackClick)
                            }

                            // 标题
                            currentTitle?.let {
                                Text(
                                    text = it,
                                    style = typo.headline,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .sizeIn(maxWidth = LayoutConstraints.PanelMaxWidth)
                                        .align(Alignment.Center),
                                )
                            }

                            // 右侧操作按钮
                            trailingContent?.let { trailing ->
                                Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                                    trailing()
                                }
                            }
                        }
                        // 顶栏扩展区（计入顶栏高度，供常驻筛选栏等）
                        headerExtra?.let { extra ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onSizeChanged { headerExtraPx = it.height },
                            ) {
                                extra()
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 标题栏水平 padding（相对页面宽）。对应旧的 Expanded `bar` / Medium `block` / Compact `cozy`
 * 三档：1200dp×4%≈48 / 800dp×4%=32 / 360dp×4%≈14.4，与旧档位基本一致。
 */
private const val SUBSCREEN_H_PADDING = 0.04f

/** 标题栏离焦模糊半径（dp）。作用于透明内容图层，需比不透明内容更大才能压掉字形。 */
private const val SUBSCREEN_HEADER_BLUR_DP = 16f
