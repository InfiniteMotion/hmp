package com.hmp.tagparser.internal

/**
 * MPEG 音频首帧解析：时长 / 码率 / 采样率。
 *
 * - CBR：时长 = 音频字节数 × 8 ÷ 头部码率；码率取头部表值。
 * - VBR：Xing/Info 头（帧数 + 字节数都在）→ 时长 = 帧数 × 每帧样本 ÷ 采样率，
 *   码率 = 音频字节 × 8 ÷ 时长。
 * - ID3v1 尾巴（"TAG" 128B）从音频字节数里剔除。
 *
 * 定位约定：调用方传入 [id3v2Size]（ID3v2 段总长，无则 0），从它开始找帧同步
 * 0xFF Ex，最多扫 64KB（编码器填充垃圾的容错上限）。
 */
internal object Mp3Duration {

    class Result(
        val durationMs: Long,
        val bitRateKbps: Int,
        val sampleRateHz: Int,
    )

    // MPEG1 Layer III 码率表（kbps，索引 1-14，0/15 保留）
    private val V1_L3 = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0)
    private val V1_L2 = intArrayOf(0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384, 0)
    private val V1_L1 = intArrayOf(0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384, 416, 448, 0)
    private val V2_L1 = intArrayOf(0, 32, 48, 56, 64, 80, 96, 112, 128, 144, 160, 176, 192, 224, 256, 0)
    private val V2_L23 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0)

    fun parse(bytes: ByteArray, id3v2Size: Int): Result? {
        val header = findFrameHeader(bytes, id3v2Size) ?: return null
        val sampleRate = header.sampleRateHz
        val samplesPerFrame = header.samplesPerFrame

        // 音频字节数 = 总长 − ID3v2 − ID3v1 尾巴
        var audioBytes = (bytes.size - id3v2Size).toLong()
        if (bytes.size >= 128 && bytes.size > id3v2Size + 128) {
            val tail = bytes.size - 128
            if (bytes[tail] == 'T'.code.toByte() && bytes[tail + 1] == 'A'.code.toByte() &&
                bytes[tail + 2] == 'G'.code.toByte()
            ) {
                audioBytes -= 128
            }
        }
        if (audioBytes <= 0) return null

        // VBR：Xing/Info 头
        val xing = parseXing(bytes, header)
        if (xing?.frames != null && xing.frames > 0 && sampleRate > 0) {
            val durationMs = xing.frames.toLong() * samplesPerFrame * 1000L / sampleRate
            if (durationMs > 0) {
                val kbps = ((xing.bytes ?: audioBytes) * 8 / durationMs).toInt() // kbps = bytes*8/(ms/1000)/1000
                return Result(durationMs, kbps, sampleRate)
            }
        }

        // CBR
        val bitRate = header.bitRateKbps
        if (bitRate <= 0) return null
        val durationMs = audioBytes * 8 * 1000L / (bitRate * 1000L)
        return Result(durationMs, bitRate, sampleRate)
    }

    // ── 首帧头 ──

    private class FrameHeader(
        val bitRateKbps: Int,
        val sampleRateHz: Int,
        val samplesPerFrame: Int,
        val xingOffset: Int,
    )

    private fun findFrameHeader(bytes: ByteArray, from: Int): FrameHeader? {
        val limit = minOf(bytes.size - 4, from + 64 * 1024)
        var i = maxOf(0, from)
        while (i < limit) {
            if (bytes[i] == 0xFF.toByte() && bytes[i + 1].toInt() and 0xE0 == 0xE0) {
                parseHeader(bytes, i)?.let { return it }
            }
            i++
        }
        return null
    }

    private fun parseHeader(b: ByteArray, at: Int): FrameHeader? {
        val b1 = b[at + 1].toInt() and 0xFF
        val b2 = b[at + 2].toInt() and 0xFF
        val versionBits = (b1 shr 3) and 3 // 0=2.5, 2=MPEG2, 3=MPEG1（1 保留）
        val layerBits = (b1 shr 1) and 3 // 1=III, 2=II, 3=I（0 保留）
        if (versionBits == 1 || layerBits == 0) return null
        val bitRateIdx = (b2 shr 4) and 0xF
        val srIdx = (b2 shr 2) and 3
        if (bitRateIdx == 0 || bitRateIdx == 15 || srIdx == 3) return null

        val bitRate = when {
            versionBits == 3 && layerBits == 3 -> V1_L1[bitRateIdx]
            versionBits == 3 && layerBits == 2 -> V1_L2[bitRateIdx]
            versionBits == 3 && layerBits == 1 -> V1_L3[bitRateIdx]
            versionBits != 3 && layerBits == 3 -> V2_L1[bitRateIdx]
            else -> V2_L23[bitRateIdx]
        }
        if (bitRate == 0) return null

        val sampleRate = when (versionBits) {
            3 -> intArrayOf(44100, 48000, 32000)[srIdx]
            2 -> intArrayOf(22050, 24000, 16000)[srIdx]
            else -> intArrayOf(11025, 12000, 8000)[srIdx]
        }
        if (sampleRate == 0) return null

        val samplesPerFrame = when {
            layerBits == 3 -> 384
            layerBits == 2 -> 1152
            layerBits == 1 && versionBits == 3 -> 1152
            else -> 576
        }
        val channelMode = (b[at + 3].toInt() shr 6) and 3
        val stereo = channelMode != 3
        val xingOffset = when {
            versionBits == 3 && layerBits == 1 -> if (stereo) 36 else 21
            else -> if (stereo) 21 else 13 // MPEG2/2.5 Layer III（Layer I/II 无 Xing，读到也会失配）
        }
        return FrameHeader(bitRate, sampleRate, samplesPerFrame, at + xingOffset)
    }

    // ── Xing/Info ──

    private class Xing(val frames: Long?, val bytes: Long?)

    private fun parseXing(b: ByteArray, header: FrameHeader): Xing? {
        val off = header.xingOffset
        if (off + 16 >= b.size) return null
        val magic = b.copyOfRange(off, off + 4).decodeToString()
        if (magic != "Xing" && magic != "Info") return null
        var r = ByteReader(b, off + 4)
        val flags = r.u32be().toInt()
        var frames: Long? = null
        var bytesV: Long? = null
        if (flags and 0x1 != 0 && r.has(4)) frames = r.u32be()
        if (flags and 0x2 != 0 && r.has(4)) bytesV = r.u32be()
        return Xing(frames, bytesV)
    }
}
