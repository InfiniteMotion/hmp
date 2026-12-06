package com.hmp.tagparser

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ID3v2.2/2.3/2.4 + MPEG 时长解析。全部合成 fixture。 */
class Id3v2Mp3Test {

    private val cover = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 9, 9)

    // ── v2.3：全字段 ──

    @Test
    fun v23FullMetadata() {
        val body = concat(
            frame23("TIT2", id3Text(1, "Title23")),   // UTF-16 BOM
            frame23("TPE1", id3Text(0, "Artist23")),  // latin-1
            frame23("TALB", id3Text(3, "Album23")),   // UTF-8
            frame23("TYER", id3Text(0, "2024")),
            frame23("TCON", id3Text(0, "(17)")),      // → Rock
            frame23("TRCK", id3Text(0, "3/12")),
            frame23("USLT", concat(byteArrayOf(0), ascii("eng"), byteArrayOf(0), ascii("line1\nline2"))),
            frame23(
                "APIC",
                concat(byteArrayOf(0), ascii("image/jpeg"), byteArrayOf(0), byteArrayOf(3), byteArrayOf(0), cover),
            ),
        )
        val mp3 = concat(id3Header(3, 0, body.size), body, cbrAudio(131072))

        val t = TagParser.parse(mp3, "mp3")
        assertNotNull(t)
        assertEquals("Title23", t.title)
        assertEquals("Artist23", t.artist)
        assertEquals("Album23", t.album)
        assertEquals("2024", t.year)
        assertEquals("Rock", t.genre)
        assertEquals("3/12", t.track)
        assertEquals("line1\nline2", t.lyrics)
        assertContentEquals(cover, t.albumArt)
        assertEquals(8192L, t.durationMs) // 131072B * 8 / 128kbps
        assertEquals(128, t.bitRateKbps)
        assertEquals(44100, t.sampleRateHz)
    }

    // ── v2.2：3 字节帧 id ──

    @Test
    fun v22Frames() {
        val body = concat(
            frame22("TT2", id3Text(0, "Title22")),
            frame22("TP1", id3Text(0, "Artist22")),
            frame22("TAL", id3Text(0, "Album22")),
            frame22("TYE", id3Text(0, "2023")),
            frame22("TCO", id3Text(0, "(13)")), // → Pop
            frame22("TRK", id3Text(0, "7")),
            frame22("ULT", concat(byteArrayOf(0), ascii("eng"), byteArrayOf(0), ascii("lyrics22"))),
            frame22("PIC", concat(byteArrayOf(0), ascii("JPG"), byteArrayOf(3), byteArrayOf(0), cover)),
        )
        val mp3 = concat(id3Header(2, 0, body.size), body, cbrAudio(2048))

        val t = TagParser.parse(mp3, "mp3")
        assertNotNull(t)
        assertEquals("Title22", t.title)
        assertEquals("Artist22", t.artist)
        assertEquals("Album22", t.album)
        assertEquals("2023", t.year)
        assertEquals("Pop", t.genre)
        assertEquals("7", t.track)
        assertEquals("lyrics22", t.lyrics)
        assertContentEquals(cover, t.albumArt)
    }

    // ── v2.4：syncsafe 帧长 + UTF-16BE 无 BOM + raw u32 编码器怪癖 ──

    @Test
    fun v24SyncsafeAndUtf16Be() {
        val body = concat(
            frame24("TIT2", id3Text(2, "Title24")), // UTF-16BE 无 BOM
            frame24("TDRC", id3Text(0, "2025")),
        )
        val mp3 = concat(id3Header(4, 0, body.size), body, cbrAudio(2048))

        val t = TagParser.parse(mp3, "mp3")
        assertNotNull(t)
        assertEquals("Title24", t.title)
        assertEquals("2025", t.year)
    }

    @Test
    fun v24RawSizeEncoderQuirk() {
        // 小写载荷：offset 处不能恰好是 4 个 [A-Z0-9]，否则 syncsafe 双试启发式无法判向
        val longArtist = "a".repeat(200)
        val body = concat(
            frame24RawSize("TPE1", id3Text(0, longArtist)),
            frame24("TALB", id3Text(0, "AlbumQuirk")),
        )
        val mp3 = concat(id3Header(4, 0, body.size), body, cbrAudio(2048))

        val t = TagParser.parse(mp3, "mp3")
        assertNotNull(t)
        assertEquals(longArtist, t.artist)
        assertEquals("AlbumQuirk", t.album)
    }

    // ── 时长 ──

    @Test
    fun vbrXingDuration() {
        // 1000 帧 × 1152 样本 / 44100 = 26122ms；500000B → 153kbps
        val mp3 = concat(id3Header(3, 0, 0), xingAudio(frames = 1000, streamBytes = 500_000))
        val t = TagParser.parse(mp3, "mp3")
        assertNotNull(t)
        assertEquals(26122L, t.durationMs)
        assertEquals(153, t.bitRateKbps)
        assertEquals(44100, t.sampleRateHz)
    }

    @Test
    fun id3v1TailExcludedFromDuration() {
        // ID3v1 = "TAG" + 125 字节内容 = 128
        val mp3 = concat(id3Header(3, 0, 0), cbrAudio(131072), ascii("TAG"), ByteArray(125))
        val t = TagParser.parse(mp3, "mp3")
        assertNotNull(t)
        assertEquals(8192L, t.durationMs)
    }

    @Test
    fun bareMpegNoTags() {
        val t = TagParser.parse(cbrAudio(16384), "mp3")
        assertNotNull(t)
        assertEquals(1024L, t.durationMs)
        assertNull(t.title)
        assertNull(t.lyrics)
    }

    // ── 容错 ──

    @Test
    fun truncatedId3KeepsParsedFields() {
        val body = concat(
            frame23("TIT2", id3Text(0, "Kept")),
            frame23("TALB", id3Text(0, "Cut")),
        )
        val full = concat(id3Header(3, 0, body.size + 64), body)
        // 裁掉 8 字节：TIT2（10+5）完整保留，TALB 帧头不足 10 字节而中止
        val truncated = full.copyOf(full.size - 8)

        val t = TagParser.parse(truncated, "mp3")
        assertNotNull(t)
        assertEquals("Kept", t.title)
    }

    @Test
    fun garbageReturnsNull() {
        assertNull(TagParser.parse(ByteArray(64) { it.toByte() }, "mp3"))
        assertNull(TagParser.parse(ByteArray(0), "mp3"))
    }

    @Test
    fun unsupportedExtensionReturnsNull() {
        assertNull(TagParser.parse(cbrAudio(2048), "wma"))
        assertNull(TagParser.parse(cbrAudio(2048), "aac"))
        assertNull(TagParser.parse(cbrAudio(2048), ""))
        // 大小写不敏感
        assertNotNull(TagParser.parse(cbrAudio(2048), "MP3"))
    }

    @Test
    fun flacBytesAreNotMpeg() {
        val flacLike = concat(ascii("fLaC"), ByteArray(64))
        // 无 ID3 也无帧同步 → null
        assertNull(TagParser.parse(flacLike, "mp3"))
    }
}
