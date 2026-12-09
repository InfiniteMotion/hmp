package com.hearablemusic.player.ui.platform

import com.hearablemusic.player.ui.common.util.OhosHapticServiceInstance
import com.hmp.domain.music.EditableMusicTags
import kotlin.concurrent.AtomicLong
import kotlin.concurrent.AtomicReference
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.posix.SEEK_END
import platform.posix.SEEK_SET
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fseek
import platform.posix.ftell

/**
 * ohos → ArkTS 的请求类型。K/N 调不到 ArkTS（napi 是单向），所以**全部走轮询桥**：
 * Kotlin 入队 → ArkTS 定时器 `hmpTakeRequest()` 取走 → 执行平台副作用 → `hmpPostRequest()` 回填。
 */
enum class OhosRequestType {
    PICK_MUSIC_FILES,
    PICK_IMAGE,
    OPEN_BACKUP_FILE,
    PICK_COVER_IMAGE,
    SHARE_MUSIC,
    SHARE_TEXT,
    SHARE_FILE,
}

/** 在途请求：payload 按 `type` 的固定字段顺序，[onResult] 为 null 表示 fire-and-forget（分享）。 */
class OhosPendingRequest(
    val type: OhosRequestType,
    val token: String,
    val payload: List<String>,
    val onResult: ((List<String>) -> Unit)?,
    /** 导入类请求（PICK_MUSIC_FILES）：进度与终态走事件回调，而非一次性 onResult。 */
    val onImportEvent: ((MusicImportEvent) -> Unit)? = null,
)

/**
 * 请求队列（对标 iOS `PlatformServicesBridge.swift` 的闭包注册）。
 *
 * iOS 由 Swift 侧直接注册闭包，Kotlin 调闭包即可；ohos 的 napi 是单向的（只有 ArkTS → Kotlin），
 * 所以改成「入队 + 轮询 + 回填」。**token 防重复拾取与串单**：同一时刻只有一笔在途。
 *
 * 线程：入队可能来自播放协程 / UI 线程，take / complete 来自 ArkTS 主线程定时器，
 * 因此用 `AtomicReference` + CAS 做无锁更新。
 */
object OhosPlatformServicesBridge {

    /** 字段分隔符（SOH）：路径与文本里不会出现，比 `|` / `\n` 更安全（payload 允许含换行与竖线）。 */
    private const val FIELD_SEP = "\u0001"

    private val queue = AtomicReference<List<OhosPendingRequest>>(emptyList())
    private val inFlight = AtomicReference<OhosPendingRequest?>(null)
    private val seq = AtomicLong(0)

    val hasPending: Boolean get() = queue.value.isNotEmpty() || inFlight.value != null

    /** 入队并返回 token。分享类请求 `onResult = null`（fire-and-forget）。 */
    fun enqueue(
        type: OhosRequestType,
        payload: List<String> = emptyList(),
        onResult: ((List<String>) -> Unit)? = null,
        onImportEvent: ((MusicImportEvent) -> Unit)? = null,
    ): String {
        val token = "${type.name.lowercase()}-${seq.addAndGet(1)}"
        val req = OhosPendingRequest(type, token, payload, onResult, onImportEvent)
        while (true) {
            val cur = queue.value
            if (queue.compareAndSet(cur, cur + req)) break
        }
        return token
    }

    /**
     * ArkTS 轮询入口。返回 `TYPE|TOKEN|field1<SOH>field2...`；无请求或上一笔未回填时返回空串。
     *
     * payload 放在**最后一段**并只切前两个 `|`，因此字段内容里含 `|` 不会被误切。
     */
    fun take(): String {
        if (inFlight.value != null) return ""
        val cur = queue.value
        val head = cur.firstOrNull() ?: return ""
        if (!queue.compareAndSet(cur, cur.drop(1))) return take()
        if (!inFlight.compareAndSet(null, head)) {
            // 另一线程刚取走：放回队首，本次轮询放弃（下一拍再取）。
            while (true) {
                val now = queue.value
                if (queue.compareAndSet(now, listOf(head) + now)) break
            }
            return ""
        }
        return "${head.type.name}|${head.token}|${head.payload.joinToString(FIELD_SEP)}"
    }

    /** ArkTS 回填。token 必须匹配当前在途请求，否则丢弃（超时 / 串单）。 */
    fun complete(token: String, payloadJoined: String): String {
        val req = inFlight.value ?: return "NO-INFLIGHT token=$token"
        if (req.token != token) return "MISMATCH inFlight=${req.token} got=$token"
        if (!inFlight.compareAndSet(req, null)) return "RACE token=$token"
        val payload = if (payloadJoined.isEmpty()) emptyList() else payloadJoined.split(FIELD_SEP)
        val cb = req.onResult
        runCatching { cb?.invoke(payload) }
        return "OK type=${req.type.name} cb=${cb != null} n=${payload.size}"
    }

    /**
     * ArkTS 上报导入进度（仅 PICK_MUSIC_FILES）。**不结束在途请求** —— 进度可多次，终态走
     * [postImportResult]；这样 UI 能在拷贝阶段就显示「12/50」，而不是等全部拷完。
     */
    fun postImportProgress(token: String, done: Int, total: Int): String {
        val req = inFlight.value ?: return "NO-INFLIGHT token=$token"
        if (req.token != token) return "MISMATCH inFlight=${req.token} got=$token"
        val cb = req.onImportEvent ?: return "NOT-IMPORT type=${req.type.name}"
        runCatching { cb(MusicImportEvent.Progress(done, total)) }
        return "OK progress=$done/$total"
    }

    /**
     * ArkTS 回填导入终态（统计 + 已落盘路径 + 失败原因），并结束在途请求。
     *
     * 失败原因必须一起带回来 —— 只回成功路径的话，用户看到的是「部分失败却无提示」。
     */
    fun postImportResult(
        token: String,
        selected: Int,
        copied: Int,
        skipped: Int,
        failed: Int,
        pathsJoined: String,
        errorsJoined: String,
    ): String {
        val req = inFlight.value ?: return "NO-INFLIGHT token=$token"
        if (req.token != token) return "MISMATCH inFlight=${req.token} got=$token"
        if (!inFlight.compareAndSet(req, null)) return "RACE token=$token"
        val paths = if (pathsJoined.isEmpty()) emptyList() else pathsJoined.split(FIELD_SEP)
        val errors = if (errorsJoined.isEmpty()) emptyList() else errorsJoined.split(FIELD_SEP)
        val cb = req.onImportEvent
        runCatching {
            cb?.invoke(
                MusicImportEvent.Finished(
                    MusicImportResult(
                        paths = paths,
                        selected = selected,
                        copied = copied,
                        skipped = skipped,
                        failed = failed,
                        errors = errors,
                    ),
                ),
            )
        }
        return "OK import selected=$selected copied=$copied skipped=$skipped failed=$failed paths=${paths.size}"
    }

    /** 读沙箱文件为字节（`pickCoverImage` 用；封面选图回填的是路径，字节在 Kotlin 侧读）。 */
    @OptIn(ExperimentalForeignApi::class)
    internal fun readFileBytes(path: String?): ByteArray? {
        if (path.isNullOrEmpty()) return null
        val f = fopen(path, "rb") ?: return null
        try {
            fseek(f, 0, SEEK_END)
            val size = ftell(f)
            if (size <= 0) return null
            fseek(f, 0, SEEK_SET)
            val out = ByteArray(size.toInt())
            out.usePinned { pinned ->
                val n = fread(pinned.addressOf(0), 1u, size.toULong(), f)
                if (n.toInt() != out.size) return null
            }
            return out
        } finally {
            fclose(f)
        }
    }
}

internal class OhosShareService : ShareService {
    override fun shareMusic(request: ShareMusicRequest) {
        OhosPlatformServicesBridge.enqueue(
            OhosRequestType.SHARE_MUSIC,
            listOf(request.filePath, request.title, request.artist, request.album),
        )
    }

    override fun shareText(subject: String, text: String) {
        OhosPlatformServicesBridge.enqueue(OhosRequestType.SHARE_TEXT, listOf(subject, text))
    }

    override fun shareFile(filePath: String, mimeType: String, chooserTitle: String) {
        OhosPlatformServicesBridge.enqueue(OhosRequestType.SHARE_FILE, listOf(filePath, mimeType, chooserTitle))
    }
}

internal class OhosFilePickerService : FilePickerService {
    override fun pickImage(onResult: (String?) -> Unit) {
        // ⚠ 必须显式命名参数：`enqueue` 的最后一个参数是 onImportEvent，尾随 lambda 会绑错。
        OhosPlatformServicesBridge.enqueue(
            OhosRequestType.PICK_IMAGE,
            onResult = { paths -> onResult(paths.firstOrNull()) },
        )
    }

    override fun openBackupFile(onResult: (String?) -> Unit) {
        OhosPlatformServicesBridge.enqueue(
            OhosRequestType.OPEN_BACKUP_FILE,
            onResult = { paths -> onResult(paths.firstOrNull()) },
        )
    }

    override val directorySelectionMode: DirectorySelectionMode = DirectorySelectionMode.UNSUPPORTED
    override fun pickDirectory(onResult: (String?) -> Unit) = onResult(null)
    override val supportsMusicFileImport: Boolean = true

    override fun pickMusicFiles(onEvent: (MusicImportEvent) -> Unit) {
        OhosPlatformServicesBridge.enqueue(OhosRequestType.PICK_MUSIC_FILES, onImportEvent = onEvent)
    }
}

internal class OhosPermissionService : PermissionService {
    override fun requestIntroPermissions(onResult: (Boolean) -> Unit) = onResult(true)
    override fun requestOverlayPermission(onResult: (Boolean) -> Unit) = onResult(false)
    override fun hasOverlayPermission(): Boolean = false
    override fun hasMusicReadAccess(): Boolean = true
    override fun openAppSettings() {}
    override fun requestMusicWriteAccess(musicId: Long, onResult: (Boolean) -> Unit) = onResult(false)
}

internal class OhosMusicTagEditService : MusicTagEditService {
    override fun pickCoverImage(onResult: (ByteArray?) -> Unit) {
        OhosPlatformServicesBridge.enqueue(
            OhosRequestType.PICK_COVER_IMAGE,
            onResult = { paths ->
                onResult(OhosPlatformServicesBridge.readFileBytes(paths.firstOrNull()))
            },
        )
    }

    override fun requestMusicWriteAccess(filePath: String, onResult: (MusicWriteAccessResult) -> Unit) =
        onResult(MusicWriteAccessResult.DENIED)

    override fun writeTagsViaSaf(filePath: String?, tags: EditableMusicTags, onResult: (Result<Unit>) -> Unit) =
        onResult(Result.failure(UnsupportedOperationException("Tag editing is not supported on ohos")))

    override val canWriteTags: Boolean get() = false
}

internal class OhosFloatingLyricsController : FloatingLyricsController {
    override val isSupported: Boolean get() = false
    override fun start() {}
    override fun stop() {}
}

/**
 * `PlatformServices` 的 ohos 聚合实现。
 *
 * 能力申报：
 * - `supportsMusicFileImport = true`：picker 导入已接通
 * - `directorySelectionMode = UNSUPPORTED`：ohos 沙箱无自定义扫描目录（同 iOS）
 * - `canWriteTags = false`：鸿蒙无系统级标签写入 API（同 iOS 策略）
 * - `floatingLyrics.isSupported = false`：无悬浮窗体系
 * - `hasMusicReadAccess = true`：沙箱内文件已授权
 *
 * 分享 / 选图 / 备份文件 / 封面选图 全部走 [OhosPlatformServicesBridge] 请求队列，
 * 由 ArkTS 壳执行（`Index.ets` 轮询 + `RequestUtil.ets`）—— 未接通时不会静默黑洞，
 * 而是"点了没反应"，因此接线必须完整（见 `docs/harmonyos/practice.md` Phase 5 补齐一节）。
 */
class OhosPlatformServices : PlatformServices {
    override val share: ShareService = OhosShareService()
    override val filePicker: FilePickerService = OhosFilePickerService()
    override val permission: PermissionService = OhosPermissionService()
    override val musicTagEdit: MusicTagEditService = OhosMusicTagEditService()
    override val haptic: HapticService = OhosHapticServiceInstance
    override val floatingLyrics: FloatingLyricsController = OhosFloatingLyricsController()
}
