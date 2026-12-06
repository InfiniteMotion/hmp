package com.hearablemusic.player.ui.common.util

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.design.metrics.HMPMetricTokens

/**
 * Phase 4 actual：ohos 手势导航栏 inset 由系统 Window 管理，Compose 侧不自行扣减；
 * 与 desktop 同口径（无 inset 扣减，沿用基准留白）。
 */
actual val bottomBarNavigationInsetDeduction: Dp = 0.dp
actual val bottomBarExtraPadding: Dp = HMPMetricTokens.Compact.cozy
