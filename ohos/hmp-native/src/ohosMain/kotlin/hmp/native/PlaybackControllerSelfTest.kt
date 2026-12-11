package hmp.native

import com.hearablemusic.player.ui.platform.OhosPlaybackController
import com.hmp.di.initKoinOhos
import com.hmp.domain.music.MusicRepository
import com.hmp.domain.music.MusicSortKey
import com.hmp.domain.music.SortDirection
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName

/**
 * P5-2 装机验收：从 Room 取真实曲目 → PlaybackController.playWith →
 * 验证 isPlaying / currentPosition 递增 / duration 正确。
 */
@OptIn(ExperimentalNativeApi::class)
@CName("hmpPlaybackControllerSelfTest")
fun hmpPlaybackControllerSelfTest(): String = try {
    val koin = initKoinOhos()
    runBlocking {
        val tracks = koin.get<MusicRepository>()
            .getAllMusicInfoAsList(MusicSortKey.TITLE, SortDirection.ASC)
        val track = tracks.firstOrNull { it.music.path.contains("Beyond") }
            ?: tracks.firstOrNull()
            ?: return@runBlocking "CTRL-SELFTEST-FAIL: no tracks in library"

        OhosPlaybackController.playWith(track)
        delay(600L)
        val p1 = OhosPlaybackController.currentPosition.value
        delay(300L)
        val p2 = OhosPlaybackController.currentPosition.value

        val playing = OhosPlaybackController.isPlaying.value
        val duration = OhosPlaybackController.duration.value
        val title = OhosPlaybackController.currentPlayingMusic.value?.music?.title
        val avsession = OhosPlaybackController.avSessionActive

        // 命令面回归：pause → playOrResume → seek → next
        OhosPlaybackController.pauseMusic()
        delay(200L)
        val paused = !OhosPlaybackController.isPlaying.value
        OhosPlaybackController.playOrResume()
        delay(200L)
        val resumed = OhosPlaybackController.isPlaying.value
        OhosPlaybackController.seekTo(30_000L)
        delay(300L)
        val seeked = OhosPlaybackController.currentPosition.value
        OhosPlaybackController.playNext()
        delay(300L)
        val nextTitle = OhosPlaybackController.currentPlayingMusic.value?.music?.title

        val ok = playing && p2 > p1 && duration > 0 && paused && resumed
        val result = if (ok) "OK" else "FAIL"
        "CTRL-SELFTEST-$result playing=$playing pos=$p1->$p2 duration=$duration title=$title " +
            "avsession=$avsession pause=$paused resume=$resumed seek=$seeked next=$nextTitle"
    }
} catch (e: Throwable) {
    "CTRL-SELFTEST-FAIL[${e::class.simpleName}]: ${e.message}"
}
