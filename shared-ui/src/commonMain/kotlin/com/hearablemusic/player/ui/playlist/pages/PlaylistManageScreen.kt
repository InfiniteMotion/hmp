package com.hearablemusic.player.ui.playlist.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import coil3.compose.AsyncImage
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.design.typography.medium
import com.hearablemusic.player.ui.common.dialogs.CreatePlaylistDialog
import com.hearablemusic.player.ui.common.dialogs.MusicPickerDialog
import com.hearablemusic.player.ui.common.dialogs.viewmodel.DialogViewModel
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.navigation.Routes
import com.hearablemusic.player.ui.common.pages.base.LocalSubScreenBottomInset
import com.hearablemusic.player.ui.common.pages.base.LocalSubScreenHeaderHeight
import com.hearablemusic.player.ui.common.pages.base.SubScreen
import com.hearablemusic.player.ui.common.pages.base.SubScreenHeaderBlur
import com.hearablemusic.player.ui.common.text.resolveForEffect
import com.hearablemusic.player.ui.common.util.LoadState
import com.hearablemusic.player.ui.common.util.LocalAppHazeState
import com.hearablemusic.player.ui.common.util.LocalHazeRenderSettings
import com.hearablemusic.player.ui.common.util.activityViewModel
import com.hearablemusic.player.ui.common.util.rememberHapticFeedback
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.add_songs_to_playlist_dialog
import com.hearablemusic.player.ui.generated.resources.cancel
import com.hearablemusic.player.ui.generated.resources.chevron_right
import com.hearablemusic.player.ui.generated.resources.delete_playlist
import com.hearablemusic.player.ui.generated.resources.delete_playlist_confirm
import com.hearablemusic.player.ui.generated.resources.edit_list
import com.hearablemusic.player.ui.generated.resources.gearshape
import com.hearablemusic.player.ui.generated.resources.ic_gallery_material_select_checkbox
import com.hearablemusic.player.ui.generated.resources.minutes_format
import com.hearablemusic.player.ui.generated.resources.music_note_list
import com.hearablemusic.player.ui.generated.resources.no_playlists_available
import com.hearablemusic.player.ui.generated.resources.ok
import com.hearablemusic.player.ui.generated.resources.pin_playlist
import com.hearablemusic.player.ui.generated.resources.play_count_display
import com.hearablemusic.player.ui.generated.resources.playlist_created
import com.hearablemusic.player.ui.generated.resources.playlist_name_hint
import com.hearablemusic.player.ui.generated.resources.plus
import com.hearablemusic.player.ui.generated.resources.rename_playlist
import com.hearablemusic.player.ui.generated.resources.songs_count
import com.hearablemusic.player.ui.generated.resources.star
import com.hearablemusic.player.ui.generated.resources.star_fill
import com.hearablemusic.player.ui.generated.resources.title_manage_user_playlists
import com.hearablemusic.player.ui.generated.resources.trash
import com.hearablemusic.player.ui.generated.resources.unpin_playlist
import com.hearablemusic.player.ui.playlist.manageablePlaylists
import com.hearablemusic.player.ui.playlist.playlistNameErrorText
import com.hearablemusic.player.ui.playlist.sortedForManagement
import com.hearablemusic.player.ui.playlist.viewmodel.PlaylistEditorEffect
import com.hearablemusic.player.ui.playlist.viewmodel.PlaylistEditorViewModel
import com.hearablemusic.player.ui.playlist.viewmodel.PlaylistManageViewModel
import com.hearablemusic.player.ui.playlist.viewmodel.PlaylistViewModel
import com.hmp.domain.playlist.Playlist
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun PlaylistManageScreen(
    // 屏级 VM：编辑模式与两组成对确认链只服务本屏，随 entry 销毁
    screenViewModel: PlaylistManageViewModel = koinViewModel(),
    // 跨屏数据 VM：自建歌单列表与系统歌单 id
    playlistViewModel: PlaylistViewModel = activityViewModel(),
    editorViewModel: PlaylistEditorViewModel = koinViewModel(),
    dialogViewModel: DialogViewModel = activityViewModel(),
    navController: NavBackStack<NavKey>,
) {
    val editorState by editorViewModel.uiState.collectAsState()
    val playlistCreatedMessage = stringResource(Res.string.playlist_created)
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pRow = proportional?.em(ProportionalSteps.ROW) ?: metrics.row
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section

    // 弹窗归屏：新建后跳到新歌单，结果不再经应用级 VM 的回调字段
    LaunchedEffect(Unit) {
        editorViewModel.effect.collect { effect ->
            when (effect) {
                is PlaylistEditorEffect.Saved -> {
                    dialogViewModel.showMessage(playlistCreatedMessage)
                    navController.add(Routes.Playlist.CustomPlaylist(effect.playlistId))
                }

                is PlaylistEditorEffect.Message -> dialogViewModel.showMessage(effect.text.resolveForEffect())
            }
        }
    }

    // 五态隐式状态机的唯一出口：编辑模式 / 待删 / 待改名 / 输入草稿 / 校验错误
    val uiState by screenViewModel.uiState.collectAsState()
    // 跨屏共享的自建歌单 / 系统歌单 id 是投影白名单
    val userCustomPlaylistsState by playlistViewModel.userCustomPlaylistsState.collectAsState()
    val systemPlaylistIds by playlistViewModel.systemPlaylistIds.collectAsState()
    // D3-17①（用户决议）：管理页只列用户自建歌单，三个系统歌单不出现 ——
    // 它们既不能删（UseCase 会拒），也不该改名（名字会与 Res.string.heart 脱钩，自愈只认 id）。
    val userCustomPlaylists = remember(userCustomPlaylistsState, systemPlaylistIds) {
        manageablePlaylists(
            (userCustomPlaylistsState as? LoadState.Success)?.data ?: emptyList(),
            systemPlaylistIds,
        )
    }
    val haptic = rememberHapticFeedback()

    val sortedList = remember(userCustomPlaylists) {
        sortedForManagement(userCustomPlaylists)
    }

    if (uiState.pendingDelete != null) {
        AlertDialog(
            onDismissRequest = screenViewModel::onDeleteDismissed,
            title = { Text(stringResource(Res.string.delete_playlist)) },
            text = { Text(stringResource(Res.string.delete_playlist_confirm)) },
            confirmButton = {
                TextButton(onClick = screenViewModel::onDeleteConfirmed) {
                    Text(stringResource(Res.string.delete_playlist), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = screenViewModel::onDeleteDismissed) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }

    if (uiState.pendingRename != null) {
        // 名称规则由 UseCase 强制（D3-05④），UI 只把错误码翻成文案；
        // 草稿、错误、待改名对象都在 UiState 里，dismiss 一次清干净。
        val renameError = uiState.renameError
        AlertDialog(
            onDismissRequest = screenViewModel::onRenameDismissed,
            title = { Text(stringResource(Res.string.rename_playlist)) },
            text = {
                OutlinedTextField(
                    value = uiState.renameValue,
                    onValueChange = screenViewModel::onRenameValueChange,
                    label = { Text(stringResource(Res.string.playlist_name_hint)) },
                    singleLine = true,
                    isError = renameError != null,
                    supportingText = renameError?.let { err ->
                        { Text(playlistNameErrorText(err), color = MaterialTheme.colorScheme.error) }
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = screenViewModel::onRenameConfirmed) {
                    Text(stringResource(Res.string.ok), color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = screenViewModel::onRenameDismissed) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }

    // 主列表与顶栏镜像共用同一份 item 定义与内边距，保证行高/间距逐像素一致。
    val listState = rememberLazyListState()
    val listContent: LazyListScope.() -> Unit = {
        items(sortedList, key = { it.id }) { playlist ->
            UserPlaylistRow(
                playlist = playlist,
                isEditMode = uiState.isEditMode,
                onClick = {
                    haptic.performClick()
                    navController.add(Routes.Playlist.CustomPlaylist(playlist.id))
                },
                onDelete = { screenViewModel.onDeleteRequested(playlist) },
                onRename = { screenViewModel.onRenameRequested(playlist) },
                onSetPinned = { pinned ->
                    haptic.performClick()
                    screenViewModel.onSetPinned(playlist.id, pinned)
                },
            )
        }
    }

    SubScreen(
        onBackClick = { navController.removeLastOrNull() },
        title = stringResource(Res.string.title_manage_user_playlists),
        trailingContent = {
            FilledIconButton(
                onClick = {
                    haptic.performClick()
                    screenViewModel.onToggleEditMode()
                },
                modifier = Modifier.size(pBlock),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(
                    painter = painterResource(if (uiState.isEditMode) Res.drawable.ic_gallery_material_select_checkbox else Res.drawable.gearshape),
                    contentDescription = stringResource(Res.string.edit_list),
                    modifier = Modifier.size(pCozy),
                )
            }
        },
        // 内容铺满：列表首项让位，滚动后条目钻入栏下，由顶栏镜像做失焦。
        contentOverlapsHeader = true,
        headerBlur = SubScreenHeaderBlur(
            state = listState,
            padding = { h ->
                PaddingValues(
                    top = h + pCompact,
                    bottom = pCompact + LocalSubScreenBottomInset.current,
                    start = pCozy,
                    end = pCozy,
                )
            },
            verticalArrangement = Arrangement.spacedBy(pMicro),
            content = listContent,
        ),
    ) {
        val headerHeight = LocalSubScreenHeaderHeight.current
        val density = LocalDensity.current
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            // 系统歌单不再列出后，只有系统歌单时这里会空 —— 给一句提示，别让页面看起来像坏了
            if (sortedList.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(Res.string.no_playlists_available),
                        style = LocalHmpTypo.current.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    // 顶栏区域不画清晰内容：该区域由模糊镜像替代（否则半透明的雾会透出下面的清晰字）。
                    .drawWithContent {
                        clipRect(top = with(density) { headerHeight.toPx() }) {
                            this@drawWithContent.drawContent()
                        }
                    },
                contentPadding = PaddingValues(
                    top = headerHeight + pCompact,
                    bottom = pCompact + LocalSubScreenBottomInset.current,
                    start = pCozy,
                    end = pCozy,
                ),
                verticalArrangement = Arrangement.spacedBy(pMicro),
                content = listContent,
            )

            FilledIconButton(
                onClick = {
                    haptic.performClick()
                    editorViewModel.onCreateRequested()
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = pRow)
                    .size(pBar),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.plus),
                    contentDescription = stringResource(Res.string.edit_list),
                    modifier = Modifier.size(pSection),
                )
            }
        }
    }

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
    editorState.musicPicker?.let { picker ->
        MusicPickerDialog(
            allMusic = picker.allMusic,
            selectedIds = picker.selectedIds,
            title = stringResource(Res.string.add_songs_to_playlist_dialog),
            onConfirm = editorViewModel::onSongsPicked,
            onDismiss = editorViewModel::onMusicPickerDismissed,
            hazeState = LocalAppHazeState.current,
            hazeRenderSettings = LocalHazeRenderSettings.current,
        )
    }
}

@Composable
private fun UserPlaylistRow(
    playlist: Playlist,
    isEditMode: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onSetPinned: (Boolean) -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    val haptic = rememberHapticFeedback()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(pBase))
            .clickable(onClick = onClick)
            .padding(vertical = pCompact, horizontal = pMicro),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(pCozy),
    ) {
        Box(
            modifier = Modifier
                .size(pBar)
                .clip(RoundedCornerShape(pCompact)),
        ) {
            if (playlist.coverUri != null && playlist.coverUri!!.isNotBlank()) {
                AsyncImage(
                    model = playlist.coverUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.music_note_list),
                        contentDescription = null,
                        modifier = Modifier.size(pBlock),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = typo.subtitle,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (playlist.songCount > 0 || playlist.totalDurationMs > 0 || playlist.playCount > 0) {
                val parts = mutableListOf<String>()
                if (playlist.songCount > 0) {
                    parts.add(stringResource(Res.string.songs_count, playlist.songCount))
                }
                if (playlist.totalDurationMs > 0) {
                    val minutes = (playlist.totalDurationMs / 1000 / 60).toInt()
                    parts.add(stringResource(Res.string.minutes_format, minutes))
                }
                if (playlist.playCount > 0 && parts.size < 2) {
                    parts.add(stringResource(Res.string.play_count_display, playlist.playCount))
                }
                if (parts.isNotEmpty()) {
                    Text(
                        text = parts.take(2).joinToString(" · "),
                        style = typo.footnote,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = pHair),
                    )
                }
            }
        }
        if (!isEditMode) {
            Icon(
                painter = painterResource(Res.drawable.chevron_right),
                contentDescription = null,
                modifier = Modifier.size(pCozy),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(pMicro)) {
                IconButton(
                    onClick = {
                        haptic.performClick()
                        onSetPinned(!playlist.isPinned)
                    },
                ) {
                    Icon(
                        painter = painterResource(
                            if (playlist.isPinned) Res.drawable.star_fill else Res.drawable.star,
                        ),
                        contentDescription = stringResource(
                            if (playlist.isPinned) Res.string.unpin_playlist else Res.string.pin_playlist,
                        ),
                        modifier = Modifier.size(pSection),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                TextButton(onClick = {
                    haptic.performClick()
                    onRename()
                }) {
                    Text(stringResource(Res.string.rename_playlist), style = typo.footnote.medium())
                }
                IconButton(
                    onClick = {
                        haptic.performClick()
                        onDelete()
                    },
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.trash),
                        contentDescription = stringResource(Res.string.delete_playlist),
                        modifier = Modifier.size(pSection),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}
