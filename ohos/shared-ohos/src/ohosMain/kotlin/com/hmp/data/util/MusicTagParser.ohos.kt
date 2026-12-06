package com.hmp.data.util

import com.hmp.tagparser.TagParser
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fseek
import platform.posix.ftell
import platform.posix.memcpy
import platform.posix.SEEK_END
import platform.posix.SEEK_SET

/**
 * ohos 标签解析：**纯 Kotlin 解析器**（`:tag-parser` 模块，用户已定方案），
 * 读文件在 POSIX 层完成，按扩展名分发。
 *
 * - 覆盖：mp3（ID3v2.2/2.3/2.4 + CBR/VBR 时长）/ m4a、alac（MP4 atom）/ flac、
 *   ogg、opus、wav —— 字段全做（title/artist/album/year/genre/track/duration/
 *   bitRate/sampleRate/lyrics/albumArt），不重演 iOS I1 的七字段 nil。
 * - wma / 裸 aac(ADTS)：返回 null —— 白名单「null 一律收」，扫描走 fallback 元数据。
 * - 解析器单测在 `:tag-parser` 的 macosArm64 host target 本机跑，不依赖模拟器。
 */
@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
actual object MusicTagParser {

    /** 防病态大文件的读入上限（真实音频远小于此）。 */
    private const val MAX_READ: Long = 256L * 1024 * 1024

    actual fun parseLyrics(filePath: String): String? {
        val bytes = readBytes(filePath) ?: return null
        return TagParser.parse(bytes, extOf(filePath))?.lyrics
    }

    actual fun parseMetadata(filePath: String): MusicMetadata? {
        val bytes = readBytes(filePath) ?: return null
        val ext = extOf(filePath)
        val tags = TagParser.parse(bytes, ext) ?: return null
        return MusicMetadata(
            title = tags.title,
            artist = tags.artist,
            album = tags.album,
            year = tags.year,
            genre = tags.genre,
            track = tags.track,
            duration = tags.durationMs,
            bitRate = tags.bitRateKbps,
            sampleRate = tags.sampleRateHz,
            format = ext.uppercase(),
            lyrics = tags.lyrics,
            albumArt = tags.albumArt,
        )
    }

    private fun extOf(path: String): String = path.substringAfterLast('.', "")

    private fun readBytes(path: String): ByteArray? = memScoped {
        val f = fopen(path, "rb") ?: return@memScoped null
        try {
            if (fseek(f, 0, SEEK_END) != 0) return@memScoped null
            val size = ftell(f)
            if (size <= 0L) return@memScoped null
            val n = minOf(size, MAX_READ).toInt()
            if (fseek(f, 0, SEEK_SET) != 0) return@memScoped null
            val buf = allocArray<ByteVar>(n)
            val read = fread(buf, 1u, n.toULong(), f).toInt()
            if (read <= 0) return@memScoped null
            val out = ByteArray(read)
            out.usePinned { pinned -> memcpy(pinned.addressOf(0), buf, read.toULong()) }
            out
        } finally {
            fclose(f)
        }
    }
}
