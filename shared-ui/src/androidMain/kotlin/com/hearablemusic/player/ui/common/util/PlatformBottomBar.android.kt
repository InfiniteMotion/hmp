package com.hearablemusic.player.ui.common.util

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.design.metrics.HMPMetricTokens

/** Android：inset 不扣减，保留 cozy 额外留白避免三按钮导航下贴屏底。 */
actual val bottomBarNavigationInsetDeduction: Dp = 0.dp
actual val bottomBarExtraPadding: Dp = HMPMetricTokens.Compact.cozy
