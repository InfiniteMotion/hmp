package com.hmp.tagparser.internal

import com.hmp.tagparser.ParsedTags

/**
 * ogg vorbis / opus：页走查 + 包重组。
 *
 * - 首包识别头：vorbis `\x01vorbis`（采样率/标称码率）或 `OpusHead`
 *   （opus 解码采样率恒 48000，OpusHead 里的 inputSampleRate 是原始输入率，不报它）
 * - 次包 comment：vorbis `\x03vorbis` / `OpusTags`，结构同 FLAC VORBIS_COMMENT
 * - 时长：末页 granulepos（vorbis 按头部采样率、opus 按 48000 折算）
 * - 封面（METADATA_BLOCK_PICTURE base64）暂不解析 —— Android/iOS 同样不取 ogg 封面
 *
 * 页头：`OggS` + ver + headerType + granule(8 LE) + serial(4) + seq(4) + crc(4) +
 * segment 数(1) + 分段表。头两包按"每页一包"处理（识别/评论包实际从不跨页）。
 */
internal object Ogg {

    fun parse(bytes: ByteArray, opus: Boolean): ParsedTags {
        var sampleRate = 0
        var nominalBitrate = 0
        var lastGranule = -1L
        var fields: VorbisComment.Fields? = null
        try {
            var pos = 0
            var packetIndex = 0
            while (pos + 27 <= bytes.size) {
                if (!matchesMagic(bytes, pos, "OggS")) break
                val granule = le64(bytes, pos + 6)
                val segCount = bytes[pos + 26].toInt() and 0xFF
                val tableEnd = pos + 27 + segCount
                if (tableEnd > bytes.size) break
                var bodyLen = 0
                for (i in 0 until segCount) bodyLen += bytes[tableEnd - segCount + i].toInt() and 0xFF
                val body = tableEnd
                if (body + bodyLen > bytes.size) break
                if (granule >= 0) lastGranule = granule

                when (packetIndex) {
                    0 -> readIdHeader(bytes, body, opus)?.let {
                        sampleRate = it.first
                        nominalBitrate = it.second
                    }
                    1 -> fields = readCommentHeader(bytes, body, body + bodyLen, opus)
                }
                packetIndex++
                pos = body + bodyLen
            }
        } catch (_: Exception) {
            // 残缺：保留已解析字段
        }

        val durationMs: Long? = if (lastGranule > 0 && sampleRate > 0) {
            lastGranule * 1000 / sampleRate
        } else {
            null
        }
        var bitRate = nominalBitrate
        if (bitRate <= 0 && durationMs != null && durationMs > 0) {
            bitRate = (bytes.size.toLong() * 8 / durationMs).toInt()
        }
        val f = fields
        return ParsedTags(
            title = f?.title?.nonEmptyOrNull(),
            artist = f?.artist?.nonEmptyOrNull(),
            album = f?.album?.nonEmptyOrNull(),
            year = f?.year?.nonEmptyOrNull(),
            genre = f?.genre?.nonEmptyOrNull(),
            track = f?.track?.nonEmptyOrNull(),
            durationMs = durationMs?.takeIf { it > 0 },
            bitRateKbps = bitRate.takeIf { it > 0 },
            sampleRateHz = sampleRate.takeIf { it > 0 },
            lyrics = f?.lyrics?.nonEmptyOrNull(),
        )
    }

    /** 返回 (采样率, 标称码率 kbps)。 */
    private fun readIdHeader(b: ByteArray, at: Int, opus: Boolean): Pair<Int, Int>? {
        return if (opus) {
            if (!matchesMagic(b, at, "OpusHead")) return null
            48000 to 0 // 解码采样率恒 48000（RFC 6716）
        } else {
            if (b[at].toInt() != 0x01 || !matchesMagic(b, at + 1, "vorbis")) return null
            if (at + 24 > b.size) return null
            val sampleRate = u32leAt(b, at + 12).toInt()
            val nominal = u32leAt(b, at + 20).toInt() / 1000
            sampleRate to nominal
        }
    }

    private fun readCommentHeader(b: ByteArray, from: Int, to: Int, opus: Boolean): VorbisComment.Fields? {
        return if (opus) {
            if (!matchesMagic(b, from, "OpusTags")) return null
            VorbisComment.parse(b, from + 8, to)
        } else {
            if (b[from].toInt() != 0x03 || !matchesMagic(b, from + 1, "vorbis")) return null
            VorbisComment.parse(b, from + 7, to)
        }
    }

    private fun le64(b: ByteArray, i: Int): Long =
        u32leAt(b, i) or (u32leAt(b, i + 4) shl 32)

    private fun String.nonEmptyOrNull(): String? = takeIf { it.isNotEmpty() }
}
