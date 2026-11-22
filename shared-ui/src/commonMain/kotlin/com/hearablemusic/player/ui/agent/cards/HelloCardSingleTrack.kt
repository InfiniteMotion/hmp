package com.hearablemusic.player.ui.agent.cards

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.hearablemusic.player.ui.common.design.colors.HelloCardPalette
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.text.UiText
import com.hearablemusic.player.ui.common.text.asString
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.card_label_recommend_phase
import com.hearablemusic.player.ui.generated.resources.card_single_ai_pick
import com.hearablemusic.player.ui.generated.resources.card_single_days_ago
import com.hearablemusic.player.ui.generated.resources.card_single_source_ai
import com.hearablemusic.player.ui.generated.resources.card_single_unknown
import com.hearablemusic.player.ui.generated.resources.card_total_plays
import com.hearablemusic.player.ui.generated.resources.unknown
import com.hmp.domain.agent.card.ForgottenContent
import com.hmp.domain.agent.card.RecommendContent
import com.hmp.domain.agent.card.SlideCard
import com.hmp.domain.music.MusicInfo
import org.jetbrains.compose.resources.painterResource

// ═══════════════════════════════════════════════════════════════════
// 家族 B：单曲展示卡（RECOMMEND / FORGOTTEN 共用骨架）
// ═══════════════════════════════════════════════════════════════════

@Composable
internal fun FamilySingleTrackCard(
    card: SlideCard,
    trackLookup: Map<Long, MusicInfo>,
    modifier: Modifier = Modifier,
    onCardClick: ((SlideCard) -> Unit)? = null,
    onLongClick: ((SlideCard) -> Unit)? = null,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pRow = proportional?.em(ProportionalSteps.ROW) ?: metrics.row
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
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

    val typo = LocalHmpTypo.current
    val meta = buildSingleTrackMeta(card)
    // 补全结果由 VM 查询后随快照下发，卡片不再自己起协程查库
    val resolved = trackLookup[meta.trackId]
    val coverUri = resolved?.music?.albumArtUri
    val artist = resolved?.music?.artist

    Card(
        modifier = clickMod,
        shape = RoundedCornerShape(pSection),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        // 与全项目其它 Card 一致：关闭 Material3 默认 1dp 阴影（深底上会在圆角边缘显出一圈假描边）
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(meta.themeColor.copy(alpha = 0.95f), meta.themeColor.copy(alpha = 0.80f)),
                    ),
                )
                .padding(pCozy),
        ) {
            // 左栏宽 = 封面边长：封面在栏内不再有居中留白（此前栏宽 100.8、封面 62.5，居中多出 19dp）。
            // columnWidth 保留为中间量，便于单处调整封面占比。
            val columnWidth = maxWidth * SINGLE_LEFT_FRACTION
            val coverSide = columnWidth * COVER_WIDTH_FRACTION

            Column(modifier = Modifier.fillMaxSize()) {
                // ── 第一行：标签 · 数字条，横排跨全宽 ──
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = meta.label.asString(),
                        style = typo.caption,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    meta.footer?.let { footerText ->
                        Text(
                            text = footerText.asString(),
                            style = typo.caption,
                            color = Color.White.copy(alpha = 0.5f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(pCompact))

                // ── 第二行：左封面 + 竖排文字，右主文案 ──
                Row(
                    // 左右两栏统一顶部间距：封面顶端与右栏文案顶端落在同一条线上
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(top = pCompact),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 左栏：封面 + 竖排（歌名/艺人），整栏撑满第二段高度。
                    // 封面与竖排文字块共用水平中心线，居中对齐。
                    Column(
                        modifier = Modifier.width(coverSide).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(coverSide)
                                .clip(RoundedCornerShape(pBase))
                                .background(Color.White.copy(alpha = 0.12f)),
                        ) {
                            if (coverUri != null) {
                                AsyncImage(
                                    model = coverUri,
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
                        // 封面与下方竖排文字的间距（略大于常规 pCompact）
                        Spacer(Modifier.height(pCozy))

                        // 竖排块 weight 吃掉剩余全部高度；RotatedColumn 用 Layout
                        // 交换测量实现旋转，视觉块完全落在容器内、贴封面底部。
                        // 竖排块与封面同宽、共用中心线。旋转测量按这个框走，收窄后需实机确认不被裁。
                        Box(
                            modifier = Modifier
                                .width(coverSide)
                                .weight(1f),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            RotatedColumn(modifier = Modifier.fillMaxSize()) {
                                // 旋转前先按左端（Start）对齐：顺时针转 90° 后左端变成顶端，
                                // 两列才会齐头（用 Center 会各自居中、顶部参差）。
                                // 顺序：艺人在前、歌名在后 → 旋转后歌名在外侧（靠卡片边缘）。
                                artist?.let { artistName ->
                                    Text(
                                        text = artistName,
                                        style = typo.footnote,
                                        color = Color.White.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Start,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                Spacer(Modifier.height(pMicro))
                                Text(
                                    text = meta.title.asString(),
                                    style = typo.subtitle.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(pSection))

                    // 右栏：主文案，撑满剩余高度、从顶端排到卡片底部
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.Top,
                    ) {
                        meta.subtitle?.let {
                            Text(
                                text = it.asString(),
                                style = typo.footnote,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 16,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }

// ═══════════════════════════════════════════════════════════════════
}
// 家族 B 辅助：SingleTrackMeta + buildSingleTrackMeta
// ═══════════════════════════════════════════════════════════════════

private data class SingleTrackMeta(
    val trackId: Long,
    val label: UiText,
    val title: UiText,
    val subtitle: UiText?, // 补充文案（LLM 产出 → Raw）
    val footer: UiText?, // 底部数字条文本
    val durationSec: Int,
    val themeColor: Color,
)

private fun buildSingleTrackMeta(card: SlideCard): SingleTrackMeta = when (val c = card.content) {
    is RecommendContent -> SingleTrackMeta(
        trackId = c.trackId,
        label = UiText.Res(Res.string.card_label_recommend_phase, listOf(c.currentPhase.label)),
        title = UiText.Raw(c.trackTitle),
        subtitle = c.reason?.let { UiText.Raw(it) },
        footer = if (!c.sourceLabel.isNullOrEmpty()) {
            UiText.Res(Res.string.card_single_source_ai, listOf(c.sourceLabel.orEmpty()))
        } else {
            UiText.Res(Res.string.card_single_ai_pick)
        },
        durationSec = c.durationSec,
        themeColor = HelloCardPalette.SingleTrack.Recommend,
    )

    is ForgottenContent -> SingleTrackMeta(
        trackId = c.trackId,
        label = UiText.Res(Res.string.card_single_days_ago, listOf(c.daysSince)),
        title = UiText.Raw(c.trackTitle),
        subtitle = c.emotionText?.let { UiText.Raw(it) },
        footer = UiText.Res(Res.string.card_total_plays, listOf(c.playCount)),
        durationSec = c.durationSec,
        themeColor = HelloCardPalette.SingleTrack.Forgotten,
    )

    else -> SingleTrackMeta(
        trackId = 0,
        label = UiText.Res(Res.string.card_single_unknown),
        title = UiText.Res(Res.string.card_single_unknown),
        subtitle = null,
        footer = null,
        durationSec = 0,
        themeColor = Color.Gray,
    )
}

// ═══════════════════════════════════════════════════════════════════
// AsyncCoverForTrack — 纯渲染：coverUri 有值显示 AsyncImage，否则占位 unknown
// ═══════════════════════════════════════════════════════════════════

@Composable
private fun AsyncCoverForTrack(
    coverUri: String?,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(pBase))
            .background(Color.White.copy(alpha = 0.1f)),
        contentAlignment = Alignment.Center,
    ) {
        if (!coverUri.isNullOrEmpty()) {
            AsyncImage(
                model = coverUri,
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
}

/**
 * 整组旋转 90° 的竖排容器。
 *
 * 用 [Layout] 做**宽高交换测量**：子项按「旋转后的约束」测量（maxWidth = 容器高），
 * 容器占位 = （子项高 × 子项宽），再绕**左上角**旋转 —— 视觉块完全落在容器内，
 * 没有 `Modifier.rotate` 绕中心旋转导致的向上溢出（实测盖住封面）。
 * 旋转方向为顺时针：原第一行位于最右列、自上而下阅读。
 */
@Composable
private fun RotatedColumn(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Layout(
        content = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val inner = Constraints(maxWidth = constraints.maxHeight)
        val column = measurables.first().measure(inner)
        // 旋转后文字块的视觉尺寸 = (column.height 宽 × column.width 高)，正好等于声明框。
        // 绕**中心**旋转（中心不动），再把 column 中心放到声明框中心 —— 文字块中心严格居中，
        // 与旋转方向无关。旧写法绕左上角 place(0,0)，文字落到框外、中心偏、缩窄即被裁。
        layout(column.height, column.width) {
            column.placeWithLayer(
                (column.height - column.width) / 2,
                (column.width - column.height) / 2,
            ) {
                rotationZ = 90f
                transformOrigin = TransformOrigin.Center
            }
        }
    }
}

/** 左栏占可用宽的比例：只承载封面与竖排文字，主文案需要更宽的右栏。 */
private const val SINGLE_LEFT_FRACTION = 0.32f

/** 封面边长占左栏宽的比例：封面缩小，让竖排歌名/艺人成为左栏主体。 */
private const val COVER_WIDTH_FRACTION = 0.62f
