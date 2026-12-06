package com.hmp.tagparser.internal

/** ID3v1 / MP4 gnre 用的 80 个标准流派名（ID3v2.3 spec 附录 A）。 */
internal object Id3Genres {
    val NAMES = arrayOf(
        "Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge",
        "Hip-Hop", "Jazz", "Metal", "New Age", "Oldies", "Other", "Pop", "R&B",
        "Rap", "Reggae", "Rock", "Techno", "Industrial", "Alternative", "Ska",
        "Death Metal", "Pranks", "Soundtrack", "Euro-Techno", "Ambient",
        "Trip-Hop", "Vocal", "Jazz+Funk", "Fusion", "Trance", "Classical",
        "Instrumental", "Acid", "House", "Game", "Sound Clip", "Gospel", "Noise",
        "AlternRock", "Bass", "Soul", "Punk", "Space", "Meditative",
        "Instrumental Pop", "Instrumental Rock", "Ethnic", "Gothic", "Darkwave",
        "Techno-Industrial", "Electronic", "Pop-Folk", "Eurodance", "Dream",
        "Southern Rock", "Comedy", "Cult", "Gangsta", "Top 40", "Christian Rap",
        "Pop/Funk", "Jungle", "Native American", "Cabaret", "New Wave",
        "Psychedelic", "Rave", "Showtunes", "Trailer", "Lo-Fi", "Tribal",
        "Acid Punk", "Acid Jazz", "Polka", "Retro", "Musical", "Rock & Roll",
        "Hard Rock",
    )

    fun nameOrNull(index: Int): String? = NAMES.getOrNull(index)

    /** TCON 内容规整："(17)" → 流派名；"(17)Rock" → "Rock"；"Rock" → 原样。 */
    fun normalizeTcon(raw: String): String {
        val text = raw.trim()
        if (!text.startsWith("(")) return text
        val close = text.indexOf(')')
        if (close < 0) return text
        val num = text.substring(1, close).toIntOrNull()
        val rest = text.substring(close + 1).trim()
        if (num == null) return text
        return when {
            rest.isNotEmpty() -> rest
            num in NAMES.indices -> NAMES[num]
            else -> text
        }
    }
}
