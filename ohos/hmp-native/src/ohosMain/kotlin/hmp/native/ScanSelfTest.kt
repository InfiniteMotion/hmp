package hmp.native

import com.hmp.data.database.AppDatabase
import com.hmp.data.database.OhosAppPaths
import com.hmp.data.util.CoverArtStore
import com.hmp.data.util.stableIdFor
import com.hmp.di.initKoinOhos
import com.hmp.domain.music.MusicRepository
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import platform.posix.F_OK
import platform.posix.S_IFDIR
import platform.posix.S_IFMT
import platform.posix.access
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite
import platform.posix.mkdir
import platform.posix.stat
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName

/**
 * P3-4 装机验收（plan：hdc 推样本进沙箱 → 扫描 → 入库字段核对）。
 *
 * 环境证伪了前半句：模拟器无 root、shell 写不进应用沙箱（SELinux），
 * 改为 native 侧合成样本落盘 `filesDir/p3-samples/`（字节布局与
 * `:tag-parser` 的 28 个单测 fixture 同构），走**真实链路**：
 *
 * 写样本 → `MusicRepository.loadMusicFromDevice()`（POSIX 扫描 → tag-parser
 * → 封面落盘 → upsert 三表）→ 逐字段硬核对（期望值由构造参数精确推出）。
 *
 * 覆盖：mp3(ID3v2.4+CBR+USLT+APIC) / m4a(mvhd+esds+ilst) / flac(STREAMINFO+
 * VORBIS_COMMENT+PICTURE) / ogg vorbis(nominal 码率) / opus(48k 固定解码率) /
 * wav(fmt+id3 chunk) / aac、wma(fallback) + 反例：5 秒下限、非白名单。
 */
@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
@CName("hmpScanSelfTest")
fun hmpScanSelfTest(): String {
    val log = StringBuilder()
    return try {
        val sampleDir = "${OhosAppPaths.require()}/p3-samples"
        val (samples, expected, excluded) = buildSamples()

        ensureDir(sampleDir)
        for (s in samples) writeBytes("$sampleDir/${s.name}", s.bytes)

        val koin = initKoinOhos()
        runBlocking {
            val scan = koin.get<MusicRepository>().loadMusicFromDevice()
            check(scan.isSuccess) { "loadMusicFromDevice failed: ${scan.exceptionOrNull()?.message}" }
            verify(koin.get<AppDatabase>(), sampleDir, samples, expected, excluded, log)
        }
        log.toString()
    } catch (e: Throwable) {
        "$log SCAN-SELFTEST-FAIL[${e::class.simpleName}]: ${e.message}"
    }
}

// ── 验收核对 ──────────────────────────────────────────────

private class Sample(val name: String, val bytes: ByteArray)

private class Expected(
    val file: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val bitRateKbps: Int?,
    val sampleRateHz: Int?,
    val format: String,
    val lyrics: String?,
    val cover: ByteArray?, // null → 期望 albumArtUri 为空串
)

private suspend fun verify(
    db: AppDatabase,
    sampleDir: String,
    samples: List<Sample>,
    expected: List<Expected>,
    excluded: List<String>,
    log: StringBuilder,
) {
    val failures = mutableListOf<String>()
    val bytesByName = samples.associateBy { it.name }
    val musicDao = db.musicDao()
    val extraDao = db.musicExtraDao()

    for (e in expected) {
        val id = stableIdFor("$sampleDir/${e.file}")
        val m = musicDao.getMusicById(id).first()
        val extra = extraDao.getByIds(listOf(id)).firstOrNull()
        if (m == null || extra == null) {
            failures.add("${e.file}: 未入库(m=${m != null},extra=${extra != null})")
            continue
        }
        if (m.title != e.title) failures.add("${e.file}.title='${m.title}' want='${e.title}'")
        if (m.artist != e.artist) failures.add("${e.file}.artist='${m.artist}' want='${e.artist}'")
        if (m.album != e.album) failures.add("${e.file}.album='${m.album}' want='${e.album}'")
        if (m.duration != e.durationMs) failures.add("${e.file}.duration=${m.duration} want=${e.durationMs}")
        if (extra.bitRate != e.bitRateKbps) failures.add("${e.file}.bitRate=${extra.bitRate} want=${e.bitRateKbps}")
        if (extra.sampleRate != e.sampleRateHz) failures.add("${e.file}.sampleRate=${extra.sampleRate} want=${e.sampleRateHz}")
        if (extra.format != e.format) failures.add("${e.file}.format='${extra.format}' want='${e.format}'")
        if (extra.lyrics != e.lyrics) failures.add("${e.file}.lyrics='${extra.lyrics}' want='${e.lyrics}'")
        val fileSize = bytesByName[e.file]?.bytes?.size?.toLong()
        if (extra.fileSize != fileSize) failures.add("${e.file}.fileSize=${extra.fileSize} want=$fileSize")
        val wantUri = e.cover?.let { "${OhosAppPaths.require()}/covers/${CoverArtStore.fileNameFor(it)}" } ?: ""
        if (m.albumArtUri != wantUri) failures.add("${e.file}.cover='${m.albumArtUri}' want='$wantUri'")
        if (e.cover != null && access(wantUri, F_OK) != 0) failures.add("${e.file}: 封面未落盘 $wantUri")
        log.append("${e.file}[d=${m.duration} br=${extra.bitRate} sr=${extra.sampleRate}]; ")
    }

    for (x in excluded) {
        val id = stableIdFor("$sampleDir/$x")
        if (musicDao.getMusicById(id).first() != null) failures.add("$x: 应被排除却入库了")
    }

    val count = musicDao.getMusicCount().first()
    if (count != expected.size) failures.add("count=$count want=${expected.size}")

    if (failures.isEmpty()) {
        log.append("SCAN-SELFTEST-OK ${expected.size} tracks")
    } else {
        log.append("SCAN-SELFTEST-FAIL: ${failures.joinToString(" | ")}")
    }
}

// ── 样本构造（字节布局与 :tag-parser 单测 fixture 同构） ──────────────

private fun buildSamples(): Triple<List<Sample>, List<Expected>, List<String>> {
    val coverRed = concat(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()), ascii("red-p3-cover"))
    val coverBlue = concat(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()), ascii("blue-p3-cover"))

    // 1. mp3：ID3v2.4 文本 + USLT + APIC + CBR 音频 80064B
    //    时长 = 80064×8×1000/128000 = 5004ms（Mp3Duration CBR 公式）
    val mp3 = concat(
        id3v24Tag(
            frame24("TIT2", id3Text(0, "Mp3 Title")),
            frame24("TPE1", id3Text(0, "Mp3 Artist")),
            frame24("TALB", id3Text(0, "Mp3 Album")),
            frame24("TDRC", id3Text(0, "2026")),
            frame24("USLT", usltData("mp3 lyrics body")),
            frame24("APIC", apicData(coverRed)),
        ),
        cbrAudio(80_064),
    )

    // 2. m4a：mvhd(1000/6000) + mp4a(44100<<16) + esds(avgBitrate 128000→128) + ilst
    val m4a = concat(
        mp4Box("ftyp", concat(ascii("M4A "), u32be(0), ascii("M4A "))),
        mp4Box("mdat", ByteArray(64)),
        mp4Box(
            "moov",
            concat(
                mp4FullBox("mvhd", concat(u32be(0), u32be(0), u32be(1000), u32be(6000))),
                mp4Box(
                    "trak",
                    mp4Box(
                        "mdia",
                        mp4Box("minf", mp4Box("stbl", mp4FullBox("stsd", concat(u32be(1), mp4aEntry())))),
                    ),
                ),
                mp4Box(
                    "udta",
                    mp4FullBox(
                        "meta",
                        mp4Box(
                            "ilst",
                            concat(
                                mp4IlstItem("nam", "M4a Title"),
                                mp4IlstItem("ART", "M4a Artist"),
                                mp4IlstItem("alb", "M4a Album"),
                                mp4IlstItem("day", "2026"),
                                mp4IlstItem("lyr", "m4a lyrics body"),
                            ),
                        ),
                    ),
                ),
            ),
        ),
    )

    // 3. flac：STREAMINFO(44100/264600 样本=6s) + VORBIS_COMMENT + PICTURE，补零到 90000B
    //    → 码率 = 90000×8/6000 = 120
    val flacBody = concat(
        ascii("fLaC"),
        flacBlock(false, 0, flacStreamInfo(44100, 2, 16, 264_600)),
        flacBlock(
            false,
            4,
            vorbisComment(
                listOf(
                    "TITLE=Flac Title",
                    "ARTIST=Flac Artist",
                    "ALBUM=Flac Album",
                    "DATE=2025",
                    "GENRE=Jazz",
                    "TRACKNUMBER=7",
                    "LYRICS=flac lyrics body",
                ),
            ),
        ),
        flacBlock(true, 6, flacPictureBlock(coverBlue)),
    )
    val flac = padTo(flacBody, 90_000)

    // 4. ogg vorbis：识别头(44100, nominal 96000bps→96) + 评论头 + granule 264600 → 6000ms
    val ogg = concat(
        oggPage(0, 2, vorbisIdPacket(2, 44100, 96_000)),
        oggPage(0, 0, vorbisCommentPacket(listOf("TITLE=Ogg Title", "ARTIST=Ogg Artist", "ALBUM=Ogg Album", "DATE=2025", "LYRICS=ogg lyrics body"))),
        oggPage(264_600, 4, ByteArray(64)),
    )

    // 5. opus：OpusHead(inputRate 44100 → 解码率恒报 48000) + granule 288000 → 6000ms；补零到 90000B → 120
    val opusBody = concat(
        oggPage(0, 2, opusHeadPacket(2, 44_100)),
        oggPage(0, 0, opusTagsPacket(listOf("TITLE=Opus Title", "ARTIST=Opus Artist", "ALBUM=Opus Album", "LYRICS=opus lyrics body"))),
        oggPage(288_000, 4, ByteArray(64)),
    )
    val opus = padTo(opusBody, 90_000)

    // 6. wav：fmt(PCM 8000Hz 单声道 8bit, byteRate 8000) + id3 chunk + data 48000B → 6000ms / 64kbps
    val wav = wavFile(
        wavChunk("fmt ", concat(u16le(1), u16le(1), u32le(8000), u32le(8000), u16le(1), u16le(8))),
        wavChunk(
            "id3 ",
            id3v24Tag(
                frame24("TIT2", id3Text(0, "Wav Title")),
                frame24("TPE1", id3Text(0, "Wav Artist")),
                frame24("TALB", id3Text(0, "Wav Album")),
                frame24("USLT", usltData("wav lyrics body")),
            ),
        ),
        wavChunk("data", ByteArray(48_000)),
    )

    val samples = listOf(
        Sample("tagged.mp3", mp3),
        Sample("tagged.m4a", m4a),
        Sample("tagged.flac", flac),
        Sample("comment.ogg", ogg),
        Sample("opus-test.opus", opus),
        Sample("pcm.wav", wav),
        Sample("plain-aac.aac", ascii("not-a-real-aac-payload")),
        Sample("plain-wma.wma", ascii("not-a-real-wma-payload")),
        // 反例（不入库）
        Sample("short.mp3", concat(id3v24Tag(frame24("TIT2", id3Text(0, "Short"))), cbrAudio(25_000))), // 1562ms < 5s
        Sample("readme.txt", ascii("this is not music")),
    )

    val expected = listOf(
        Expected("tagged.mp3", "Mp3 Title", "Mp3 Artist", "Mp3 Album", 5004, 128, 44100, "MP3", "mp3 lyrics body", coverRed),
        Expected("tagged.m4a", "M4a Title", "M4a Artist", "M4a Album", 6000, 128, 44100, "M4A", "m4a lyrics body", null),
        Expected("tagged.flac", "Flac Title", "Flac Artist", "Flac Album", 6000, 120, 44100, "FLAC", "flac lyrics body", coverBlue),
        Expected("comment.ogg", "Ogg Title", "Ogg Artist", "Ogg Album", 6000, 96, 44100, "OGG", "ogg lyrics body", null),
        Expected("opus-test.opus", "Opus Title", "Opus Artist", "Opus Album", 6000, 120, 48000, "OPUS", "opus lyrics body", null),
        Expected("pcm.wav", "Wav Title", "Wav Artist", "Wav Album", 6000, 64, 8000, "WAV", "wav lyrics body", null),
        Expected("plain-aac.aac", "plain-aac", "Unknown Artist", "Unknown Album", 0, null, null, "AAC", null, null),
        Expected("plain-wma.wma", "plain-wma", "Unknown Artist", "Unknown Album", 0, null, null, "WMA", null, null),
    )
    val excluded = listOf("short.mp3", "readme.txt")
    return Triple(samples, expected, excluded)
}

// ── 字节构造助手（与 :tag-parser Fixtures.kt 同构，独立第三份——host 测试源集不进 .so） ──

private fun concat(vararg parts: ByteArray): ByteArray {
    val out = ByteArray(parts.sumOf { it.size })
    var p = 0
    for (part in parts) {
        part.copyInto(out, p)
        p += part.size
    }
    return out
}

private fun ascii(s: String): ByteArray = ByteArray(s.length) { s[it].code.toByte() }

private fun u16le(v: Int): ByteArray = byteArrayOf(v.toByte(), (v shr 8).toByte())

private fun u24be(v: Int): ByteArray = byteArrayOf((v shr 16).toByte(), (v shr 8).toByte(), v.toByte())

private fun u32be(v: Long): ByteArray = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())

private fun u32le(v: Long): ByteArray = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())

private fun u64le(v: Long): ByteArray = ByteArray(8) { i -> ((v shr (8 * i)) and 0xFF).toByte() }

private fun syncsafe(n: Int): ByteArray = byteArrayOf(
    ((n shr 21) and 0x7F).toByte(),
    ((n shr 14) and 0x7F).toByte(),
    ((n shr 7) and 0x7F).toByte(),
    (n and 0x7F).toByte(),
)

private fun padTo(bytes: ByteArray, totalSize: Int): ByteArray = if (bytes.size >= totalSize) bytes else concat(bytes, ByteArray(totalSize - bytes.size))

// ── ID3 / MPEG ──

private fun id3v24Tag(vararg frames: ByteArray): ByteArray {
    val body = concat(*frames)
    return concat(ascii("ID3"), byteArrayOf(4, 0, 0), syncsafe(body.size), body)
}

private fun frame24(id: String, data: ByteArray): ByteArray = concat(ascii(id), syncsafe(data.size), byteArrayOf(0, 0), data)

private fun id3Text(encoding: Int, text: String): ByteArray = concat(byteArrayOf(encoding.toByte()), ascii(text))

private fun usltData(text: String): ByteArray = concat(byteArrayOf(0), ascii("eng"), byteArrayOf(0), ascii(text))

private fun apicData(cover: ByteArray): ByteArray = concat(byteArrayOf(0), ascii("image/jpeg"), byteArrayOf(0), byteArrayOf(3), byteArrayOf(0), cover)

private val MPEG1_L3_128K_44100 = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00.toByte())

private fun cbrAudio(totalAudioBytes: Int): ByteArray = concat(MPEG1_L3_128K_44100, ByteArray(totalAudioBytes - 4))

// ── MP4 ──

private fun mp4Box(type: String, payload: ByteArray): ByteArray = concat(u32be((payload.size + 8).toLong()), ascii(type), payload)

private fun mp4Box(type: ByteArray, payload: ByteArray): ByteArray = concat(u32be((payload.size + 8).toLong()), type, payload)

private fun mp4FullBox(type: String, payload: ByteArray): ByteArray = mp4Box(type, concat(byteArrayOf(0, 0, 0, 0), payload))

private fun mp4IlstItem(suffix: String, text: String): ByteArray = mp4Box(
    byteArrayOf(0xA9.toByte()) + ascii(suffix),
    mp4Box("data", concat(u32be(1), u32be(0), ascii(text))),
)

private fun mp4aEntry(): ByteArray {
    val entryBody = concat(
        ByteArray(6), // reserved
        byteArrayOf(0, 1), // dataReferenceIndex
        ByteArray(8), // reserved
        byteArrayOf(0, 2), // channels
        byteArrayOf(0, 16), // sampleSize
        byteArrayOf(0, 0), // preDefined
        byteArrayOf(0, 0), // reserved
        byteArrayOf(0xAC.toByte(), 0x44, 0, 0), // samplerate 16.16 = 44100
        esdsBox(),
    )
    return mp4Box("mp4a", entryBody)
}

/** esds：ES_Descriptor(0x03) → DecoderConfigDescriptor(0x04，avgBitrate 128000 bps → 128 kbps)。 */
private fun esdsBox(): ByteArray {
    val dcd = concat(
        byteArrayOf(0x40), // objectTypeIndication: AAC LC
        byteArrayOf(0x15), // streamType
        byteArrayOf(0, 0, 0), // bufferSizeDB
        u32be(128_000), // maxBitrate
        u32be(128_000), // avgBitrate
    )
    val esDescriptor = concat(byteArrayOf(0x03, (3 + 2 + dcd.size).toByte()), byteArrayOf(0, 1, 0), byteArrayOf(0x04, dcd.size.toByte()), dcd)
    return mp4FullBox("esds", esDescriptor)
}

// ── FLAC / Vorbis ──

private fun flacBlock(last: Boolean, type: Int, body: ByteArray): ByteArray = concat(byteArrayOf(((if (last) 0x80 else 0) or type).toByte()), u24be(body.size), body)

private fun flacStreamInfo(sampleRate: Int, channels: Int, bps: Int, totalSamples: Long): ByteArray {
    val out = ByteArray(34)
    out[0] = 0x10
    out[1] = 0x00
    out[2] = 0x10
    out[3] = 0x00
    val bits = (sampleRate.toLong() shl 44) or ((channels - 1).toLong() shl 41) or
        ((bps - 1).toLong() shl 36) or (totalSamples - 1)
    for (i in 0 until 8) out[10 + i] = ((bits shr (56 - 8 * i)) and 0xFF).toByte()
    return out
}

private fun vorbisComment(entries: List<String>): ByteArray {
    val vendor = "hmp-scan-selftest"
    var out = concat(u32le(vendor.length.toLong()), ascii(vendor), u32le(entries.size.toLong()))
    for (e in entries) out = concat(out, u32le(e.length.toLong()), ascii(e))
    return out
}

private fun flacPictureBlock(data: ByteArray): ByteArray = concat(
    u32be(3),
    u32be("image/jpeg".length.toLong()), ascii("image/jpeg"),
    u32be(0),
    u32be(500), u32be(500), u32be(24), u32be(0),
    u32be(data.size.toLong()),
    data,
)

// ── ogg ──

private fun oggPage(granule: Long, headerType: Int, body: ByteArray): ByteArray = concat(
    ascii("OggS"),
    byteArrayOf(0, headerType.toByte()),
    u64le(granule),
    u32le(0x1234),
    u32le(0),
    u32le(0),
    byteArrayOf(1, body.size.toByte()),
    body,
)

private fun vorbisIdPacket(channels: Int, sampleRate: Int, nominalBps: Int): ByteArray = concat(
    byteArrayOf(1), ascii("vorbis"),
    u32le(0), byteArrayOf(channels.toByte()), u32le(sampleRate.toLong()),
    u32le(0), u32le(nominalBps.toLong()), u32le(0), byteArrayOf(0xB8.toByte()),
)

private fun vorbisCommentPacket(entries: List<String>): ByteArray = concat(byteArrayOf(3), ascii("vorbis"), vorbisComment(entries))

private fun opusHeadPacket(channels: Int, inputRate: Int): ByteArray = concat(ascii("OpusHead"), byteArrayOf(1, channels.toByte()), u16le(312), u32le(inputRate.toLong()), u16le(0), byteArrayOf(0))

private fun opusTagsPacket(entries: List<String>): ByteArray = concat(ascii("OpusTags"), vorbisComment(entries))

// ── wav ──

private fun wavChunk(id: String, payload: ByteArray): ByteArray = concat(
    ascii(id),
    u32le(payload.size.toLong()),
    payload,
    if (payload.size % 2 == 1) byteArrayOf(0) else ByteArray(0),
)

private fun wavFile(vararg chunks: ByteArray): ByteArray {
    val body = concat(*chunks)
    return concat(ascii("RIFF"), u32le((body.size + 4).toLong()), ascii("WAVE"), body)
}

// ── POSIX 落盘 ──

@OptIn(ExperimentalForeignApi::class)
private fun ensureDir(path: String) = memScoped {
    val st = alloc<stat>()
    if (stat(path, st.ptr) == 0) {
        check((st.st_mode.toInt() and S_IFMT.toInt()) == S_IFDIR.toInt()) { "不是目录: $path" }
    } else {
        check(mkdir(path, 448u) == 0) { "mkdir 失败: $path" } // 448 = 0700
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun writeBytes(path: String, bytes: ByteArray) = memScoped {
    val f = fopen(path, "wb") ?: error("fopen 失败: $path")
    try {
        bytes.usePinned { pinned ->
            val n = fwrite(pinned.addressOf(0), 1u, bytes.size.toULong(), f).toInt()
            check(n == bytes.size) { "fwrite 只写了 $n/${bytes.size}: $path" }
        }
    } finally {
        fclose(f)
    }
}
