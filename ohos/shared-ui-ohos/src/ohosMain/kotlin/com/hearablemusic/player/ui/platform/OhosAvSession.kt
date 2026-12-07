package com.hearablemusic.player.ui.platform

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.cstr
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.AVSessionKit.OHAVSession.AVSession_PlaybackPosition
import platform.AVSessionKit.OHAVSession.OH_AVMetadataBuilder_Create
import platform.AVSessionKit.OHAVSession.OH_AVMetadataBuilder_Destroy
import platform.AVSessionKit.OHAVSession.OH_AVMetadataBuilder_GenerateAVMetadata
import platform.AVSessionKit.OHAVSession.OH_AVMetadataBuilder_SetAlbum
import platform.AVSessionKit.OHAVSession.OH_AVMetadataBuilder_SetArtist
import platform.AVSessionKit.OHAVSession.OH_AVMetadataBuilder_SetAssetId
import platform.AVSessionKit.OHAVSession.OH_AVMetadataBuilder_SetDuration
import platform.AVSessionKit.OHAVSession.OH_AVMetadataBuilder_SetTitle
import platform.AVSessionKit.OHAVSession.OH_AVMetadata_Destroy
import platform.AVSessionKit.OHAVSession.OH_AVSession_Activate
import platform.AVSessionKit.OHAVSession.OH_AVSession_Create
import platform.AVSessionKit.OHAVSession.OH_AVSession_Destroy
import platform.AVSessionKit.OHAVSession.OH_AVSession_SetAVMetadata
import platform.AVSessionKit.OHAVSession.OH_AVSession_SetPlaybackPosition
import platform.AVSessionKit.OHAVSession.OH_AVSession_SetPlaybackState
import platform.AVSessionKit.OHAVSession.PLAYBACK_STATE_PAUSED
import platform.AVSessionKit.OHAVSession.PLAYBACK_STATE_PLAYING
import platform.AVSessionKit.OHAVSession.SESSION_TYPE_AUDIO

/**
 * HarmonyOS AVSession：通知栏 / 锁屏媒体信息展示。
 *
 * 与 [OhosAvPlayerEngine] 分开 —— 本类只管「系统媒体会话」，不碰解码。
 * 命令回调（通知栏按钮）需要 staticCFunction + StableRef，留到 P5-4；
 * 本阶段先让通知栏显示曲目与播放状态（判据主体）。
 */
@OptIn(ExperimentalForeignApi::class)
internal object OhosAvSession {
    private var session: CPointer<cnames.structs.OH_AVSession>? = null

    val isActive: Boolean get() = session != null

    fun create(bundleName: String = "com.hearablemusic.hmp", abilityName: String = "EntryAbility"): Boolean = memScoped {
        if (session != null) return@memScoped true
        val out = alloc<CPointerVar<cnames.structs.OH_AVSession>>()
        val err = OH_AVSession_Create(SESSION_TYPE_AUDIO, "HMP_AUDIO_SESSION", bundleName, abilityName, out.ptr)
        if (err != 0u || out.value == null) return@memScoped false
        session = out.value
        OH_AVSession_Activate(out.value)
        true
    }

    /** 用 builder 构造 metadata 并推给系统。 */
    fun setMetadata(assetId: String, title: String, artist: String, album: String, durationMs: Long) = memScoped {
        val s = session ?: return@memScoped
        val b = alloc<CPointerVar<cnames.structs.OH_AVMetadataBuilderStruct>>()
        if (OH_AVMetadataBuilder_Create(b.ptr) != 0u || b.value == null) return@memScoped
        val builder = b.value!!
        try {
            OH_AVMetadataBuilder_SetAssetId(builder, assetId.cstr)
            OH_AVMetadataBuilder_SetTitle(builder, title.cstr)
            OH_AVMetadataBuilder_SetArtist(builder, artist.cstr)
            OH_AVMetadataBuilder_SetAlbum(builder, album.cstr)
            OH_AVMetadataBuilder_SetDuration(builder, durationMs)
            val meta = alloc<CPointerVar<cnames.structs.OH_AVMetadataStruct>>()
            if (OH_AVMetadataBuilder_GenerateAVMetadata(builder, meta.ptr) == 0u && meta.value != null) {
                try {
                    OH_AVSession_SetAVMetadata(s, meta.value)
                } finally {
                    OH_AVMetadata_Destroy(meta.value)
                }
            }
        } finally {
            OH_AVMetadataBuilder_Destroy(builder)
        }
    }

    fun setPlaying(playing: Boolean, positionMs: Long, durationMs: Long) = memScoped {
        val s = session ?: return@memScoped
        OH_AVSession_SetPlaybackState(s, if (playing) PLAYBACK_STATE_PLAYING else PLAYBACK_STATE_PAUSED)
        val pos = alloc<AVSession_PlaybackPosition>()
        pos.elapsedTime = positionMs
        pos.updateTime = 0L
        OH_AVSession_SetPlaybackPosition(s, pos.ptr)
    }

    fun release() {
        session?.let { OH_AVSession_Destroy(it) }
        session = null
    }
}
