package com.hmp.tagparser.internal

/** ID3 / MP4 / Vorbis comment 的文本解码。commonMain 无 charset API，全手写。 */
internal object TextCodecs {

    /** ID3 编码字节 0-3 → 文本；多余尾零剔除；多值（v2.4 \0 分隔）取首值。 */
    fun decodeId3Text(raw: ByteArray, encoding: Int): String {
        val text = when (encoding) {
            0 -> latin1(raw)

            1 -> utf16(raw, bigEndian = null)

            // 带 BOM，无 BOM 按 LE（规范如此）
            2 -> utf16(raw, bigEndian = true)

            else -> raw.decodeToString() // 3 = UTF-8；残值容错也走 UTF-8
        }
        return cleanText(text)
    }

    /** 去尾零、按 NUL 取首值、去首尾空白。空串归一成空（调用方按 null 判）。 */
    fun cleanText(text: String): String {
        val first = text.substringBefore('\u0000')
        return first.trim()
    }

    fun latin1(raw: ByteArray): String = buildString(raw.size) {
        for (b in raw) append((b.toInt() and 0xFF).toChar())
    }

    /**
     * UTF-16 解码（含代理对）。
     * @param bigEndian null = 检测 BOM（无 BOM 回退 LE）；true/false = 强制字节序
     */
    fun utf16(raw: ByteArray, bigEndian: Boolean?): String {
        if (raw.size < 2) return ""
        var be = bigEndian ?: false
        var off = 0
        if (raw[0] == 0xFE.toByte() && raw[1] == 0xFF.toByte()) {
            be = true
            off = 2
        } else if (raw[0] == 0xFF.toByte() && raw[1] == 0xFE.toByte()) {
            be = false
            off = 2
        }
        val sb = StringBuilder((raw.size - off) / 2)
        var i = off
        while (i + 1 < raw.size) {
            val u = unit(raw, i, be)
            i += 2
            if (u in 0xD800..0xDBFF && i + 1 < raw.size) {
                val lo = unit(raw, i, be)
                if (lo in 0xDC00..0xDFFF) {
                    sb.append(u.toChar()).append(lo.toChar())
                    i += 2
                    continue
                }
            }
            sb.append(u.toChar())
        }
        return sb.toString()
    }

    private fun unit(raw: ByteArray, i: Int, be: Boolean): Int = if (be) {
        ((raw[i].toInt() and 0xFF) shl 8) or (raw[i + 1].toInt() and 0xFF)
    } else {
        ((raw[i + 1].toInt() and 0xFF) shl 8) or (raw[i].toInt() and 0xFF)
    }
}
