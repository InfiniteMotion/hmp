package com.hearablemusic.player.ui.common.components.base

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps

@Composable
fun TitleWidget(
    title: String,
    content: @Composable () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    val typo = LocalHmpTypo.current
    val proportional = LocalProportionalScope.current
    // 比例作用域内全部走「旧档位 → 比例」台阶；未接入页面回退旧 token。
    val indicatorWidth = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val indicatorHeight = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val indicatorShape = RoundedCornerShape(
        proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair,
    )
    val titleGap = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val contentPadding = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    HMPCard {
        // Header Section with enhanced visual hierarchy
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Enhanced accent indicator with gradient effect
            Box(
                modifier = Modifier
                    .width(indicatorWidth)
                    .height(indicatorHeight)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            ),
                        ),
                        shape = indicatorShape,
                    ),
            )

            Spacer(modifier = Modifier.width(titleGap))

            Text(
                text = title,
                style = typo.headline,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier,
            )
        }

        // Content Section with subtle top padding
        Box(
            modifier = Modifier.fillMaxWidth()
                .padding(vertical = contentPadding),
        ) {
            content()
        }
    }
}
