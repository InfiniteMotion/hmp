package com.hmp.tagparser.internal

/**
 * ID3v2.2 / 2.3 / 2.4 标签解析（只读 mp3 文件头部的 ID3 段，不管音频帧）。
 *
 * 覆盖：文本帧（TT2/TIT2 标题、TP1/TPE1 艺人、TAL/TALB 专辑、TYE/TYER/TDRC 年份、
 * TCO/TCON 流派、TRK/TRCK 音轨）、USLT/ULT 歌词、PIC/APIC 封面、四种文本编码、
 * unsynchronisation（v2.2/2.3 全局 + v2.4 帧级）、extended header 跳过。
 *
 * 容错：残缺文件返回已解析到的字段，不抛。压缩/加密帧跳过（仍推进游标）。
 *
 * 已知编码器怪癖的处理：v2.4 帧长按 spec 是 syncsafe，但个别编码器写普通 u32 ——
 * 解析后校验"下一帧 id 是否合法"，不合法则换普通 u32 再试（JAudioTagger 同款策略）。
 */
internal object Id3v2 {

    class Tags(
        var title: String? = null,
        var artist: String? = null,
        var album: String? = null,
        var year: String? = null,
        var genre: String? = null,
        var track: String? = null,
        var lyrics: String? = null,
        var albumArt: ByteArray? = null,
    )

    class Tag(val totalSize: Int, val tags: Tags)

    /** 文件头有合法 ID3v2 就解析（totalSize 含 header/footer，供定位音频首帧用）；否则 null。 */
    fun parse(bytes: ByteArray): Tag? {
        if (bytes.size < 10) return null
        if (bytes[0] != 'I'.code.toByte() || bytes[1] != 'D'.code.toByte() || bytes[2] != '3'.code.toByte()) {
            return null
        }
        val major = bytes[3].toInt() and 0xFF
        if (major < 2 || major > 4) return null
        val flags = bytes[5].toInt() and 0xFF
        val bodySize = syncsafe(bytes, 6).toInt()
        if (bodySize <= 0) return Tag(10, Tags())
        val unsyncGlobal = flags and 0x80 != 0
        val hasExtended = flags and 0x40 != 0
        val hasFooter = major == 4 && flags and 0x10 != 0

        val bodyEnd = minOf(bytes.size, 10 + bodySize)
        var body = bytes.copyOfRange(10, bodyEnd)
        if (unsyncGlobal && major < 4) body = deUnsync(body)

        val tags = Tags()
        try {
            var r = ByteReader(body)
            if (hasExtended) {
                when (major) {
                    3 -> r.skip(r.u32be().toInt()) // v2.3 扩展头大小不含自身
                    4 -> r.skip(r.u32be().toInt() - 4) // v2.4 syncsafe，含自身
                }
            }
            if (major == 2) parseFramesV22(r, tags) else parseFramesV34(r, major, tags)
        } catch (_: IndexOutOfBoundsException) {
            // 残缺：保留已解析字段
        }
        val total = 10 + bodySize + if (hasFooter) 10 else 0
        return Tag(total, tags)
    }

    // ── v2.2：id(3) + size(3 BE)，无 flags ──
    private fun parseFramesV22(r: ByteReader, tags: Tags) {
        while (r.remaining >= 6) {
            val id = r.ascii(3)
            val size = r.u24be()
            if (id[0] == '\u0000') return // padding
            val data = r.bytesAtMost(size)
            when (id) {
                "TT2" -> tags.title = textOf(data)
                "TP1" -> tags.artist = textOf(data)
                "TAL" -> tags.album = textOf(data)
                "TYE" -> tags.year = textOf(data)
                "TCO" -> tags.genre = genreOf(data)
                "TRK" -> tags.track = textOf(data)
                "ULT" -> parseLyricsFrame(data, tags)
                "PIC" -> parsePictureFrame(data, tags, v22 = true)
            }
        }
    }

    // ── v2.3 / v2.4：id(4) + size(4) + flags(2) ──
    private fun parseFramesV34(r: ByteReader, major: Int, tags: Tags) {
        while (r.remaining >= 10) {
            val id = r.ascii(4)
            if (id[0] == '\u0000') return // padding
            if (!isFrameId(id)) return // 垃圾/错位，停止
            val rawSize = r.u32be().toInt()
            r.u8() // status flags
            val formatFlags = r.u8()
            val size = if (major == 4) pickV24Size(r, rawSize) else rawSize
            if (size <= 0) continue
            val data = r.bytesAtMost(size)

            // v2.3：0x80 压缩（4B 解压大小前置）/ 0x40 加密 / 0x20 分组（1B 前置）
            // v2.4：0x08 压缩 / 0x04 加密 / 0x40 分组（1B）/ 0x02 帧级 unsync / 0x01 数据长度指示（4B 前置）
            val compressed = if (major == 3) formatFlags and 0x80 != 0 else formatFlags and 0x08 != 0
            val encrypted = if (major == 3) formatFlags and 0x40 != 0 else formatFlags and 0x04 != 0
            val grouped = if (major == 3) formatFlags and 0x20 != 0 else formatFlags and 0x40 != 0
            val frameUnsync = major == 4 && formatFlags and 0x02 != 0
            val hasDataLength = major == 4 && formatFlags and 0x01 != 0
            if (compressed || encrypted) continue
            var payload = data
            if (grouped && payload.isNotEmpty()) payload = payload.copyOfRange(1, payload.size)
            if (hasDataLength && payload.size >= 4) payload = payload.copyOfRange(4, payload.size)
            if (frameUnsync) payload = deUnsync(payload)

            if (payload.isEmpty()) continue
            val encoding = payload[0].toInt() and 0xFF
            when (id) {
                "TIT2" -> tags.title = textOf(payload)
                "TPE1" -> tags.artist = textOf(payload)
                "TALB" -> tags.album = textOf(payload)
                "TYER", "TDRC" -> if (tags.year == null) tags.year = textOf(payload)
                "TCON" -> tags.genre = genreOf(payload)
                "TRCK" -> tags.track = textOf(payload)
                "USLT" -> parseLyricsFrame(payload, tags)
                "APIC" -> parsePictureFrame(payload, tags, v22 = false)
            }
        }
    }

    /** v2.4 帧长 syncsafe，个别编码器写普通 u32：看下一帧 id 合法性选一种。 */
    private fun pickV24Size(r: ByteReader, rawSize: Int): Int {
        val syncsafeSize = unsyncSafe(rawSize)
        val nextIsSyncsafe = isFrameId(peekId(r, syncsafeSize))
        if (nextIsSyncsafe || syncsafeSize == rawSize) return syncsafeSize
        if (isFrameId(peekId(r, rawSize))) return rawSize
        return syncsafeSize
    }

    private fun peekId(r: ByteReader, offset: Int): String = try {
        r.bytes.copyOfRange(r.pos + offset, r.pos + offset + 4).decodeToString()
    } catch (_: Exception) {
        ""
    }

    private fun isFrameId(id: String): Boolean =
        id.length == 4 && id.all { it in 'A'..'Z' || it in '0'..'9' }

    private fun genreOf(data: ByteArray): String = Id3Genres.normalizeTcon(textOf(data))

    /** 帧数据 = encoding(1B) + 文本。剥掉 encoding 字节再解码（latin1 不剥会带 NUL、UTF-8 带 \u0001）。 */
    private fun textOf(data: ByteArray): String {
        if (data.isEmpty()) return ""
        return TextCodecs.decodeId3Text(data.copyOfRange(1, data.size), data[0].toInt() and 0xFF)
    }

    /** USLT/ULT：encoding(1) + lang(3) + 描述（按编码 NUL 终止）+ 歌词文本。 */
    private fun parseLyricsFrame(data: ByteArray, tags: Tags) {
        if (data.isEmpty()) return
        val encoding = data[0].toInt() and 0xFF
        if (data.size < 5) return
        var i = 4 // encoding + lang
        i = skipNullTerminated(data, i, encoding)
        if (i > data.size) return
        val raw = data.copyOfRange(i, data.size)
        val text = TextCodecs.decodeId3Text(raw, encoding)
        if (text.isNotEmpty()) tags.lyrics = text
    }

    /** APIC：encoding + MIME(latin-1 NUL) + picType(1) + 描述(NUL) + 数据；PIC：encoding + 格式(3) + picType + 描述 + 数据。 */
    private fun parsePictureFrame(data: ByteArray, tags: Tags, v22: Boolean) {
        if (data.isEmpty()) return
        val encoding = data[0].toInt() and 0xFF
        var i = 1
        if (v22) {
            i += 3 // 3 字符图像格式（"JPG"/"PNG"）
        } else {
            while (i < data.size && data[i] != 0.toByte()) i++ // MIME
            i++ // NUL
        }
        if (i >= data.size) return
        val picType = data[i].toInt() and 0xFF
        i += 1
        i = skipNullTerminated(data, i, encoding)
        if (i > data.size) return
        val image = data.copyOfRange(i, data.size)
        if (image.isEmpty()) return
        // 优先正面封面（type 3）；没有封面先收，已有非 3 的封面遇到 3 则替换
        val current = tags.albumArt
        when {
            current == null || picType == 3 -> tags.albumArt = image
        }
    }

    private fun skipNullTerminated(data: ByteArray, from: Int, encoding: Int): Int {
        var i = from
        if (encoding == 1 || encoding == 2) {
            while (i + 1 < data.size && !(data[i] == 0.toByte() && data[i + 1] == 0.toByte())) i += 2
            i += 2
        } else {
            while (i < data.size && data[i] != 0.toByte()) i++
            i++
        }
        return i
    }

    private fun syncsafe(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0x7F) shl 21) or
            ((b[off + 1].toLong() and 0x7F) shl 14) or
            ((b[off + 2].toLong() and 0x7F) shl 7) or
            (b[off + 3].toLong() and 0x7F)

    /** 已按普通 u32 读出的 4 字节 → 按 syncsafe 重新解释。 */
    private fun unsyncSafe(v: Int): Int {
        val b0 = (v ushr 24) and 0x7F
        val b1 = (v ushr 16) and 0x7F
        val b2 = (v ushr 8) and 0x7F
        val b3 = v and 0x7F
        return (b0 shl 21) or (b1 shl 14) or (b2 shl 7) or b3
    }

    /** FF 00 → FF（unsynchronisation 逆操作）。 */
    private fun deUnsync(b: ByteArray): ByteArray {
        val out = ByteArray(b.size)
        var o = 0
        var i = 0
        while (i < b.size) {
            out[o++] = b[i]
            if (b[i] == 0xFF.toByte() && i + 1 < b.size && b[i + 1] == 0.toByte()) i++
            i++
        }
        return out.copyOf(o)
    }
}
