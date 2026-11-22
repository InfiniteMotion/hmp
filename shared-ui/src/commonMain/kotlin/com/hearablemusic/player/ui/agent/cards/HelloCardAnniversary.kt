package com.hearablemusic.player.ui.agent.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.design.colors.HelloCardPalette
import com.hearablemusic.player.ui.common.design.metrics.LayoutConstraints
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.design.typography.medium
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.text.UiText
import com.hearablemusic.player.ui.common.text.asString
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.card_ann_milestone
import com.hearablemusic.player.ui.generated.resources.card_ann_playlist
import com.hearablemusic.player.ui.generated.resources.card_ann_that_day_plays
import com.hearablemusic.player.ui.generated.resources.card_ann_times_played
import com.hearablemusic.player.ui.generated.resources.card_ann_times_unit
import com.hearablemusic.player.ui.generated.resources.card_ann_total_times
import com.hearablemusic.player.ui.generated.resources.card_ann_years_ago_playlist
import com.hearablemusic.player.ui.generated.resources.card_ann_years_ago_short
import com.hearablemusic.player.ui.generated.resources.card_ann_years_ago_today
import com.hearablemusic.player.ui.generated.resources.card_total_plays
import com.hmp.domain.agent.card.AnniversaryContent
import com.hmp.domain.agent.card.AnniversarySubtype
import com.hmp.domain.agent.card.SlideCard

// ═══════════════════════════════════════════════════════════════════
// 家族 B-new：ANNIVERSARY 专用卡——4 种子类型差异化视觉
// ═══════════════════════════════════════════════════════════════════

/** ANNIVERSARY 子类型 → 视觉配置（颜色、emoji、徽章文本、标签）。 */
private data class AnniversaryVisual(
    val themeColor: Color,
    val label: UiText, // 顶部小标签（如 "N 年前的今天"）
    val badgeMain: UiText, // 徽章主文本（如 "3" / "100" / "50h"）
    val badgeSub: UiText?, // 徽章副文本（如 "年前" / "次" / null）
    val footerParts: List<UiText>, // 底部数字条分片
)

private fun AnniversaryContent.resolveVisual(): AnniversaryVisual = when (subtype) {
    AnniversarySubtype.FIRST_PLAY -> AnniversaryVisual(
        themeColor = HelloCardPalette.Anniversary.FirstPlay,
        label = UiText.Res(Res.string.card_ann_years_ago_today, listOf(yearsAgo ?: 1)),
        badgeMain = UiText.Raw((yearsAgo ?: 1).toString()),
        badgeSub = UiText.Res(Res.string.card_ann_years_ago_short),
        footerParts = buildList {
            // 只取日期部分，"N 年前" 已由 label + 徽章表达
            specificDate?.substringBefore("·")?.trim()?.let { add(UiText.Raw(it)) }
            if ((thatDayPlays ?: 0) > 0) add(UiText.Res(Res.string.card_ann_that_day_plays, listOf(thatDayPlays ?: 0)))
            add(UiText.Res(Res.string.card_total_plays, listOf(totalPlays)))
            totalListenHours?.let { if (it > 0) add(UiText.Raw("${it}h")) }
        },
    )

    AnniversarySubtype.PLAYLIST_CREATE -> AnniversaryVisual(
        themeColor = HelloCardPalette.Anniversary.PlaylistCreate,
        label = UiText.Res(Res.string.card_ann_years_ago_playlist, listOf(yearsAgo ?: 1)),
        badgeMain = UiText.Res(Res.string.card_ann_playlist),
        badgeSub = null,
        footerParts = buildList {
            specificDate?.substringBefore("·")?.trim()?.let { add(UiText.Raw(it)) }
            add(UiText.Res(Res.string.card_ann_times_played, listOf(totalPlays)))
        },
    )

    AnniversarySubtype.PLAY_MILESTONE -> AnniversaryVisual(
        themeColor = HelloCardPalette.Anniversary.PlayMilestone,
        label = UiText.Res(Res.string.card_ann_milestone),
        badgeMain = UiText.Raw((milestoneValue ?: 100).toString()),
        badgeSub = UiText.Res(Res.string.card_ann_times_unit),
        footerParts = buildList {
            // "100 次" 已由徽章表达，放总数供参考
            add(UiText.Res(Res.string.card_ann_total_times, listOf(totalPlays)))
            totalListenHours?.let { if (it > 0) add(UiText.Raw("${it}h")) }
        },
    )

    AnniversarySubtype.DURATION_MILESTONE -> AnniversaryVisual(
        themeColor = HelloCardPalette.Anniversary.DurationMilestone,
        label = UiText.Res(Res.string.card_ann_milestone),
        badgeMain = UiText.Raw("${milestoneValue ?: 10}h"),
        badgeSub = null,
        footerParts = buildList {
            // "50h" 已由徽章表达，放累计总数 + 播放次数
            add(UiText.Res(Res.string.card_ann_total_times, listOf(totalPlays)))
            totalListenHours?.let { if (it > 0) add(UiText.Raw("${it}h")) }
        },
    )
}

@Composable
internal fun FamilyAnniversaryCard(
    card: SlideCard,
    modifier: Modifier = Modifier,
    onCardClick: ((SlideCard) -> Unit)? = null,
    onLongClick: ((SlideCard) -> Unit)? = null,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pRow = proportional?.em(ProportionalSteps.ROW) ?: metrics.row
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val content = card.content as? AnniversaryContent ?: return
    val visual = content.resolveVisual()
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
                        colors = listOf(visual.themeColor.copy(alpha = 0.95f), visual.themeColor.copy(alpha = 0.75f)),
                    ),
                )
                .padding(pCozy),
        ) {
            // 装饰性圆斑（右上角）
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(pRow)
                    .clip(RoundedCornerShape(pBlock))
                    .background(Color.White.copy(alpha = 0.08f)),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(pBar)
                    .clip(RoundedCornerShape(pSection))
                    .background(Color.White.copy(alpha = 0.06f)),
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(pCozy),
            ) {
                // ═══ 左：徽章区（ANNIVERSARY 专属视觉焦点）═══
                AnniversaryBadge(
                    visual = visual,
                    size = LayoutConstraints.AnniversaryBadgeSize,
                )

                // ═══ 右：信息区 ═══
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.Center,
                ) {
                    // 标签
                    Text(
                        text = visual.label.asString(),
                        style = typo.footnote.medium(),
                        color = Color.White.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    // 主标题
                    Text(
                        text = content.trackTitle,
                        style = typo.headline,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = pHair),
                    )

                    // 分割线：padding 必须在 height/background 之前 —— 顺序颠倒时 padding
                    // 作用在 1dp 的线内部，撑不出任何上下间距，标题与文案会贴线（原 bug）。
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = pCompact)
                            .height(metrics.stroke.thin)
                            .background(Color.White.copy(alpha = 0.2f)),
                    )

                    // 情感文案（Llm 生成的那句话）
                    content.emotionText?.let {
                        Text(
                            text = it,
                            style = typo.body,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // 底部数据点（多行垂直排列）
                    Column(
                        modifier = Modifier.padding(top = pMicro),
                        verticalArrangement = Arrangement.spacedBy(pHair),
                    ) {
                        visual.footerParts.forEach { part ->
                            Text(
                                text = "· ${part.asString()}",
                                style = typo.footnote,
                                color = Color.White.copy(alpha = 0.55f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** ANNIVERSARY 专属徽章：圆形或方形（PLAYLIST_CREATE），内含大数字/emoji。 */
@Composable
private fun AnniversaryBadge(
    visual: AnniversaryVisual,
    size: androidx.compose.ui.unit.Dp,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    // 长度判断必须在解析之后：本地化后文本长度会变（如「歌单」→ "Playlist"）
    val badgeMainText = visual.badgeMain.asString()
    val badgeSubText = visual.badgeSub?.asString()
    val isSquareEmoji = badgeSubText == null && badgeMainText.length <= 2
    val typo = LocalHmpTypo.current
    Box(
        modifier = Modifier
            .size(size)
            .clip(if (isSquareEmoji) RoundedCornerShape(pCozy) else RoundedCornerShape(size / 2))
            .background(Color.White.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        if (badgeSubText != null) {
            // 徽章主副两行（如 "3" + "年前" / "100" + "次"）
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = badgeMainText,
                    style = when (badgeMainText.length) {
                        in 1..2 -> typo.display
                        3 -> typo.title
                        else -> typo.subtitle
                    },
                    color = Color.White,
                    maxLines = 1,
                )
                Text(
                    text = badgeSubText,
                    style = typo.caption,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1,
                )
            }
        } else {
            // 单行徽章文本（如 "歌单" / "50h"）
            Text(
                text = badgeMainText,
                style = when {
                    badgeMainText.length <= 2 -> typo.title
                    badgeMainText.length <= 4 -> typo.headline
                    else -> typo.subtitle
                },
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}
