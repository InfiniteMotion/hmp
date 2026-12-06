package com.hmp.data.util

import com.hmp.domain.music.EditableMusicTags

/**
 * P3-6 定策：与 iOS 同策略 —— **不提供标签写入入口**，`canWriteTags = false`。
 *
 * iOS 侧（`MusicTagEditor.ios.kt`）在 `TagWriterBridge` 未注册时返回
 * `Result.failure(UnsupportedOperationException)`；ohos 没有对应的写标签桥
 * （鸿蒙无对标的系统级标签写入 API，AVMetadataExtractor 只读取），
 * 直接走同一条失败路径。**不提供入口后再报错** —— 那是 iOS 明确记下的反模式。
 *
 * 不用 `error()` 抛异常：调用方按 `Result` 契约处理，失败是可预期的分支而非崩溃。
 */
actual object MusicTagEditor {
    actual fun writeTags(filePath: String, tags: EditableMusicTags): Result<Unit> =
        Result.failure(UnsupportedOperationException("Tag editing is not supported on this platform yet"))
}
