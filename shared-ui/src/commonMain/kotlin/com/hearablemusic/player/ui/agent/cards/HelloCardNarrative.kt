package com.hearablemusic.player.ui.agent.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.design.colors.HelloCardPalette
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.text.asString
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.card_narrative_avg_daily
import com.hearablemusic.player.ui.generated.resources.card_narrative_header
import com.hmp.domain.agent.card.NarrativeContent
import com.hmp.domain.agent.card.SlideCard
import com.hmp.domain.agent.card.zhName
import org.jetbrains.compose.resources.stringResource

// ═══════════════════════════════════════════════════════════════════
// 家族 F：NARRATIVE —— 听歌报告叙事段（常驻卡，长文案）
// ═══════════════════════════════════════════════════════════════════

/**
 * 报告叙事卡：展示 HelloSubAgent 生成的散文式听歌总结。
 *
 * 与 GREETING 卡的区别：文案更长（一二百字）、常驻不轮播、带时间维度标签。
 * 点击落点（进报告页）暂空——P5 报告页改造后再接。
 */
@Composable
internal fun FamilyNarrativeCard(
    card: SlideCard,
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
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val c = card.content as NarrativeContent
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
                        colors = listOf(HelloCardPalette.Narrative.Start.copy(alpha = 0.95f), HelloCardPalette.Narrative.End.copy(alpha = 0.90f)),
                    ),
                )
                .padding(horizontal = pSection, vertical = pCozy),
        ) {
            // `SpaceBetween` → `Center`：本卡是"顶部标签 + 一段正文 + 可选脚注"的三段式，
            // 但**中间那段并不存在**。SpaceBetween 会把首尾两段硬推到上下两端，
            // 于是在横屏 420dp 高的卡里留下一条贯穿整卡的空白带（截图里"一大坨死紫"的主因）。
            // 改成 Center 后，内容作为一个整体垂直居中；间距靠显式 spacedBy 控制，
            // 不会再出现"内容少 → 空白多"的反比关系。
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(pBase)) {
                    // ① 顶部标签：时间维度 + 生成时间
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(pCompact),
                    ) {
                        Text(
                            text = stringResource(Res.string.card_narrative_header, c.timeRange.zhName()),
                            style = typo.subtitle,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                        Text(
                            text = formatGeneratedAgo(c.generatedAt)?.asString().orEmpty(),
                            style = typo.micro,
                            color = Color.White.copy(alpha = 0.45f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(pMicro))
                                .background(Color.White.copy(alpha = 0.10f))
                                .padding(horizontal = pMicro, vertical = pHair),
                        )
                    }

                    // ② 叙事正文：不限制行数，让生成的报告文案完整显示（用户 2026-11-16 定）
                    Text(
                        text = c.narrative,
                        style = typo.footnote,
                        color = Color.White,
                    )
                }

                // ③ 底部：日均听歌时长（有值才显示）
                val avg = c.avgDailyMinutes
                if (avg != null && avg > 0f) {
                    Spacer(Modifier.height(pCozy))
                    Text(
                        text = stringResource(Res.string.card_narrative_avg_daily, formatAvgMinutes(avg).asString()),
                        style = typo.caption,
                        color = Color.White.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }
}

/** 生成时间 → "今天 / N 天前 / N 个月前" 相对表述 */
