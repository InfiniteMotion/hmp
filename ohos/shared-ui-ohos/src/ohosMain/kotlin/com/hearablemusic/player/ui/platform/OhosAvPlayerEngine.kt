package com.hearablemusic.player.ui.platform

import com.hmp.domain.music.MusicInfo
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.value
import platform.MediaKit.AVPlayer.AV_INFO_TYPE_EOS
import platform.MediaKit.AVPlayer.OH_AVPlayerOnInfoCallback
import platform.MediaKit.AVPlayer.OH_AVPlayer_GetCurrentTime
import platform.MediaKit.AVPlayer.OH_AVPlayer_GetDuration
import platform.MediaKit.AVPlayer.OH_AVPlayer_Pause
import platform.MediaKit.AVPlayer.OH_AVPlayer_Play
import platform.MediaKit.AVPlayer.OH_AVPlayer_Prepare
import platform.MediaKit.AVPlayer.OH_AVPlayer_Release
import platform.MediaKit.AVPlayer.OH_AVPlayer_Reset
import platform.MediaKit.AVPlayer.OH_AVPlayer_Seek
import platform.MediaKit.AVPlayer.OH_AVPlayer_SetFDSource
import platform.MediaKit.AVPlayer.OH_AVPlayer_SetOnInfoCallback
import platform.MediaKit.AVPlayer.OH_AVPlayer_Create
import platform.posix.O_RDONLY
import platform.posix.close
import platform.posix.fstat
import platform.posix.open
import platform.posix.stat

private const val TAG = "OhosAvPlayerEngine"

/**
 * HarmonyOS 播放引擎：薄封装 NDK `OH_AVPlayer`（K/N 自带 platform.MediaKit.AVPlayer 绑定）。
 *
 * 设计取舍：
 * - 本地文件走 `OH_AVPlayer_SetFDSource`（SetURLSource 面向 HTTP；P5-1 实测 file:// 返回 INVALID_VAL）。
 * - 进度用调用方轮询 `currentTimeMs()` / `durationMs()`（P5-1 实测可读且递增）。
 * - **播放结束走 `OH_AVPlayer_SetOnInfoCallback`（API 12+）的 `AV_INFO_TYPE_EOS`**：只用它判
 *   结束，进度仍靠轮询 —— info 回调只拿 type，位置仍读 `GetCurrentTime`。
 * - 切歌由调用方驱动：stop() → setSource() → prepare() → play()。
 *
 * 所有方法非线程安全，约定在播放控制协程的单一上下文中调用（EOS 回调除外，见下）。
 */
@OptIn(ExperimentalForeignApi::class)
internal object OhosAvPlayerEngine {
    private var player: kotlinx.cinterop.CPointer<cnames.structs.OH_AVPlayer>? = null
    private var fd: Int = -1

    /**
     * 播放结束回调。**由 AVPlayer 的回调线程触发**，实现方必须自行切线程（不能直接动引擎）。
     * 用 listener 而不是直接引用 [OhosPlaybackController]：避免两个 object 的初始化互相依赖。
     */
    var onEndOfStream: (() -> Unit)? = null

    /** C 回调：只判 type 并转发，不抛异常（C 回调里抛异常会 abort 进程）。 */
    private val infoCallback: OH_AVPlayerOnInfoCallback = staticCFunction { _, type, _, _ ->
        if (type == AV_INFO_TYPE_EOS) {
            runCatching { onEndOfStream?.invoke() }
        }
    }

    val isPrepared: Boolean get() = player != null

    /** 打开源文件并切到新曲目。返回是否成功。 */
    fun setSource(path: String): Result<Unit> = try {
        release()
        val f = open(path, O_RDONLY)
        check(f >= 0) { "open failed: $path" }
        fd = f
        val size = memScoped {
            val st = alloc<stat>()
            check(fstat(fd, st.ptr) == 0) { "fstat failed: $path" }
            st.st_size.toLong()
        }
        val p = OH_AVPlayer_Create() ?: error("OH_AVPlayer_Create returned null")
        player = p
        // 每次新建 player 都要重新挂 info 回调（回调绑定在实例上）。
        OH_AVPlayer_SetOnInfoCallback(p, infoCallback, null)
        val err = OH_AVPlayer_SetFDSource(p, fd, 0L, size)
        check(err == 0u) { "SetFDSource failed: $err" }
        Result.success(Unit)
    } catch (e: Throwable) {
        release()
        Result.failure(e)
    }

    fun prepare(): Result<Unit> = try {
        val p = player ?: error("no player")
        val err = OH_AVPlayer_Prepare(p)
        check(err == 0u) { "Prepare failed: $err" }
        Result.success(Unit)
    } catch (e: Throwable) {
        Result.failure(e)
    }

    fun play(): Result<Unit> = try {
        val p = player ?: error("no player")
        val err = OH_AVPlayer_Play(p)
        check(err == 0u) { "Play failed: $err" }
        Result.success(Unit)
    } catch (e: Throwable) {
        Result.failure(e)
    }

    fun pause() {
        player?.let { OH_AVPlayer_Pause(it) }
    }

    fun seek(positionMs: Long) {
        player?.let { OH_AVPlayer_Seek(it, positionMs.toInt(), 1u) } // 1 = AV_SEEK_NEXT_SYNC
    }

    fun currentTimeMs(): Long = memScoped {
        val p = player ?: return@memScoped 0L
        val v = alloc<IntVar>()
        if (OH_AVPlayer_GetCurrentTime(p, v.ptr) == 0u) v.value.toLong() else 0L
    }

    fun durationMs(): Long = memScoped {
        val p = player ?: return@memScoped 0L
        val v = alloc<IntVar>()
        if (OH_AVPlayer_GetDuration(p, v.ptr) == 0u) v.value.toLong() else 0L
    }

    fun reset() {
        player?.let { OH_AVPlayer_Reset(it) }
    }

    fun release() {
        player?.let { OH_AVPlayer_Release(it) }
        player = null
        if (fd >= 0) close(fd)
        fd = -1
    }
}
