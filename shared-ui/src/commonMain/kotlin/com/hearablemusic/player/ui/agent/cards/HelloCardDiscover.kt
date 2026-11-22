package com.hearablemusic.player.ui.agent.cards
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.card_discover_footnote
import com.hearablemusic.player.ui.generated.resources.card_discover_title
import com.hearablemusic.player.ui.generated.resources.card_unknown_artist
import com.hearablemusic.player.ui.generated.resources.card_unknown_track
import com.hearablemusic.player.ui.generated.resources.unknown
import com.hmp.domain.agent.card.DiscoverContent
import com.hmp.domain.agent.card.SlideCard
import com.hmp.domain.music.MusicInfo
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

// ═══════════════════════════════════════════════════════════════════
// 家族 C：DISCOVER —— 多曲目探索
// ═══════════════════════════════════════════════════════════════════

@Composable
internal fun FamilyDiscoverCard(
    card: SlideCard,
    trackLookup: Map<Long, MusicInfo>,
    modifier: Modifier = Modifier,
    onCardClick: ((SlideCard) -> Unit)? = null,
    onLongClick: ((SlideCard) -> Unit)? = null,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val c = card.content as DiscoverContent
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

    // 补全结果由 VM 查询后随快照下发（兼容旧缓存里 title/artist 为空的卡）
    val resolvedTracks = c.trackIds.map { trackLookup[it] }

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
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(HelloCardPalette.Discover.Start.copy(alpha = 0.95f), HelloCardPalette.Discover.End.copy(alpha = 0.90f)),
                    ),
                )
                .padding(pCozy),
        ) {
            // 内容均匀铺满：标签/理由贴顶、总量贴底，中间的曲目列表用 weight 吃掉剩余高度，
            // 并在内部 SpaceEvenly 均分 —— 卡片变高时列表自动拉开，不再挤在中间留白。
            Column(modifier = Modifier.fillMaxSize()) {
                // ① 主题标签
                Text(
                    text = stringResource(Res.string.card_discover_title, c.target),
                    style = typo.subtitle,
                    color = Color.White,
                )

                // ② 推荐理由
                Text(
                    text = c.reason,
                    style = typo.footnote,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = pMicro, bottom = pCompact),
                )

                // ③ 曲目预览列表（最多 3 首，紧凑布局）
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    c.trackIds.take(3).forEachIndexed { idx, _ ->
                        val resolved = resolvedTracks.getOrNull(idx)
                        val uri = resolved?.music?.albumArtUri
                        val title = (c.trackTitles.getOrNull(idx).orEmpty().ifBlank { resolved?.music?.title.orEmpty() }).ifBlank { stringResource(Res.string.card_unknown_track) }
                        val artist = (c.trackArtists.getOrNull(idx).orEmpty().ifBlank { resolved?.music?.artist.orEmpty() }).ifBlank { stringResource(Res.string.card_unknown_artist) }
                        val dur = c.trackDurations.getOrNull(idx)?.coerceAtLeast(0) ?: 0

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(vertical = pMicro),
                            horizontalArrangement = Arrangement.spacedBy(pCompact),
                        ) {
                            // 封面（48×48dp，圆角 10dp）
                            Box(
                                modifier = Modifier
                                    .size(pBar)
                                    .clip(RoundedCornerShape(pCompact))
                                    .background(Color.White.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!uri.isNullOrEmpty()) {
                                    AsyncImage(
                                        model = uri,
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

                            // 标题 + 艺术家
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title.ifBlank { stringResource(Res.string.card_unknown_track) },
                                    style = typo.body.medium(),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = artist.ifBlank { stringResource(Res.string.card_unknown_artist) },
                                    style = typo.caption,
                                    color = Color.White.copy(alpha = 0.66f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            // 时长
                            Text(
                                text = if (dur > 0) formatDurationSec(dur) else "",
                                style = typo.caption,
                                color = Color.White.copy(alpha = 0.58f),
                            )
                        }
                    }
                }

                // ④ 底部总量
                Text(
                    text = stringResource(Res.string.card_discover_footnote, c.trackIds.size),
                    style = typo.footnote,
                    color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.padding(top = pCompact),
                )
            }
        }
    }
}
