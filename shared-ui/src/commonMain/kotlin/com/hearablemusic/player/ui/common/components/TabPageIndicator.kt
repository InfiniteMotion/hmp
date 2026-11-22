package com.hearablemusic.player.ui.common.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.hearablemusic.player.ui.common.design.animation.HmpMotion
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps

@Composable
fun TabPageIndicator(
    modifier: Modifier = Modifier,
    currentPage: Int,
    totalPages: Int = 4,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.3f),
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    Row(
        modifier = modifier.fillMaxWidth()
            .padding(top = pCozy),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(totalPages) { index ->
            val isSelected = index == currentPage
            val barColor by animateColorAsState(
                targetValue = if (isSelected) activeColor else inactiveColor,
                animationSpec = HmpMotion.micro(),
            )
            val barWidth = pBlock
            val barHeight = pHair

            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(barHeight)
                    .padding(horizontal = pMicro)
                    .background(
                        color = barColor,
                        shape = RoundedCornerShape(pHair),
                    ),
            )
        }
    }
}
