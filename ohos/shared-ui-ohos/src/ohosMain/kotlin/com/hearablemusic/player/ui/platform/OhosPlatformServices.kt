package com.hearablemusic.player.ui.platform

import com.hearablemusic.player.ui.common.util.OhosHapticServiceInstance
import com.hmp.domain.music.EditableMusicTags

/**
 * Phase 4：`PlatformServices` 的 ohos 聚合实现。
 *
 * 与 iOS 同款「Swift 式闭包桥」：能力由 ArkTS 壳在 Phase 5 注册闭包，
 * 未注册一律静默降级（回调 null / 空实现）——不提供入口后再报错。
 *
 * 能力申报（D4-04 / D2-12）：
 * - `supportsMusicFileImport = true`：Phase 3 P3-5 已做 picker 导入，Phase 5 接 UI 入口
 * - `directorySelectionMode = UNSUPPORTED`：ohos 沙箱无自定义扫描目录（同 iOS）
 * - `canWriteTags = false`：Phase 3 P3-6 定策，与 iOS 同策略
 * - `floatingLyrics.isSupported = false`：无悬浮窗体系
 * - `hasMusicReadAccess = true`：沙箱内文件已授权
 */
object OhosPlatformServicesBridge {
    var shareMusic: ((ShareMusicRequest) -> Unit)? = null
    var shareText: ((String, String) -> Unit)? = null
    var shareFile: ((String, String, String) -> Unit)? = null
    var pickImage: ((onResult: (String?) -> Unit) -> Unit)? = null
    var openBackupFile: ((onResult: (String?) -> Unit) -> Unit)? = null
    var pickMusicFiles: ((onResult: (List<String>) -> Unit) -> Unit)? = null

    /**
     * P5 修复：设置页「添加音乐文件」入口的等待回调。
     *
     * ArkTS 侧无 N-API → Kotlin 的直接调用通道，改由 hmp-native 导出
     * `hmpTakePickMusicRequest` / `hmpPickMusicFilesResult` 两个 C API，
     * ArkTS 定时器拾取请求 → 弹 picker → 拷贝 → 回填路径。
     */
    var pendingPickMusicResult: ((List<String>) -> Unit)? = null
    var pickCoverImage: ((onResult: (ByteArray?) -> Unit) -> Unit)? = null
}

internal class OhosShareService : ShareService {
    override fun shareMusic(request: ShareMusicRequest) { OhosPlatformServicesBridge.shareMusic?.invoke(request) }
    override fun shareText(subject: String, text: String) { OhosPlatformServicesBridge.shareText?.invoke(subject, text) }
    override fun shareFile(filePath: String, mimeType: String, chooserTitle: String) {
        OhosPlatformServicesBridge.shareFile?.invoke(filePath, mimeType, chooserTitle)
    }
}

internal class OhosFilePickerService : FilePickerService {
    override fun pickImage(onResult: (String?) -> Unit) { OhosPlatformServicesBridge.pickImage?.invoke(onResult) ?: onResult(null) }
    override fun openBackupFile(onResult: (String?) -> Unit) { OhosPlatformServicesBridge.openBackupFile?.invoke(onResult) ?: onResult(null) }
    override val directorySelectionMode: DirectorySelectionMode = DirectorySelectionMode.UNSUPPORTED
    override fun pickDirectory(onResult: (String?) -> Unit) = onResult(null)
    override val supportsMusicFileImport: Boolean = true
    override fun pickMusicFiles(onResult: (List<String>) -> Unit) {
        // 优先用 ArkTS 直接注册的闭包（若将来注册）；否则走 hmp-native 的请求队列。
        val direct = OhosPlatformServicesBridge.pickMusicFiles
        if (direct != null) {
            direct(onResult)
        } else {
            OhosPlatformServicesBridge.pendingPickMusicResult = onResult
        }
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
        OhosPlatformServicesBridge.pickCoverImage?.invoke(onResult) ?: onResult(null)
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

class OhosPlatformServices : PlatformServices {
    override val share: ShareService = OhosShareService()
    override val filePicker: FilePickerService = OhosFilePickerService()
    override val permission: PermissionService = OhosPermissionService()
    override val musicTagEdit: MusicTagEditService = OhosMusicTagEditService()
    override val haptic: HapticService = OhosHapticServiceInstance
    override val floatingLyrics: FloatingLyricsController = OhosFloatingLyricsController()
}
