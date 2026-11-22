package com.hearablemusic.player.ui.library.pages

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.hearablemusic.player.ui.common.components.SegmentedControl
import com.hearablemusic.player.ui.common.components.SegmentedOption
import com.hearablemusic.player.ui.common.components.base.TitleWidget
import com.hearablemusic.player.ui.common.design.metrics.LayoutConstraints
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.LocalWindowSizeInfo
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.navigation.Routes
import com.hearablemusic.player.ui.common.pages.base.SubScreen
import com.hearablemusic.player.ui.common.util.LoadState
import com.hearablemusic.player.ui.common.util.commonFormat
import com.hearablemusic.player.ui.common.util.formatEpochMillis
import com.hearablemusic.player.ui.common.util.isRenderableExtra
import com.hearablemusic.player.ui.common.util.nowEpochMillis
import com.hearablemusic.player.ui.common.util.rememberHapticFeedback
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.artist_introduction
import com.hearablemusic.player.ui.generated.resources.completed
import com.hearablemusic.player.ui.generated.resources.creative_background
import com.hearablemusic.player.ui.generated.resources.duration
import com.hearablemusic.player.ui.generated.resources.edit_music_tags
import com.hearablemusic.player.ui.generated.resources.incomplete
import com.hearablemusic.player.ui.generated.resources.just_now
import com.hearablemusic.player.ui.generated.resources.labels
import com.hearablemusic.player.ui.generated.resources.last_played
import com.hearablemusic.player.ui.generated.resources.liked_no
import com.hearablemusic.player.ui.generated.resources.liked_status
import com.hearablemusic.player.ui.generated.resources.liked_yes
import com.hearablemusic.player.ui.generated.resources.loading
import com.hearablemusic.player.ui.generated.resources.lyrics
import com.hearablemusic.player.ui.generated.resources.never
import com.hearablemusic.player.ui.generated.resources.personal_stats
import com.hearablemusic.player.ui.generated.resources.playlist_count
import com.hearablemusic.player.ui.generated.resources.popular_lyrics
import com.hearablemusic.player.ui.generated.resources.recent_history
import com.hearablemusic.player.ui.generated.resources.rename
import com.hearablemusic.player.ui.generated.resources.retry
import com.hearablemusic.player.ui.generated.resources.similar_music
import com.hearablemusic.player.ui.generated.resources.skipped_count
import com.hearablemusic.player.ui.generated.resources.song_achievements
import com.hearablemusic.player.ui.generated.resources.song_description
import com.hearablemusic.player.ui.generated.resources.song_detail_empty
import com.hearablemusic.player.ui.generated.resources.song_detail_tab_intro
import com.hearablemusic.player.ui.generated.resources.song_detail_tab_lyrics
import com.hearablemusic.player.ui.generated.resources.song_detail_tab_user
import com.hearablemusic.player.ui.generated.resources.sort_play_count
import com.hearablemusic.player.ui.generated.resources.title_song_detail
import com.hearablemusic.player.ui.generated.resources.user_rating
import com.hearablemusic.player.ui.library.pages.components.AlbumCover
import com.hearablemusic.player.ui.library.viewmodel.SongDetailSection
import com.hearablemusic.player.ui.library.viewmodel.SongDetailViewModel
import com.hearablemusic.player.ui.player.pages.TechnicalInfoCard
import com.hmp.domain.music.MusicExtra
import com.hmp.domain.music.MusicInfo
import com.hmp.domain.music.MusicLabel
import com.hmp.domain.setting.model.PlaybackHistory
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SongDetailScreen(
    navController: NavBackStack<NavKey>,
    musicId: Long,
    viewModel: SongDetailViewModel = koinViewModel(),
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCard = proportional?.em(ProportionalSteps.CARD) ?: metrics.card
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    // 手动调用 loadSongDetail 方法，传入 musicId
    // 同时监听返回栈变化：从标签编辑页返回后重新加载，展示最新标签
    LaunchedEffect(musicId, navController.size) {
        viewModel.loadSongDetail(musicId)
    }
    val uiState by viewModel.uiState.collectAsState()
    val haptic = rememberHapticFeedback()

    val title = when (val state = uiState.detail) {
        is LoadState.Success -> state.data.musicInfo.music.title
        else -> stringResource(Res.string.title_song_detail)
    }

    SubScreen(
        onBackClick = { navController.removeLastOrNull() },
        title = title,
        trailingContent = {
            if (uiState.detail is LoadState.Success) {
                FilledIconButton(
                    onClick = {
                        haptic.performClick()
                        navController.add(Routes.Library.EditMusicTags(musicId))
                    },
                    modifier = Modifier.size(pBlock),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.rename),
                        contentDescription = stringResource(Res.string.edit_music_tags),
                        modifier = Modifier.size(pSection),
                    )
                }
            }
        },
    ) {
        val isLandscape = LocalWindowSizeInfo.current.isLandscape
        val typo = LocalHmpTypo.current
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .fillMaxWidth()
                .padding(horizontal = pBlock, vertical = pCozy),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (val state = uiState.detail) {
                is LoadState.Loading, LoadState.Idle -> {
                    SongDetailLoading()
                }

                is LoadState.Success -> {
                    val data = state.data
                    if (isLandscape) {
                        val music = data.musicInfo.music
                        val userInfo = data.musicInfo.userInfo
                        val extra = data.musicInfo.extra
                        val validLabels = data.labels.filterNotNull().filter { it.label.name.isNotBlank() }

                        SongDetailExpanded(
                            onOpenPlayer = {
                                haptic.performClick()
                                navController.add(Routes.Player.Player)
                            },
                            artist = music.artist,
                            album = music.album,
                            albumArtUri = music.albumArtUri,
                            musicExtra = extra,
                            userInfo = userInfo,
                            playbackHistory = data.playbackHistory,
                            validLabels = validLabels,
                        )
                    } else {
                        SongDetailPoster(
                            artist = data.musicInfo.music.artist,
                            album = data.musicInfo.music.album,
                            albumArtUri = data.musicInfo.music.albumArtUri,
                            musicExtra = data.musicInfo.extra,
                            onOpenPlayer = {
                                haptic.performClick()
                                navController.add(Routes.Player.Player)
                            },
                        )
                        SongDetailInfo(
                            musicInfo = data.musicInfo,
                            labels = data.labels,
                            playbackHistory = data.playbackHistory,
                            selectedSection = uiState.selectedSection,
                            onSectionSelected = viewModel::onSectionSelected,
                        )
                    }
                    Spacer(modifier = Modifier.height(pSection))
                }

                is LoadState.Error -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth().height(pCard),
                    ) {
                        Text(
                            text = state.message,
                            style = typo.body,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(modifier = Modifier.height(pCozy))
                        Button(onClick = { viewModel.onRetry() }) {
                            Text(stringResource(Res.string.retry))
                        }
                    }
                }

                else -> {}
            }
        }
    }
}

@Composable
private fun SongDetailPoster(
    artist: String,
    album: String,
    albumArtUri: String?,
    musicExtra: MusicExtra?,
    onOpenPlayer: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHero = proportional?.em(ProportionalSteps.HERO) ?: metrics.hero
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(pSection),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(pCozy),
    ) {
        Box(
            modifier = Modifier
                .clickable(onClick = onOpenPlayer),
        ) {
            AlbumCover(
                albumArtUri,
                pHero,
                corner = pSection,
                shadow = LayoutConstraints.ShadowElevation,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = artist,
                style = typo.subtitle,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.86f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(pMicro))
            Text(
                text = album,
                style = typo.body,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TechnicalInfoCard(extra = musicExtra)
    }
}

@Composable
private fun SongDetailExpanded(
    onOpenPlayer: () -> Unit,
    artist: String,
    album: String,
    albumArtUri: String?,
    musicExtra: MusicExtra?,
    userInfo: com.hmp.domain.music.UserInfo?,
    playbackHistory: List<PlaybackHistory>,
    validLabels: List<MusicLabel>,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pHero = proportional?.em(ProportionalSteps.HERO) ?: metrics.hero
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(pSection),
    ) {
        // 左栏：封面 + 技术信息 + 个人统计 + 标签 + 最近播放
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(pSection),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(pBase),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(pSection))
                        .clickable(onClick = onOpenPlayer),
                ) {
                    AlbumCover(albumArtUri, pHero, corner = pSection, shadow = LayoutConstraints.ShadowElevation)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = artist,
                        style = typo.subtitle,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.86f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(pMicro))
                    Text(
                        text = album,
                        style = typo.body,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TechnicalInfoCard(extra = musicExtra)
            }

            TitleWidget(title = stringResource(Res.string.personal_stats)) {
                Column(verticalArrangement = Arrangement.spacedBy(pCompact)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(pCompact),
                    ) {
                        StatItem(stringResource(Res.string.sort_play_count), (userInfo?.playCount ?: 0).toString(), Modifier.weight(1f))
                        StatItem(stringResource(Res.string.skipped_count), (userInfo?.skippedCount ?: 0).toString(), Modifier.weight(1f))
                        StatItem(stringResource(Res.string.playlist_count), (userInfo?.inCustomPlaylistCount ?: 0).toString(), Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(pCompact),
                    ) {
                        StatItem(stringResource(Res.string.user_rating), (userInfo?.userRating ?: 0).toString(), Modifier.weight(1f))
                        StatItem(stringResource(Res.string.last_played), formatLastPlayed(userInfo?.lastPlayed), Modifier.weight(1f))
                        StatItem(
                            stringResource(Res.string.liked_status),
                            userInfo?.liked?.let { if (it) stringResource(Res.string.liked_yes) else stringResource(Res.string.liked_no) } ?: stringResource(Res.string.liked_no),
                            Modifier.weight(1f),
                        )
                    }
                }
            }

            if (validLabels.isNotEmpty()) {
                TitleWidget(title = stringResource(Res.string.labels)) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(pCompact),
                        verticalArrangement = Arrangement.spacedBy(pMicro),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        validLabels.forEach { label ->
                            AssistChip(onClick = { }, label = { Text(label.label.name) }, border = null)
                        }
                    }
                }
            }

            if (playbackHistory.isNotEmpty()) {
                TitleWidget(title = stringResource(Res.string.recent_history)) {
                    Column(verticalArrangement = Arrangement.spacedBy(pCompact)) {
                        playbackHistory.forEach { history ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(pBase),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            ) {
                                Column(modifier = Modifier.padding(pCompact)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${stringResource(Res.string.duration)}: ${formatDuration(history.playDuration)}", style = typo.footnote, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        history.source?.let { Text(it, style = typo.footnote, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                    }
                                    Spacer(modifier = Modifier.height(pMicro))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(formatTimestamp(history.playedAt), style = typo.footnote, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            if (history.isCompleted) stringResource(Res.string.completed) else stringResource(Res.string.incomplete),
                                            style = typo.caption,
                                            color = if (history.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                TitleWidget(title = stringResource(Res.string.recent_history)) {
                    Text(stringResource(Res.string.song_detail_empty), style = typo.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // 中栏：完整歌词
        Column(Modifier.weight(1f)) {
            val lyricsFull = (musicExtra?.lyrics ?: "None Full Lyrics")
                .replace(Regex("\\[.*?]"), "")
                .lines()
                .filter { it.isNotBlank() }
                .joinToString("\n")
                .trim()

            if (lyricsFull.isNotBlank() && lyricsFull != "None Full Lyrics") {
                TitleWidget(title = stringResource(Res.string.lyrics)) {
                    Text(
                        text = lyricsFull,
                        style = typo.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = typo.body.lineHeight * 1.2,
                    )
                }
            }
        }
        // 右栏：歌曲介绍 + 精选歌词
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(pSection),
        ) {
            if (musicExtra == null) return@Column

            // 富化文案直接读 MusicExtra：旧 DailyMusicInfo（已删除）的 6 个文本字段本就是同一批列
            // （lyric 在该表上叫 popLyric），无需再经 getMusicExtraById 回查一次
            val background = musicExtra.backgroundIntroduce?.takeIf { it.isRenderableExtra() }
            val description = musicExtra.description?.takeIf { it.isRenderableExtra() }
            val singerIntroduce = musicExtra.singerIntroduce?.takeIf { it.isRenderableExtra() }
            val rewards = musicExtra.rewards?.takeIf { it.isRenderableExtra() }
            val relevantMusic = musicExtra.relevantMusic?.takeIf { it.isRenderableExtra() }
            val popLyric = musicExtra.popLyric?.takeIf { it.isRenderableExtra() }

            val hasIntroContent = background != null || description != null || singerIntroduce != null || rewards != null

            if (hasIntroContent) {
                TitleWidget(title = stringResource(Res.string.song_description)) {
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(pBase)) {
                        if (background != null) {
                            Text(background, style = typo.body, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = typo.body.lineHeight * 1.2)
                            Spacer(modifier = Modifier.height(pCompact))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        }
                        if (description != null) {
                            Text(description, style = typo.body, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = typo.body.lineHeight * 1.2)
                            Spacer(modifier = Modifier.height(pCompact))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        }
                        if (singerIntroduce != null) {
                            Text(singerIntroduce, style = typo.body, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = typo.body.lineHeight * 1.2)
                            Spacer(modifier = Modifier.height(pCompact))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        }
                        if (rewards != null) {
                            Text(rewards, style = typo.body, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = typo.body.lineHeight * 1.2)
                        }
                    }
                }
            }
            if (relevantMusic != null) {
                TitleWidget(title = stringResource(Res.string.similar_music)) {
                    Text(relevantMusic, style = typo.body, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = typo.body.lineHeight * 1.2)
                }
            }
            if (popLyric != null) {
                TitleWidget(title = stringResource(Res.string.popular_lyrics)) {
                    Text(popLyric, style = typo.body, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = typo.body.lineHeight * 1.2)
                }
            }
        }
    }
}

private fun formatTimestamp(timestamp: Long): String = formatEpochMillis(timestamp, "yyyy-MM-dd HH:mm")

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return commonFormat("%02d:%02d", minutes, seconds)
}

@Composable
private fun formatLastPlayed(timestamp: Long?): String {
    if (timestamp == null || timestamp == 0L) return stringResource(Res.string.never)
    val now = nowEpochMillis()
    val diff = now - timestamp

    return when {
        diff < 60000L -> stringResource(Res.string.just_now)

        diff < 3600000L -> "${diff / 60000L}m ago"

        diff < 86400000L -> "${diff / 3600000L}h ago"

        diff < 604800000L -> "${diff / 86400000L}d ago"

        else -> {
            formatEpochMillis(timestamp, "MM-dd")
        }
    }
}

@Composable
private fun SongDetailLoading() {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pHero = proportional?.em(ProportionalSteps.HERO) ?: metrics.hero
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(pHero),
        shape = RoundedCornerShape(pSection),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.38f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(pBase),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(pSection),
                    strokeWidth = pHair,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(Res.string.loading),
                    style = typo.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun StatItem(label: String, value: String, modifier: Modifier = Modifier) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val typo = LocalHmpTypo.current
    Card(
        modifier = modifier.aspectRatio(1f),
        shape = RoundedCornerShape(pCozy),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
        ),
        border = BorderStroke(metrics.stroke.thin, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pCompact),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(pMicro, Alignment.CenterVertically),
        ) {
            Text(
                text = label,
                style = typo.caption,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(pBase))
            Text(
                text = value,
                style = typo.subtitle.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SongDetailInfo(
    musicInfo: MusicInfo,
    labels: List<MusicLabel?> = emptyList(),
    playbackHistory: List<PlaybackHistory> = emptyList(),
    selectedSection: String,
    onSectionSelected: (String) -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val typo = LocalHmpTypo.current
    val haptic = rememberHapticFeedback()

    // 富化文案直接读 MusicExtra：旧 DailyMusicInfo（已删除）的 6 个文本字段本就是同一批列
    // （lyric 在该表上叫 popLyric），无需再经 getMusicExtraById 回查一次
    val musicExtra = musicInfo.extra
    val background = musicExtra?.backgroundIntroduce?.takeIf { it.isRenderableExtra() }
    val description = musicExtra?.description?.takeIf { it.isRenderableExtra() }
    val singerIntroduce = musicExtra?.singerIntroduce?.takeIf { it.isRenderableExtra() }
    val rewards = musicExtra?.rewards?.takeIf { it.isRenderableExtra() }
    val relevantMusic = musicExtra?.relevantMusic?.takeIf { it.isRenderableExtra() }
    val popLyric = musicExtra?.popLyric?.takeIf { it.isRenderableExtra() }

    Column(modifier = Modifier.fillMaxWidth()) {
        SegmentedControl(
            modifier = Modifier.fillMaxWidth(),
            options = listOf(
                SegmentedOption(SongDetailSection.USER, stringResource(Res.string.song_detail_tab_user)),
                SegmentedOption(SongDetailSection.INTRO, stringResource(Res.string.song_detail_tab_intro)),
                SegmentedOption(SongDetailSection.LYRICS, stringResource(Res.string.song_detail_tab_lyrics)),
            ),
            selectedOption = selectedSection,
            onOptionSelected = {
                onSectionSelected(it)
                haptic.performClick()
            },
        )

        Spacer(modifier = Modifier.height(pBase))

        when (selectedSection) {
            SongDetailSection.INTRO -> {
                // 创作背景
                if (background != null) {
                    TitleWidget(title = stringResource(Res.string.creative_background)) {
                        Text(
                            text = background,
                            style = typo.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = typo.body.lineHeight * 1.2,
                        )
                    }
                    Spacer(modifier = Modifier.height(pCozy))
                }

                // 描述信息
                if (description != null) {
                    TitleWidget(title = stringResource(Res.string.song_description)) {
                        Text(
                            text = description,
                            style = typo.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = typo.body.lineHeight * 1.2,
                        )
                    }
                    Spacer(modifier = Modifier.height(pCozy))
                }

                // 歌手介绍
                if (singerIntroduce != null) {
                    TitleWidget(title = stringResource(Res.string.artist_introduction)) {
                        Text(
                            text = singerIntroduce,
                            style = typo.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = typo.body.lineHeight * 1.2,
                        )
                    }
                    Spacer(modifier = Modifier.height(pCozy))
                }

                // 奖项成就
                if (rewards != null) {
                    TitleWidget(title = stringResource(Res.string.song_achievements)) {
                        Text(
                            text = rewards,
                            style = typo.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = typo.body.lineHeight * 1.2,
                        )
                    }
                    Spacer(modifier = Modifier.height(pCozy))
                }

                // 相关音乐
                if (relevantMusic != null) {
                    TitleWidget(title = stringResource(Res.string.similar_music)) {
                        Text(
                            text = relevantMusic,
                            style = typo.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = typo.body.lineHeight * 1.2,
                        )
                    }
                    Spacer(modifier = Modifier.height(pCozy))
                }

                // 标签展示
                val validLabels = labels.filterNotNull().filter { it.label.name.isNotBlank() }
                if (validLabels.isNotEmpty()) {
                    TitleWidget(title = stringResource(Res.string.labels)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(pCompact),
                            verticalArrangement = Arrangement.spacedBy(pMicro),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            validLabels.forEach { label ->
                                AssistChip(
                                    onClick = { },
                                    label = { Text(label.label.name) },
                                    border = null,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(pCozy))
                }
            }

            SongDetailSection.LYRICS -> {
                val lyricsFull = (musicInfo.extra?.lyrics ?: "None Full Lyrics")
                    .replace(Regex("\\[.*?]"), "")
                    .lines()
                    .filter { it.isNotBlank() }
                    .joinToString("\n")
                    .trim()

                if (popLyric != null) {
                    TitleWidget(title = stringResource(Res.string.popular_lyrics)) {
                        Text(
                            text = popLyric,
                            style = typo.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = typo.body.lineHeight * 1.2,
                        )
                    }
                    Spacer(modifier = Modifier.height(pCozy))
                }

                if (lyricsFull.isNotBlank() && lyricsFull != "None Full Lyrics") {
                    TitleWidget(title = stringResource(Res.string.lyrics)) {
                        Text(
                            text = lyricsFull,
                            style = typo.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = typo.body.lineHeight * 1.2,
                        )
                    }
                    Spacer(modifier = Modifier.height(pCozy))
                }
            }

            SongDetailSection.USER -> {
                // 用户统计
                val userInfo = musicInfo.userInfo

                TitleWidget(title = stringResource(Res.string.personal_stats)) {
                    Column(verticalArrangement = Arrangement.spacedBy(pCompact)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(pCompact),
                        ) {
                            StatItem(
                                label = stringResource(Res.string.sort_play_count),
                                value = (userInfo?.playCount ?: 0).toString(),
                                modifier = Modifier.weight(1f),
                            )
                            StatItem(
                                label = stringResource(Res.string.skipped_count),
                                value = (userInfo?.skippedCount ?: 0).toString(),
                                modifier = Modifier.weight(1f),
                            )
                            StatItem(
                                label = stringResource(Res.string.playlist_count),
                                value = (userInfo?.inCustomPlaylistCount ?: 0).toString(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(pCompact),
                        ) {
                            StatItem(
                                label = stringResource(Res.string.user_rating),
                                value = (userInfo?.userRating ?: 0).toString(),
                                modifier = Modifier.weight(1f),
                            )
                            StatItem(
                                label = stringResource(Res.string.last_played),
                                value = formatLastPlayed(userInfo?.lastPlayed),
                                modifier = Modifier.weight(1f),
                            )
                            StatItem(
                                label = stringResource(Res.string.liked_status),
                                value = userInfo?.liked?.let { if (it) stringResource(Res.string.liked_yes) else stringResource(Res.string.liked_no) } ?: stringResource(Res.string.liked_no),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(pCozy))

                // 最近播放历史
                if (playbackHistory.isNotEmpty()) {
                    TitleWidget(title = stringResource(Res.string.recent_history)) {
                        Column(verticalArrangement = Arrangement.spacedBy(pCompact)) {
                            playbackHistory.forEach { history ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(pBase),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                    ),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                ) {
                                    Column(modifier = Modifier.padding(pCompact)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = "${stringResource(Res.string.duration)}: ${formatDuration(history.playDuration)}",
                                                style = typo.footnote,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            history.source?.let {
                                                Text(
                                                    text = it,
                                                    style = typo.footnote,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(pMicro))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = formatTimestamp(history.playedAt),
                                                style = typo.footnote,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                text = if (history.isCompleted) stringResource(Res.string.completed) else stringResource(Res.string.incomplete),
                                                style = typo.caption,
                                                color = if (history.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(pCozy))
                } else {
                    TitleWidget(title = stringResource(Res.string.recent_history)) {
                        Text(
                            text = stringResource(Res.string.song_detail_empty),
                            style = typo.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(pCozy))
                }
            }
        }
    }
}
