package com.hearablemusic.player.ui.playlist.pages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.hearablemusic.player.ui.common.components.base.BackButton
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.dialogs.CreatePlaylistDialog
import com.hearablemusic.player.ui.common.dialogs.MusicPickerDialog
import com.hearablemusic.player.ui.common.dialogs.PlaylistPickerDialog
import com.hearablemusic.player.ui.common.dialogs.base.InputDialog
import com.hearablemusic.player.ui.common.dialogs.viewmodel.DialogManagerViewModel
import com.hearablemusic.player.ui.common.dialogs.viewmodel.DialogViewModel
import com.hearablemusic.player.ui.common.layout.LocalTopInset
import com.hearablemusic.player.ui.common.layout.ProportionalBox
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.text.resolveForEffect
import com.hearablemusic.player.ui.common.util.LoadState
import com.hearablemusic.player.ui.common.util.LocalAppHazeState
import com.hearablemusic.player.ui.common.util.LocalHazeRenderSettings
import com.hearablemusic.player.ui.common.util.activityViewModel
import com.hearablemusic.player.ui.common.util.commonFormat
import com.hearablemusic.player.ui.common.util.rememberHapticFeedback
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.add_songs_to_playlist
import com.hearablemusic.player.ui.generated.resources.added_n_songs_to_playlist
import com.hearablemusic.player.ui.generated.resources.edit_list
import com.hearablemusic.player.ui.generated.resources.edit_playlist_description
import com.hearablemusic.player.ui.generated.resources.gearshape
import com.hearablemusic.player.ui.generated.resources.playlist_description_hint
import com.hearablemusic.player.ui.generated.resources.playlist_name_hint
import com.hearablemusic.player.ui.generated.resources.playlist_updated
import com.hearablemusic.player.ui.generated.resources.plus
import com.hearablemusic.player.ui.generated.resources.rename_playlist
import com.hearablemusic.player.ui.generated.resources.select_playlist
import com.hearablemusic.player.ui.library.pages.components.musiclist.EditConfig
import com.hearablemusic.player.ui.library.pages.components.musiclist.FullItemOptions
import com.hearablemusic.player.ui.library.pages.components.musiclist.HeaderBarTotalHeight
import com.hearablemusic.player.ui.library.pages.components.musiclist.HeaderConfig
import com.hearablemusic.player.ui.library.pages.components.musiclist.MusicList
import com.hearablemusic.player.ui.library.pages.components.musiclist.MusicListCallbacksAdapter
import com.hearablemusic.player.ui.library.pages.components.musiclist.MusicListEditToolbar
import com.hearablemusic.player.ui.library.pages.components.musiclist.MusicListHeader
import com.hearablemusic.player.ui.library.pages.components.musiclist.playlistPresetMusicListConfig
import com.hearablemusic.player.ui.library.pages.components.musiclist.rememberMusicListState
import com.hearablemusic.player.ui.platform.PlaybackController
import com.hearablemusic.player.ui.playlist.viewmodel.PlaylistEditorEffect
import com.hearablemusic.player.ui.playlist.viewmodel.PlaylistEditorViewModel
import com.hearablemusic.player.ui.playlist.viewmodel.PlaylistEffect
import com.hearablemusic.player.ui.playlist.viewmodel.PlaylistScreenViewModel
import com.hearablemusic.player.ui.playlist.viewmodel.PlaylistViewModel
import com.hmp.domain.music.MusicInfo
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import com.hearablemusic.player.ui.common.navigation.Routes as NavRoutes

@Composable
fun PlaylistScreen(
    navController: NavBackStack<NavKey>,
    playlistId: Long? = null,
    playlistName: String? = null,
    // 屏级 VM：选中歌单 / 弹窗 / 条目动作只服务本屏，随 entry 销毁
    screenViewModel: PlaylistScreenViewModel = koinViewModel(),
    editorViewModel: PlaylistEditorViewModel = koinViewModel(),
    // 跨屏数据 VM：自建歌单列表（加歌候选与排序都用它）
    playlistViewModel: PlaylistViewModel = activityViewModel(),
    // 7.5 P1：旧 VM 是 controller 的零逻辑包装，直接用平台门面（白名单允许）
    playbackController: PlaybackController = koinInject(),
    dialogViewModel: DialogViewModel = activityViewModel(),
    dialogManagerViewModel: DialogManagerViewModel = activityViewModel(),
) {
    val haptic = rememberHapticFeedback()
    val dialogManager = dialogManagerViewModel.dialogManager
    val addSongsDialogTitle = stringResource(Res.string.add_songs_to_playlist)
    val selectPlaylistTitle = stringResource(Res.string.select_playlist)
    val addedNSongsMessageFormat = stringResource(Res.string.added_n_songs_to_playlist)

    // 7.5 P1：添加歌曲的候选框与完成提示走 VM 一次性效果（原回调链在 UI 里做过滤与 toast）
    LaunchedEffect(Unit) {
        screenViewModel.effect.collect { effect ->
            when (effect) {
                is PlaylistEffect.SongsAdded ->
                    dialogManager.showMessage(commonFormat(addedNSongsMessageFormat, effect.count))
            }
        }
    }

    // 唯一状态出口：歌单数据、屏级弹窗都在这里
    val uiState by screenViewModel.uiState.collectAsState()
    val editorState by editorViewModel.uiState.collectAsState()
    val playlistUpdatedMessage = stringResource(Res.string.playlist_updated)

    // 弹窗归屏：编辑结果回本屏刷新，不再经应用级 VM 的回调字段
    LaunchedEffect(Unit) {
        editorViewModel.effect.collect { effect ->
            when (effect) {
                is PlaylistEditorEffect.Saved -> {
                    screenViewModel.loadPlaylistById(effect.playlistId)
                    dialogManager.showMessage(playlistUpdatedMessage)
                }

                is PlaylistEditorEffect.Message -> dialogManager.showMessage(effect.text.resolveForEffect())
            }
        }
    }
    // 跨屏共享的播放态与自建歌单列表是投影白名单，不并进本屏状态
    val isPlaying by playbackController.isPlaying.collectAsState()
    val userCustomPlaylistsState by playlistViewModel.userCustomPlaylistsState.collectAsState()

    LaunchedEffect(playlistId, playlistName) {
        when {
            playlistId != null -> screenViewModel.loadPlaylistById(playlistId)
            playlistName != null -> screenViewModel.getSelectedPlaylist(playlistName)
        }
    }

    val playlist = (uiState.playlist as? LoadState.Success)?.data ?: emptyList()
    val userCustomPlaylists = (userCustomPlaylistsState as? LoadState.Success)?.data ?: emptyList()
    val playlistMeta = uiState.playlistMeta
    val selectedPlaylistId = uiState.selectedPlaylistId
    val isCustomPlaylist = uiState.isCustomPlaylist

    // 列表滚动状态：页面层持有，跨重组稳定（弃用封面折叠后无需 nestedScroll 派生值）。
    val musicListState = rememberLazyListState()

    // 重命名 / 描述弹窗：可见性与输入初值由 VM 状态与歌单元数据派生
    InputDialog(
        visible = uiState.showRenameDialog && selectedPlaylistId != null,
        title = stringResource(Res.string.rename_playlist),
        hint = stringResource(Res.string.playlist_name_hint),
        initialValue = uiState.playlistName,
        onConfirm = screenViewModel::onRenameConfirmed,
        onDismiss = screenViewModel::onRenameDismissed,
    )
    InputDialog(
        visible = uiState.showDescriptionDialog && selectedPlaylistId != null,
        title = stringResource(Res.string.edit_playlist_description),
        hint = stringResource(Res.string.playlist_description_hint),
        initialValue = playlistMeta?.description.orEmpty(),
        singleLine = false,
        minLines = 2,
        maxLines = 4,
        onConfirm = screenViewModel::onDescriptionConfirmed,
        onDismiss = screenViewModel::onDescriptionDismissed,
    )

    if (editorState.visible) {
        CreatePlaylistDialog(
            state = editorState,
            onNameChange = editorViewModel::onNameChange,
            onDescriptionChange = editorViewModel::onDescriptionChange,
            onPinnedChange = editorViewModel::onPinnedChange,
            onAddSongs = editorViewModel::onAddSongsRequested,
            onSubmit = editorViewModel::onSubmit,
            onDismiss = editorViewModel::onDismiss,
            hazeState = LocalAppHazeState.current,
            hazeRenderSettings = LocalHazeRenderSettings.current,
        )
    }

    uiState.musicPicker?.let { picker ->
        MusicPickerDialog(
            allMusic = picker.allMusic,
            selectedIds = picker.selectedIds,
            title = addSongsDialogTitle,
            onConfirm = screenViewModel::onSongsPicked,
            onDismiss = screenViewModel::onMusicPickerDismissed,
            hazeState = LocalAppHazeState.current,
            hazeRenderSettings = LocalHazeRenderSettings.current,
        )
    }
    uiState.playlistPicker?.let { picker ->
        PlaylistPickerDialog(
            playlists = picker.playlists,
            title = selectPlaylistTitle,
            onDismiss = screenViewModel::onPlaylistPickerDismissed,
            onSelectPlaylist = { playlist -> screenViewModel.onPlaylistPicked(playlist.id) },
            hazeState = LocalAppHazeState.current,
            hazeRenderSettings = LocalHazeRenderSettings.current,
        )
    }

    val onShufflePlay: () -> Unit = {
        selectedPlaylistId?.let { screenViewModel.recordPlaylistPlay(it) }
        playbackController.addAllToPlaylistByShuffle(playlist)
        navController.add(NavRoutes.Player.Player)
    }
    val onOrderPlay: () -> Unit = {
        selectedPlaylistId?.let { screenViewModel.recordPlaylistPlay(it) }
        playbackController.addAllToPlaylistInOrder(playlist)
        navController.add(NavRoutes.Player.Player)
    }
    val onAddSongsClick: (() -> Unit)? = if (isCustomPlaylist && selectedPlaylistId != null) {
        { screenViewModel.onAddSongsRequested() }
    } else {
        null
    }

    // ── 7.7 自定制顶栏（弃用 SubScreen，与 Gallery 同一套骨架）──
    // 返回 + 歌单名 + 编辑歌单信息 + 控制栏（排序/随机/加歌/进编辑）合成一整条栏，列表在其下方滚动。
    // 编辑态由本页持有（受控），编辑入口与工具栏都渲染在顶栏。
    val typo = LocalHmpTypo.current
    val topInset = LocalTopInset.current
    val listEditState = rememberMusicListState()
    // 顶栏底边 y（窗口坐标）：由顶栏 onGloballyPositioned 测得，下发给列表项判断是否钻入栏下。
    // 初始 Float.MAX_VALUE = 未测得，避免首帧所有项误判为模糊。

    ProportionalBox(modifier = Modifier.fillMaxSize()) { pageScope ->
        val hPadding = pageScope.w(PLAYLIST_H_PADDING)
        val titleGap = pageScope.em(ProportionalSteps.COZY)
        val barGap = pageScope.em(ProportionalSteps.COMPACT)
        // 顶栏内尺寸统一从 pageScope 取（弃用 SubScreen 后，函数体顶部的 proportional 可能为 null）。
        val barBlock = pageScope.em(ProportionalSteps.BLOCK)
        val barSection = pageScope.em(ProportionalSteps.SECTION)
        val titleRowHeight = titleGap + barBlock
        val topBarHeight = topInset + titleRowHeight + barGap + HeaderBarTotalHeight + barGap

        val callbacks = object : MusicListCallbacksAdapter() {
            override fun onItemClick(musicInfo: MusicInfo, index: Int) {
                haptic.performClick()
                screenViewModel.onPlay(musicInfo)
            }
            override fun onMenuClick(musicInfo: MusicInfo) {
                val menuConfig = DialogViewModel.MusicDetailMenuConfig(
                    showAddToSpecificPlaylist = true,
                    showShare = true,
                    showViewDetail = true,
                    showPlayNext = true,
                    showRemoveFromCurrentPlaylist = false,
                    showDelete = false,
                )
                dialogViewModel.showMusicDetailDialog(musicInfo, menuConfig)
            }
            override fun onRemoveFromPlaylist(musicInfo: MusicInfo) {
                selectedPlaylistId?.let { pid -> screenViewModel.removeItemFromPlaylist(musicInfo.music.id, pid) }
            }
            override fun onRemove(musicInfo: MusicInfo) {
                selectedPlaylistId?.let { pid -> screenViewModel.removeItemFromPlaylist(musicInfo.music.id, pid) }
            }
            override fun onBatchAddToPlaylist(selectedIds: Set<Long>) {
                screenViewModel.onBatchAddToPlaylistRequested(selectedIds, userCustomPlaylists)
            }
            override fun onPinToTop(musicInfo: MusicInfo) {
                val ids = listOf(musicInfo.music.id) + playlist.map { it.music.id }.filter { it != musicInfo.music.id }
                selectedPlaylistId?.let { pid -> screenViewModel.reorderPlaylistItems(pid, ids) }
            }
        }
        val baseConfig = playlistPresetMusicListConfig(
            onOrderPlay = onOrderPlay,
            onShufflePlay = onShufflePlay,
            callbacks = callbacks,
            // 加歌按钮随控制栏上提到顶栏，列表内 header 不再渲染。
            headerTrailing = null,
        )
        val config = baseConfig.copy(
            // 控制栏与编辑工具栏都由本页顶栏渲染，列表自身不再渲染 header。
            header = HeaderConfig.None,
            edit = EditConfig(enabled = true, showToolbar = false),
            item = baseConfig.item.copy(
                fullOptions = baseConfig.item.fullOptions?.copy(showRemoveButton = true)
                    ?: FullItemOptions(showPinButton = true, showRemoveButton = true, showMenuButton = true),
            ),
            // 顶部内边距让出整条顶栏（封面区域已移除，列表直接是歌曲）。
            contentPadding = PaddingValues(
                top = topBarHeight,
                bottom = baseConfig.contentPadding.calculateBottomPadding(),
                start = baseConfig.contentPadding.calculateLeftPadding(LayoutDirection.Ltr),
                end = baseConfig.contentPadding.calculateRightPadding(LayoutDirection.Ltr),
            ),
        )
        // 顶栏控制栏内容（原 Simple header：排序 / 随机 / 加歌）
        val controlHeader = HeaderConfig.Simple(
            onOrderPlay = onOrderPlay,
            onShufflePlay = onShufflePlay,
            trailing = if (onAddSongsClick != null) {
                {
                    IconButton(
                        onClick = {
                            haptic.performClick()
                            onAddSongsClick()
                        },
                        modifier = Modifier.size(barBlock),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.plus),
                            contentDescription = stringResource(Res.string.add_songs_to_playlist),
                            modifier = Modifier.size(barSection),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            } else {
                null
            },
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                // 子页需自行补系统导航栏让位（原 SubScreen 基类职责，弃用后在本页补回）。
                .navigationBarsPadding(),
        ) {
            // ── 列表层：铺满整屏，靠 contentPadding.top 让出顶栏；歌曲项滚入栏下即离焦 ──
            MusicList(
                musicInfoList = playlist,
                config = config,
                listState = musicListState,
                modifier = Modifier.fillMaxSize(),
                isPlaying = isPlaying,
                state = listEditState,
                headerBlurHeight = topBarHeight,
            )

            // ── 顶栏（overlay 在列表之上）──
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
            ) {
                // 状态栏让位
                Spacer(Modifier.height(topInset))
                // 返回 + 歌单名（左对齐，与返回按钮留出更大间距）+ 编辑歌单信息
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = hPadding)
                        .padding(top = titleGap, bottom = barGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BackButton(onClick = { navController.removeLastOrNull() })
                    Text(
                        text = uiState.playlistName,
                        style = typo.display,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = titleGap + barGap, end = titleGap),
                    )
                    if (isCustomPlaylist && playlistMeta != null) {
                        FilledIconButton(
                            onClick = {
                                haptic.performClick()
                                editorViewModel.onEditRequested(playlistMeta)
                            },
                            modifier = Modifier.size(barBlock),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.gearshape),
                                contentDescription = stringResource(Res.string.edit_list),
                                modifier = Modifier.size(titleGap),
                            )
                        }
                    }
                }
                // 控制栏 ↔ 编辑工具栏（两者高度同为 48dp，切换不跳）
                if (listEditState.isEditMode) {
                    MusicListEditToolbar(
                        config = config.edit,
                        state = listEditState,
                        allIds = playlist.map { it.music.id }.toSet(),
                        callbacks = config.callbacks,
                        onExitEditMode = {
                            listEditState.exitEditMode()
                            config.callbacks.onExitEditMode()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    MusicListHeader(
                        config = controlHeader,
                        modifier = Modifier.fillMaxWidth(),
                        showEditButton = config.edit.enabled,
                        onEditClick = {
                            listEditState.enterEditMode()
                            config.callbacks.onEnterEditMode()
                        },
                        listCount = playlist.size,
                    )
                }
                Spacer(Modifier.height(barGap))
            }
        }
    }
}

private const val PLAYLIST_H_PADDING = 0.04f

/** 列表项离焦模糊半径（dp）。经验约束：不超过 item 行高。 */
private const val PLAYLIST_BLUR_RADIUS_DP = 12f
