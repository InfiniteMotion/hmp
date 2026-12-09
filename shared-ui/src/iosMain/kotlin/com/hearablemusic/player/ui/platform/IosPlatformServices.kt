package com.hearablemusic.player.ui.platform

import com.hearablemusic.player.ui.common.util.IosHapticServiceInstance

/**
 * iOS 平台服务桥（A3/A4：Swift 侧能力 → commonMain PlatformServices）。
 *
 * 与 IosPlaybackCommands 同模式：Swift 桥（PlaybackBridge.swift）在启动时注册闭包，
 * Kotlin 侧判空转发；未注册的能力静默降级（null 分支返回等价空实现）。
 *
 * 语义对齐：
 * - 分享/文件选择：Swift 侧用 UIActivityViewController / PHPicker / UIDocumentPicker
 * - 触觉：Taptic Engine（见 PlatformHaptics.ios.kt）
 * - 悬浮歌词：iOS 无悬浮窗体系，空实现（与 Desktop 一致）
 * - 权限：iOS 媒体库权限在 AppDelegate 引导；无悬浮窗权限概念 → 恒授权
 * - 标签编辑：写权限恒授权（沙盒 Documents 可写），写入走 shared MusicTagEditor
 */
object IosPlatformServicesBridge {

    // ── ShareService ──

    var shareMusic: ((ShareMusicRequest) -> Unit)? = null
    var shareText: ((String, String) -> Unit)? = null
    var shareFile: ((String, String, String) -> Unit)? = null

    // ── FilePickerService ──

    var pickImage: ((onResult: (String?) -> Unit) -> Unit)? = null
    var openBackupFile: ((onResult: (String?) -> Unit) -> Unit)? = null

    /**
     * 旧桥（`PlatformServicesBridge.swift` 现有注册）：只回成功路径，**无进度 / 无失败原因**。
     *
     * 保留它是为了 **Swift 侧零改动**：接口事件化后，未注册 [pickMusicFilesWithEvents]
     * 时自动回退到这里（退化为「只有终态」），iOS 仍能编译与工作。
     */
    var pickMusicFiles: ((onResult: (List<String>) -> Unit) -> Unit)? = null

    /**
     * 新桥：进度 + 统计（[MusicImportEvent]）。Swift 侧改注册它即可拿到完整反馈，
     * 无需再改 Kotlin 侧。
     */
    var pickMusicFilesWithEvents: ((onEvent: (MusicImportEvent) -> Unit) -> Unit)? = null

    // ── MusicTagEditService 选图 ──

    var pickCoverImage: ((onResult: (ByteArray?) -> Unit) -> Unit)? = null

    // ── 悬浮歌词（iOS 空实现，保留注册口以便未来 Live Activity 扩展） ──

    var floatingLyricsStart: (() -> Unit)? = null
    var floatingLyricsStop: (() -> Unit)? = null
}

/** 分享：Swift UIActivityViewController。 */
internal class IosShareService : ShareService {
    override fun shareMusic(request: ShareMusicRequest) {
        IosPlatformServicesBridge.shareMusic?.invoke(request)
    }

    override fun shareText(subject: String, text: String) {
        IosPlatformServicesBridge.shareText?.invoke(subject, text)
    }

    override fun shareFile(filePath: String, mimeType: String, chooserTitle: String) {
        IosPlatformServicesBridge.shareFile?.invoke(filePath, mimeType, chooserTitle)
    }
}

/** 文件选择：Swift PHPicker / UIDocumentPicker。 */
internal class IosFilePickerService : FilePickerService {
    override fun pickImage(onResult: (String?) -> Unit) = IosPlatformServicesBridge.pickImage?.invoke(onResult) ?: onResult(null)

    override fun openBackupFile(onResult: (String?) -> Unit) = IosPlatformServicesBridge.openBackupFile?.invoke(onResult) ?: onResult(null)

    // iOS 沙箱内无「自定义扫描目录」概念：音乐来自 Documents 目录（Files App 导入），
    // 故相关区块不渲染（见 LibrarySettingsScreen），本方法恒回调 null。
    override val directorySelectionMode: DirectorySelectionMode = DirectorySelectionMode.UNSUPPORTED

    override fun pickDirectory(onResult: (String?) -> Unit) = onResult(null)

    // iOS 沙箱音乐来自 Documents，用户可以导入文件；Android/Desktop 不需要此入口。
    override val supportsMusicFileImport: Boolean = true

    /**
     * 导入音乐文件。优先走事件桥（进度 + 统计）；未注册时回退旧桥。
     *
     * 旧桥只给成功路径 → 选中数 / 失败原因缺失（按「全部成功」填），
     * 这是 **已知限制**，不是静默造假：iOS 的拷贝已在后台队列不阻塞主线程，
     * 缺的是进度与失败原因。要补就注册 [IosPlatformServicesBridge.pickMusicFilesWithEvents]。
     */
    override fun pickMusicFiles(onEvent: (MusicImportEvent) -> Unit) {
        val withEvents = IosPlatformServicesBridge.pickMusicFilesWithEvents
        if (withEvents != null) {
            withEvents(onEvent)
            return
        }
        val legacy = IosPlatformServicesBridge.pickMusicFiles
        if (legacy == null) {
            onEvent(MusicImportEvent.Finished(MusicImportResult()))
            return
        }
        legacy { paths ->
            onEvent(
                MusicImportEvent.Finished(
                    MusicImportResult(paths = paths, selected = paths.size, copied = paths.size),
                ),
            )
        }
    }
}

/**
 * 权限：iOS 媒体库权限在 AppDelegate 首启引导（MPMediaLibrary requestAuthorization）；
 * 无悬浮窗权限概念 → 恒授权；曲目写权限按沙盒语义恒可写。
 */
internal class IosPermissionService : PermissionService {
    override fun requestIntroPermissions(onResult: (allGranted: Boolean) -> Unit) = onResult(true)
    override fun requestOverlayPermission(onResult: (granted: Boolean) -> Unit) = onResult(true)
    override fun hasOverlayPermission(): Boolean = true

    /** iOS 沙箱内 Documents 目录恒可读：媒体库权限已在 AppDelegate 引导。 */
    override fun hasMusicReadAccess(): Boolean = true

    override fun openAppSettings() = Unit
    override fun requestMusicWriteAccess(musicId: Long, onResult: (granted: Boolean) -> Unit) = onResult(true)
}

/** 标签编辑桥：选图走 Swift PHPicker；写权限恒授权；写入走 shared MusicTagEditor。 */
internal class IosMusicTagEditService : MusicTagEditService {

    override fun pickCoverImage(onResult: (ByteArray?) -> Unit) = IosPlatformServicesBridge.pickCoverImage?.invoke(onResult) ?: onResult(null)

    override fun requestMusicWriteAccess(filePath: String, onResult: (MusicWriteAccessResult) -> Unit) {
        val exists = platform.Foundation.NSFileManager.defaultManager.fileExistsAtPath(filePath)
        onResult(if (exists) MusicWriteAccessResult.GRANTED else MusicWriteAccessResult.NOT_FOUND)
    }

    override fun writeTagsViaSaf(filePath: String?, tags: com.hmp.domain.music.EditableMusicTags, onResult: (Result<Unit>) -> Unit) {
        val result = if (filePath == null) {
            Result.failure(IllegalStateException("Music file path is null"))
        } else {
            com.hmp.data.util.MusicTagEditor.writeTags(filePath, tags)
        }
        onResult(result)
    }

    /**
     * iOS 不能写标签 —— 这条申报是 UI 降级用的（D2-12）。
     *
     * 底下 `MusicTagEditor.ios.kt` 要有 Swift 注册的写桥才可能成功，而全仓没有任何地方注册
     * `TagWriterBridge`（对照 `MetadataParserBridge` / `ArtworkBridge` 都在 `AppDelegate` 注册了），
     * 所以两条保存路径都会合流到同一个 `UnsupportedOperationException`。
     * 长期做法是给 Swift 写一个基于 `AVAssetExportSession` 的 writer 并注册；
     * 在它有生之前，本端的正确表现是**不提供保存入口**，而不是提供后再报错。
     */
    override val canWriteTags: Boolean = false
}

/** 悬浮歌词：iOS 无悬浮窗体系，空实现（与 Desktop 一致）。 */
internal class IosFloatingLyricsService : FloatingLyricsController {
    override fun start() {
        IosPlatformServicesBridge.floatingLyricsStart?.invoke()
    }
    override fun stop() {
        IosPlatformServicesBridge.floatingLyricsStop?.invoke()
    }
}

/**
 * 聚合实现：iosMain 的 IosUiKoinModule 注册（Koin 单例）。
 * 构造无参（共享 `IosHapticService` 单例，见 PlatformHaptics.ios.kt）。
 */
internal class IosPlatformServices : PlatformServices {
    override val share: ShareService = IosShareService()
    override val filePicker: FilePickerService = IosFilePickerService()
    override val permission: PermissionService = IosPermissionService()
    override val musicTagEdit: MusicTagEditService = IosMusicTagEditService()
    override val haptic: HapticService = IosHapticServiceInstance
    override val floatingLyrics: FloatingLyricsController = IosFloatingLyricsService()
}
