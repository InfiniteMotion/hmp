package com.hearablemusic.player.ui.player.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Color.Companion.Transparent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.hearablemusic.player.ui.common.components.base.HMPCard
import com.hearablemusic.player.ui.common.design.metrics.HMPMetricTokens
import com.hearablemusic.player.ui.common.design.metrics.LayoutConstraints
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.design.typography.medium
import com.hearablemusic.player.ui.common.dialogs.viewmodel.DialogManagerViewModel
import com.hearablemusic.player.ui.common.dialogs.viewmodel.DialogViewModel
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.LocalWindowSizeInfo
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.layout.WindowWidthSizeClass
import com.hearablemusic.player.ui.common.navigation.Routes
import com.hearablemusic.player.ui.common.util.LoadState
import com.hearablemusic.player.ui.common.util.activityViewModel
import com.hearablemusic.player.ui.common.util.isRenderableExtra
import com.hearablemusic.player.ui.common.util.rememberHapticFeedback
import com.hearablemusic.player.ui.common.viewmodel.PaletteColors
import com.hearablemusic.player.ui.common.viewmodel.ThemeViewModel
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.agent_capsule_desc
import com.hearablemusic.player.ui.generated.resources.album_label
import com.hearablemusic.player.ui.generated.resources.artist_introduction
import com.hearablemusic.player.ui.generated.resources.artist_label
import com.hearablemusic.player.ui.generated.resources.backward_end_fill
import com.hearablemusic.player.ui.generated.resources.chevron_up_circle
import com.hearablemusic.player.ui.generated.resources.creative_background
import com.hearablemusic.player.ui.generated.resources.favorite
import com.hearablemusic.player.ui.generated.resources.forward_end_fill
import com.hearablemusic.player.ui.generated.resources.heart
import com.hearablemusic.player.ui.generated.resources.heart_fill
import com.hearablemusic.player.ui.generated.resources.identify_song
import com.hearablemusic.player.ui.generated.resources.labels
import com.hearablemusic.player.ui.generated.resources.liked_status
import com.hearablemusic.player.ui.generated.resources.lyrics
import com.hearablemusic.player.ui.generated.resources.more
import com.hearablemusic.player.ui.generated.resources.music_note_list
import com.hearablemusic.player.ui.generated.resources.music_title_placeholder
import com.hearablemusic.player.ui.generated.resources.next
import com.hearablemusic.player.ui.generated.resources.pause
import com.hearablemusic.player.ui.generated.resources.personal_stats
import com.hearablemusic.player.ui.generated.resources.play_fill
import com.hearablemusic.player.ui.generated.resources.play_pause
import com.hearablemusic.player.ui.generated.resources.playback_mode
import com.hearablemusic.player.ui.generated.resources.playlist
import com.hearablemusic.player.ui.generated.resources.playlist_count
import com.hearablemusic.player.ui.generated.resources.previous
import com.hearablemusic.player.ui.generated.resources.radio_card_idle
import com.hearablemusic.player.ui.generated.resources.recommendation_mode
import com.hearablemusic.player.ui.generated.resources.related_info
import com.hearablemusic.player.ui.generated.resources.repeat
import com.hearablemusic.player.ui.generated.resources.repeat_1
import com.hearablemusic.player.ui.generated.resources.scope
import com.hearablemusic.player.ui.generated.resources.shuffle
import com.hearablemusic.player.ui.generated.resources.skipped_count
import com.hearablemusic.player.ui.generated.resources.sleep_timer
import com.hearablemusic.player.ui.generated.resources.song_achievements
import com.hearablemusic.player.ui.generated.resources.song_description
import com.hearablemusic.player.ui.generated.resources.song_detail_tab_intro
import com.hearablemusic.player.ui.generated.resources.sort_play_count
import com.hearablemusic.player.ui.generated.resources.timer
import com.hearablemusic.player.ui.generated.resources.user_rating
import com.hearablemusic.player.ui.library.pages.components.AlbumCover
import com.hearablemusic.player.ui.library.pages.components.musiclist.CurrentPlayingConfig
import com.hearablemusic.player.ui.library.pages.components.musiclist.EditConfig
import com.hearablemusic.player.ui.library.pages.components.musiclist.FullItemOptions
import com.hearablemusic.player.ui.library.pages.components.musiclist.HeaderConfig
import com.hearablemusic.player.ui.library.pages.components.musiclist.ItemConfig
import com.hearablemusic.player.ui.library.pages.components.musiclist.ItemVariant
import com.hearablemusic.player.ui.library.pages.components.musiclist.MusicList
import com.hearablemusic.player.ui.library.pages.components.musiclist.MusicListCallbacksAdapter
import com.hearablemusic.player.ui.library.pages.components.musiclist.defaultMusicListConfig
import com.hearablemusic.player.ui.library.viewmodel.SongDetailData
import com.hearablemusic.player.ui.library.viewmodel.SongDetailViewModel
import com.hearablemusic.player.ui.player.components.DotPager
import com.hearablemusic.player.ui.player.components.RadioEntryCard
import com.hearablemusic.player.ui.player.viewmodel.LyricsPresentation
import com.hearablemusic.player.ui.player.viewmodel.PlayerCallbacks
import com.hearablemusic.player.ui.player.viewmodel.PlayerScreenViewModel
import com.hmp.domain.agent.runtime.sub.radio.RadioCardState
import com.hmp.domain.agent.runtime.sub.radio.RadioState
import com.hmp.domain.config.DisplayMode
import com.hmp.domain.config.LyricsAlignment
import com.hmp.domain.enum.PlaybackMode
import com.hmp.domain.music.Music
import com.hmp.domain.music.MusicInfo
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

// 格式化时间为 mm:ss（commonMain 无 String.format，用 padStart 等价实现）
fun formatTime(millis: Long): String {
    val totalSeconds = millis / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
}

@Composable
fun PlayerScreen(navController: NavBackStack<NavKey>) {
    // 常驻页（与四个 Tab 同级）：应用级 VM，出栈不销毁；勿改 koinViewModel()
    val playerScreenViewModel: PlayerScreenViewModel = activityViewModel()
    val themeViewModel: ThemeViewModel = activityViewModel()
    val dialogViewModel: DialogViewModel = activityViewModel()
    val onOpenChat: () -> Unit = { navController.add(Routes.Companion.Chat) }

    val density = LocalDensity.current
    val dismissThreshold = with(density) { LayoutConstraints.PanelHeightLarge.toPx() }
    val offsetY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = rememberHapticFeedback()
    val hazeState = rememberHazeState()

    // 7.5 P1：整屏状态由 PlayerScreenViewModel 聚合（播放/队列/歌词配置/电台入口卡）。
    // 例外（按 §5 白名单/生命周期加载登记）：palette 是全局主题投影；
    // songDetail 是按 musicId 的 LaunchedEffect 生命周期加载，仅信息页使用。
    val uiState by playerScreenViewModel.uiState.collectAsState()
    val radioUiState = uiState.radio
    val paletteColors by themeViewModel.paletteColors.collectAsState()

    // 2026-11-14：播放页电台入口不再静默失败，失败原因由 VM 的 effect 带出。
    val dialogManager = activityViewModel<DialogManagerViewModel>().dialogManager
    LaunchedEffect(playerScreenViewModel) {
        playerScreenViewModel.effect.collect { effect ->
            when (effect) {
                is PlayerScreenViewModel.Effect.RadioUnavailable -> dialogManager.showMessage(effect.reason)
            }
        }
    }

    val playerUiState = uiState.player
    val lyricsSettingsState = uiState.lyrics
    // 供 callbacks 使用的三项（其余字段在 SubScreen 内解构）
    val musicInfo = playerUiState.musicInfo
    val isPlaying = playerUiState.isPlaying
    val isLiked = playerUiState.isLiked

    val callbacks = object : PlayerCallbacks {
        override fun onSeek(position: Long) {
            playerScreenViewModel.onSeek(position)
        }
        override fun onPlayPause() {
            playerScreenViewModel.onPlayPause(isPlaying)
        }
        override fun onNext() {
            playerScreenViewModel.onNext()
        }
        override fun onPrevious() {
            playerScreenViewModel.onPrevious()
        }
        override fun onPlaybackModeChange() {
            playerScreenViewModel.onPlaybackModeChange()
        }
        override fun onFavorite() {
            musicInfo?.let { playerScreenViewModel.onFavorite(it, !isLiked) }
        }
        override fun onShowTimerDialog() {
            dialogViewModel.showTimerDialog()
        }
        override fun onHeartMode() {
            navController.add(Routes.Player.Lyrics)
        }
        override fun onArtistClick(artistName: String) {
            navController.add(Routes.Library.Artist(artistName))
        }
        override fun onClearPlaylist() {
            playerScreenViewModel.onClearPlaylist()
        }
        override fun onPlayItem(musicInfo: MusicInfo) {
            playerScreenViewModel.onPlayAt(musicInfo)
        }
        override fun onMoveToTop(musicInfo: MusicInfo) {
            playerScreenViewModel.onMoveToTop(musicInfo)
        }
        override fun onRemoveFromPlaylist(musicInfo: MusicInfo) {
            playerScreenViewModel.onRemoveFromPlaylist(musicInfo)
        }
        override fun onBackClick() {
            navController.removeLastOrNull()
        }
    }

    // 监听音乐变化并加载相关信息
    LaunchedEffect(musicInfo?.music?.id) {
        musicInfo?.music?.id?.let { id ->
            playerScreenViewModel.loadLikedStatus(id)
            playerScreenViewModel.loadMusicLabels(id)
            playerScreenViewModel.loadMusicLyrics(id)
        }
    }

    // 嵌套滚动处理
    val nestedScrollConnection = rememberPlayerScreenNestedScroll(
        dismissThreshold = dismissThreshold,
        offsetY = offsetY,
        scope = scope,
        haptic = { haptic.performLightClick() },
        onDismiss = {
            navController.removeLastOrNull()
            haptic.performGestureEnd()
        },
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            // 键盘快捷键（对齐旧桌面版行为；KMP API，Android 外接键盘同样生效）：
            // Space 播放/暂停、←/→ 上一首/下一首、L 心动模式（进歌词页）
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.Spacebar -> {
                            callbacks.onPlayPause()
                            true
                        }

                        Key.DirectionLeft -> {
                            callbacks.onPrevious()
                            true
                        }

                        Key.DirectionRight -> {
                            callbacks.onNext()
                            true
                        }

                        Key.L -> {
                            callbacks.onHeartMode()
                            true
                        }

                        else -> false
                    }
                } else {
                    false
                }
            }
            .offset { IntOffset(0, offsetY.value.toInt()) }
            .graphicsLayer {
                alpha = 1f - (offsetY.value / (2 * dismissThreshold)).coerceIn(0f, 1f)
            }
            .nestedScroll(nestedScrollConnection), // 添加嵌套滚动支持
    ) {
        val metrics = LocalHmpMetrics.current
        // 7.7 比例布局：scope 为空时逐项回退旧 token
        val proportional = LocalProportionalScope.current
        val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
        val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
        val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
        val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
        var playlistExpanded by remember { mutableStateOf(false) }

        // 解构状态以便在代码中使用（musicInfo / isPlaying / isLiked 复用外层变量）
        val currentPosition = playerUiState.currentPosition
        val duration = playerUiState.duration
        val playbackMode = playerUiState.playbackMode
        val remainingTime = playerUiState.remainingTime
        val lyricsPresentation = playerUiState.lyrics
        val playlist = playerUiState.playlist
        val currentIndex = playerUiState.currentIndex

        val lyricsOriginalTextSize = lyricsSettingsState.lyricsOriginalTextSize
        val lyricsTranslatedTextSize = lyricsSettingsState.lyricsTranslatedTextSize
        val lyricsCurrentTimeTextSize = lyricsSettingsState.lyricsCurrentTimeTextSize
        val lyricsLineSpacing = lyricsSettingsState.lyricsLineSpacing
        val lyricsDisplayMode = lyricsSettingsState.lyricsDisplayMode
        val lyricsAlignment = lyricsSettingsState.lyricsAlignment
        val lyricsKaraokeEnabled = lyricsSettingsState.lyricsKaraokeEnabled

        // key 隔离：与 SongDetailScreen 的实例分开，否则同 owner 下 loadSongDetail 会互相覆盖
        val songDetailViewModel: SongDetailViewModel = koinViewModel(key = "player-info")
        val songDetailState by songDetailViewModel.uiState.collectAsState()
        LaunchedEffect(musicInfo?.music?.id) {
            musicInfo?.music?.id?.let { songDetailViewModel.loadSongDetail(it) }
        }

        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
        ) {
            val sizeClass = LocalWindowSizeInfo.current.widthSizeClass
            val windowSizeInfo = LocalWindowSizeInfo.current
            val isPhoneLandscape = windowSizeInfo.isPhoneLandscape
            val isLandscape = windowSizeInfo.isLandscape
            val screenHeight = maxHeight
            val containerWidth = maxWidth
            val scrollState = rememberScrollState()
            val coverSize = when (sizeClass) {
                WindowWidthSizeClass.Compact -> minOf(containerWidth * 0.65f, LayoutConstraints.PanelMaxWidth)

                WindowWidthSizeClass.Medium, WindowWidthSizeClass.Expanded ->
                    minOf(containerWidth * 0.35f, LayoutConstraints.CoverMaxWidthWide.coerceAtMost(maxHeight * 0.5f))
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (hazeState != null) Modifier.hazeSource(state = hazeState) else Modifier),
            ) {
                if (isPhoneLandscape) {
                    // 手机横屏：左栏封面，右栏 tabs
                    var selectedTab by remember { mutableStateOf("controls") }
                    var isProgrammaticScroll by remember { mutableStateOf(false) }
                    Row(modifier = Modifier.fillMaxSize().displayCutoutPadding()) {
                        var dragOffset by remember { mutableFloatStateOf(0f) }
                        Box(
                            Modifier.weight(0.35f).fillMaxHeight()
                                .pointerInput(Unit) {
                                    detectHorizontalDragGestures(
                                        onDragEnd = {
                                            if (dragOffset > 100f) {
                                                callbacks.onPrevious()
                                            } else if (dragOffset < -100f) {
                                                callbacks.onNext()
                                            }
                                            dragOffset = 0f
                                        },
                                        onDragCancel = { dragOffset = 0f },
                                        onHorizontalDrag = { _, dragAmount -> dragOffset += dragAmount },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            AlbumCover(
                                musicInfo?.music?.albumArtUri,
                                minOf(containerWidth * 0.5f, LayoutConstraints.DialogMaxWidth),
                                HMPMetricTokens.Compact.cozy,
                                HMPMetricTokens.Compact.compact,
                                modifier = Modifier.graphicsLayer { translationX = dragOffset },
                            )
                        }
                        Column(Modifier.weight(0.65f).fillMaxHeight().padding(start = pCozy, end = pSection).padding(vertical = pCozy), horizontalAlignment = Alignment.CenterHorizontally) {
                            val tabs = listOf("controls", "lyrics", "info", "radio", "playlist")
                            val pagerState = rememberPagerState(initialPage = 0) { tabs.size }
                            LaunchedEffect(selectedTab) {
                                val idx = tabs.indexOf(selectedTab)
                                if (idx >= 0 && idx != pagerState.currentPage) {
                                    isProgrammaticScroll = true
                                    pagerState.animateScrollToPage(idx)
                                    isProgrammaticScroll = false
                                }
                            }
                            LaunchedEffect(pagerState.currentPage) {
                                if (!isProgrammaticScroll) selectedTab = tabs[pagerState.currentPage]
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                HorizontalPager(state = pagerState) { page ->
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        when (tabs[page]) {
                                            "controls" -> Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = pCozy), horizontalAlignment = Alignment.CenterHorizontally) {
                                                MusicInfo(musicInfo?.music, { callbacks.onArtistClick(it) }, centerAlign = true)
                                                Spacer(Modifier.height(pSection))
                                                SeekBar(currentPosition, duration) { callbacks.onSeek(it) }
                                                PlaybackControlsButtons(
                                                    isPlaying = isPlaying,
                                                    playbackMode = playbackMode,
                                                    isLike = isLiked,
                                                    remainingTime = remainingTime,
                                                    playlistExpanded = selectedTab == "playlist",
                                                    onPlayPause = {
                                                        haptic.performClick()
                                                        callbacks.onPlayPause()
                                                    },
                                                    onNext = {
                                                        haptic.performClick()
                                                        callbacks.onNext()
                                                    },
                                                    onPrevious = {
                                                        haptic.performClick()
                                                        callbacks.onPrevious()
                                                    },
                                                    onPlaybackModeChange = {
                                                        haptic.performContextClick()
                                                        callbacks.onPlaybackModeChange()
                                                    },
                                                    onFavorite = {
                                                        haptic.performConfirm()
                                                        callbacks.onFavorite()
                                                    },
                                                    onChatClick = onOpenChat,
                                                    onPlaylistToggle = { selectedTab = if (selectedTab == "playlist") "controls" else "playlist" },
                                                    onTimerClick = { callbacks.onShowTimerDialog() },
                                                    onHeartMode = {
                                                        haptic.performConfirm()
                                                        callbacks.onHeartMode()
                                                    },
                                                )
                                            }

                                            "playlist" -> PlaylistTabContent(playlist, currentIndex, onPlayItem = { callbacks.onPlayItem(it) }, onMoveToTop = { callbacks.onMoveToTop(it) }, onRemoveFromPlaylist = { callbacks.onRemoveFromPlaylist(it) }, onClearPlaylist = { callbacks.onClearPlaylist() })

                                            "info" -> SongDetailInfoTab(songDetailState.detail, musicInfo?.extra, musicInfo?.userInfo)

                                            "radio" -> if (musicInfo != null) {
                                                Box(Modifier.fillMaxSize().padding(horizontal = pCozy), contentAlignment = Alignment.Center) {
                                                    RadioEntryCard(
                                                        radioState = radioUiState.radioState,
                                                        radioCard = radioUiState.radioCard,
                                                        quotaExhausted = radioUiState.quotaExhausted,
                                                        onStartRadio = playerScreenViewModel::onStartRadio,
                                                        onStopRadio = playerScreenViewModel::onStopRadio,
                                                        onOpenConsole = playerScreenViewModel::onOpenConsole,
                                                    )
                                                }
                                            }

                                            else -> AdvancedLyrics(
                                                Modifier.fillMaxSize().padding(vertical = pCozy),
                                                lyricsPresentation,
                                                currentPosition,
                                                { callbacks.onSeek(it) },
                                                lyricsOriginalTextSize,
                                                lyricsTranslatedTextSize,
                                                lyricsCurrentTimeTextSize,
                                                lyricsLineSpacing,
                                                karaokeEnabled = lyricsKaraokeEnabled,
                                                isPlaying = isPlaying,
                                                paletteColors = paletteColors,
                                                displayMode = lyricsDisplayMode,
                                                alignment = lyricsAlignment,
                                            )
                                        }
                                    } // center Box
                                }
                            }
                        }
                    }
                } else if (isLandscape) {
                    // 平板横屏：左控制 + 右 3tab
                    var selectedTab by remember { mutableStateOf("lyrics") }
                    var isProgrammaticScroll by remember { mutableStateOf(false) }
                    Row(modifier = Modifier.fillMaxSize()) {
                        Column(Modifier.weight(0.4f).fillMaxHeight()) {
                            Spacer(Modifier.height(pBase))
                            PlayerHeader({ callbacks.onBackClick() })
                            Column(Modifier.weight(1f).padding(horizontal = pCozy).padding(top = pSection, bottom = pCompact), horizontalAlignment = Alignment.CenterHorizontally) {
                                MusicInfo(musicInfo?.music, { callbacks.onArtistClick(it) }, centerAlign = true)
                                Spacer(Modifier.height(pCozy))
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AlbumCover(musicInfo?.music?.albumArtUri, LayoutConstraints.PanelMaxWidth, pCozy, pCompact) }
                                Spacer(Modifier.height(pCozy))
                                SeekBar(currentPosition, duration) { callbacks.onSeek(it) }
                                PlaybackControlsButtons(
                                    isPlaying = isPlaying,
                                    playbackMode = playbackMode,
                                    isLike = isLiked,
                                    remainingTime = remainingTime,
                                    playlistExpanded = selectedTab == "playlist",
                                    onPlayPause = {
                                        haptic.performClick()
                                        callbacks.onPlayPause()
                                    },
                                    onNext = {
                                        haptic.performClick()
                                        callbacks.onNext()
                                    },
                                    onPrevious = {
                                        haptic.performClick()
                                        callbacks.onPrevious()
                                    },
                                    onPlaybackModeChange = {
                                        haptic.performContextClick()
                                        callbacks.onPlaybackModeChange()
                                    },
                                    onFavorite = {
                                        haptic.performConfirm()
                                        callbacks.onFavorite()
                                    },
                                    onChatClick = onOpenChat,
                                    onPlaylistToggle = { selectedTab = if (selectedTab == "playlist") "lyrics" else "playlist" },
                                    onTimerClick = { callbacks.onShowTimerDialog() },
                                    onHeartMode = {
                                        haptic.performConfirm()
                                        callbacks.onHeartMode()
                                    },
                                )
                                Spacer(Modifier.height(pCompact))
                            }
                        }
                        Box(Modifier.width(metrics.stroke.thin).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
                        Column(Modifier.weight(0.6f).fillMaxHeight().padding(start = pCozy, end = pSection).padding(vertical = pCozy), horizontalAlignment = Alignment.CenterHorizontally) {
                            val tabs = listOf("lyrics", "info", "radio", "playlist")
                            val pagerState = rememberPagerState(initialPage = 0) { tabs.size }
                            LaunchedEffect(selectedTab) {
                                val idx = tabs.indexOf(selectedTab)
                                if (idx >= 0 && idx != pagerState.currentPage) {
                                    isProgrammaticScroll = true
                                    pagerState.animateScrollToPage(idx)
                                    isProgrammaticScroll = false
                                }
                            }
                            LaunchedEffect(pagerState.currentPage) {
                                if (!isProgrammaticScroll) selectedTab = tabs[pagerState.currentPage]
                            }
                            Box(Modifier.weight(1f)) {
                                HorizontalPager(state = pagerState) { page ->
                                    when (tabs[page]) {
                                        "playlist" -> PlaylistTabContent(playlist, currentIndex, onPlayItem = { callbacks.onPlayItem(it) }, onMoveToTop = { callbacks.onMoveToTop(it) }, onRemoveFromPlaylist = { callbacks.onRemoveFromPlaylist(it) }, onClearPlaylist = { callbacks.onClearPlaylist() })

                                        "info" -> SongDetailInfoTab(songDetailState.detail, musicInfo?.extra, musicInfo?.userInfo)

                                        "radio" -> if (musicInfo != null) {
                                            Box(Modifier.fillMaxSize().padding(horizontal = pCozy), contentAlignment = Alignment.Center) {
                                                RadioEntryCard(
                                                    radioState = radioUiState.radioState,
                                                    radioCard = radioUiState.radioCard,
                                                    quotaExhausted = radioUiState.quotaExhausted,
                                                    onStartRadio = playerScreenViewModel::onStartRadio,
                                                    onStopRadio = playerScreenViewModel::onStopRadio,
                                                    onOpenConsole = playerScreenViewModel::onOpenConsole,
                                                )
                                            }
                                        }

                                        else -> AdvancedLyrics(
                                            Modifier.fillMaxSize().padding(vertical = pCozy),
                                            lyricsPresentation,
                                            currentPosition,
                                            { callbacks.onSeek(it) },
                                            lyricsOriginalTextSize,
                                            lyricsTranslatedTextSize,
                                            lyricsCurrentTimeTextSize,
                                            lyricsLineSpacing,
                                            karaokeEnabled = lyricsKaraokeEnabled,
                                            isPlaying = isPlaying,
                                            paletteColors = paletteColors,
                                            displayMode = lyricsDisplayMode,
                                            alignment = lyricsAlignment,
                                        )
                                    }
                                }
                                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = pCompact)) {
                                    PlayerTabBar(
                                        selectedTab,
                                        { selectedTab = it },
                                        tabs = listOf(
                                            "lyrics" to stringResource(Res.string.lyrics),
                                            "info" to stringResource(Res.string.song_detail_tab_intro),
                                            "radio" to stringResource(Res.string.radio_card_idle),
                                            "playlist" to stringResource(Res.string.playlist),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState),
                    ) {
                        // 播放器主界面容器：强制填满一屏高度
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(screenHeight),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = pCozy)
                                    .weight(1f), // 使顶部区域占据剩余空间
                            ) {
                                Spacer(modifier = Modifier.height(pCozy))
                                PlayerHeader({ callbacks.onBackClick() })
                                Spacer(modifier = Modifier.height(pSection))
                                MusicInfo(musicInfo?.music, { callbacks.onArtistClick(it) })
                                Spacer(modifier = Modifier.height(pCozy))
                                // 封面区域：使用 weight(1f) 实现弹性缩放
                                MusicInfoExtra(
                                    musicInfo = musicInfo,
                                    lyricsPresentation = lyricsPresentation,
                                    currentPosition = currentPosition,
                                    originalTextSize = lyricsOriginalTextSize,
                                    translatedTextSize = lyricsTranslatedTextSize,
                                    currentTimeTextSize = lyricsCurrentTimeTextSize,
                                    lineSpacing = lyricsLineSpacing,
                                    displayMode = lyricsDisplayMode,
                                    alignment = lyricsAlignment,
                                    karaokeEnabled = lyricsKaraokeEnabled,
                                    paletteColors = paletteColors,
                                    isPlaying = isPlaying,
                                    onSeek = { callbacks.onSeek(it) },
                                    onOpenConsole = playerScreenViewModel::onOpenConsole,
                                    radioState = radioUiState.radioState,
                                    radioCard = radioUiState.radioCard,
                                    radioQuotaExhausted = radioUiState.quotaExhausted,
                                    onStartRadio = playerScreenViewModel::onStartRadio,
                                    onStopRadio = playerScreenViewModel::onStopRadio,
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            Spacer(modifier = Modifier.height(pCozy))

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                SeekBar(
                                    currentPosition = currentPosition,
                                    duration = duration,
                                    onSeek = { callbacks.onSeek(it) },
                                )
                                // 播放控制按钮区
                                PlaybackControlsButtons(
                                    isPlaying = isPlaying,
                                    playbackMode = playbackMode,
                                    isLike = isLiked,
                                    remainingTime = remainingTime,
                                    playlistExpanded = playlistExpanded,
                                    onPlayPause = {
                                        haptic.performClick()
                                        callbacks.onPlayPause()
                                    },
                                    onNext = {
                                        haptic.performClick()
                                        callbacks.onNext()
                                    },
                                    onPrevious = {
                                        haptic.performClick()
                                        callbacks.onPrevious()
                                    },
                                    onPlaybackModeChange = {
                                        haptic.performContextClick()
                                        callbacks.onPlaybackModeChange()
                                    },
                                    onFavorite = {
                                        haptic.performConfirm()
                                        callbacks.onFavorite()
                                    },
                                    onChatClick = onOpenChat,
                                    onTimerClick = { callbacks.onShowTimerDialog() },
                                    onHeartMode = {
                                        haptic.performConfirm()
                                        callbacks.onHeartMode()
                                    },
                                    onPlaylistToggle = {
                                        playlistExpanded = !playlistExpanded
                                    },
                                )
                            }
                            Spacer(modifier = Modifier.height(pCozy))
                        }

                        // 播放列表区域：位于主界面下方
                        PlaylistArea(
                            expanded = playlistExpanded,
                            playlist = playlist,
                            currentIndex = currentIndex,
                            scrollState = scrollState,
                            onClearPlaylist = { callbacks.onClearPlaylist() },
                            onPlayItem = { callbacks.onPlayItem(it) },
                            onMoveToTop = { callbacks.onMoveToTop(it) },
                            onRemoveFromPlaylist = { callbacks.onRemoveFromPlaylist(it) },
                        )
                    }
                } // else
            }
        }
    }
}

// 歌曲标题、艺术家、专辑信息
@Composable
fun MusicInfo(
    music: Music?,
    onArtistClick: (String) -> Unit,
    centerAlign: Boolean = false,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val typo = LocalHmpTypo.current
    Column(
        horizontalAlignment = if (centerAlign) Alignment.CenterHorizontally else Alignment.Start,
        modifier = Modifier.padding(horizontal = pBlock),
    ) {
        val artistLabel = stringResource(Res.string.artist_label)
        Text(
            text = music?.title ?: stringResource(Res.string.music_title_placeholder),
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
            style = typo.display,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(pCompact))
        Text(
            text = music?.artist ?: artistLabel,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
            style = typo.subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clickable {
                onArtistClick(music?.artist ?: artistLabel)
            },
        )
        Spacer(modifier = Modifier.height(pMicro))
        Text(
            text = music?.album ?: stringResource(Res.string.album_label),
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
            style = typo.subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// 标签，专辑封面，歌词
@Composable
fun MusicInfoExtra(
    modifier: Modifier = Modifier,
    musicInfo: MusicInfo?,
    lyricsPresentation: LyricsPresentation?,
    currentPosition: Long,
    originalTextSize: Int = 14,
    translatedTextSize: Int = 14,
    currentTimeTextSize: Int = 16,
    lineSpacing: Int = 6,
    displayMode: DisplayMode = DisplayMode.DUAL,
    alignment: LyricsAlignment = LyricsAlignment.CENTER,
    karaokeEnabled: Boolean = true,
    paletteColors: PaletteColors? = null,
    isPlaying: Boolean = true,
    onSeek: (Long) -> Unit,
    onOpenConsole: () -> Unit,
    radioState: RadioState?,
    radioCard: RadioCardState,
    radioQuotaExhausted: Boolean,
    onStartRadio: () -> Unit,
    onStopRadio: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val contents = listOf<@Composable () -> Unit>(
        {
            Column(
                modifier = Modifier
                    .padding(pCozy)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(pCozy),
            ) {
                if (musicInfo?.extra != null) {
                    TechnicalInfoCard(musicInfo.extra)
                }
                musicInfo?.let {
                    RadioEntryCard(
                        radioState = radioState,
                        radioCard = radioCard,
                        quotaExhausted = radioQuotaExhausted,
                        onStartRadio = onStartRadio,
                        onStopRadio = onStopRadio,
                        onOpenConsole = onOpenConsole,
                    )
                }
            }
        },
        {
            AlbumCover(
                musicInfo?.music?.albumArtUri,
                LayoutConstraints.PanelHeight,
                pCozy,
                pCompact,
            )
        },
        {
            AdvancedLyrics(
                modifier = Modifier.padding(vertical = pCozy),
                lyricsPresentation = lyricsPresentation,
                currentPosition = currentPosition,
                onSeek = onSeek,
                originalTextSize = originalTextSize,
                translatedTextSize = translatedTextSize,
                currentTimeTextSize = currentTimeTextSize,
                lineSpacing = lineSpacing,
                karaokeEnabled = karaokeEnabled,
                paletteColors = paletteColors,
                isPlaying = isPlaying,
                displayMode = displayMode,
                alignment = alignment,
            )
        },
    )
    DotPager(
        modifier = modifier.fillMaxWidth(),
        pageContent = contents,
        initialPage = 1,
    )
}

// 音乐进度条和时间显示
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeekBar(
    currentPosition: Long,
    duration: Long,
    onSeek: (Long) -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val haptic = rememberHapticFeedback()
    val typo = LocalHmpTypo.current
    var sliderPosition by remember { mutableFloatStateOf(0f) }
    var isSeeking by remember { mutableStateOf(false) }

    // 监听位置变化
    LaunchedEffect(currentPosition, duration) {
        if (!isSeeking && duration > 0) {
            sliderPosition = currentPosition.toFloat() / duration
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = pSection),
    ) {
        Slider(
            value = sliderPosition,
            onValueChange = { newValue ->
                isSeeking = true // 用户开始拖动，设置为true
                haptic.performDragStart()
                sliderPosition = newValue
            },
            onValueChangeFinished = {
                haptic.performGestureEnd()
                val seekPosition = (sliderPosition * duration).toLong()
                onSeek(seekPosition)
                isSeeking = false // 拖动结束，设置为false
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(pCompact),
            enabled = true,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
            ),
            track = { sliderState ->
                SliderDefaults.Track(
                    sliderState = sliderState,
                    modifier = Modifier.height(pMicro),
                    thumbTrackGapSize = 0.dp,
                    trackInsideCornerSize = 0.dp,
                    drawStopIndicator = null,
                )
            },
            thumb = {
                Box(
                    modifier = Modifier
                        .size(pMicro)
                        .background(
                            color = Color.Transparent,
                        ),
                )
            },
        )
        Row(
            modifier = Modifier.fillMaxWidth()
                .padding(pCompact),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatTime(currentPosition),
                style = typo.footnote,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatTime(duration),
                style = typo.footnote,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// 播放控制按钮（上一首、播放/暂停、下一首 + 副行五键）
// 设计总纲 2.5 重排：副行 = 播放模式 · 收藏 · 对话 · 播放列表 · 更多；
// 心动模式与睡眠定时收入「更多」菜单（定时激活时菜单项显示倒计时、更多按钮带角标）
@Composable
fun PlaybackControlsButtons(
    isPlaying: Boolean,
    playbackMode: PlaybackMode,
    isLike: Boolean,
    remainingTime: Long?,
    playlistExpanded: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onPlaybackModeChange: () -> Unit,
    onFavorite: () -> Unit,
    onChatClick: () -> Unit,
    onPlaylistToggle: () -> Unit,
    onTimerClick: () -> Unit,
    onHeartMode: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pRow = proportional?.em(ProportionalSteps.ROW) ?: metrics.row
    val haptic = rememberHapticFeedback()
    var showMoreMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 播放控制按钮区域
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(
                onClick = onPrevious,
                modifier = Modifier.size(pRow),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.backward_end_fill),
                    tint = MaterialTheme.colorScheme.onSurface,
                    contentDescription = stringResource(Res.string.previous),
                )
            }

            IconButton(
                onClick = onPlayPause,
                modifier = Modifier.size(pRow),
            ) {
                Icon(
                    painter = painterResource(if (isPlaying) Res.drawable.pause else Res.drawable.play_fill),
                    tint = MaterialTheme.colorScheme.onSurface,
                    contentDescription = stringResource(Res.string.play_pause),
                )
            }

            IconButton(
                onClick = onNext,
                modifier = Modifier.size(pRow),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.forward_end_fill),
                    tint = MaterialTheme.colorScheme.onSurface,
                    contentDescription = stringResource(Res.string.next),
                )
            }
        }

        Spacer(modifier = Modifier.height(pCozy))

        // 副行五键：播放模式 · 收藏 · 对话 · 播放列表 · 更多
        Row(
            modifier = Modifier.fillMaxWidth()
                .padding(horizontal = pCozy),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPlaybackModeChange) {
                Icon(
                    painter = painterResource(
                        when (playbackMode) {
                            PlaybackMode.SHUFFLE -> Res.drawable.shuffle
                            PlaybackMode.REPEAT_ONE -> Res.drawable.repeat_1
                            PlaybackMode.SEQUENTIAL -> Res.drawable.repeat
                        },
                    ),
                    tint = MaterialTheme.colorScheme.onSurface,
                    contentDescription = stringResource(Res.string.playback_mode),
                )
            }

            // 收藏态由外部参数单源驱动（review 2026-08-28：移除本地乐观翻转双源真值，状态回传即时反映）
            IconButton(onClick = onFavorite) {
                Icon(
                    painter = painterResource(if (isLike) Res.drawable.heart_fill else Res.drawable.heart),
                    contentDescription = stringResource(Res.string.favorite),
                    tint = if (isLike) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }

            // 对话：直接进对话页（轻量浮层已移除）
            IconButton(
                onClick = {
                    haptic.performClick()
                    onChatClick()
                },
            ) {
                Icon(
                    painter = painterResource(Res.drawable.scope),
                    tint = MaterialTheme.colorScheme.onSurface,
                    contentDescription = stringResource(Res.string.agent_capsule_desc),
                )
            }

            // 播放列表按钮
            IconButton(
                onClick = {
                    haptic.performClick()
                    onPlaylistToggle()
                },
            ) {
                Icon(
                    tint = if (playlistExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    painter = painterResource(
                        if (playlistExpanded) Res.drawable.chevron_up_circle else Res.drawable.music_note_list,
                    ),
                    contentDescription = stringResource(Res.string.playlist),
                )
            }

            // 更多：心动模式 + 睡眠定时（定时激活时菜单项显示倒计时、按钮带角标）
            Box {
                IconButton(onClick = { showMoreMenu = true }) {
                    Icon(
                        painter = painterResource(Res.drawable.more),
                        tint = MaterialTheme.colorScheme.onSurface,
                        contentDescription = stringResource(Res.string.recommendation_mode),
                    )
                }
                if (remainingTime != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(pCompact)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.recommendation_mode)) },
                        onClick = {
                            showMoreMenu = false
                            onHeartMode()
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(Res.drawable.identify_song),
                                contentDescription = null,
                            )
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (remainingTime != null) {
                                    formatTime(remainingTime)
                                } else {
                                    stringResource(Res.string.sleep_timer)
                                },
                            )
                        },
                        onClick = {
                            showMoreMenu = false
                            onTimerClick()
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(Res.drawable.timer),
                                contentDescription = null,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistTabContent(
    playlist: List<MusicInfo>,
    currentIndex: Int,
    onPlayItem: (MusicInfo) -> Unit,
    onMoveToTop: (MusicInfo) -> Unit,
    onRemoveFromPlaylist: (MusicInfo) -> Unit,
    onClearPlaylist: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val haptic = rememberHapticFeedback()
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = pBlock, vertical = pCozy)) {
        HMPCard(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = Modifier,
        ) {
            if (playlist.isNotEmpty()) {
                val callbacks = object : MusicListCallbacksAdapter() {
                    override fun onItemClick(musicInfo: MusicInfo, index: Int) {
                        haptic.performClick()
                        onPlayItem(musicInfo)
                    }
                    override fun onRemoveFromPlaylist(musicInfo: MusicInfo) {
                        onRemoveFromPlaylist(musicInfo)
                    }
                }
                MusicList(musicInfoList = playlist, config = defaultMusicListConfig(callbacks).copy(header = HeaderConfig.None, item = ItemConfig(showIndex = true, variant = ItemVariant.Full, fullOptions = FullItemOptions(showPinButton = true, showRemoveButton = true, showMenuButton = false)), edit = EditConfig(enabled = false), currentPlaying = CurrentPlayingConfig(index = currentIndex, autoScrollToCurrent = true)), modifier = Modifier.fillMaxSize(), isPlaying = false)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SongDetailInfoTab(songDetailState: LoadState<SongDetailData>, musicExtra: com.hmp.domain.music.MusicExtra?, userInfo: com.hmp.domain.music.UserInfo?) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = pBlock, vertical = pCozy), verticalArrangement = Arrangement.spacedBy(pCozy)) {
        TechnicalInfoCard(extra = musicExtra, modifier = Modifier.fillMaxWidth())
        if (songDetailState is LoadState.Success) {
            val data = songDetailState.data
            // 富化文案直接读 MusicExtra：旧 DailyMusicInfo（已删除）的 6 个文本字段本就是同一批列，
            // 无需再经 getMusicExtraById 回查一次
            val background = musicExtra?.backgroundIntroduce?.takeIf { it.isRenderableExtra() }
            val description = musicExtra?.description?.takeIf { it.isRenderableExtra() }
            val singerIntroduce = musicExtra?.singerIntroduce?.takeIf { it.isRenderableExtra() }
            val rewards = musicExtra?.rewards?.takeIf { it.isRenderableExtra() }
            if (background != null || description != null || singerIntroduce != null || rewards != null) {
                InfoCard(stringResource(Res.string.related_info)) {
                    if (background != null) InfoRow(stringResource(Res.string.creative_background), background)
                    if (description != null) InfoRow(stringResource(Res.string.song_description), description)
                    if (singerIntroduce != null) InfoRow(stringResource(Res.string.artist_introduction), singerIntroduce)
                    if (rewards != null) InfoRow(stringResource(Res.string.song_achievements), rewards)
                }
            }
            if (userInfo != null) {
                InfoCard(title = stringResource(Res.string.personal_stats)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(pCompact)) {
                        StatCell(stringResource(Res.string.sort_play_count), (userInfo.playCount ?: 0).toString(), Modifier.weight(1f))
                        StatCell(stringResource(Res.string.skipped_count), (userInfo.skippedCount ?: 0).toString(), Modifier.weight(1f))
                        StatCell(stringResource(Res.string.playlist_count), (userInfo.inCustomPlaylistCount ?: 0).toString(), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(pCompact))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(pCompact)) {
                        StatCell(stringResource(Res.string.user_rating), (userInfo.userRating ?: 0).toString(), Modifier.weight(1f))
                        StatCell(stringResource(Res.string.liked_status), if (userInfo.liked) "♥" else "♡", Modifier.weight(1f))
                    }
                }
            }
            val validLabels = data.labels.filterNotNull().filter { it.label.name.isNotBlank() }
            if (validLabels.isNotEmpty()) {
                InfoCard(title = stringResource(Res.string.labels)) { FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(pCompact), verticalArrangement = Arrangement.spacedBy(pMicro)) { validLabels.forEach { label -> AssistChip(onClick = {}, label = { Text(label.label.name, style = typo.caption) }, border = null) } } }
            }
        } else if (songDetailState is LoadState.Loading) {
            Box(Modifier.fillMaxWidth().padding(pSection), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(pSection), strokeWidth = pHair) }
        }
    }
}

@Composable
private fun InfoCard(title: String, content: @Composable () -> Unit) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val typo = LocalHmpTypo.current
    HMPCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(pBase),
        contentPadding = Modifier.padding(pCozy),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(pCompact)) {
            Text(title, style = typo.body.medium(), color = MaterialTheme.colorScheme.onSurface)
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val typo = LocalHmpTypo.current
    Column {
        Text(label, style = typo.footnote.medium(), color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(pHair))
        Text(value, style = typo.footnote, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val typo = LocalHmpTypo.current
    Surface(modifier, shape = RoundedCornerShape(pCompact), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), tonalElevation = 0.dp) {
        Column(Modifier.padding(pCompact), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = typo.body.medium(), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(label, style = typo.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PlayerTabBar(
    selectedTab: String,
    onTabSelected: (String) -> Unit,
    tabs: List<Pair<String, String>> = listOf("lyrics" to stringResource(Res.string.lyrics), "info" to stringResource(Res.string.song_detail_tab_intro), "playlist" to stringResource(Res.string.playlist)),
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val haptic = rememberHapticFeedback()
    val typo = LocalHmpTypo.current
    Surface(shape = RoundedCornerShape(pCozy), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)) {
        Row(Modifier.padding(pMicro)) {
            tabs.forEach { (id, label) ->
                Box(
                    Modifier.clip(RoundedCornerShape(pCozy)).background(if (selectedTab == id) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color.Transparent).clickable {
                        haptic.performClick()
                        onTabSelected(id)
                    }.padding(horizontal = pCozy, vertical = pCompact),
                ) { Text(label, style = typo.footnote.medium(), color = if (selectedTab == id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
            }
        }
    }
}
