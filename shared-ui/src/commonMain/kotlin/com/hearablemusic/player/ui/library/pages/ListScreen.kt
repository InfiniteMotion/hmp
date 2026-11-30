package com.hearablemusic.player.ui.library.pages

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Color.Companion.Transparent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import coil3.compose.AsyncImage
import com.hearablemusic.player.ui.common.components.Capsule
import com.hearablemusic.player.ui.common.components.HeaderBlurWindow
import com.hearablemusic.player.ui.common.components.SharedLabelIcon
import com.hearablemusic.player.ui.common.components.base.NewPlaylistButton
import com.hearablemusic.player.ui.common.design.colors.ColorTokens
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.design.typography.medium
import com.hearablemusic.player.ui.common.dialogs.CreatePlaylistDialog
import com.hearablemusic.player.ui.common.dialogs.MusicPickerDialog
import com.hearablemusic.player.ui.common.dialogs.viewmodel.DialogViewModel
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.LocalShellInsets
import com.hearablemusic.player.ui.common.layout.LocalWindowSizeInfo
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.layout.WindowWidthSizeClass
import com.hearablemusic.player.ui.common.navigation.Routes
import com.hearablemusic.player.ui.common.text.resolveForEffect
import com.hearablemusic.player.ui.common.util.LoadState
import com.hearablemusic.player.ui.common.util.LocalAppHazeState
import com.hearablemusic.player.ui.common.util.LocalHazeRenderSettings
import com.hearablemusic.player.ui.common.util.activityViewModel
import com.hearablemusic.player.ui.common.util.iconRes
import com.hearablemusic.player.ui.common.util.rememberHapticFeedback
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.add_songs_to_playlist_dialog
import com.hearablemusic.player.ui.generated.resources.banner_daily_B
import com.hearablemusic.player.ui.generated.resources.banner_daily_BB
import com.hearablemusic.player.ui.generated.resources.banner_daily_C
import com.hearablemusic.player.ui.generated.resources.banner_daily_CC
import com.hearablemusic.player.ui.generated.resources.banner_daily_D
import com.hearablemusic.player.ui.generated.resources.banner_daily_DD
import com.hearablemusic.player.ui.generated.resources.banner_daily_GG
import com.hearablemusic.player.ui.generated.resources.default_list
import com.hearablemusic.player.ui.generated.resources.explore
import com.hearablemusic.player.ui.generated.resources.heart_list
import com.hearablemusic.player.ui.generated.resources.history_list
import com.hearablemusic.player.ui.generated.resources.manage_playlists
import com.hearablemusic.player.ui.generated.resources.minutes_format
import com.hearablemusic.player.ui.generated.resources.more
import com.hearablemusic.player.ui.generated.resources.music_note_list
import com.hearablemusic.player.ui.generated.resources.play_count_display
import com.hearablemusic.player.ui.generated.resources.playlist_created
import com.hearablemusic.player.ui.generated.resources.songs_count
import com.hearablemusic.player.ui.generated.resources.suitable_for_now
import com.hearablemusic.player.ui.generated.resources.title_playlist
import com.hearablemusic.player.ui.generated.resources.user_custom_playlists
import com.hearablemusic.player.ui.library.pages.components.ListGroupName
import com.hearablemusic.player.ui.playlist.sortedForManagement
import com.hearablemusic.player.ui.playlist.viewmodel.PlaylistEditorEffect
import com.hearablemusic.player.ui.playlist.viewmodel.PlaylistEditorViewModel
import com.hearablemusic.player.ui.playlist.viewmodel.PlaylistViewModel
import com.hmp.domain.enum.LabelName
import com.hmp.domain.playlist.Playlist
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** HD 强调色板（统一定义在 ColorTokens）。 */
private val HDGreen = ColorTokens.HDGreen
private val HDBlue = ColorTokens.HDBlue
private val HDPurple = ColorTokens.HDPurple
private val HDOrange = ColorTokens.HDOrange

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListScreen(
    playlistViewModel: PlaylistViewModel = activityViewModel(),
    editorViewModel: PlaylistEditorViewModel = koinViewModel(),
    dialogViewModel: DialogViewModel = activityViewModel(),
    navController: NavBackStack<NavKey>,
) {
    val genreList by playlistViewModel.genrePlaylistName.collectAsState()
    val moodList by playlistViewModel.moodPlaylistName.collectAsState()
    val scenarioList by playlistViewModel.scenarioPlaylistName.collectAsState()
    val languageList by playlistViewModel.languagePlaylistName.collectAsState()
    val eraList by playlistViewModel.eraPlaylistName.collectAsState()
    val userCustomPlaylistsState by playlistViewModel.userCustomPlaylistsState.collectAsState()
    val userCustomPlaylists = (userCustomPlaylistsState as? LoadState.Success)?.data ?: emptyList()
    val editorState by editorViewModel.uiState.collectAsState()
    val playlistCreatedMessage = stringResource(Res.string.playlist_created)
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCard = proportional?.em(ProportionalSteps.CARD) ?: metrics.card
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHero = proportional?.em(ProportionalSteps.HERO) ?: metrics.hero
    val pRow = proportional?.em(ProportionalSteps.ROW) ?: metrics.row
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val haptic = rememberHapticFeedback()

    // 弹窗归屏：结果回到本屏处理（新建后跳进新歌单），不再把回调存进应用级 DialogViewModel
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
    val sizeClass = LocalWindowSizeInfo.current.widthSizeClass
    val isLandscape = LocalWindowSizeInfo.current.isLandscape
    val typo = LocalHmpTypo.current
    val contentHorizontalPadding = when (sizeClass) {
        WindowWidthSizeClass.Expanded -> pBlock
        WindowWidthSizeClass.Medium -> pSection
        WindowWidthSizeClass.Compact -> pCozy
    }

    // 与列表管理页共用同一套排序口径
    val sortedUserPlaylists = remember(userCustomPlaylists) {
        sortedForManagement(userCustomPlaylists)
    }

    // 系统歌单空封面时的默认图：靠 id 判定（歌单名可重名，id 唯一）。
    val currentId = playlistViewModel.currentPlaylistId
    val likedId = playlistViewModel.likedPlaylistId
    val recentId = playlistViewModel.recentPlaylistId
    fun defaultCoverFor(playlistId: Long): DrawableResource? = if (playlistId == currentId) {
        Res.drawable.default_list
    } else if (playlistId == likedId) {
        Res.drawable.heart_list
    } else if (playlistId == recentId) {
        Res.drawable.history_list
    } else {
        null
    }

    // 标签分组全空（只有默认+自建歌单）时，下方没有其它分组撑高度，
    // 第一行歌单改用多行网格铺满空间；否则保持原横向单行。
    val noTagGroups = scenarioList.isEmpty() && genreList.isEmpty() &&
        moodList.isEmpty() && languageList.isEmpty() && eraList.isEmpty()

    // 脱离 TabScreen：自绘 overlay 顶栏 + 列表铺满整屏，滚动时内容钻入栏下被离焦。
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val topInset = LocalShellInsets.current.topInset
    val headerGap = pCozy
    // 顶栏高度实测：display 字号的行高不等同于 em(BLOCK)，写死会裁字。
    var headerPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(density) { headerPx.toDp() }
    val headerHeightPx = headerPx.toFloat()
    val pageContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(pSection),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 用户自定义播放列表
            Column {
                ListGroupName(
                    bannerNameF = stringResource(Res.string.user_custom_playlists),
                    bannerNameS = stringResource(Res.string.banner_daily_GG),
                    themeColor = HDPurple,
                    trailing = {
                        TextButton(
                            onClick = {
                                haptic.performClick()
                                navController.add(Routes.Playlist.UserPlaylistManage)
                            },
                        ) {
                            Text(
                                text = stringResource(Res.string.manage_playlists),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                )
                if (noTagGroups) {
                    // 只有默认+自建歌单：下方无其它分组，用网格铺满空间。
                    // 竖屏 2 列 / 横屏 4 列：按列数分块，每行 Row 用 weight 均分 + aspectRatio 保正方形，
                    // 列数由结构保证（不依赖宽度测量，避免 LazyColumn 内约束传递问题）。
                    val columns = if (isLandscape) 4 else 2
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = contentHorizontalPadding),
                        verticalArrangement = Arrangement.spacedBy(pCozy),
                    ) {
                        sortedUserPlaylists.chunked(columns).forEach { rowPlaylists ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(pCozy),
                            ) {
                                rowPlaylists.forEach { playlist ->
                                    UserListCard(
                                        playlist = playlist,
                                        onClick = {
                                            haptic.performClick()
                                            navController.add(Routes.Playlist.CustomPlaylist(playlist.id))
                                        },
                                        defaultCover = defaultCoverFor(playlist.id),
                                        modifier = Modifier.weight(1f).aspectRatio(1f),
                                    )
                                }
                                // 末行不足列数时用空 weight 补齐，避免剩余卡片被拉宽。
                                repeat(columns - rowPlaylists.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = contentHorizontalPadding),
                        horizontalArrangement = Arrangement.spacedBy(pCozy),
                    ) {
                        items(sortedUserPlaylists, key = { it.id }) { playlist ->
                            UserListCard(
                                playlist = playlist,
                                onClick = {
                                    haptic.performClick()
                                    navController.add(Routes.Playlist.CustomPlaylist(playlist.id))
                                },
                                defaultCover = defaultCoverFor(playlist.id),
                                modifier = Modifier.size(pHero),
                            )
                        }
                    }
                }
            }

            // 适用场景 (Scenario) - 沉浸推荐
            LabelListGroup(
                data = scenarioList,
                bannerNameF = stringResource(Res.string.banner_daily_D),
                bannerNameS = stringResource(Res.string.banner_daily_DD),
                themeColor = HDGreen,
            ) { list ->
                val scenarioListState = rememberLazyListState()
                val scenarioFlingBehavior = rememberSnapFlingBehavior(lazyListState = scenarioListState)

                LazyRow(
                    state = scenarioListState,
                    flingBehavior = scenarioFlingBehavior,
                    contentPadding = PaddingValues(horizontal = contentHorizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(pCozy),
                ) {
                    items(list, key = { it.name }) { label ->
                        ScenarioCard(
                            label = label,
                            onClick = {
                                haptic.performClick()
                                navController.add(Routes.Playlist.Playlist(label.name))
                            },
                            sizeClass = sizeClass,
                        )
                    }
                }
            }

            // 风格流派 (Genre) - 横向画廊
            LabelListGroup(
                data = genreList,
                bannerNameF = stringResource(Res.string.banner_daily_B),
                bannerNameS = stringResource(Res.string.banner_daily_BB),
                themeColor = HDBlue,
            ) { list ->
                val genreListState = rememberLazyListState()
                val genreFlingBehavior = rememberSnapFlingBehavior(lazyListState = genreListState)

                LazyRow(
                    state = genreListState,
                    flingBehavior = genreFlingBehavior,
                    contentPadding = PaddingValues(horizontal = contentHorizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(pCozy),
                ) {
                    items(list, key = { it.name }) { label ->
                        GenreCard(
                            label = label,
                            onClick = {
                                haptic.performClick()
                                navController.add(Routes.Playlist.Playlist(label.name))
                            },
                        )
                    }
                }
            }

            // 音乐情绪 (Mood) - 网格探索
            LabelListGroup(
                data = moodList,
                bannerNameF = stringResource(Res.string.banner_daily_C),
                bannerNameS = stringResource(Res.string.banner_daily_CC),
                themeColor = HDOrange,
            ) { list ->
                Box(modifier = Modifier.height(pCard)) {
                    LazyHorizontalGrid(
                        rows = GridCells.Fixed(2),
                        contentPadding = PaddingValues(horizontal = contentHorizontalPadding),
                        horizontalArrangement = Arrangement.spacedBy(pCozy),
                        verticalArrangement = Arrangement.spacedBy(pCozy),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(list, key = { it.name }) { label ->
                            MoodCard(
                                label = label,
                                onClick = {
                                    haptic.performClick()
                                    navController.add(Routes.Playlist.Playlist(label.name))
                                },
                            )
                        }
                    }
                }
            }

            // 探索更多 (Language & Era) - 标签云
            LabelListGroup(
                data = languageList + eraList,
                bannerNameF = stringResource(Res.string.explore),
                bannerNameS = stringResource(Res.string.more),
                themeColor = HDPurple,
            ) { list ->
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(pCozy),
                    verticalArrangement = Arrangement.spacedBy(pCozy),
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = contentHorizontalPadding),
                ) {
                    list.forEach { label ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(pCozy))
                                .clickable {
                                    haptic.performClick()
                                    navController.add(Routes.Playlist.Playlist(label.name))
                                },
                        ) {
                            Capsule(
                                text = label.name,
                                style = typo.body.medium(),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(pRow))
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    clipRect(top = headerHeightPx) { this@drawWithContent.drawContent() }
                },
            contentPadding = PaddingValues(top = headerHeight, bottom = pRow),
            verticalArrangement = Arrangement.spacedBy(pSection),
        ) {
            item(key = "list-content") { pageContent() }
        }
        HeaderBlurWindow(
            mainState = listState,
            height = headerHeight,
            contentPadding = PaddingValues(top = headerHeight, bottom = pRow),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            item(key = "list-content") { pageContent() }
        }
        // 顶栏 overlay（标题 + 新建按钮）
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onSizeChanged { headerPx = it.height },
        ) {
            Spacer(Modifier.height(topInset))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = contentHorizontalPadding, vertical = headerGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.title_playlist),
                    style = typo.display,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.weight(1f))
                NewPlaylistButton(onClick = editorViewModel::onCreateRequested)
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

// ================== 局部组件定义 ==================

@Composable
fun <T> LabelListGroup(
    data: List<T>,
    bannerNameF: String,
    bannerNameS: String,
    themeColor: Color,
    content: @Composable (List<T>) -> Unit,
) {
    if (data.isNotEmpty()) {
        Column {
            ListGroupName(
                bannerNameF = bannerNameF,
                bannerNameS = bannerNameS,
                themeColor = themeColor,
            )
            content(data)
        }
    }
}

@Composable
private fun GenreCard(
    label: LabelName,
    onClick: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCard = proportional?.em(ProportionalSteps.CARD) ?: metrics.card
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pPanel = proportional?.em(ProportionalSteps.PANEL) ?: metrics.panel
    val typo = LocalHmpTypo.current
    Card(
        onClick = onClick,
        modifier = Modifier
            .width(pCard)
            .height(pPanel),
        shape = RoundedCornerShape(pCozy),
        elevation = CardDefaults.cardElevation(defaultElevation = pMicro),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 背景图
            SharedLabelIcon(
                iconRes = label.iconRes,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // 渐变遮罩
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Transparent,
                                Color.Black.copy(alpha = 0.7f),
                            ),
                        ),
                    ),
            )
            // 文字
            Text(
                text = label.name,
                style = typo.subtitle.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(pCozy),
            )
        }
    }
}

@Composable
private fun MoodCard(
    label: LabelName,
    onClick: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pPanel = proportional?.em(ProportionalSteps.PANEL) ?: metrics.panel
    val typo = LocalHmpTypo.current
    Card(
        onClick = onClick,
        modifier = Modifier.size(pPanel),
        shape = RoundedCornerShape(pCozy),
        elevation = CardDefaults.cardElevation(defaultElevation = pMicro),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            SharedLabelIcon(
                iconRes = label.iconRes,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // 渐变遮罩 + 标题（与 GenreCard 同款式；原先这里只有一个空 Box）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Transparent,
                                Color.Black.copy(alpha = 0.7f),
                            ),
                        ),
                    ),
            )
            Text(
                text = label.name,
                style = typo.subtitle.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(pCozy),
            )
        }
    }
}

@Composable
private fun ScenarioCard(
    label: LabelName,
    onClick: () -> Unit,
    sizeClass: WindowWidthSizeClass,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCard = proportional?.em(ProportionalSteps.CARD) ?: metrics.card
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHero = proportional?.em(ProportionalSteps.HERO) ?: metrics.hero
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val typo = LocalHmpTypo.current
    Card(
        onClick = onClick,
        modifier = Modifier
            .width(pHero)
            .height(pCard),
        shape = RoundedCornerShape(pCozy),
        elevation = CardDefaults.cardElevation(defaultElevation = pMicro),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            SharedLabelIcon(
                iconRes = label.iconRes,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Transparent,
                                Color.Black.copy(alpha = 0.4f),
                                Color.Black.copy(alpha = 0.8f),
                            ),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(pCozy),
            ) {
                Text(
                    text = label.name,
                    style = typo.subtitle.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
                Spacer(modifier = Modifier.height(pMicro))
                Text(
                    text = stringResource(Res.string.suitable_for_now),
                    style = typo.footnote,
                    color = Color.White.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
fun UserListCard(
    playlist: Playlist,
    onClick: () -> Unit,
    /** 系统歌单空封面时的默认图（当前 / 心动 / 最近）；普通歌单传 null 走图标占位。 */
    defaultCover: DrawableResource? = null,
    /** 尺寸由调用方决定：横向单行给固定 pHero，网格给 weight(1f)+aspectRatio(1f)。 */
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pPanel = proportional?.em(ProportionalSteps.PANEL) ?: metrics.panel
    val typo = LocalHmpTypo.current
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(pCozy),
        elevation = CardDefaults.cardElevation(defaultElevation = pMicro),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (playlist.coverUri != null && playlist.coverUri!!.isNotBlank()) {
                AsyncImage(
                    model = playlist.coverUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (defaultCover != null) {
                // 系统歌单空封面：用专属默认图（当前 / 心动 / 最近）。
                Image(
                    painter = painterResource(defaultCover),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                ),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.music_note_list),
                        contentDescription = null,
                        modifier = Modifier
                            .size(pPanel),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Transparent,
                                0.5f to Transparent,
                                1.0f to Color.Black.copy(alpha = 0.8f),
                            ),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(pCozy),
            ) {
                Text(
                    text = playlist.name,
                    style = typo.subtitle.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (playlist.songCount > 0 || playlist.playCount > 0 || playlist.totalDurationMs > 0) {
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
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = pMicro),
                        )
                    }
                }
            }
        }
    }
}
