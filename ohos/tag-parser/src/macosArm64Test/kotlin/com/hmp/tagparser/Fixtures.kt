package com.hmp.tagparser

/** 测试字节流构造助手（合成 fixture，不读真实文件）。 */

internal fun concat(vararg parts: ByteArray): ByteArray {
    val out = ByteArray(parts.sumOf { it.size })
    var p = 0
    for (part in parts) {
        part.copyInto(out, p)
        p += part.size
    }
    return out
}

internal fun ascii(s: String): ByteArray = ByteArray(s.length) { s[it].code.toByte() }

internal fun u16be(v: Int): ByteArray = byteArrayOf((v shr 8).toByte(), v.toByte())

internal fun u16le(v: Int): ByteArray = byteArrayOf(v.toByte(), (v shr 8).toByte())

internal fun u24be(v: Int): ByteArray =
    byteArrayOf((v shr 16).toByte(), (v shr 8).toByte(), v.toByte())

internal fun u32be(v: Long): ByteArray =
    byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())

internal fun u32le(v: Long): ByteArray =
    byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())

internal fun syncsafe(n: Int): ByteArray = byteArrayOf(
    ((n shr 21) and 0x7F).toByte(),
    ((n shr 14) and 0x7F).toByte(),
    ((n shr 7) and 0x7F).toByte(),
    (n and 0x7F).toByte(),
)

internal fun utf16leBom(s: String): ByteArray = concat(
    byteArrayOf(0xFF.toByte(), 0xFE.toByte()),
    ByteArray(s.length * 2) { i ->
        if (i % 2 == 0) (s[i / 2].code and 0xFF).toByte() else ((s[i / 2].code shr 8) and 0xFF).toByte()
    },
)

internal fun utf16beNoBom(s: String): ByteArray =
    ByteArray(s.length * 2) { i ->
        if (i % 2 == 0) ((s[i / 2].code shr 8) and 0xFF).toByte() else (s[i / 2].code and 0xFF).toByte()
    }

// ── ID3 ──

internal fun id3Header(major: Int, flags: Int, bodySize: Int): ByteArray =
    concat(ascii("ID3"), byteArrayOf(major.toByte(), 0, flags.toByte()), syncsafe(bodySize))

internal fun frame22(id: String, data: ByteArray): ByteArray = concat(ascii(id), u24be(data.size), data)

internal fun frame23(id: String, data: ByteArray, formatFlags: Int = 0): ByteArray =
    concat(ascii(id), u32be(data.size.toLong()), byteArrayOf(0, formatFlags.toByte()), data)

internal fun frame24(id: String, data: ByteArray, formatFlags: Int = 0): ByteArray =
    concat(ascii(id), syncsafe(data.size), byteArrayOf(0, formatFlags.toByte()), data)

/** v2.4 个别编码器写普通 u32 帧长（非 syncsafe）。 */
internal fun frame24RawSize(id: String, data: ByteArray): ByteArray =
    concat(ascii(id), u32be(data.size.toLong()), byteArrayOf(0, 0), data)

/** encoding 0=latin1, 1=UTF-16LE+BOM, 2=UTF-16BE 无 BOM, 3=UTF-8。 */
internal fun id3Text(encoding: Int, text: String): ByteArray {
    val body = when (encoding) {
        0 -> ascii(text)
        1 -> utf16leBom(text)
        2 -> utf16beNoBom(text)
        else -> text.encodeToByteArray()
    }
    return concat(byteArrayOf(encoding.toByte()), body)
}

// ── MPEG ──

/** MPEG1 Layer III 128kbps 44100Hz 立体声，无 CRC。 */
internal val MPEG1_L3_128K_44100 = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00.toByte())

/** CBR 音频：header + 填充，总 [totalAudioBytes] 字节。 */
internal fun cbrAudio(totalAudioBytes: Int): ByteArray =
    concat(MPEG1_L3_128K_44100, ByteArray(totalAudioBytes - 4))

/** VBR：帧头后偏移 36 放 Xing（frames+bytes）。 */
internal fun xingAudio(frames: Int, streamBytes: Int, tail: Int = 64): ByteArray = concat(
    MPEG1_L3_128K_44100,
    ByteArray(32),
    ascii("Xing"),
    u32be(0x3),
    u32be(frames.toLong()),
    u32be(streamBytes.toLong()),
    ByteArray(tail),
)

// ── MP4 ──

internal fun mp4Box(type: String, payload: ByteArray): ByteArray =
    concat(u32be((payload.size + 8).toLong()), ascii(type), payload)

internal fun mp4Box(type: ByteArray, payload: ByteArray): ByteArray =
    concat(u32be((payload.size + 8).toLong()), type, payload)

internal fun mp4FullBox(type: String, payload: ByteArray): ByteArray =
    mp4Box(type, concat(byteArrayOf(0, 0, 0, 0), payload))

/** 0xA9 前缀的 atom type（©nam 等，按字节写避免 ASCII 假设）。 */
internal fun copyrightType(suffix: String): ByteArray =
    byteArrayOf(0xA9.toByte()) + ascii(suffix)

internal fun mp4DataBox(dataType: Int, payload: ByteArray): ByteArray =
    mp4Box("data", concat(u32be(dataType.toLong()), u32be(0), payload))

internal fun mp4IlstItem(type: ByteArray, dataType: Int, payload: ByteArray): ByteArray =
    mp4Box(type, mp4DataBox(dataType, payload))

// ── FLAC ──

internal fun flacBlock(last: Boolean, type: Int, body: ByteArray): ByteArray =
    concat(byteArrayOf(((if (last) 0x80 else 0) or type).toByte()), u24be(body.size), body)

internal fun flacStreamInfo(sampleRate: Int, channels: Int, bps: Int, totalSamples: Long): ByteArray {
    val out = ByteArray(34)
    out[0] = 0x10; out[1] = 0x00 // minBlocksize 4096
    out[2] = 0x10; out[3] = 0x00 // maxBlocksize 4096
    val bits = (sampleRate.toLong() shl 44) or ((channels - 1).toLong() shl 41) or
        ((bps - 1).toLong() shl 36) or (totalSamples - 1)
    for (i in 0 until 8) out[10 + i] = ((bits shr (56 - 8 * i)) and 0xFF).toByte()
    return out
}

internal fun vorbisComment(entries: List<String>): ByteArray {
    val vendor = "hmp-test"
    var out = concat(u32le(vendor.length.toLong()), ascii(vendor), u32le(entries.size.toLong()))
    for (e in entries) out = concat(out, u32le(e.length.toLong()), ascii(e))
    return out
}

internal fun flacPictureBlock(data: ByteArray): ByteArray = concat(
    u32be(3), // 正面封面
    u32be("image/jpeg".length.toLong()), ascii("image/jpeg"),
    u32be(0), // 描述空
    u32be(500), u32be(500), u32be(24), u32be(0), // w/h/depth/colors
    u32be(data.size.toLong()),
    data,
)

// ── ogg ──

internal fun u64le(v: Long): ByteArray = ByteArray(8) { i -> ((v shr (8 * i)) and 0xFF).toByte() }

/** ogg 页（测试体 < 255B，单分段）。CRC 填零（解析器不校验）。 */
internal fun oggPage(granule: Long, headerType: Int, body: ByteArray): ByteArray = concat(
    ascii("OggS"),
    byteArrayOf(0, headerType.toByte()),
    u64le(granule),
    u32le(0x1234), // serial
    u32le(0), // seq
    u32le(0), // crc
    byteArrayOf(1, body.size.toByte()), // 分段数(1) + 分段表(1 段)
    body,
)

/** vorbis 识别头包：\x01vorbis + 版本 + 声道 + 采样率 + 码率 max/nominal/min。 */
internal fun vorbisIdPacket(channels: Int, sampleRate: Int, nominalBps: Int): ByteArray = concat(
    byteArrayOf(1), ascii("vorbis"),
    u32le(0), byteArrayOf(channels.toByte()), u32le(sampleRate.toLong()),
    u32le(0), u32le(nominalBps.toLong()), u32le(0), byteArrayOf(0xB8.toByte()),
)

internal fun vorbisCommentPacket(entries: List<String>): ByteArray =
    concat(byteArrayOf(3), ascii("vorbis"), vorbisComment(entries))

internal fun opusHeadPacket(channels: Int, inputRate: Int): ByteArray = concat(
    ascii("OpusHead"), byteArrayOf(1, channels.toByte()), u16le(312), u32le(inputRate.toLong()), u16le(0), byteArrayOf(0),
)

internal fun opusTagsPacket(entries: List<String>): ByteArray =
    concat(ascii("OpusTags"), vorbisComment(entries))

// ── wav ──

/** RIFF chunk（size 不含填充，数据奇数长补零对齐）。 */
internal fun wavChunk(id: String, payload: ByteArray): ByteArray = concat(
    ascii(id), u32le(payload.size.toLong()), payload,
    if (payload.size % 2 == 1) byteArrayOf(0) else ByteArray(0),
)

internal fun wavFile(vararg chunks: ByteArray): ByteArray {
    val body = concat(*chunks)
    return concat(ascii("RIFF"), u32le((body.size + 4).toLong()), ascii("WAVE"), body)
}
