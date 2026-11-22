package com.hearablemusic.player.ui.agent.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.design.colors.HelloCardPalette
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.text.asString
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.card_greeting_phase
import com.hmp.domain.agent.card.GreetingContent
import com.hmp.domain.agent.card.SlideCard
import org.jetbrains.compose.resources.stringResource

// ═══════════════════════════════════════════════════════════════════
// 家族 E：GREETING —— 纯文案（去封面槽）
// ═══════════════════════════════════════════════════════════════════

@Composable
internal fun FamilyGreetingCard(
    card: SlideCard,
    modifier: Modifier = Modifier,
    onCardClick: ((SlideCard) -> Unit)? = null,
    onLongClick: ((SlideCard) -> Unit)? = null,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val c = card.content as GreetingContent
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
                        colors = listOf(HelloCardPalette.Greeting.Start.copy(alpha = 0.95f), HelloCardPalette.Greeting.End.copy(alpha = 0.90f)),
                    ),
                )
                .padding(pSection),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.Top,
            ) {
                // 时段感知问候
                Text(
                    text = stringResource(Res.string.card_greeting_phase, c.phase.label.asString()),
                    style = typo.body,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(bottom = pCompact),
                )

                // 主文案（居中，根据内容长度自动适配）
                Text(
                    text = c.text,
                    style = typo.body,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
