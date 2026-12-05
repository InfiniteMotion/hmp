package com.hearablemusic.player.ui.common.util

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * iOS：`navigationBars` inset 覆盖 Home Indicator 安全区（约 34dp）。
 * 扣减 8dp 让胶囊比完整遵守安全区时低 8dp，下缘距屏底约 12dp —— 紧贴 indicator 上方。
 * 不叠加额外留白。
 */
actual val bottomBarNavigationInsetDeduction: Dp = 8.dp // design-token-exception: iOS Home Indicator 安全区扣减，非设计间距 token
actual val bottomBarExtraPadding: Dp = 0.dp
