package com.hmp.tagparser.internal

import com.hmp.tagparser.ParsedTags

/**
 * WAV（RIFF）解析：chunk 走查。
 *
 * - `fmt `：采样率 + byteRate → 时长（data 大小 ÷ byteRate）与码率
 * - `LIST`/`INFO`：INAM/IART/IPRD/ICRD/IGNR/ITRK（ICRD 取 '-' 前作年份）
 * - `id3 `：整段 ID3v2 标签，复用 [Id3v2]（歌词/封面只有这里来；字段优先级高于 LIST INFO）
 * - RIFF chunk 数据按偶数对齐（size 不含填充字节）
 */
internal object Wav {

    fun parse(bytes: ByteArray): ParsedTags {
        var sampleRate = 0
        var byteRate = 0
        var dataBytes = -1L
        var listInfo: VorbisComment.Fields? = null
        var id3Tags: Id3v2.Tags? = null
        try {
            if (bytes.size < 12) return ParsedTags()
            if (!matchesMagic(bytes, 0, "RIFF") || !matchesMagic(bytes, 8, "WAVE")) return ParsedTags()
            var pos = 12
            while (pos + 8 <= bytes.size) {
                val id = chunkId(bytes, pos)
                val size = u32leAt(bytes, pos + 4).toInt()
                if (size < 0) break
                val body = pos + 8
                if (body + size > bytes.size) break
                when (id) {
                    "fmt " -> if (size >= 16) {
                        val sr = u32leAt(bytes, body + 4).toInt()
                        val br = u32leAt(bytes, body + 8).toInt()
                        if (sr > 0) sampleRate = sr
                        if (br > 0) byteRate = br
                    }

                    "data" -> if (size > 0) dataBytes = size.toLong()

                    "LIST" -> listInfo = readListInfo(bytes, body, body + size) ?: listInfo

                    "id3 ", "ID3 " -> {
                        val tag = Id3v2.parse(bytes.copyOfRange(body, body + size)) ?: break
                        if (tag.tags.title != null || tag.tags.lyrics != null || tag.tags.albumArt != null ||
                            tag.tags.artist != null || tag.tags.album != null
                        ) {
                            id3Tags = tag.tags
                        }
                    }
                }
                pos = body + size + (size % 2)
            }
        } catch (_: Exception) {
            // 残缺：保留已解析字段
        }

        val durationMs: Long? = if (dataBytes > 0 && byteRate > 0) dataBytes * 1000 / byteRate else null
        val t = id3Tags
        val l = listInfo
        return ParsedTags(
            title = (t?.title ?: l?.title)?.nonEmptyOrNull(),
            artist = (t?.artist ?: l?.artist)?.nonEmptyOrNull(),
            album = (t?.album ?: l?.album)?.nonEmptyOrNull(),
            year = (t?.year ?: l?.year)?.nonEmptyOrNull(),
            genre = (t?.genre ?: l?.genre)?.nonEmptyOrNull(),
            track = (t?.track ?: l?.track)?.nonEmptyOrNull(),
            durationMs = durationMs?.takeIf { it > 0 },
            bitRateKbps = (byteRate * 8 / 1000).takeIf { it > 0 },
            sampleRateHz = sampleRate.takeIf { it > 0 },
            lyrics = t?.lyrics?.nonEmptyOrNull(),
            albumArt = t?.albumArt,
        )
    }

    private fun chunkId(b: ByteArray, at: Int): String = buildString(4) {
        for (i in 0 until 4) append((b[at + i].toInt() and 0xFF).toChar())
    }

    private fun readListInfo(b: ByteArray, from: Int, to: Int): VorbisComment.Fields? {
        if (from + 4 > to || !matchesMagic(b, from, "INFO")) return null
        val f = VorbisComment.Fields()
        var pos = from + 4
        while (pos + 8 <= to) {
            val id = chunkId(b, pos)
            val size = u32leAt(b, pos + 4).toInt()
            if (size < 0 || pos + 8 + size > to) break
            val text = TextCodecs.cleanText(b.copyOfRange(pos + 8, pos + 8 + size).decodeToString())
            if (text.isNotEmpty()) {
                when (id) {
                    "INAM" -> f.title = text
                    "IART" -> f.artist = text
                    "IPRD" -> f.album = text
                    "ICRD" -> f.year = text.substringBefore('-')
                    "IGNR" -> f.genre = text
                    "ITRK" -> f.track = text
                }
            }
            pos = pos + 8 + size + (size % 2)
        }
        return f
    }

    private fun String.nonEmptyOrNull(): String? = takeIf { it.isNotEmpty() }
}
