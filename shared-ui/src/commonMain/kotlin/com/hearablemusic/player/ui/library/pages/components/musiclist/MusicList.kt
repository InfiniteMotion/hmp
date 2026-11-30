package com.hearablemusic.player.ui.library.pages.components.musiclist

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.components.HeaderBlurWindow
import com.hearablemusic.player.ui.common.design.animation.HmpMotion
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.util.LocalAppHazeState
import com.hearablemusic.player.ui.common.util.hazeStyleForIntensity
import com.hearablemusic.player.ui.common.util.hazeContainerColor
import com.hmp.domain.music.MusicInfo
import dev.chrisbanes.haze.hazeEffect

/**
 * 增强版音乐列表根组件。根据 [config] 渲染头部、编辑栏、列表内容；内部持有 [LazyListState] 与 [MusicListState]。
 *
 * @param musicInfoList 数据源
 * @param config 统一配置（头部、单项、列表、编辑、索引、滚动条、当前播放、回调）
 * @param modifier 根 Modifier
 * @param isPlaying 是否正在播放（可用于将来在单项上显示播放图标等）
 */
@Composable
fun MusicList(
    musicInfoList: List<MusicInfo>,
    config: MusicListConfig,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    isPlaying: Boolean = false,
    // 受控模式：调用方持有编辑/多选状态（如 Gallery 自定制顶栏时，需在自己的顶栏渲染编辑入口与工具栏）。
    // 默认自建，其它页行为不变。
    state: MusicListState = rememberMusicListState(),
    // 顶栏离焦：> 0 时该高度内的清晰内容不绘制，改用「只读镜像列表 + 模糊」替代。
    headerBlurHeight: Dp = 0.dp,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val density = LocalDensity.current
    val currentIndex = config.currentPlaying.index
    val isCurrentPlaying: (Int) -> Boolean = { index -> currentIndex == index }

    LaunchedEffect(currentIndex, listState) {
        if (currentIndex != null &&
            currentIndex in musicInfoList.indices &&
            config.currentPlaying.autoScrollToCurrent
        ) {
            val offsetPx = config.currentPlaying.scrollOffsetForCenter?.let { dp ->
                with(density) { dp.toPx() }.toInt()
            } ?: 0
            listState.animateScrollToItem(
                index = currentIndex,
                scrollOffset = offsetPx,
            )
        }
    }

    // 7.7 Sticky 玻璃顶栏：header 从「同层 Column 上一个」改为 overlay 在列表之上。
    // 列表项上滑时钻到 header 底下，被 header 的 hazeEffect 模糊（hazeSource 在 AppRoot 根，
    // 列表项与动态背景都是采样源）。列表用 contentPadding.top 让出 header 高度，初始不遮挡。
    val hasHeader = config.header !is HeaderConfig.None
    val headerTop = if (hasHeader) HeaderBarTotalHeight + pBase else 0.dp
    val hazeState = LocalAppHazeState.current
    // 离焦高度：自绘顶栏用显式参数；在 SubScreen 内则自动取模板顶栏高度。
    val subScreenHeaderHeight = com.hearablemusic.player.ui.common.pages.base.LocalSubScreenHeaderHeight.current
    val effectiveHeaderHeight = if (headerBlurHeight > 0.dp) headerBlurHeight else subScreenHeaderHeight
    // 自绘顶栏的页已把顶栏高度加进 config.contentPadding，这里不能再补；只有 SubScreen 场景需要。
    val headerPaddingExtra = if (headerBlurHeight > 0.dp) 0.dp else subScreenHeaderHeight
    // 二级页底部让位：在 SubScreen 内读到契约值，Tab 主页读到默认 0.dp（它们自己按 weight 让位）。
    val bottomInset = com.hearablemusic.player.ui.common.pages.base.LocalSubScreenBottomInset.current
    val listContentPadding = PaddingValues(
        top = config.contentPadding.calculateTopPadding() + headerTop + headerPaddingExtra,
        bottom = config.contentPadding.calculateBottomPadding() + bottomInset,
        start = config.contentPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
        end = config.contentPadding.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
    )

    // 在支持离焦的容器内（SubScreen）时，把镜像所需的滚动状态与项定义注册给宿主，
    // 由宿主负责渲染；调用方不必再手写 headerBlur / contentPadding。
    val blurHost = com.hearablemusic.player.ui.common.components.LocalHeaderBlurHost.current
    val latestList by rememberUpdatedState(musicInfoList)
    val latestConfig by rememberUpdatedState(config)
    val latestState by rememberUpdatedState(state)
    val latestPlaying by rememberUpdatedState(isCurrentPlaying)
    SideEffect {
        if (blurHost != null && headerBlurHeight <= 0.dp && blurHost.binding == null) {
            blurHost.register(
                com.hearablemusic.player.ui.common.components.HeaderBlurBinding(
                    state = listState,
                    padding = { h ->
                        PaddingValues(
                            top = h + latestConfig.contentPadding.calculateTopPadding() + headerTop,
                            bottom = latestConfig.contentPadding.calculateBottomPadding() + bottomInset,
                            start = latestConfig.contentPadding.calculateLeftPadding(LayoutDirection.Ltr),
                            end = latestConfig.contentPadding.calculateRightPadding(LayoutDirection.Ltr),
                        )
                    },
                    verticalArrangement = Arrangement.Top,
                    content = {
                        musicListItems(
                            musicInfoList = latestList,
                            config = latestConfig.copy(contentPadding = listContentPadding),
                            state = latestState,
                            isCurrentPlaying = latestPlaying,
                            columnSpacing = pCompact,
                        )
                    },
                ),
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // ── 列表层（铺满，顶部让出 header）──
        val showEditToolbar = config.edit.enabled && state.isEditMode && config.edit.showToolbar
        val indexStripWidth = pSection
        val showIndexStrip = config.indexJump.enabled && musicInfoList.size > 10
        val showScrollbar = config.scrollbar.enabled && !showIndexStrip

        Box(modifier = Modifier.fillMaxSize()) {
            MusicListContent(
                musicInfoList = musicInfoList,
                config = config.copy(contentPadding = listContentPadding),
                listState = listState,
                state = state,
                isCurrentPlaying = isCurrentPlaying,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (showIndexStrip) {
                            Modifier.padding(end = indexStripWidth)
                        } else {
                            Modifier
                        },
                    ),
                clipTop = effectiveHeaderHeight,
            )
            if (showScrollbar) {
                MusicListScrollbar(
                    listState = listState,
                    config = config.scrollbar,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxSize()
                        // 与列表内容让位一致：config.contentPadding.top + headerTop。
                        // Gallery 自定制顶栏时 header=None（headerTop=0），玻璃栏高度在 contentPadding.top，
                        // 索引条必须跟着让位，否则被玻璃栏盖住。
                        .padding(top = config.contentPadding.calculateTopPadding() + headerTop),
                )
            }
            if (showIndexStrip) {
                MusicListIndexStrip(
                    musicInfoList = musicInfoList,
                    listState = listState,
                    config = config.indexJump,
                    currentPlayingIndex = config.currentPlaying.index,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(indexStripWidth)
                        .fillMaxHeight()
                        .padding(top = config.contentPadding.calculateTopPadding() + headerTop),
                    columns = config.list.columns,
                )
            }
            // 顶栏离焦：只读镜像列表，联动主列表滚动（item 定义与主列表共用）。
            if (headerBlurHeight > 0.dp) {
                val mirrorConfig = config.copy(contentPadding = listContentPadding)
                val columnSpacing = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
                HeaderBlurWindow(
                    mainState = listState,
                    height = headerBlurHeight,
                    contentPadding = listContentPadding,
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    musicListItems(
                        musicInfoList = musicInfoList,
                        config = mirrorConfig,
                        state = state,
                        isCurrentPlaying = isCurrentPlaying,
                        columnSpacing = columnSpacing,
                    )
                }
            }
        }

        // ── Sticky header / 编辑栏（overlay 在列表上方，带 haze 玻璃）──
        // 编辑栏独立于 hasHeader：调用方自定制顶栏（header=None）时，进入编辑后仍需要
        // 全选/退出/批量操作（由 config.edit.showToolbar 控制是否由本组件渲染）。
        if (hasHeader || showEditToolbar) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .then(
                        if (hazeState != null) {
                            Modifier.hazeEffect(
                                state = hazeState,
                                style = hazeStyleForIntensity(),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .background(
                        if (hazeState != null) {
                            hazeContainerColor()
                        } else {
                            MaterialTheme.colorScheme.background
                        },
                    )
                    .border(
                        metrics.stroke.hairline,
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                    ),
            ) {
                AnimatedContent(
                    targetState = showEditToolbar,
                    transitionSpec = {
                        fadeIn(animationSpec = HmpMotion.micro()) togetherWith fadeOut(animationSpec = HmpMotion.micro())
                    },
                    label = "editMode",
                ) { isEdit ->
                    if (isEdit) {
                        MusicListEditToolbar(
                            config = config.edit,
                            state = state,
                            allIds = musicInfoList.map { it.music.id }.toSet(),
                            callbacks = config.callbacks,
                            onExitEditMode = {
                                state.exitEditMode()
                                config.callbacks.onExitEditMode()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else if (hasHeader) {
                        MusicListHeader(
                            config = config.header,
                            modifier = Modifier.fillMaxWidth(),
                            showEditButton = config.edit.enabled,
                            onEditClick = {
                                state.enterEditMode()
                                config.callbacks.onEnterEditMode()
                            },
                            listCount = musicInfoList.size,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 非懒加载版音乐列表。与 [MusicList] 共用同一套 [MusicListConfig]，但使用 Column 逐项 compose，
 * 不依赖 [LazyListState]，适用于嵌入已有滚动容器（如外层 LazyColumn/Column+verticalScroll）的场景。
 * 不展示滚动条与索引条（无列表滚动状态）。
 *
 * @param musicInfoList 数据源
 * @param config 统一配置（与 [MusicList] 相同）
 * @param modifier 根 Modifier
 * @param isPlaying 是否正在播放
 */
@Composable
fun FixedMusicList(
    musicInfoList: List<MusicInfo>,
    config: MusicListConfig,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val state = rememberMusicListState()
    val currentIndex = config.currentPlaying.index
    val isCurrentPlaying: (Int) -> Boolean = { index -> currentIndex == index }

    Column(modifier = modifier.fillMaxWidth()) {
        val showEditToolbar = config.edit.enabled && state.isEditMode && config.edit.showToolbar
        AnimatedContent(
            targetState = showEditToolbar,
            transitionSpec = {
                fadeIn(animationSpec = HmpMotion.micro()) togetherWith fadeOut(animationSpec = HmpMotion.micro())
            },
            label = "editMode",
        ) { isEdit ->
            if (isEdit) {
                MusicListEditToolbar(
                    config = config.edit,
                    state = state,
                    allIds = musicInfoList.map { it.music.id }.toSet(),
                    callbacks = config.callbacks,
                    onExitEditMode = {
                        state.exitEditMode()
                        config.callbacks.onExitEditMode()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                MusicListHeader(
                    config = config.header,
                    modifier = Modifier.fillMaxWidth(),
                    showEditButton = config.edit.enabled,
                    onEditClick = {
                        state.enterEditMode()
                        config.callbacks.onEnterEditMode()
                    },
                    listCount = musicInfoList.size.takeIf { config.header !is HeaderConfig.None },
                )
            }
        }
        Spacer(modifier = Modifier.height(pBase))
        Box(modifier = Modifier.fillMaxWidth()) {
            FixedMusicListContent(
                musicInfoList = musicInfoList,
                config = config,
                state = state,
                isCurrentPlaying = isCurrentPlaying,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
