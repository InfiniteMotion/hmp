package hmp.native

import com.hearablemusic.player.ui.platform.OhosPlatformServicesBridge
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName

/**
 * ohos → ArkTS 的通用请求桥（分享 / 选图 / 备份文件 / 封面选图 / 导入音乐）。
 *
 * 链路：Kotlin 侧入队（`OhosPlatformServicesBridge.enqueue`）→ ArkTS 定时器调
 * [hmpTakeRequest] 拾取 → 执行平台副作用（picker / 分享面板）→ [hmpPostRequest] 回填
 * → 回调 ViewModel。
 *
 * 与 P5 早期的 `hmpTakePickMusicRequest` / `hmpPickMusicFilesResult` 的区别：
 * 那对导出只服务「导入音乐」一种请求；这里是**通用队列**，类型在串首
 * （`TYPE|TOKEN|field1<SOH>field2`），字段用 SOH（\u0001）分隔以容忍路径 / 文本里的 `|` 与换行。
 *
 * token 防重复拾取与串单：同一时刻只有一笔在途（`take` 遇到在途请求返回空串）。
 */
@OptIn(ExperimentalNativeApi::class)
@CName("hmpTakeRequest")
fun hmpTakeRequest(): String = OhosPlatformServicesBridge.take()

/** ArkTS 回填结果。token 必须匹配当前在途请求，否则丢弃（超时 / 串单）。 */
@OptIn(ExperimentalNativeApi::class)
@CName("hmpPostRequest")
fun hmpPostRequest(token: String, payloadJoined: String): String =
    OhosPlatformServicesBridge.complete(token, payloadJoined)

/**
 * 导入进度上报（**不结束在途请求**，可多次调用）。
 *
 * 拷贝阶段就要让 UI 看到「12/50」—— 等全部拷完再回填，用户看到的是「点了没反应」。
 */
@OptIn(ExperimentalNativeApi::class)
@CName("hmpPostImportProgress")
fun hmpPostImportProgress(token: String, done: Int, total: Int): String =
    OhosPlatformServicesBridge.postImportProgress(token, done, total)

/**
 * 导入终态回填（统计 + 已落盘路径 + 失败原因），并结束在途请求。
 *
 * 失败原因必须一起带回来 —— 只回成功路径的话，部分失败会静默。
 */
@OptIn(ExperimentalNativeApi::class)
@CName("hmpPostImportResult")
fun hmpPostImportResult(
    token: String,
    selected: Int,
    copied: Int,
    skipped: Int,
    failed: Int,
    pathsJoined: String,
    errorsJoined: String,
): String = OhosPlatformServicesBridge.postImportResult(
    token = token,
    selected = selected,
    copied = copied,
    skipped = skipped,
    failed = failed,
    pathsJoined = pathsJoined,
    errorsJoined = errorsJoined,
)
