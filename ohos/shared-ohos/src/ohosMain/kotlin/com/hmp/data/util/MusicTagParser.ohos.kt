package com.hmp.data.util

/**
 * Phase 1 桩。
 *
 * Phase 3 实现要点：
 * - **jaudiotagger 是 JVM-only，ohos 不可用** —— 必须走鸿蒙 `AVMetadataExtractor`
 *   （`@kit.MediaKit`）经 N-API 桥，与 iOS 走 AVAsset 的模式同构。
 * - iOS 侧已踩过的坑（TODO I1）：bitRate / sampleRate / 歌词 / 年份 / 流派 / 音轨号 / 封面
 *   七个字段在桥里传 `nil`，导致 iOS 详情页与 Android 不对齐。ohos 从零开始，直接做全。
 */
actual object MusicTagParser {
    actual fun parseLyrics(filePath: String): String? =
        error("Phase 3: AVMetadataExtractor 桥待实现")

    actual fun parseMetadata(filePath: String): MusicMetadata? =
        error("Phase 3: AVMetadataExtractor 桥待实现")
}
