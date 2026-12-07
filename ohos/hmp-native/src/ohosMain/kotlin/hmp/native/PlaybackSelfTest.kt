package hmp.native

import com.hmp.data.database.OhosAppPaths
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.MediaKit.AVPlayer.AV_PLAYING
import platform.MediaKit.AVPlayer.OH_AVPlayer_Create
import platform.MediaKit.AVPlayer.OH_AVPlayer_GetCurrentTime
import platform.MediaKit.AVPlayer.OH_AVPlayer_GetDuration
import platform.MediaKit.AVPlayer.OH_AVPlayer_GetState
import platform.MediaKit.AVPlayer.OH_AVPlayer_Play
import platform.MediaKit.AVPlayer.OH_AVPlayer_Prepare
import platform.MediaKit.AVPlayer.OH_AVPlayer_Release
import platform.MediaKit.AVPlayer.OH_AVPlayer_SetFDSource
import platform.MediaKit.AVPlayer.OH_AVPlayer_SetURLSource
import platform.posix.O_RDONLY
import platform.posix.close
import platform.posix.fstat
import platform.posix.open
import platform.posix.access
import platform.posix.stat
import platform.posix.usleep

/**
 * P5-1 装机验收：证明 K/N → NDK `libavplayer.so` 直连可用。
 *
 * 用 Phase 3 导入的真实曲目（`filesDir/music/`），走最小 API 链：
 *   Create → SetURLSource → Prepare → Play →（轮询状态/进度）→ Release。
 *
 * 不做回调：回调生命周期（StableRef）留到 P5-2 引擎填充时处理，
 * 本阶段判据是「链接通过 + 状态机走到 PLAYING + 进度非零」。
 */
@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
@CName("hmpPlaybackSelfTest")
fun hmpPlaybackSelfTest(path: String?): String {
    val filePath = path ?: "${OhosAppPaths.require()}/music/Beyond - 喜欢你.mp3"
    return try {
        check(access(filePath, 0) == 0) { "file not found: $filePath" }

        val player = OH_AVPlayer_Create()
            ?: return "PLAYBACK-SELFTEST-FAIL: OH_AVPlayer_Create returned null (libavplayer.so not linked?)"

        var fd = -1
        try {
            // 本地文件：优先 file:// URI，失败则退到 fd source（SetURLSource 主要面向 HTTP）。
            var err = OH_AVPlayer_SetURLSource(player, "file://$filePath")
            if (err != 0u) {
                fd = open(filePath, O_RDONLY)
                check(fd >= 0) { "open failed: $filePath" }
                val size = memScoped {
                    val st = alloc<stat>()
                    check(fstat(fd, st.ptr) == 0) { "fstat failed" }
                    st.st_size
                }
                err = OH_AVPlayer_SetFDSource(player, fd, 0L, size.toLong())
            }
            check(err == 0u) { "SetSource failed: $err (path=$filePath)" }

            err = OH_AVPlayer_Prepare(player)
            check(err == 0u) { "Prepare failed: $err" }

            err = OH_AVPlayer_Play(player)
            check(err == 0u) { "Play failed: $err" }

            fun sample(): Triple<UInt, Int, Int> = memScoped {
                val s = alloc<UIntVar>()
                val p = alloc<IntVar>()
                val d = alloc<IntVar>()
                OH_AVPlayer_GetState(player, s.ptr)
                OH_AVPlayer_GetCurrentTime(player, p.ptr)
                OH_AVPlayer_GetDuration(player, d.ptr)
                Triple(s.value, p.value, d.value)
            }

            // 等首个非零进度（最多 ~2s）
            var sample = sample()
            repeat(40) {
                if (sample.second > 0) return@repeat
                usleep(50_000u)
                sample = sample()
            }
            val first = sample.second
            // 再等 200ms 采样，验证进度递增（这才是「真的在播」的判据）
            usleep(200_000u)
            sample = sample()
            val second = sample.second
            val duration = sample.third

            val ok = first > 0 && second > first && duration > 0
            val result = if (ok) "OK" else "FAIL"
            "PLAYBACK-SELFTEST-$result state=${sample.first} pos=$first->$second duration=$duration file=$filePath"
        } finally {
            OH_AVPlayer_Release(player)
            if (fd >= 0) close(fd)
        }
    } catch (e: Throwable) {
        "PLAYBACK-SELFTEST-FAIL[${e::class.simpleName}]: ${e.message}"
    }
}
