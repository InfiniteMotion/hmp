package com.hearablemusic.player.ui.library.pages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.hearablemusic.player.ui.common.components.base.SearchButton
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.dialogs.PlaylistPickerDialog
import com.hearablemusic.player.ui.common.dialogs.base.ConfirmDialog
import com.hearablemusic.player.ui.common.dialogs.viewmodel.DialogViewModel
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.LocalShellInsets
import com.hearablemusic.player.ui.common.layout.LocalWindowSizeInfo
import com.hearablemusic.player.ui.common.layout.ProportionalBox
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.navigation.Routes
import com.hearablemusic.player.ui.common.util.LoadState
import com.hearablemusic.player.ui.common.util.LocalAppHazeState
import com.hearablemusic.player.ui.common.util.LocalHazeRenderSettings
import com.hearablemusic.player.ui.common.util.activityViewModel
import com.hearablemusic.player.ui.common.util.commonFormat
import com.hearablemusic.player.ui.common.util.rememberHapticFeedback
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.added_n_songs_to_playlist
import com.hearablemusic.player.ui.generated.resources.confirm_batch_remove_from_library
import com.hearablemusic.player.ui.generated.resources.confirm_remove_from_library
import com.hearablemusic.player.ui.generated.resources.select_playlist
import com.hearablemusic.player.ui.generated.resources.title_gallery
import com.hearablemusic.player.ui.library.pages.components.musiclist.CurrentPlayingConfig
import com.hearablemusic.player.ui.library.pages.components.musiclist.EditConfig
import com.hearablemusic.player.ui.library.pages.components.musiclist.GalleryItemOptions
import com.hearablemusic.player.ui.library.pages.components.musiclist.HeaderBarTotalHeight
import com.hearablemusic.player.ui.library.pages.components.musiclist.HeaderConfig
import com.hearablemusic.player.ui.library.pages.components.musiclist.ItemConfig
import com.hearablemusic.player.ui.library.pages.components.musiclist.ItemVariant
import com.hearablemusic.player.ui.library.pages.components.musiclist.ListConfig
import com.hearablemusic.player.ui.library.pages.components.musiclist.MusicList
import com.hearablemusic.player.ui.library.pages.components.musiclist.MusicListCallbacksAdapter
import com.hearablemusic.player.ui.library.pages.components.musiclist.MusicListEditToolbar
import com.hearablemusic.player.ui.library.pages.components.musiclist.MusicListHeader
import com.hearablemusic.player.ui.library.pages.components.musiclist.galleryPresetMusicListConfig
import com.hearablemusic.player.ui.library.pages.components.musiclist.indexJumpConfigForOrderBy
import com.hearablemusic.player.ui.library.pages.components.musiclist.rememberMusicListState
import com.hearablemusic.player.ui.library.viewmodel.GalleryEffect
import com.hearablemusic.player.ui.library.viewmodel.GalleryViewModel
import com.hearablemusic.player.ui.platform.PlaybackController
import com.hearablemusic.player.ui.playlist.viewmodel.PlaylistViewModel
import com.hmp.domain.music.MusicInfo
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
fun GalleryScreen(
    // 屏级 VM：列表 / 排序 / 两条确认链都归本屏，entry 随 Tabs 常驻
    galleryViewModel: GalleryViewModel = activityViewModel(),
    // 7.5 P1：旧 VM 是 controller 的零逻辑包装，直接用平台门面（白名单允许）
    playbackController: PlaybackController = koinInject(),
    dialogViewModel: DialogViewModel = activityViewModel(),
    playlistViewModel: PlaylistViewModel = activityViewModel(),
    navController: NavBackStack<NavKey>,
) {
    val isPlaying by playbackController.isPlaying.collectAsState()
    val uiState by galleryViewModel.uiState.collectAsState()
    val musicInfoList = uiState.musicList
    val currentPlayingMusic by playbackController.currentPlayingMusic.collectAsState()
    val selectedGenre = uiState.orderBy
    val selectedOrder = uiState.orderType
    val userCustomPlaylistsState by playlistViewModel.userCustomPlaylistsState.collectAsState()
    val userCustomPlaylists = (userCustomPlaylistsState as? LoadState.Success)?.data ?: emptyList()
    val currentPlayingIndex = musicInfoList.indexOfFirst { it.music.id == currentPlayingMusic?.music?.id }.takeIf { it >= 0 }

    val onPlay: (MusicInfo) -> Unit = galleryViewModel::onPlay
    val addToPlaylist = playbackController::addToPlaylist
    val onFavorite = playbackController::updateMusicLikedStatus
    val onDetail: (MusicInfo) -> Unit = { navController.add(Routes.Library.SongDetail(it.music.id)) }
    val onShufflePlay: () -> Unit = {
        playbackController.addAllToPlaylistByShuffle(musicInfoList)
        navController.add(Routes.Player.Player)
    }
    val onOrderPlay: () -> Unit = {
        playbackController.addAllToPlaylistInOrder(musicInfoList)
        navController.add(Routes.Player.Player)
    }
    val onFilterGenreChange = galleryViewModel::onOrderByChanged
    val onFilterOrderChange = galleryViewModel::onOrderTypeChanged
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pRow = proportional?.em(ProportionalSteps.ROW) ?: metrics.row
    val haptic = rememberHapticFeedback()
    val isLandscape = LocalWindowSizeInfo.current.isLandscape

    val selectPlaylistTitle = stringResource(Res.string.select_playlist)
    val addedNSongsMessageFormat = stringResource(Res.string.added_n_songs_to_playlist)

    // 批量加入歌单完成后由本屏提示（结果不回写 VM 状态）
    LaunchedEffect(Unit) {
        galleryViewModel.effect.collect { effect ->
            when (effect) {
                is GalleryEffect.SongsAdded ->
                    dialogViewModel.showMessage(commonFormat(addedNSongsMessageFormat, effect.count))
            }
        }
    }

    val callbacks = object : MusicListCallbacksAdapter() {
        override fun onItemClick(musicInfo: MusicInfo, index: Int) {
            haptic.performClick()
            onPlay(musicInfo)
        }
        override fun onMenuClick(musicInfo: MusicInfo) {
            val menuConfig = DialogViewModel.MusicDetailMenuConfig(
                showAddToSpecificPlaylist = true,
                showShare = true,
                showViewDetail = true,
                showPlayNext = true,
                showRemoveFromCurrentPlaylist = false,
                showDelete = true,
            )
            dialogViewModel.showMusicDetailDialog(musicInfo, menuConfig)
        }
        override fun onBatchAddToPlaylist(selectedIds: Set<Long>) {
            galleryViewModel.onBatchAddToPlaylistRequested(selectedIds, userCustomPlaylists)
        }
        override fun onBatchDelete(selectedIds: Set<Long>) {
            if (selectedIds.isEmpty()) return
            galleryViewModel.onBatchRemoveRequested(selectedIds)
        }
    }
    val config = galleryPresetMusicListConfig(callbacks).copy(
        header = HeaderConfig.Full(
            selectedGenre = selectedGenre,
            selectedOrder = selectedOrder,
            onFilterGenreChange = onFilterGenreChange,
            onFilterOrderChange = onFilterOrderChange,
            onOrderPlay = onOrderPlay,
            onShufflePlay = onShufflePlay,
            singleRowFilter = isLandscape,
        ),
        item = ItemConfig(
            showIndex = true,
            showCheckbox = true,
            variant = ItemVariant.Gallery,
            galleryOptions = GalleryItemOptions(
                showPinButton = false,
                showRemoveButton = false,
                showMenuButton = true,
            ),
        ),
        list = ListConfig(
            enableLongPressToEnterEdit = true,
            bottomSpacerHeight = pRow,
            columns = if (isLandscape) 2 else 1,
        ),
        edit = EditConfig(
            enabled = true,
            // 由本页顶栏渲染编辑入口与工具栏（标题/搜索在同一栏），MusicList 不再自渲染。
            showToolbar = false,
        ),
        indexJump = indexJumpConfigForOrderBy(selectedGenre, selectedOrder),
        currentPlaying = CurrentPlayingConfig(
            index = currentPlayingIndex,
            autoScrollToCurrent = false,
        ),
    )

    // 7.7：Gallery 抛弃 TabScreen 模板，自定制顶部——状态栏 + 标题/搜索 + 排序筛选/播放
    // 合成一整条栏。列表项上滑钻到栏下时「自身模糊」（歌词式离焦 Modifier.blur，背景保持清晰），
    // 不再用 haze——haze 会连背景一起糊，与周边反差大，不是歌词那种内容离焦质感。
    val typo = LocalHmpTypo.current
    // 受控列表状态：本页顶栏要渲染编辑入口与工具栏，需要持有 isEditMode/selectedIds。
    val musicListState = rememberMusicListState()
    // 滚动状态提升到页面层：MusicList 的默认 listState 是建在 key/CompositionLocal 子树里的
    // rememberLazyListState，弹窗或播放状态触发重组时会被重建、滚动位置回到顶部。
    // 由本页持有并传入，位置跨重组稳定。
    val scrollState = rememberLazyListState()
    // 顶栏实测高度（px）：排序面板展开时顶栏变高，离焦窗口须跟随。
    // 放在 ProportionalBox 外，避免 SubcomposeLayout 重组时 remember 被重建；0 表示尚未测量。
    var measuredTopBarHeightPx by remember { mutableStateOf(0f) }
    val topInset = LocalShellInsets.current.topInset
    val density = LocalDensity.current
    ProportionalBox(modifier = Modifier.fillMaxSize()) { pageScope ->
        val titleGap = pageScope.em(ProportionalSteps.COZY)
        val hPadding = pageScope.w(0.04f)
        // 标题↔控制栏、控制栏↔底部分割线 两段可见间距统一（用户微调：原 title 下方偏大）。
        val barGap = pageScope.em(ProportionalSteps.COMPACT)
        // 顶栏内容高度：状态栏 + 标题行（上 gap + 文字高） + barGap + 控制栏 + barGap
        val titleRowHeight = titleGap + pageScope.em(ProportionalSteps.BLOCK)
        val glassBarHeight = topInset + titleRowHeight + barGap + HeaderBarTotalHeight + barGap
        val listConfig = config.copy(
            header = HeaderConfig.None,
            contentPadding = PaddingValues(
                top = glassBarHeight + pageScope.em(ProportionalSteps.BASE),
                bottom = config.contentPadding.calculateBottomPadding(),
                start = config.contentPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                end = config.contentPadding.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
            ),
        )

        Box(modifier = Modifier.fillMaxSize()) {
            // ── 列表层（铺满，顶部让出整条栏）──
            // 顶栏离焦：headerBlurHeight 内的清晰内容不绘制，由 MusicList 内部的只读镜像 + 模糊替代。
            key(uiState.deleteToken) {
                MusicList(
                    musicInfoList = musicInfoList,
                    config = listConfig,
                    modifier = Modifier.fillMaxSize(),
                    listState = scrollState,
                    isPlaying = isPlaying,
                    state = musicListState,
                    // 离焦高度跟随顶栏实测高度（含排序面板展开动画）；首帧未测量时用静态公式兜底。
                    headerBlurHeight = if (measuredTopBarHeightPx > 0f) {
                        with(density) { measuredTopBarHeightPx.toDp() }
                    } else {
                        glassBarHeight
                    },
                )
            }

            // ── 整条玻璃顶栏（从状态栏到列表之上，overlay）──
            // 全透明、无描边：顶栏下方的内容由列表的模糊镜像替代（离焦在 MusicList 内完成）。
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    // 实测顶栏高度：排序面板展开/收起（含动画）时同步离焦窗口高度。
                    .onGloballyPositioned { measuredTopBarHeightPx = it.size.height.toFloat() },
            ) {
                // 状态栏让位区（玻璃覆盖，内容不顶到状态栏图标）
                Spacer(Modifier.height(topInset))
                // 标题 + 搜索
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = hPadding)
                        .padding(top = titleGap, bottom = barGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.title_gallery),
                        style = typo.display,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.weight(1f))
                    SearchButton(onClick = { navController.add(Routes.Library.Search) })
                }
                // 排序 / 筛选 / 播放（原 MusicList header 内容，上提到玻璃栏）。
                // 编辑态：同一位置换成 MusicListEditToolbar（全选/退出/批量删除），
                // 两者高度同为 48dp（Compact.bar），切换不跳。
                if (musicListState.isEditMode) {
                    MusicListEditToolbar(
                        config = config.edit,
                        state = musicListState,
                        allIds = musicInfoList.map { it.music.id }.toSet(),
                        callbacks = config.callbacks,
                        onExitEditMode = {
                            musicListState.exitEditMode()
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
                            musicListState.enterEditMode()
                            config.callbacks.onEnterEditMode()
                        },
                        listCount = musicInfoList.size,
                    )
                }
                // 控制栏 ↔ 底部分割线：与标题↔控制栏用同一个 barGap，两段视觉等距。
                Spacer(Modifier.height(barGap))
            }
        }
    }

    // 单项移除确认
    ConfirmDialog(
        visible = uiState.pendingRemove != null,
        title = stringResource(Res.string.confirm_remove_from_library),
        message = "",
        onConfirm = galleryViewModel::onRemoveConfirmed,
        onDismiss = galleryViewModel::onRemoveDismissed,
    )

    // 批量移除确认
    uiState.pendingBatchRemove?.let { batchIds ->
        val count = batchIds.size
        ConfirmDialog(
            visible = true,
            title = stringResource(Res.string.confirm_batch_remove_from_library, count),
            message = "",
            onConfirm = galleryViewModel::onBatchRemoveConfirmed,
            onDismiss = galleryViewModel::onBatchRemoveDismissed,
        )
    }

    uiState.playlistPicker?.let { picker ->
        PlaylistPickerDialog(
            playlists = picker.playlists,
            title = selectPlaylistTitle,
            onDismiss = galleryViewModel::onPlaylistPickerDismissed,
            onSelectPlaylist = { playlist -> galleryViewModel.onPlaylistPicked(playlist.id) },
            hazeState = LocalAppHazeState.current,
            hazeRenderSettings = LocalHazeRenderSettings.current,
        )
    }
}
