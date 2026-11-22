package com.hearablemusic.player.ui.agent.cards
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.hearablemusic.player.ui.common.design.colors.HelloCardPalette
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.util.LocalAppHazeState
import com.hearablemusic.player.ui.common.util.activityViewModel
import com.hearablemusic.player.ui.common.util.hazeStyleForIntensity
import com.hearablemusic.player.ui.common.util.hazeTintAlpha
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.card_anchor_not_playing
import com.hearablemusic.player.ui.generated.resources.card_unknown
import com.hearablemusic.player.ui.generated.resources.none
import com.hearablemusic.player.ui.platform.PlaybackController
import com.hearablemusic.player.ui.player.pages.AdvancedLyrics
import com.hearablemusic.player.ui.player.viewmodel.LyricsPresentation
import com.hearablemusic.player.ui.player.viewmodel.PlayerScreenViewModel
import com.hmp.domain.agent.card.AnchorContent
import com.hmp.domain.agent.card.SlideCard
import com.hmp.domain.agent.card.SlideType
import com.hmp.domain.agent.card.TimePhase
import com.hmp.domain.config.LyricsAlignment
import com.hmp.domain.music.MusicInfo
import dev.chrisbanes.haze.hazeEffect
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
// ═══════════════════════════════════════════════════════════════════
// ANCHOR / RADIO_STATUS 独立构建函数（UI 层直接调用，不走 agent）
// ═══════════════════════════════════════════════════════════════════

/**
 * 只快照**低频**信息（曲目 / 播放态 / 时长）。实时进度不进快照：
 * 它是 100ms 一跳的高频数据，进快照会让整份 HelloCardsState 以 10Hz 重建。
 */
internal fun buildAnchorCard(
    music: MusicInfo?,
    isPlaying: Boolean,
    durationMs: Long,
): SlideCard = SlideCard(
    cardId = "anchor", // 固定 ID，避免每次 replace 生成新 cardId 导致动画
    type = SlideType.ANCHOR,
    content = AnchorContent(
        trackTitle = music?.music?.title,
        artistName = music?.music?.artist,
        bpm = null,
        phase = detectTimePhaseLocal(com.hmp.data.util.currentHour()),
        albumArtUri = music?.music?.albumArtUri,
        isPlaying = isPlaying,
        durationSec = (durationMs / 1000).toInt(),
        sourceLabel = null,
    ),
)

/** UI 层需要当前时间，共享层用 JVM 的 LocalTime 可能会编译不通过 KMP */
private fun detectTimePhaseLocal(hour: Int): TimePhase = when (hour) {
    in 0..6 -> TimePhase.NIGHT
    in 7..9 -> TimePhase.MORNING_COMMUTE
    in 9..11 -> TimePhase.WORK
    in 12..13 -> TimePhase.LUNCH
    in 14..17 -> TimePhase.WORK
    in 18..19 -> TimePhase.EVENING_COMMUTE
    in 20..23 -> TimePhase.EVENING_LEISURE
    else -> TimePhase.UNKNOWN
}

/** 电台卡「主播按语」位只认模型真按语——本地落库路径全是占位文案，不能当按语展示。 */
// ═══════════════════════════════════════════════════════════════════
// 家族 A：ANCHOR —— 播放器快照（封面主导）
// ═══════════════════════════════════════════════════════════════════

@Composable
internal fun FamilyAnchorCard(
    card: SlideCard,
    modifier: Modifier = Modifier,
    onCardClick: ((SlideCard) -> Unit)? = null,
    onLongClick: ((SlideCard) -> Unit)? = null,
    isCurrentPage: Boolean = true,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val c = card.content as AnchorContent
    val typo = LocalHmpTypo.current

    // 7.7 视觉统一：播放态=纯玻璃（底色全透明，只剩 haze 透出全局动态背景），
    // 非播放态=固定家族色靛蓝实底（与其它 Hello 卡一致）。判据与 DynamicBackground 相同：
    // isPlaying && currentMusic != null —— 玻璃底下必须有动态背景才有意义。
    val pbController = koinInject<PlaybackController>()
    val isPlaying by pbController.isPlaying.collectAsState()
    val currentPlayingMusic by pbController.currentPlayingMusic.collectAsState()
    val glassHaze = LocalAppHazeState.current?.takeIf { isPlaying && currentPlayingMusic != null }
    // 玻璃态用淡 surface tint + 细描边勾出卡片轮廓（全透明会让卡片融进动态背景、看不出形）。
    val cardContainerColor = if (glassHaze != null) {
        MaterialTheme.colorScheme.surface.copy(alpha = hazeTintAlpha())
    } else {
        HelloCardPalette.Anchor.Start
    }
    val cardBorder = if (glassHaze != null) {
        Modifier.border(metrics.stroke.hairline, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f), RoundedCornerShape(pSection))
    } else {
        Modifier
    }

    // 高频播放进度只把 State 往下传，不在本函数体里读 value：
    // 谁读谁重组。进度条下沉到叶子组件，卡片主体不再以 10Hz 重组。
    val positionState = pbController.currentPosition.collectAsState()
    // 歌词取自应用级 PlayerScreenViewModel：它已用 LyricsTimingGenerator 补全时间轴
    // （lineEnds / 逐字 / 双语都依赖这份数据），卡片不再自己 parse。
    val playerViewModel: PlayerScreenViewModel = activityViewModel()
    val playerUiState by playerViewModel.uiState.collectAsState()
    val lyrics by remember { derivedStateOf { playerUiState.player.lyrics } }

    val clickMod = modifier.clip(RoundedCornerShape(pSection)).let { m ->
        when {
            onLongClick != null -> m.pointerInput(card.cardId) {
                detectTapGestures(
                    onLongPress = { onLongClick.invoke(card) },
                    onTap = { /* 短按留给 Pager 手势 */ },
                )
            }

            onCardClick != null -> m.clickable { onCardClick.invoke(card) }

            else -> m
        }
    }

    Card(
        modifier = clickMod,
        shape = RoundedCornerShape(pSection),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        // 与全项目其它 Card 一致：关闭 Material3 默认 1dp 阴影（深底上会在圆角边缘显出一圈假描边）
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (glassHaze != null) {
                        Modifier.hazeEffect(
                            state = glassHaze,
                            style = hazeStyleForIntensity(),
                        )
                    } else {
                        Modifier
                    },
                )
                .background(cardContainerColor, RoundedCornerShape(pSection))
                .then(cardBorder)
                .padding(pCozy),
        ) {
            // 封面边长 = min(卡片高 × 0.78, 可用宽 − 文字保底)；文字列用 weight 吃掉剩余。
            // 封面恒为正方形，宽度富余时长到高度上限，紧张时让位保证文字可读（此前无尺寸约束，
            // 平板左列变宽后图片被 Crop 切成横条）。
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                // 两栏（手机同样适用）：左栏静态信息竖排，右栏整块歌词。
                // 左栏按可用宽的 44% 定，封面再受卡片高的 0.78 限制，避免左栏过高。
                AnchorTwoColumnLayout(
                    albumArtUri = c.albumArtUri,
                    title = c.trackTitle ?: stringResource(Res.string.card_anchor_not_playing),
                    artist = c.artistName ?: stringResource(Res.string.card_unknown),
                    lyrics = lyrics,
                    isActive = isCurrentPage,
                    positionState = positionState,
                    columnWidth = maxWidth * LEFT_COLUMN_FRACTION,
                    coverSide = minOf(
                        maxWidth * LEFT_COLUMN_FRACTION,
                        maxHeight * COVER_HEIGHT_FRACTION,
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** 封面不超过卡片高度的比例：宽度富余时封面长到的高度上限。 */
private const val COVER_HEIGHT_FRACTION = 0.78f

/**
 * Anchor 卡两栏布局：左栏竖排静态信息（封面 / 歌名 / 艺人 / 进度），右栏整块给歌词。
 *
 * 所有场景统一使用（2026-11-15 用户定）；左栏宽由调用方按可用宽比例给出。
 * 目前歌词只显示当前行（放大居中）—— 后续接 `LyricsPresentation` 换滚动列表时，
 * 只需替换右栏内容，左栏与整体结构不动。
 */
@Composable
private fun AnchorTwoColumnLayout(
    albumArtUri: String?,
    title: String,
    artist: String,
    lyrics: LyricsPresentation?,
    isActive: Boolean,
    positionState: State<Long>,
    columnWidth: Dp,
    coverSide: Dp,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    val typo = LocalHmpTypo.current
    val proportional = LocalProportionalScope.current
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // ── 左栏：封面 + 静态信息（竖排）──
        Column(
            modifier = Modifier.width(columnWidth),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(coverSide)
                    // 封面是卡片内子元素，圆角比卡片本身（pSection）小一档
                    .clip(RoundedCornerShape(pBase)),
            ) {
                if (albumArtUri != null) {
                    AsyncImage(
                        model = albumArtUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Image(
                        painter = painterResource(Res.drawable.none),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.height(pCompact))
            Text(
                text = title,
                style = typo.subtitle.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(pMicro))
            Text(
                text = artist,
                style = typo.footnote,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.width(pCozy))

        // ── 右栏：复用高级歌词组件（逐字关闭，卡片内不需要卡拉 OK）──
        AdvancedLyrics(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            lyricsPresentation = lyrics,
            currentPosition = positionState.value,
            originalTextSize = 12,
            translatedTextSize = 10,
            lineSpacing = 2,
            karaokeEnabled = false,
            isPlaying = isActive,
            alignment = LyricsAlignment.CENTER,
            // 卡片右栏只有 150–330dp，默认 pBlock 行内边距会吃掉近半宽度
            lineHorizontalPadding = pMicro,
        )
    }
}

/** 左栏占可用宽的比例：手机上保证右栏仍能放下 7–8 个中文字/行。 */
private const val LEFT_COLUMN_FRACTION = 0.44f
