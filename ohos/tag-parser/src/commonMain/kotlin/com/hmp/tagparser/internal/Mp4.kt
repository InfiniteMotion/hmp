package com.hmp.tagparser.internal

import com.hmp.tagparser.ParsedTags

/**
 * MP4/M4A 容器解析（ISO BMFF atom 走查）。
 *
 * - 时长：`moov→mvhd`（timescale + duration；version 0 用 u32，version 1 用 u64）
 * - 标签：`moov→udta→meta→ilst`（©nam/©ART/©alb/©day/©gen/gnre/trkn/covr/©lyr）；
 *   `meta` 是 FullBox（type 后 4 字节 version/flags 再才是子 atom）——漏跳这 4 字节
 *   是 m4a 标签读不出来的最常见原因。
 * - 采样率：`moov→trak→mdia→minf→stbl→stsd→mp4a|alac`（AudioSampleEntry 偏移 32 的 16.16 定点）
 * - 码率：`esds`（DecoderConfigDescriptor.avgBitrate）；读不到回退 fileSize×8÷时长
 * - moov 在文件尾（流式布局）必须能正确跳过 `mdat` 找到 —— size==1 走 64 位扩展 size。
 *
 * © = 0xA9，全部按字节比较（ASCII decode 假设会错）。
 */
internal object Mp4 {

    fun parse(bytes: ByteArray): ParsedTags {
        val ctx = Ctx(bytes)
        try {
            var pos = 0
            while (pos + 8 <= bytes.size) {
                val size = boxLen(bytes, pos)
                if (size < 8) break
                if (typeAt(bytes, pos) == "moov") {
                    ctx.readMoov(pos, pos + size.toInt())
                }
                pos += size.toInt()
            }
        } catch (_: Exception) {
            // 残缺：保留已解析字段
        }
        return ctx.build()
    }

    /** 收集态：字段 + 最终组装。 */
    private class Ctx(private val bytes: ByteArray) {
        var timescale = 0L
        var durationUnits = -1L
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var year: String? = null
        var genre: String? = null
        var track: String? = null
        var lyrics: String? = null
        var albumArt: ByteArray? = null
        var sampleRate = 0
        var bitRate = 0

        fun readMoov(from: Int, to: Int) {
            forEachChild(bytes, from + 8, to) { start ->
                when (typeAt(bytes, start)) {
                    "mvhd" -> readMvhd(start)
                    "trak" -> readTrak(start)
                    "udta" -> readUdta(start)
                }
                true
            }
        }

        private fun readMvhd(start: Int) {
            val r = ByteReader(bytes, start + 8)
            val version = r.u8()
            r.skip(3)
            if (version == 1) {
                r.skip(16)
                timescale = r.u32be()
                durationUnits = r.u64be()
            } else {
                r.skip(8)
                timescale = r.u32be()
                durationUnits = r.u32be()
            }
        }

        private fun readTrak(start: Int) {
            val trakTo = start + boxLen(bytes, start).toInt()
            val mdia = findChild(bytes, start, trakTo, "mdia") ?: return
            val minf = findChild(bytes, mdia, mdia + boxLen(bytes, mdia).toInt(), "minf") ?: return
            val stbl = findChild(bytes, minf, minf + boxLen(bytes, minf).toInt(), "stbl") ?: return
            val stsd = findChild(bytes, stbl, stbl + boxLen(bytes, stbl).toInt(), "stsd") ?: return
            // stsd：FullBox，8 header + 4 version/flags + 4 entryCount 后才是条目
            forEachChild(bytes, stsd + 16, stsd + boxLen(bytes, stsd).toInt()) { entry ->
                val t = typeAt(bytes, entry)
                if (t == "mp4a" || t == "alac") {
                    readAudioEntry(entry)
                    return@forEachChild false
                }
                true
            }
        }

        private fun readAudioEntry(entry: Int) {
            val r = ByteReader(bytes, entry + 8 + 6 + 2 + 8)
            r.skip(2 + 2 + 4)
            val sr = (r.u32be() shr 16).toInt()
            if (sr > 0) sampleRate = sr
            val entryTo = entry + boxLen(bytes, entry).toInt()
            // AudioSampleEntry 固定字段 36 字节（header 8 + reserved/dataRef/ch/sampleRate…），子 box 在其后
            val esds = findChild(bytes, entry, entryTo, "esds", bodyOffset = 36)
            if (esds != null) {
                val br = readEsdsBitrate(bytes, esds)
                if (br > 0) bitRate = br
            }
        }

        private fun readUdta(start: Int) {
            val udtaTo = start + boxLen(bytes, start).toInt()
            val meta = findChild(bytes, start, udtaTo, "meta") ?: return
            // meta 是 FullBox：子 atom 从 header(8) + version/flags(4) 开始
            val metaTo = meta + boxLen(bytes, meta).toInt()
            val ilst = findChild(bytes, meta, metaTo, "ilst", bodyOffset = 12) ?: return
            val ilstTo = ilst + boxLen(bytes, ilst).toInt()
            forEachChild(bytes, ilst + 8, ilstTo) { item ->
                readIlstItem(item)
                true
            }
        }

        private fun readIlstItem(item: Int) {
            val t = typeAt(bytes, item)
            val itemTo = item + boxLen(bytes, item).toInt()
            forEachChild(bytes, item + 8, itemTo) { child ->
                if (typeAt(bytes, child) == "data") {
                    applyData(t, child)
                    return@forEachChild false
                }
                true
            }
        }

        private fun applyData(itemType: String, dataBox: Int) {
            val r = ByteReader(bytes, dataBox + 8)
            val versionFlags = r.u32be()
            val dataType = (versionFlags and 0x00FF_FFFF).toInt()
            r.skip(4) // locale
            val headerLen = 16
            val dataTo = dataBox + boxLen(bytes, dataBox).toInt()
            if (dataTo <= r.pos) return
            val payload = bytes.copyOfRange(r.pos, dataTo)
            if (payload.isEmpty()) return
            fun text(): String = when (dataType) {
                2 -> TextCodecs.utf16(payload, bigEndian = null)
                else -> payload.decodeToString()
            }.trim()
            when (itemType) {
                "©nam" -> title = text()
                "©ART" -> artist = text()
                "©alb" -> album = text()
                "©day" -> year = text()
                "©gen" -> genre = text()
                "©lyr" -> lyrics = text()
                "gnre" -> if (payload.size >= 2) {
                    genre = Id3Genres.nameOrNull((payload.u16beAt(0)) - 1)
                }
                "trkn" -> if (payload.size >= 4) {
                    val n = payload.u16beAt(2)
                    if (n > 0) {
                        var s = n.toString()
                        if (payload.size >= 6) {
                            val total = payload.u16beAt(4)
                            if (total > 0) s += "/$total"
                        }
                        track = s
                    }
                }
                "covr" -> if (albumArt == null && (dataType == 13 || dataType == 14 || payload.isNotEmpty())) {
                    albumArt = payload
                }
            }
        }

        fun build(): ParsedTags {
            val durationMs = if (timescale > 0 && durationUnits > 0) {
                durationUnits * 1000 / timescale
            } else {
                null
            }
            var br = bitRate
            if (br == 0 && durationMs != null && durationMs > 0) {
                br = (bytes.size.toLong() * 8 / durationMs).toInt()
            }
            return ParsedTags(
                title = title?.nonEmptyOrNull(),
                artist = artist?.nonEmptyOrNull(),
                album = album?.nonEmptyOrNull(),
                year = year?.nonEmptyOrNull(),
                genre = genre?.nonEmptyOrNull(),
                track = track?.nonEmptyOrNull(),
                durationMs = durationMs?.takeIf { it > 0 },
                bitRateKbps = br.takeIf { it > 0 },
                sampleRateHz = sampleRate.takeIf { it > 0 },
                lyrics = lyrics?.nonEmptyOrNull(),
                albumArt = albumArt,
            )
        }
    }

    // ── box 基础设施 ──

    /** box 全长（含 8 字节 header；size==1 走 64 位扩展）。非法返回 0。 */
    private fun boxLen(bytes: ByteArray, start: Int): Long {
        if (start + 8 > bytes.size) return 0
        var size = u32beAt(bytes, start).toLong()
        if (size == 1L) {
            if (start + 16 > bytes.size) return 0
            size = u64beAt(bytes, start + 8)
        }
        return size
    }

    /** box type（4 字节，© 原样保留为字符 U+00A9）。 */
    private fun typeAt(bytes: ByteArray, start: Int): String {
        if (start + 8 > bytes.size) return ""
        return buildString(4) {
            for (i in 4..7) append((bytes[start + i].toInt() and 0xFF).toChar())
        }
    }

    private fun forEachChild(
        bytes: ByteArray,
        from: Int,
        to: Int,
        visit: (start: Int) -> Boolean,
    ) {
        var pos = from
        while (pos + 8 <= to) {
            val size = boxLen(bytes, pos)
            if (size < 8 || pos + size > to) return
            if (!visit(pos)) return
            pos += size.toInt()
        }
    }

    /** 在 [from, to) 的 box 内容区里找 type 直属子 box；[bodyOffset] 用于 FullBox（meta +4）。 */
    private fun findChild(bytes: ByteArray, from: Int, to: Int, type: String, bodyOffset: Int = 8): Int? {
        var found: Int? = null
        forEachChild(bytes, from + bodyOffset, to) { start ->
            if (typeAt(bytes, start) == type) {
                found = start
                return@forEachChild false
            }
            true
        }
        return found
    }

    /** esds：FullBox + ES_Descriptor(0x03) → DecoderConfigDescriptor(0x04) → 末位 avgBitrate(u32)。 */
    private fun readEsdsBitrate(bytes: ByteArray, esdsStart: Int): Int {
        return try {
            val r = ByteReader(bytes, esdsStart + 8 + 4) // header + version/flags
            if (r.u8() != 0x03) return 0
            skipDescriptorLength(r)
            r.skip(3) // ES_ID(2) + flags(1)
            if (r.u8() != 0x04) return 0
            skipDescriptorLength(r)
            r.skip(1 + 1 + 3 + 4) // objectType + streamType + bufferSizeDB(3) + maxBitrate(4)
            // avgBitrate 单位是 bit/s，ParsedTags.bitRateKbps 要 kbps
            (r.u32be() / 1000).toInt()
        } catch (_: Exception) {
            0
        }
    }

    private fun skipDescriptorLength(r: ByteReader) {
        while (r.has(1)) {
            if (r.u8() and 0x80 == 0) return
        }
    }

    private fun u32beAt(b: ByteArray, i: Int): Long =
        ((b[i].toLong() and 0xFF) shl 24) or ((b[i + 1].toLong() and 0xFF) shl 16) or
            ((b[i + 2].toLong() and 0xFF) shl 8) or (b[i + 3].toLong() and 0xFF)

    private fun u64beAt(b: ByteArray, i: Int): Long =
        (u32beAt(b, i) shl 32) or u32beAt(b, i + 4)

    private fun ByteArray.u16beAt(i: Int): Int =
        ((this[i].toInt() and 0xFF) shl 8) or (this[i + 1].toInt() and 0xFF)

    private fun String.nonEmptyOrNull(): String? = takeIf { it.isNotEmpty() }
}
