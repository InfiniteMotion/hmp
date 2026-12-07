package hmp.native

import com.hearablemusic.player.ui.platform.OhosPlatformServicesBridge
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName

/**
 * 设置页「添加音乐文件」入口的 N-API 桥（补齐 Phase 4 未接的 pickMusicFiles 闭包）。
 *
 * 链路：Compose 点按钮 → `OhosFilePickerService.pickMusicFiles` 把回调存进
 * [OhosPlatformServicesBridge.pendingPickMusicResult] → ArkTS 定时器调
 * `hmpTakePickMusicRequest()` 拾取 token → 弹 DocumentViewPicker + 拷进沙箱
 * → `hmpPickMusicFilesResult(token, 换行分隔路径)` 回填 → ViewModel 触发增量扫描。
 *
 * token 机制：take 时生成并记入 inFlight，result 时必须匹配；防止一次请求被多次拾取。
 */
private var requestSeq = 0L
private var inFlightToken: String? = null

/** ArkTS 轮询入口：有待处理请求时返回 token 并标记在途，否则返回空串。 */
@OptIn(ExperimentalNativeApi::class)
@CName("hmpTakePickMusicRequest")
fun hmpTakePickMusicRequest(): String {
    if (inFlightToken != null) return "" // 上一笔还没回填，不重复发
    if (OhosPlatformServicesBridge.pendingPickMusicResult == null) return ""
    val token = "pick-${++requestSeq}"
    inFlightToken = token
    return token
}

/** ArkTS 回填结果：token 匹配才回调（不匹配说明已超时/串单，静默丢弃）。 */
@OptIn(ExperimentalNativeApi::class)
@CName("hmpPickMusicFilesResult")
fun hmpPickMusicFilesResult(token: String, pathsJoined: String): String {
    if (inFlightToken != token) return "MISMATCH inFlight=$inFlightToken got=$token"
    inFlightToken = null
    // ArkTS 用换行分隔路径：避免 JSON 转义（路径含中文/空格/引号）。
    val paths = if (pathsJoined.isEmpty()) emptyList() else pathsJoined.split('\n').filter { it.isNotEmpty() }
    val cb = OhosPlatformServicesBridge.pendingPickMusicResult
    OhosPlatformServicesBridge.pendingPickMusicResult = null
    cb?.invoke(paths)
    return "OK cb=${cb != null} n=${paths.size} paths=${paths.joinToString(",")}"
}
