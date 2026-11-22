package com.hearablemusic.player.ui.agent.cards
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.hearablemusic.player.ui.common.design.colors.HelloCardPalette
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.design.typography.medium
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.util.LocalAppHazeState
import com.hearablemusic.player.ui.common.util.hazeStyleForIntensity
import com.hearablemusic.player.ui.common.util.hazeTintAlpha
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.card_radio_candidate
import com.hearablemusic.player.ui.generated.resources.card_radio_continuing
import com.hearablemusic.player.ui.generated.resources.card_radio_enrich_optimizing
import com.hearablemusic.player.ui.generated.resources.card_radio_next
import com.hearablemusic.player.ui.generated.resources.card_radio_reorder_skipped
import com.hearablemusic.player.ui.generated.resources.card_radio_theme_ready
import com.hearablemusic.player.ui.generated.resources.card_radio_title_default
import com.hearablemusic.player.ui.generated.resources.card_radio_title_theme
import com.hearablemusic.player.ui.generated.resources.card_radio_upcoming
import com.hearablemusic.player.ui.generated.resources.card_radio_why
import com.hearablemusic.player.ui.generated.resources.unknown
import com.hearablemusic.player.ui.platform.PlaybackController
import com.hmp.domain.agent.card.RadioStatusContent
import com.hmp.domain.agent.card.SlideCard
import com.hmp.domain.agent.runtime.sub.radio.RadioCardState
import com.hmp.domain.agent.runtime.sub.radio.RadioMessage
import dev.chrisbanes.haze.hazeEffect
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
// ═══════════════════════════════════════════════════════════════════
// 家族 D：RADIO_STATUS —— 电台运行态（左 ANCHOR + 右 Radio 状态）
// ═══════════════════════════════════════════════════════════════════

@Composable
internal fun FamilyRadioStatusCard(
    card: SlideCard,
    modifier: Modifier = Modifier,
    onCardClick: ((SlideCard) -> Unit)? = null,
    onLongClick: ((SlideCard) -> Unit)? = null,
    /** 由 HelloCardsViewModel 快照下发，卡片不再直连 MasterAgent。 */
    radioMessage: RadioMessage? = null,
    radioCard: RadioCardState = RadioCardState(theme = null, upcomingCount = 0, nextTitle = null, lastAdjust = null),
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pPanel = proportional?.em(ProportionalSteps.PANEL) ?: metrics.panel
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val c = card.content as RadioStatusContent
    val typo = LocalHmpTypo.current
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

    // 短时消息与队列动态来自 HelloCardsViewModel 快照（数据组装不再在卡内直连 agent）。

    // 7.7 视觉统一：播放态=纯玻璃（底色全透明，只剩 haze 透出全局动态背景），
    // 非播放态=固定家族色玫红实底。判据与 DynamicBackground 相同（isPlaying && 有曲目）。
    val pbController = koinInject<PlaybackController>()
    val isPlaying by pbController.isPlaying.collectAsState()
    val currentPlayingMusic by pbController.currentPlayingMusic.collectAsState()
    val glassHaze = LocalAppHazeState.current?.takeIf { isPlaying && currentPlayingMusic != null }
    // 玻璃态用淡 surface tint + 细描边勾出卡片轮廓（全透明会让卡片融进动态背景、看不出形）。
    val cardContainerColor = if (glassHaze != null) {
        MaterialTheme.colorScheme.surface.copy(alpha = hazeTintAlpha())
    } else {
        HelloCardPalette.RadioStatus.Start
    }
    val cardBorder = if (glassHaze != null) {
        Modifier.border(metrics.stroke.hairline, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f), RoundedCornerShape(pSection))
    } else {
        Modifier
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
                .padding(horizontal = pCozy, vertical = pCozy),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // —— 顶部主题栏（横跨全宽）——
                val titleMain = c.stationTheme?.let {
                    stringResource(Res.string.card_radio_title_theme, it)
                } ?: stringResource(Res.string.card_radio_title_default)
                Text(
                    text = "$titleMain · ${c.actionText}",
                    style = typo.subtitle,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(pBase))

                // —— 始终左右分栏（BUILDING/PLAYING/PAUSED 统一结构）——
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // ══ 左半：简化 ANCHOR（封面 + 标题 + 歌手，BUILDING 时可能为空） ══
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // 圆形封面
                        Box(
                            modifier = Modifier
                                .size(pPanel)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(Color.White.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!c.albumArtUri.isNullOrEmpty()) {
                                AsyncImage(
                                    model = c.albumArtUri,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Image(
                                    painter = painterResource(Res.drawable.unknown),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(Modifier.height(pCompact))
                        c.nowPlayingTitle?.let {
                            Text(
                                text = it,
                                style = typo.title,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        c.nowPlayingArtist?.let {
                            Text(
                                text = it,
                                style = typo.caption,
                                color = Color.White.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(Modifier.width(pCozy))

                    // ══ 右半：Radio 专属状态区（BUILDING 显示 loading，PLAYING/PAUSED 显示按语/队列动态/短时消息） ══
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (c.progressPercent != null) {
                            // —— BUILDING：右半显示 loading 进度 ——
                            LinearProgressIndicator(
                                progress = { c.progressPercent!! / 100f },
                                modifier = Modifier.fillMaxWidth().height(pMicro).clip(RoundedCornerShape(pHair)),
                                color = Color.White.copy(alpha = 0.9f),
                                trackColor = Color.White.copy(alpha = 0.15f),
                            )
                            Spacer(Modifier.height(pCompact))
                            Text(
                                text = c.actionText,
                                style = typo.footnote.medium(),
                                color = Color.White.copy(alpha = 0.8f),
                            )
                            c.nowPlayingTitle?.let {
                                Spacer(Modifier.height(pMicro))
                                Text(
                                    text = stringResource(Res.string.card_radio_candidate, it),
                                    style = typo.caption,
                                    color = Color.White.copy(alpha = 0.55f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            // 主播按语 —— 电台灵魂（大字体核心差异化）。
                            // 只展示**这首歌**的按语（模型 whys 字段下发、随曲目换段更新）；
                            // 整段的编排思路（lastAdjust）是主播内部工作记忆，不上 UI。
                            c.nowPlayingWhy?.let { why ->
                                Text(
                                    text = stringResource(Res.string.card_radio_why, why),
                                    style = typo.body.medium(),
                                    color = Color.White,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(pCompact))
                            }

                            // 队列动态：待播数与下一首分行（下一首本地推断兜底）
                            if (radioCard.upcomingCount > 0) {
                                Text(
                                    text = stringResource(Res.string.card_radio_upcoming, radioCard.upcomingCount),
                                    style = typo.footnote,
                                    color = Color.White.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(pMicro))
                            }
                            (radioCard.nextTitle ?: c.nextTrackTitle)?.let {
                                Text(
                                    text = stringResource(Res.string.card_radio_next, it),
                                    style = typo.footnote,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(pCompact))
                            }

                            // 短时消息（4s 自动退场）——垂直居中布局，不再用 weight 撑底
                            radioMessage?.let { msg ->
                                val msgText = when (msg) {
                                    is RadioMessage.ReorderSkipped ->
                                        stringResource(Res.string.card_radio_reorder_skipped, msg.count)

                                    is RadioMessage.EnrichOptimizing ->
                                        stringResource(Res.string.card_radio_enrich_optimizing)

                                    is RadioMessage.TrackContinuing ->
                                        stringResource(Res.string.card_radio_continuing, msg.title)

                                    is RadioMessage.ThemeChanged ->
                                        stringResource(Res.string.card_radio_theme_ready, msg.theme)
                                }
                                Text(
                                    text = msgText,
                                    style = typo.caption,
                                    color = Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(pCompact))
                                        .background(Color.White.copy(alpha = 0.12f))
                                        .padding(horizontal = pCompact, vertical = pMicro),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
