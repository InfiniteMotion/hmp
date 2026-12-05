package com.hearablemusic.player.ui.common.util

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.design.metrics.HMPMetricTokens

/** Desktop：无系统手势区，inset 为 0，沿用基准留白。 */
actual val bottomBarNavigationInsetDeduction: Dp = 0.dp
actual val bottomBarExtraPadding: Dp = HMPMetricTokens.Compact.cozy
