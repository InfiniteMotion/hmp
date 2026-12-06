package com.hearablemusic.player.ui.common.util

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image

/**
 * Phase 4 actual：ohos CMP 走 skiko fusion-renderer（Phase 1 已验证），
 * 与 desktop 同款 `Image.makeFromEncoded` 解码；失败返回 null（契约要求）。
 */
actual fun ByteArray.decodeToImageBitmap(): ImageBitmap? = try {
    Image.makeFromEncoded(this).toComposeImageBitmap()
} catch (_: Exception) {
    null
}
