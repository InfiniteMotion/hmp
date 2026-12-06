package com.hmp.tagparser.internal

/**
 * Vorbis comment 解析：FLAC 的 VORBIS_COMMENT 块、ogg vorbis 的 0x03 包、
 * opus 的 OpusTags 包共用。长度全 LE（与 ID3/MP4 的 BE 相反）。
 */
internal object VorbisComment {

    class Fields(
        var title: String? = null,
        var artist: String? = null,
        var album: String? = null,
        var year: String? = null,
        var genre: String? = null,
        var track: String? = null,
        var lyrics: String? = null,
    )

    fun parse(b: ByteArray, from: Int, to: Int): Fields? {
        val r = ByteReader(b, from)
        if (!r.has(4)) return null
        val vendorLen = r.u32le().toInt()
        if (vendorLen < 0 || !r.has(vendorLen)) return null
        r.skip(vendorLen)
        if (!r.has(4)) return null
        val count = r.u32le().toInt()
        if (count < 0 || count > 10_000) return null
        val f = Fields()
        repeat(count) {
            if (!r.has(4)) return f
            val len = r.u32le().toInt()
            if (len < 0 || !r.has(len)) return f
            val entry = r.bytes(len).decodeToString()
            val eq = entry.indexOf('=')
            if (eq <= 0) return@repeat
            val key = entry.substring(0, eq).uppercase()
            val value = entry.substring(eq + 1).trim()
            if (value.isEmpty()) return@repeat
            when (key) {
                "TITLE" -> f.title = value
                "ARTIST" -> f.artist = value
                "ALBUM" -> f.album = value
                "DATE" -> f.year = value
                "GENRE" -> f.genre = value
                "TRACKNUMBER" -> f.track = value
                "LYRICS", "UNSYNCEDLYRICS" -> f.lyrics = value
            }
        }
        return f
    }
}
