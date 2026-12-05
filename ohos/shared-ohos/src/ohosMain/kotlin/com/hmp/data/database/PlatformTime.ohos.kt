package com.hmp.data.database

/**
 * Phase 1 桩。
 *
 * Phase 3 实现要点：必须是 **Unix epoch 毫秒**。iOS 侧曾误用
 * `timeIntervalSinceReferenceDate`（自 2001 起算），导致落库时间少约 31 年、
 * `strftime(..., 'unixepoch')` 永不命中、跨端备份后排序错乱 —— 见
 * `PlatformTime.ios.kt` 的注释。ohos 从零开始，直接按 Unix epoch 实现。
 */
actual fun currentTimeMillis(): Long = error("Phase 3: ohos 墙上时钟待实现")
