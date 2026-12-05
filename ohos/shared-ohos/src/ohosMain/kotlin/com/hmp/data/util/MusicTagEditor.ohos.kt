package com.hmp.data.util

import com.hmp.domain.music.EditableMusicTags

/**
 * Phase 1 桩。
 *
 * Phase 3 决策点：iOS 侧 `canWriteTags = false`（未注册 `TagWriterBridge`，
 * 两条保存路径都合流到 `UnsupportedOperationException`），所以 iOS **不提供保存入口**。
 * ohos 是新平台，可以选择：
 *   (a) 与 iOS 同策略 —— 入口隐藏，`canWriteTags = false`；
 *   (b) 实装写入（鸿蒙有 `AVMetadataExtractor` 读，写入需另找方案）。
 * 不要提供入口后再报错 —— 那是 iOS 明确记下的反模式。
 */
actual object MusicTagEditor {
    actual fun writeTags(filePath: String, tags: EditableMusicTags): Result<Unit> =
        error("Phase 3: 标签写入能力待决策（建议先按 iOS 同策略隐藏入口）")
}
