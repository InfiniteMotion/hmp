package com.hmp.tagparser

import com.hmp.tagparser.internal.Flac
import com.hmp.tagparser.internal.Id3v2
import com.hmp.tagparser.internal.Mp3Duration
import com.hmp.tagparser.internal.Mp4
import com.hmp.tagparser.internal.Ogg
import com.hmp.tagparser.internal.Wav

/**
 * 纯 Kotlin 音频标签解析器入口：按扩展名分发。
 *
 * 覆盖面（批准计划 D3）：
 *  - mp3：ID3v2.2/2.3/2.4 文本帧 + USLT 歌词 + APIC 封面 + 时长（CBR 首帧估算 / VBR Xing|Info）
 *  - m4a / alac：MP4 atom 走查（moov→mvhd 时长、udta→meta→ilst 标签、stsd→mp4a|alac 采样率、esds 码率）
 *  - flac：STREAMINFO（时长/采样率）+ VORBIS_COMMENT + PICTURE
 *  - wav：RIFF fmt（时长/码率/采样率）+ LIST INFO + 可选 id3 块（第二批）
 *  - ogg / opus：页走查 + Vorbis|Opus 头 + vorbis comment（第二批）
 *  - wma / 裸 aac(ADTS)：返回 null —— 扫描侧 fallback（白名单「null 一律收」语义）
 *
 * 容错契约：残缺/非预期文件返回 null 或尽量少的字段，**不抛**。
 */
object TagParser {

    /** [extension] 不含点、大小写不敏感（"mp3"/"MP3" 均可）。不支持的格式返回 null。 */
    fun parse(bytes: ByteArray, extension: String): ParsedTags? = when (extension.lowercase()) {
        "mp3" -> parseMp3(bytes)
        "m4a", "alac" -> Mp4.parse(bytes)
        "flac" -> Flac.parse(bytes)
        "ogg" -> Ogg.parse(bytes, opus = false)
        "opus" -> Ogg.parse(bytes, opus = true)
        "wav" -> Wav.parse(bytes)
        else -> null // wma/aac 永远 null（走扫描 fallback）
    }

    private fun parseMp3(bytes: ByteArray): ParsedTags? {
        val id3 = Id3v2.parse(bytes)
        val duration = Mp3Duration.parse(bytes, id3?.totalSize ?: 0)
        if (id3 == null && duration == null) return null
        val t = id3?.tags
        return ParsedTags(
            title = t?.title,
            artist = t?.artist,
            album = t?.album,
            year = t?.year,
            genre = t?.genre,
            track = t?.track,
            durationMs = duration?.durationMs,
            bitRateKbps = duration?.bitRateKbps,
            sampleRateHz = duration?.sampleRateHz,
            lyrics = t?.lyrics,
            albumArt = t?.albumArt,
        )
    }
}
