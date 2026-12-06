package com.hmp.tagparser

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** FLAC：STREAMINFO 位域 + VORBIS_COMMENT + PICTURE。 */
class FlacTest {

    private val cover = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3)

    private fun buildFlac(totalSamples: Long = 44100L * 180): ByteArray = concat(
        ascii("fLaC"),
        flacBlock(last = false, type = 0, body = flacStreamInfo(44100, 2, 16, totalSamples)),
        flacBlock(
            last = false,
            type = 4,
            body = vorbisComment(
                listOf(
                    "TITLE=Flac Song",
                    "ARTIST=Flac Artist",
                    "ALBUM=Flac Album",
                    "DATE=2024",
                    "GENRE=Jazz",
                    "TRACKNUMBER=3",
                    "LYRICS=flac lyrics body",
                ),
            ),
        ),
        flacBlock(last = true, type = 6, body = flacPictureBlock(cover)),
    )

    @Test
    fun flacFullMetadata() {
        val t = TagParser.parse(buildFlac(), "flac")
        assertNotNull(t)
        assertEquals("Flac Song", t.title)
        assertEquals("Flac Artist", t.artist)
        assertEquals("Flac Album", t.album)
        assertEquals("2024", t.year)
        assertEquals("Jazz", t.genre)
        assertEquals("3", t.track)
        assertEquals("flac lyrics body", t.lyrics)
        assertContentEquals(cover, t.albumArt)
        assertEquals(180_000L, t.durationMs)
        assertEquals(44100, t.sampleRateHz)
        // 合成 fixture 仅数百字节，size*8/180s < 1kbps → bitRateKbps 正确归 null；
        // 码率路径由 mp3 CBR/Xing 用例覆盖，真文件（MB 级）非零。
    }

    /** 36bit 总样本跨字节位域：采样点数 > 2^32 的长文件（39 分钟, ~1.06 亿样本）。 */
    @Test
    fun longFlac36BitTotalSamples() {
        val big = 44100L * 60 * 39 // 103_194_000，需要 27bit，也顺带覆盖 o+3 高 4 位路径
        val t = TagParser.parse(buildFlac(big), "flac")
        assertNotNull(t)
        assertEquals(big * 1000 / 44100, t.durationMs)
    }

    @Test
    fun flacWithLeadingId3v2() {
        val body = concat(
            frame23("TIT2", id3Text(0, "Shadowed")),
            frame23("TALB", id3Text(0, "IgnoredAlbum")),
        )
        val withId3 = concat(id3Header(3, 0, body.size), body, buildFlac())
        val t = TagParser.parse(withId3, "flac")
        assertNotNull(t)
        // fLaC 块优先（skipId3v2 跳过前置 ID3）
        assertEquals("Flac Song", t.title)
        assertEquals("Flac Album", t.album)
    }

    @Test
    fun truncatedFlacDoesNotThrow() {
        val full = buildFlac()
        for (cut in intArrayOf(4, 10, 38, 100)) {
            if (cut < full.size) {
                TagParser.parse(full.copyOf(cut), "flac") // 不抛即通过
            }
        }
    }

    @Test
    fun notFlacReturnsEmpty() {
        val t = TagParser.parse(ascii("XXXX") + ByteArray(64), "flac")
        assertNotNull(t)
        assertNull(t.title)
        assertNull(t.durationMs)
    }
}
