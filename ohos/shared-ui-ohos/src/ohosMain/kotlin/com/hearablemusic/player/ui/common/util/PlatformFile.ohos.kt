package com.hearablemusic.player.ui.common.util

import kotlinx.cinterop.ExperimentalForeignApi
import platform.posix.W_OK
import platform.posix.access

/**
 * Phase 4 actual：POSIX `access(path, W_OK)`。ohos 沙箱内文件通常可写；
 * 路径不存在时 access 返回非 0（false），与桌面 `File.canWrite()` 语义一致。
 */
@OptIn(ExperimentalForeignApi::class)
actual fun isFilePathWritable(path: String): Boolean = access(path, W_OK) == 0
