package com.hearablemusic.player.ui.platform

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.cstr
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.value
import kotlin.concurrent.AtomicInt
import platform.AVSessionKit.OHAVSession.AVSESSION_CALLBACK_RESULT_SUCCESS
import platform.AVSessionKit.OHAVSession.AVSessionCallback_Result
import platform.AVSessionKit.OHAVSession.AVSession_ControlCommand
import platform.AVSessionKit.OHAVSession.AVSession_PlaybackPosition
import platform.AVSessionKit.OHAVSession.CONTROL_CMD_PAUSE
import platform.AVSessionKit.OHAVSession.CONTROL_CMD_PLAY
import platform.AVSessionKit.OHAVSession.CONTROL_CMD_PLAY_NEXT
import platform.AVSessionKit.OHAVSession.CONTROL_CMD_PLAY_PREVIOUS
import platform.AVSessionKit.OHAVSession.CONTROL_CMD_STOP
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
import platform.AVSessionKit.OHAVSession.OH_AVSession_RegisterCommandCallback
import platform.AVSessionKit.OHAVSession.OH_AVSession_RegisterForwardCallback
import platform.AVSessionKit.OHAVSession.OH_AVSession_RegisterRewindCallback
import platform.AVSessionKit.OHAVSession.OH_AVSession_RegisterSeekCallback
import platform.AVSessionKit.OHAVSession.OH_AVSession_SetAVMetadata
import platform.AVSessionKit.OHAVSession.OH_AVSession_SetPlaybackPosition
import platform.AVSessionKit.OHAVSession.OH_AVSession_SetPlaybackState
import platform.AVSessionKit.OHAVSession.OH_AVSession_UnregisterCommandCallback
import platform.AVSessionKit.OHAVSession.OH_AVSession_UnregisterForwardCallback
import platform.AVSessionKit.OHAVSession.OH_AVSession_UnregisterRewindCallback
import platform.AVSessionKit.OHAVSession.OH_AVSession_UnregisterSeekCallback
import platform.AVSessionKit.OHAVSession.OH_AVSessionCallback_OnCommand
import platform.AVSessionKit.OHAVSession.OH_AVSessionCallback_OnFastForward
import platform.AVSessionKit.OHAVSession.OH_AVSessionCallback_OnRewind
import platform.AVSessionKit.OHAVSession.OH_AVSessionCallback_OnSeek
import platform.AVSessionKit.OHAVSession.PLAYBACK_STATE_PAUSED
import platform.AVSessionKit.OHAVSession.PLAYBACK_STATE_PLAYING
import platform.AVSessionKit.OHAVSession.SESSION_TYPE_AUDIO

/**
 * HarmonyOS AVSession：通知栏 / 锁屏媒体信息展示 **与** 命令回调。
 *
 * 与 [OhosAvPlayerEngine] 分开 —— 本类只管「系统媒体会话」，不碰解码。
 *
 * 命令回调（API 13+）走 `OH_AVSession_RegisterCommandCallback` / `RegisterSeekCallback` /
 * `RegisterForwardCallback` / `RegisterRewindCallback`：
 * - 回调是 C 函数指针，用 `staticCFunction` 生成，**不能捕获局部状态**，只能引用 object 单例；
 * - 回调由系统线程触发，**只做投递**：命令转给 [OhosPlaybackController]，其方法内部自己
 *   `scope.launch`；整个分发体包 `runCatching` —— C 回调里抛异常会直接 abort 进程；
 * - 不需要 `StableRef`：`userData` 传 null，状态全在 object 单例里（比 iOS 桥更简单）。
 *
 * 未注册的命令（收藏 / 循环模式 / 音量）通知栏不显示对应控件 —— ohos 侧这些能力本就是空桩。
 */
@OptIn(ExperimentalForeignApi::class)
internal object OhosAvSession {
    private var session: CPointer<cnames.structs.OH_AVSession>? = null
    private var callbacksRegistered = false

    /** 装机自测用：已注册的命令数与最后一次命令（回调线程可能并发，用 AtomicInt）。 */
    private val commandCount = AtomicInt(0)
    private val lastCommandCode = AtomicInt(Int.MIN_VALUE)

    val isActive: Boolean get() = session != null
    val hasCallbacks: Boolean get() = callbacksRegistered
    val receivedCommands: Int get() = commandCount.value
    val lastCommand: Int get() = lastCommandCode.value

    // ── C 回调：只投递，不做事 ──

    private val onCommand: OH_AVSessionCallback_OnCommand = staticCFunction { _, command, _ ->
        runCatching { dispatchCommand(command) }
        AVSESSION_CALLBACK_RESULT_SUCCESS
    }

    private val onSeek: OH_AVSessionCallback_OnSeek = staticCFunction { _, seekTime, _ ->
        runCatching { dispatchSeek(seekTime.toLong()) }
        AVSESSION_CALLBACK_RESULT_SUCCESS
    }

    private val onForward: OH_AVSessionCallback_OnFastForward = staticCFunction { _, seekTime, _ ->
        runCatching { dispatchRelative(seekTime.toLong()) }
        AVSESSION_CALLBACK_RESULT_SUCCESS
    }

    private val onRewind: OH_AVSessionCallback_OnRewind = staticCFunction { _, seekTime, _ ->
        runCatching { dispatchRelative(-seekTime.toLong()) }
        AVSESSION_CALLBACK_RESULT_SUCCESS
    }

    /** 命令 → 控制器。STOP 在播放器语义里就是「停」，HMP 无 stop 态，退化为暂停。 */
    private fun dispatchCommand(command: AVSession_ControlCommand) {
        commandCount.addAndGet(1)
        lastCommandCode.value = command
        when (command) {
            CONTROL_CMD_PLAY -> OhosPlaybackController.playOrResume()
            CONTROL_CMD_PAUSE -> OhosPlaybackController.pauseMusic()
            CONTROL_CMD_STOP -> OhosPlaybackController.pauseMusic()
            CONTROL_CMD_PLAY_NEXT -> OhosPlaybackController.playNext()
            CONTROL_CMD_PLAY_PREVIOUS -> OhosPlaybackController.playPrevious()
            else -> Unit // 未注册/未知命令：返回 SUCCESS，避免系统反复重试
        }
    }

    private fun dispatchSeek(targetMs: Long) {
        commandCount.addAndGet(1)
        OhosPlaybackController.seekTo(targetMs)
    }

    /** 快进 / 快退：按系统给的步长做相对 seek，并夹在 [0, duration] 内。 */
    private fun dispatchRelative(deltaMs: Long) {
        commandCount.addAndGet(1)
        val cur = OhosPlaybackController.currentPosition.value
        val dur = OhosPlaybackController.duration.value
        val target = cur + deltaMs
        OhosPlaybackController.seekTo(if (dur > 0L) target.coerceIn(0L, dur) else target.coerceAtLeast(0L))
    }

    /** 装机自测钩子：直接触发 **真实的 C 函数指针**（证明 staticCFunction 产物可调用）。 */
    fun simulateCommand(command: AVSession_ControlCommand): AVSessionCallback_Result =
        onCommand.invoke(null, command, null)

    fun simulateSeek(targetMs: Long): AVSessionCallback_Result =
        onSeek.invoke(null, targetMs.toULong(), null)

    fun create(bundleName: String = "com.hearablemusic.hmp", abilityName: String = "EntryAbility"): Boolean = memScoped {
        if (session != null) return@memScoped true
        val out = alloc<CPointerVar<cnames.structs.OH_AVSession>>()
        val err = OH_AVSession_Create(SESSION_TYPE_AUDIO, "HMP_AUDIO_SESSION", bundleName, abilityName, out.ptr)
        if (err != 0u || out.value == null) return@memScoped false
        session = out.value
        OH_AVSession_Activate(out.value)
        registerCallbacks(out.value!!)
        true
    }

    /** 注册通知栏命令。逐条注册（API 13+ 的签名就是按命令注册）。 */
    private fun registerCallbacks(s: CPointer<cnames.structs.OH_AVSession>) {
        if (callbacksRegistered) return
        var ok = true
        listOf(
            CONTROL_CMD_PLAY,
            CONTROL_CMD_PAUSE,
            CONTROL_CMD_STOP,
            CONTROL_CMD_PLAY_NEXT,
            CONTROL_CMD_PLAY_PREVIOUS,
        ).forEach { cmd ->
            if (OH_AVSession_RegisterCommandCallback(s, cmd, onCommand, null) != 0u) ok = false
        }
        if (OH_AVSession_RegisterSeekCallback(s, onSeek, null) != 0u) ok = false
        if (OH_AVSession_RegisterForwardCallback(s, onForward, null) != 0u) ok = false
        if (OH_AVSession_RegisterRewindCallback(s, onRewind, null) != 0u) ok = false
        callbacksRegistered = ok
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
        val s = session
        if (s != null && callbacksRegistered) {
            listOf(
                CONTROL_CMD_PLAY,
                CONTROL_CMD_PAUSE,
                CONTROL_CMD_STOP,
                CONTROL_CMD_PLAY_NEXT,
                CONTROL_CMD_PLAY_PREVIOUS,
            ).forEach { cmd -> OH_AVSession_UnregisterCommandCallback(s, cmd, onCommand) }
            OH_AVSession_UnregisterSeekCallback(s, onSeek)
            OH_AVSession_UnregisterForwardCallback(s, onForward)
            OH_AVSession_UnregisterRewindCallback(s, onRewind)
            callbacksRegistered = false
        }
        s?.let { OH_AVSession_Destroy(it) }
        session = null
    }
}
