package hmp.native

import com.hearablemusic.player.ui.di.installKoinOhosWithSharedUi
import com.hearablemusic.player.ui.platform.OhosPlaybackController
import com.hearablemusic.player.ui.platform.OhosPlaybackDeps
import com.hmp.domain.music.MusicRepository
import com.hmp.domain.music.MusicSortKey
import com.hmp.domain.music.SortDirection
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import platform.AVSessionKit.OHAVSession.CONTROL_CMD_PAUSE
import platform.AVSessionKit.OHAVSession.CONTROL_CMD_PLAY
import platform.AVSessionKit.OHAVSession.CONTROL_CMD_PLAY_NEXT
import platform.AVSessionKit.OHAVSession.CONTROL_CMD_PLAY_PREVIOUS
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName

/**
 * P5 收口装机验收：通知栏命令回调是否真的可用。
 *
 * 验证方式：**不模拟系统 UI 点击**，而是直接调用 `OhosAvSession` 注册给 C API 的那个
 * `staticCFunction` 函数指针（[OhosPlaybackController.simulateAvSessionCommand]），
 * 再看控制器状态是否真的变了 —— 证明「函数指针有效 + 分发链路通 + 控制器执行命令」。
 *
 * 判据：回调注册成功 + 会话激活 + pause/play/seek/next/prev 全部生效 + 收到命令数达标。
 *
 * ⚠ 不在启动时自动跑（会真的开始播放并抢焦点）；装机验证时手动在 Index.ets 里调用一次。
 */
@OptIn(ExperimentalNativeApi::class)
@CName("hmpAvSessionSelfTest")
fun hmpAvSessionSelfTest(): String = try {
    // 幂等装配 + 注入 OhosPlaybackDeps（顺带把注入状态打进日志）
    val koin = installKoinOhosWithSharedUi()
    runBlocking {
        val tracks = koin.get<MusicRepository>()
            .getAllMusicInfoAsList(MusicSortKey.TITLE, SortDirection.ASC)
        if (tracks.isEmpty()) return@runBlocking "AVS-SELFTEST-FAIL: no tracks in library"
        val track = tracks.firstOrNull { it.music.path.contains("Beyond") } ?: tracks.first()

        // 队列至少 3 首，next / prev 才看得出下标变化。
        OhosPlaybackController.addAllToPlaylistInOrder(tracks.take(3))
        OhosPlaybackController.playAt(track)
        delay(900L)

        val active = OhosPlaybackController.avSessionActive
        val registered = OhosPlaybackController.avSessionCallbacksRegistered
        val index0 = OhosPlaybackController.currentIndex.value

        OhosPlaybackController.simulateAvSessionCommand(CONTROL_CMD_PAUSE)
        delay(350L)
        val paused = !OhosPlaybackController.isPlaying.value

        OhosPlaybackController.simulateAvSessionCommand(CONTROL_CMD_PLAY)
        delay(350L)
        val resumed = OhosPlaybackController.isPlaying.value

        OhosPlaybackController.simulateAvSessionSeek(45_000L)
        delay(450L)
        val seeked = OhosPlaybackController.currentPosition.value

        OhosPlaybackController.simulateAvSessionCommand(CONTROL_CMD_PLAY_NEXT)
        delay(600L)
        val indexNext = OhosPlaybackController.currentIndex.value

        OhosPlaybackController.simulateAvSessionCommand(CONTROL_CMD_PLAY_PREVIOUS)
        delay(600L)
        val indexPrev = OhosPlaybackController.currentIndex.value

        val received = OhosPlaybackController.avSessionReceivedCommands
        val ok = active && registered && paused && resumed && seeked > 30_000L &&
            indexNext != index0 && indexPrev == index0 && received >= 5
        val result = if (ok) "OK" else "FAIL"
        "AVS-SELFTEST-$result session=$active callbacks=$registered pause=$paused resume=$resumed " +
            "seek=$seeked idx=$index0->$indexNext->$indexPrev cmds=$received deps=${OhosPlaybackDeps.installed}"
    }
} catch (e: Throwable) {
    "AVS-SELFTEST-FAIL[${e::class.simpleName}]: ${e.message}"
}
