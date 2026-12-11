package com.hmp.tagparser

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** WAV：fmt 时长 + LIST INFO + id3 chunk（合并优先级：id3 > LIST）。 */
class WavTest {

    private val cover = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x77, 0x88.toByte())

    private fun buildWav(withId3: Boolean = true): ByteArray {
        // PCM mono 22050Hz 16bit → byteRate 44100；data 44100B → 1000ms
        val fmt = wavChunk(
            "fmt ",
            concat(
                u16be(1),
                u16be(1),
                u32le(22_050),
                u32le(44_100),
                u16be(2),
                u16be(16),
            ),
        )
        val data = wavChunk("data", ByteArray(44_100))
        val list = wavChunk(
            "LIST",
            concat(
                ascii("INFO"),
                wavChunk("INAM", ascii("Wav Song")),
                wavChunk("IART", ascii("Wav Artist")),
                wavChunk("IPRD", ascii("Wav Album")),
                wavChunk("ICRD", ascii("2024-05-01")), // 年份取 '-' 前
                wavChunk("IGNR", ascii("Blues")),
                wavChunk("ITRK", ascii("3/12")),
            ),
        )
        var chunks = arrayOf(fmt, data, list)
        if (withId3) {
            val body = concat(
                frame23("TIT2", id3Text(0, "Id3 Wins")),
                frame23("USLT", concat(byteArrayOf(0), ascii("eng"), byteArrayOf(0), ascii("wav lyrics"))),
                frame23("APIC", concat(byteArrayOf(0), ascii("image/jpeg"), byteArrayOf(0), byteArrayOf(3), byteArrayOf(0), cover)),
            )
            chunks += wavChunk("id3 ", concat(id3Header(3, 0, body.size), body))
        }
        return wavFile(*chunks)
    }

    @Test
    fun wavFullMetadata() {
        val t = TagParser.parse(buildWav(), "wav")
        assertNotNull(t)
        assertEquals("Id3 Wins", t.title) // id3 chunk 覆盖 LIST INAM
        assertEquals("Wav Artist", t.artist) // id3 没有的字段从 LIST 来
        assertEquals("Wav Album", t.album)
        assertEquals("2024", t.year)
        assertEquals("Blues", t.genre)
        assertEquals("3/12", t.track)
        assertEquals("wav lyrics", t.lyrics)
        assertContentEquals(cover, t.albumArt)
        assertEquals(1000L, t.durationMs)
        assertEquals(22_050, t.sampleRateHz)
        assertEquals(352, t.bitRateKbps) // 44100 B/s × 8
    }

    @Test
    fun wavListOnly() {
        val t = TagParser.parse(buildWav(withId3 = false), "wav")
        assertNotNull(t)
        assertEquals("Wav Song", t.title)
        assertNull(t.lyrics)
        assertNull(t.albumArt)
    }

    @Test
    fun truncatedWavDoesNotThrow() {
        val full = buildWav()
        for (cut in intArrayOf(12, 30, 100, 40_000)) {
            if (cut < full.size) TagParser.parse(full.copyOf(cut), "wav")
        }
    }

    @Test
    fun notWavReturnsEmpty() {
        val t = TagParser.parse(ascii("XXXX") + ByteArray(64), "wav")
        assertNotNull(t)
        assertNull(t.title)
        assertNull(t.durationMs)
    }
}
