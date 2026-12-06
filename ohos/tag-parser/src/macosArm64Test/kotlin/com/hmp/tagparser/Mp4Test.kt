package com.hmp.tagparser

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** m4a：moov 在 mdat 后（流式布局）也必须能走到底。 */
class Mp4Test {

    private val cover = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x55, 0x66)

    private fun buildM4a(): ByteArray {
        val ftyp = mp4Box("ftyp", concat(ascii("M4A "), u32be(0), ascii("M4A mp42")))
        val mdat = mp4Box("mdat", ByteArray(500) { 0x55 })

        val mvhd = mp4FullBox("mvhd", concat(u32be(0), u32be(0), u32be(1000), u32be(180_000), ByteArray(84)))

        // esds：ES_Descriptor → DecoderConfigDescriptor → avgBitrate(末位 u32)
        val esds = mp4FullBox(
            "esds",
            byteArrayOf(
                0x03, 0x12, 0x00, 0x01, 0x00, // ES_Descriptor：ES_ID+flags
                0x04, 0x0D, 0x40, 0x05, 0x00, 0x00, 0x00, // DecoderConfig：objType+streamType+bufSize
                0x00, 0x01, 0xF4.toByte(), 0x00, // maxBitrate 128000
                0x00, 0x01, 0xF4.toByte(), 0x00, // avgBitrate 128000
            ),
        )
        val mp4a = mp4Box(
            "mp4a",
            concat(
                ByteArray(6), u16be(1),            // reserved + data_reference_index
                ByteArray(8),                       // reserved ×2
                u16be(2), u16be(16), u16be(0), u16be(0), // channels/samplesize/predef/reserved
                u32be(44100L shl 16),               // 16.16 采样率
                esds,
            ),
        )
        val stsd = mp4FullBox("stsd", concat(u32be(1), mp4a))
        val stbl = mp4Box("stbl", stsd)
        val minf = mp4Box("minf", stbl)
        val mdia = mp4Box("mdia", concat(mp4Box("mdhd", ByteArray(24)), mp4Box("hdlr", ByteArray(24)), minf))
        val trak = mp4Box("trak", concat(mp4Box("tkhd", ByteArray(84)), mdia))

        val ilst = mp4Box(
            "ilst",
            concat(
                mp4IlstItem(copyrightType("nam"), 1, "M4A Song".encodeToByteArray()),
                mp4IlstItem(copyrightType("ART"), 1, "M4A Artist".encodeToByteArray()),
                mp4IlstItem(copyrightType("alb"), 1, "M4A Album".encodeToByteArray()),
                mp4IlstItem(copyrightType("day"), 1, "2024".encodeToByteArray()),
                mp4IlstItem(copyrightType("gen"), 1, "Pop".encodeToByteArray()),
                mp4IlstItem(ascii("trkn"), 0, concat(byteArrayOf(0, 0), u16be(3), u16be(12))),
                mp4IlstItem(ascii("covr"), 13, cover),
                mp4IlstItem(copyrightType("lyr"), 1, "m4a lyrics".encodeToByteArray()),
            ),
        )
        val meta = mp4Box(
            "meta",
            concat(
                byteArrayOf(0, 0, 0, 0), // FullBox version/flags
                mp4Box("hdlr", concat(u32be(0), u32be(0), ascii("mdir"), ByteArray(12))),
                ilst,
            ),
        )
        val udta = mp4Box("udta", meta)
        val moov = mp4Box("moov", concat(mvhd, trak, udta))

        return concat(ftyp, mdat, moov)
    }

    @Test
    fun m4aFullMetadata() {
        val t = TagParser.parse(buildM4a(), "m4a")
        assertNotNull(t)
        assertEquals("M4A Song", t.title)
        assertEquals("M4A Artist", t.artist)
        assertEquals("M4A Album", t.album)
        assertEquals("2024", t.year)
        assertEquals("Pop", t.genre)
        assertEquals("3/12", t.track)
        assertEquals("m4a lyrics", t.lyrics)
        assertContentEquals(cover, t.albumArt)
        assertEquals(180_000L, t.durationMs)
        assertEquals(44100, t.sampleRateHz)
        assertEquals(128, t.bitRateKbps)
    }

    @Test
    fun alacExtensionSameParser() {
        val t = TagParser.parse(buildM4a(), "alac")
        assertNotNull(t)
        assertEquals("M4A Song", t.title)
    }

    @Test
    fun truncatedM4aDoesNotThrow() {
        val full = buildM4a()
        for (cut in intArrayOf(8, 16, 64, 200)) {
            val t = TagParser.parse(full.copyOf(cut), "m4a")
            assertNotNull(t) // 空结果也是结果，不抛
        }
    }

    @Test
    fun emptyBytesReturnEmptyTags() {
        val t = TagParser.parse(ByteArray(0), "m4a")
        assertNotNull(t)
        assertNull(t.title)
        assertNull(t.durationMs)
    }
}
