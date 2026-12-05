package com.hearablemusic.player.ui.common.util

import androidx.compose.ui.unit.Dp

/**
 * 融合底栏底部 padding 的平台调整。
 *
 * 底栏底部总间距 = `navigationBars` inset - [navigationInsetDeduction] + [extraPadding]。
 *
 * iOS 的 `navigationBars` inset 覆盖 Home Indicator 安全区（约 34dp），
 * 完全遵守会让胶囊偏高；允许扣减一部分让胶囊下沉到 indicator 上方。
 * Android 三按钮导航的 inset 本身偏小，不扣减，并保留 [extraPadding] 避免贴屏底。
 */
expect val bottomBarNavigationInsetDeduction: Dp

/** 在 inset 之外追加的额外底部留白（Android 用，iOS/Desktop 为 0）。 */
expect val bottomBarExtraPadding: Dp
