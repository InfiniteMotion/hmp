package hmp.native

import com.hearablemusic.player.ui.di.installKoinOhosWithSharedUi
import com.hearablemusic.player.ui.platform.OhosPlatformServicesBridge
import com.hearablemusic.player.ui.platform.OhosPlaybackController
import com.hearablemusic.player.ui.platform.OhosPlaybackDeps
import com.hearablemusic.player.ui.platform.OhosRequestType
import com.hearablemusic.player.ui.startup.DefaultPlaylistGuard
import com.hmp.domain.music.MusicRepository
import com.hmp.domain.music.MusicSortKey
import com.hmp.domain.music.SortDirection
import com.hmp.domain.playlist.usecase.ManagePlaylistUseCase
import com.hmp.domain.setting.SettingsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName

/**
 * Phase 5 补齐的装机验收：平台层接口是否**真的连上**（不是"编译过"）。
 *
 * 四段判据：
 * 1. [OhosPlaybackDeps] 注入成功（收藏 / 标签 / 歌词能落库的前提）；
 * 2. 请求桥闭环：enqueue → take → complete 协议正确（**不触发真实 picker**，只验队列与 token）；
 * 3. 收藏真落库：经 `ManagePlaylistUseCase` 写「心动」歌单，再从库读回；
 * 4. 定时关闭：`startTimer` → `timerRemaining` 有值 → `cancelTimer` → 回 null。
 *
 * ⚠ 不在启动时自动跑（会改曲库收藏状态）；装机验证时手动在 `Index.ets` 里调用一次。
 */
@OptIn(ExperimentalNativeApi::class)
@CName("hmpPlatformBridgeSelfTest")
fun hmpPlatformBridgeSelfTest(): String = try {
    val koin = installKoinOhosWithSharedUi()
    runBlocking {
        val deps = OhosPlaybackDeps.installed

        // ① 请求桥闭环（纯协议，不弹 picker）
        var got: List<String>? = null
        // ⚠ 显式命名参数：`enqueue` 最后一个参数是 onImportEvent，尾随 lambda 会绑错。
        val token = OhosPlatformServicesBridge.enqueue(
            OhosRequestType.SHARE_TEXT,
            listOf("subject", "te|xt"),
            onResult = { got = it },
        )
        val raw = OhosPlatformServicesBridge.take()
        val encodedOk = raw.startsWith("SHARE_TEXT|$token|") && raw.endsWith("subject\u0001te|xt")
        val diag = OhosPlatformServicesBridge.complete(token, "a\u0001b")
        val closedOk = got == listOf("a", "b") && OhosPlatformServicesBridge.take() == ""

        // ② 系统歌单（收藏依赖「心动」歌单 id；AppRoot 启动时也会自愈，这里显式确保一次）
        val manage = koin.get<ManagePlaylistUseCase>()
        val settings = koin.get<SettingsRepository>()
        DefaultPlaylistGuard(manage, settings).ensureAll(
            currentName = "默认列表",
            likedName = "心动",
            recentName = "最近播放",
        )
        val likedId = settings.getLikedPlaylistId()

        // ③ 收藏落库
        val tracks = koin.get<MusicRepository>().getAllMusicInfoAsList(MusicSortKey.TITLE, SortDirection.ASC)
        val track = tracks.firstOrNull()
        var likedOk = false
        var likedRead = false
        if (track != null) {
            OhosPlaybackController.updateMusicLikedStatus(track, true)
            delay(800L)
            likedRead = OhosPlaybackController.getCurrentLikedStatus(track.music.id)
            OhosPlaybackController.updateMusicLikedStatus(track, false)
            delay(800L)
            likedOk = likedRead && !OhosPlaybackController.getCurrentLikedStatus(track.music.id)
        }

        // ④ 定时器
        OhosPlaybackController.startTimer(1)
        val timerOn = OhosPlaybackController.timerRemaining.value != null
        OhosPlaybackController.cancelTimer()
        val timerOff = OhosPlaybackController.timerRemaining.value == null

        val ok = deps && encodedOk && closedOk && likedId != null && likedOk && timerOn && timerOff
        val result = if (ok) "OK" else "FAIL"
        "BRIDGE-SELFTEST-$result deps=$deps encode=$encodedOk closed=$closedOk post=$diag " +
            "likedId=$likedId liked=$likedRead->$likedOk timer=$timerOn->$timerOff tracks=${tracks.size}"
    }
} catch (e: Throwable) {
    "BRIDGE-SELFTEST-FAIL[${e::class.simpleName}]: ${e.message}"
}
