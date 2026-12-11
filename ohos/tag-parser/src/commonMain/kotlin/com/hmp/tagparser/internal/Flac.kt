package com.hmp.tagparser.internal

import com.hmp.tagparser.ParsedTags

/**
 * FLAC 解析：`fLaC` → 元数据块序列。
 *
 * - STREAMINFO（type 0，34B）：20bit 采样率 + 36bit 总样本 → 时长；块固定在首位
 * - VORBIS_COMMENT（type 4）：TITLE/ARTIST/ALBUM/DATE/GENRE/TRACKNUMBER/LYRICS|UNSYNCEDLYRICS
 *   （键大小写不敏感；长度全 LE —— 与 ID3/MP4 的 BE 相反，坑点）
 * - PICTURE（type 6）：type(4 BE) + MIME + 描述 + 尺寸系 + 数据；优先 type 3 正面封面
 * - 块头：1B（bit7 last + bit0-6 type）+ 3B BE 长度
 * - FLAC 文件头可能先带 ID3v2（非标但存在）——有就跳过
 */
internal object Flac {

    fun parse(bytes: ByteArray): ParsedTags {
        var durationMs: Long? = null
        var sampleRate = 0
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var year: String? = null
        var genre: String? = null
        var track: String? = null
        var lyrics: String? = null
        var albumArt: ByteArray? = null
        try {
            var pos = skipId3v2(bytes)
            if (!matches(bytes, pos, "fLaC")) return ParsedTags()
            pos += 4
            var last = false
            while (!last && pos + 4 <= bytes.size) {
                val header = bytes[pos].toInt() and 0xFF
                last = header and 0x80 != 0
                val type = header and 0x7F
                val len = ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
                    ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
                    (bytes[pos + 3].toInt() and 0xFF)
                val body = pos + 4
                if (body + len > bytes.size) break
                when (type) {
                    0 -> {
                        val info = parseStreamInfo(bytes, body)
                        durationMs = info?.first
                        sampleRate = info?.second ?: 0
                    }

                    4 -> VorbisComment.parse(bytes, body, body + len)?.let { c ->
                        if (c.title != null) title = c.title
                        if (c.artist != null) artist = c.artist
                        if (c.album != null) album = c.album
                        if (c.year != null) year = c.year
                        if (c.genre != null) genre = c.genre
                        if (c.track != null) track = c.track
                        if (c.lyrics != null) lyrics = c.lyrics
                    }

                    6 -> if (albumArt == null) {
                        albumArt = parsePicture(bytes, body, body + len)
                    }
                }
                pos = body + len
            }
        } catch (_: Exception) {
            // 残缺：保留已解析字段
        }
        var bitRate = 0
        if (durationMs != null && durationMs > 0) {
            bitRate = (bytes.size.toLong() * 8 / durationMs).toInt()
        }
        return ParsedTags(
            title = title?.nonEmptyOrNull(),
            artist = artist?.nonEmptyOrNull(),
            album = album?.nonEmptyOrNull(),
            year = year?.nonEmptyOrNull(),
            genre = genre?.nonEmptyOrNull(),
            track = track?.nonEmptyOrNull(),
            durationMs = durationMs?.takeIf { it > 0 },
            bitRateKbps = bitRate.takeIf { it > 0 },
            sampleRateHz = sampleRate.takeIf { it > 0 },
            lyrics = lyrics?.nonEmptyOrNull(),
            albumArt = albumArt,
        )
    }

    private fun skipId3v2(bytes: ByteArray): Int {
        if (bytes.size < 10) return 0
        if (bytes[0] != 'I'.code.toByte() || bytes[1] != 'D'.code.toByte() || bytes[2] != '3'.code.toByte()) return 0
        val size = ((bytes[6].toLong() and 0x7F) shl 21) or ((bytes[7].toLong() and 0x7F) shl 14) or
            ((bytes[8].toLong() and 0x7F) shl 7) or (bytes[9].toLong() and 0x7F)
        return (10 + size).toInt()
    }

    private fun matches(bytes: ByteArray, at: Int, magic: String): Boolean {
        if (at + magic.length > bytes.size) return false
        for (i in magic.indices) {
            if (bytes[at + i].toInt() and 0xFF != magic[i].code) return false
        }
        return true
    }

    /** STREAMINFO：minBlock(2) maxBlock(2) minFrame(3) maxFrame(3) 后 8 字节位域。 */
    private fun parseStreamInfo(b: ByteArray, at: Int): Pair<Long, Int>? {
        // 34B：样本率 20bit | 通道-1 3bit | 位深-1 5bit | 总样本-1 36bit（跨字节位域）
        var sampleRate = 0
        var totalSamples = 0L
        val o = at + 10
        if (o + 8 > b.size) return null
        // 位域：采样率 20bit（o..o+2 高半字节）| 通道 3bit | 位深 5bit | 总样本-1 36bit（o+3 低半字节作高 4 位 + o+4..o+7）
        sampleRate = ((b[o].toInt() and 0xFF) shl 12) or
            ((b[o + 1].toInt() and 0xFF) shl 4) or
            ((b[o + 2].toInt() and 0xF0) shr 4)
        totalSamples = ((b[o + 3].toLong() and 0x0F) shl 32) or
            ((b[o + 4].toLong() and 0xFF) shl 24) or
            ((b[o + 5].toLong() and 0xFF) shl 16) or
            ((b[o + 6].toLong() and 0xFF) shl 8) or
            (b[o + 7].toLong() and 0xFF)
        if (sampleRate <= 0 || totalSamples <= 0) return null
        val durationMs = (totalSamples + 1) * 1000 / sampleRate
        return durationMs to sampleRate
    }

    /** PICTURE：type(4 BE) + mimeLen(4)+mime + descLen(4)+desc + w/h/depth/colors(16) + dataLen(4)+data。 */
    private fun parsePicture(b: ByteArray, from: Int, to: Int): ByteArray? {
        return try {
            val r = ByteReader(b, from)
            val picType = r.u32be().toInt()
            val mimeLen = r.u32be().toInt()
            if (mimeLen < 0 || mimeLen > 256) return null
            r.skip(mimeLen)
            val descLen = r.u32be().toInt()
            if (descLen < 0 || descLen > 4096) return null
            r.skip(descLen)
            r.skip(16) // w/h/depth/colors
            val dataLen = r.u32be().toInt()
            if (dataLen <= 0 || !r.has(dataLen)) return null
            val data = r.bytes(dataLen)
            if (picType == 3) data else data.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun String.nonEmptyOrNull(): String? = takeIf { it.isNotEmpty() }
}
