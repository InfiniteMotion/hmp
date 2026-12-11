package com.hearablemusic.player.ui.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import platform.posix.SEEK_END
import platform.posix.SEEK_SET
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fseek

/**
 * Phase 4：`AlbumArtPixelsLoader` 的 ohos 实现（与 iOS/desktop 同构）。
 *
 * 封面路径是 ohos 沙箱内 POSIX 路径（Phase 3 `OhosCoverArtWriter` 落盘）；
 * skiko Image.makeFromEncoded → Bitmap 读像素 → 步进采样，供取色分析。
 */
class OhosAlbumArtPixelsLoader : AlbumArtPixelsLoader {

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun loadPixels(albumArtUri: String): IntArray? = withContext(Dispatchers.Default) {
        if (albumArtUri.isEmpty()) return@withContext null
        val bytes = readAll(albumArtUri) ?: return@withContext null
        runCatching {
            val image = Image.makeFromEncoded(bytes)
            val bitmap = Bitmap()
            bitmap.allocPixels(ImageInfo.makeN32Premul(image.width, image.height, null))
            Canvas(bitmap).drawImage(image, 0f, 0f)
            val step = maxOf(1, minOf(image.width, image.height) / 32)
            buildList {
                for (y in 0 until image.height step step) {
                    for (x in 0 until image.width step step) add(bitmap.getColor(x, y))
                }
            }.toIntArray()
        }.getOrNull()
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun readAll(path: String): ByteArray? {
        val f = fopen(path, "rb") ?: return null
        try {
            fseek(f, 0, SEEK_END)
            val size = platform.posix.ftell(f)
            if (size <= 0) return null
            fseek(f, 0, SEEK_SET)
            val out = ByteArray(size.toInt())
            out.usePinned { pinned ->
                val n = fread(pinned.addressOf(0), 1u, size.toULong(), f)
                if (n.toInt() != out.size) return null
            }
            return out
        } finally {
            fclose(f)
        }
    }
}
