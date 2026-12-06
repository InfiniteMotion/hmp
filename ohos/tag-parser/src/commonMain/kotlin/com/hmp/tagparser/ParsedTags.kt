package com.hmp.tagparser

/**
 * 解析结果。字段语义对齐 commonMain 的 `MusicMetadata`（消费方做映射），
 * 全部可空：解析器读不到的字段不猜。
 */
class ParsedTags(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val year: String? = null,
    val genre: String? = null,
    val track: String? = null,
    val durationMs: Long? = null,
    val bitRateKbps: Int? = null,
    val sampleRateHz: Int? = null,
    val lyrics: String? = null,
    val albumArt: ByteArray? = null,
)
