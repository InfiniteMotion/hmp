package com.hmp.tagparser.internal

/** 顺序读小端/大端整数的字节游标。越界一律抛 [IndexOutOfBounds]，调用方负责 try。 */
internal class ByteReader(val bytes: ByteArray, var pos: Int = 0) {    val remaining: Int get() = bytes.size - pos

    fun has(n: Int): Boolean = remaining >= n

    fun skip(n: Int) {
        pos += n
    }

    fun u8(): Int {
        val v = bytes[pos].toInt() and 0xFF
        pos += 1
        return v
    }

    fun u16be(): Int {
        val v = ((bytes[pos].toInt() and 0xFF) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
        pos += 2
        return v
    }

    fun u16le(): Int {
        val v = ((bytes[pos + 1].toInt() and 0xFF) shl 8) or (bytes[pos].toInt() and 0xFF)
        pos += 2
        return v
    }

    fun u24be(): Int {
        val v = ((bytes[pos].toInt() and 0xFF) shl 16) or
            ((bytes[pos + 1].toInt() and 0xFF) shl 8) or
            (bytes[pos + 2].toInt() and 0xFF)
        pos += 3
        return v
    }

    fun u24le(): Int {
        val v = ((bytes[pos + 2].toInt() and 0xFF) shl 16) or
            ((bytes[pos + 1].toInt() and 0xFF) shl 8) or
            (bytes[pos].toInt() and 0xFF)
        pos += 3
        return v
    }

    fun u32be(): Long {
        val v = ((bytes[pos].toLong() and 0xFF) shl 24) or
            ((bytes[pos + 1].toLong() and 0xFF) shl 16) or
            ((bytes[pos + 2].toLong() and 0xFF) shl 8) or
            (bytes[pos + 3].toLong() and 0xFF)
        pos += 4
        return v
    }

    fun u32le(): Long {
        val v = ((bytes[pos + 3].toLong() and 0xFF) shl 24) or
            ((bytes[pos + 2].toLong() and 0xFF) shl 16) or
            ((bytes[pos + 1].toLong() and 0xFF) shl 8) or
            (bytes[pos].toLong() and 0xFF)
        pos += 4
        return v
    }

    fun u64be(): Long {
        val hi = u32be()
        val lo = u32be()
        return (hi shl 32) or lo
    }

    fun bytes(n: Int): ByteArray {
        val out = bytes.copyOfRange(pos, pos + n)
        pos += n
        return out
    }

    /** 读 n 字节但最多到剩余长度（尾部截断容错）。 */
    fun bytesAtMost(n: Int): ByteArray {
        val take = if (n > remaining) remaining else n
        return bytes(take)
    }

    fun ascii(n: Int): String = buildString {
        for (i in 0 until n) {
            append((bytes[pos + i].toInt() and 0xFF).toChar())
        }
        pos += n
    }
}

// ── 供 Flac/Ogg/Wav 跨函数使用的顶层助手 ──

internal fun matchesMagic(b: ByteArray, at: Int, magic: String): Boolean {
    if (at < 0 || at + magic.length > b.size) return false
    for (i in magic.indices) {
        if (b[at + i].toInt() and 0xFF != magic[i].code) return false
    }
    return true
}

internal fun u32leAt(b: ByteArray, i: Int): Long =
    ((b[i + 3].toLong() and 0xFF) shl 24) or ((b[i + 2].toLong() and 0xFF) shl 16) or
        ((b[i + 1].toLong() and 0xFF) shl 8) or (b[i].toLong() and 0xFF)

internal fun u32beAt(b: ByteArray, i: Int): Long =
    ((b[i].toLong() and 0xFF) shl 24) or ((b[i + 1].toLong() and 0xFF) shl 16) or
        ((b[i + 2].toLong() and 0xFF) shl 8) or (b[i + 3].toLong() and 0xFF)
