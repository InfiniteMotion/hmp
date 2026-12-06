package com.hmp.tagparser

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** ogg vorbis / opus：页走查 + granule 时长 + comment。 */
class OggTest {

    private val entries = listOf(
        "TITLE=Ogg Song",
        "ARTIST=Ogg Artist",
        "ALBUM=Ogg Album",
        "DATE=2024",
        "GENRE=Ambient",
        "TRACKNUMBER=5",
        "LYRICS=ogg lyrics",
    )

    @Test
    fun vorbisFullMetadata() {
        val ogg = concat(
            oggPage(0, 0x02, vorbisIdPacket(channels = 2, sampleRate = 44100, nominalBps = 128_000)),
            oggPage(0, 0x00, vorbisCommentPacket(entries)),
            oggPage(44100L * 180, 0x04, ByteArray(100) { 0x77 }),
        )
        val t = TagParser.parse(ogg, "ogg")
        assertNotNull(t)
        assertEquals("Ogg Song", t.title)
        assertEquals("Ogg Artist", t.artist)
        assertEquals("Ogg Album", t.album)
        assertEquals("2024", t.year)
        assertEquals("Ambient", t.genre)
        assertEquals("5", t.track)
        assertEquals("ogg lyrics", t.lyrics)
        assertEquals(180_000L, t.durationMs)
        assertEquals(44100, t.sampleRateHz)
        assertEquals(128, t.bitRateKbps)
    }

    @Test
    fun opusDecodesAt48k() {
        val opus = concat(
            oggPage(0, 0x02, opusHeadPacket(channels = 2, inputRate = 44100)), // 输入率 44100 也按 48000 折算
            oggPage(0, 0x00, opusTagsPacket(entries)),
            oggPage(48_000L * 60, 0x04, ByteArray(100) { 0x66 }),
        )
        val t = TagParser.parse(opus, "opus")
        assertNotNull(t)
        assertEquals("Ogg Song", t.title)
        assertEquals("ogg lyrics", t.lyrics)
        assertEquals(60_000L, t.durationMs)
        assertEquals(48_000, t.sampleRateHz)
    }

    @Test
    fun truncatedOggDoesNotThrow() {
        val full = concat(
            oggPage(0, 0x02, vorbisIdPacket(2, 44100, 128_000)),
            oggPage(0, 0x00, vorbisCommentPacket(entries)),
            oggPage(44100L * 180, 0x04, ByteArray(100)),
        )
        for (cut in intArrayOf(4, 30, 90, 130)) {
            if (cut < full.size) TagParser.parse(full.copyOf(cut), "ogg")
        }
    }

    @Test
    fun notOggReturnsEmpty() {
        val t = TagParser.parse(ascii("NOPE") + ByteArray(64), "ogg")
        assertNotNull(t)
        assertNull(t.title)
        assertNull(t.durationMs)
    }
}
