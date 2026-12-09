package com.hearablemusic.player.ui.platform

import com.hmp.domain.music.EditableMusicTags

/**
 * 平台能力接口组（冻结版，方案 §5.4）。
 *
 * 收口 UI 中散落的 Context/Intent 调用（分享/文件选择/权限/触觉/悬浮歌词），
 * 接口 + Koin 注入，非 expect/actual——expect/actual 只留给无状态纯逻辑。
 * Desktop 给空实现/等价实现。
 *
 * 调用点映射表：docs/archive/7_x/7_1/接口冻结-调用点映射表.md
 */

/** 分享请求（DialogEvent.ShareMusic 的平台无关形态）。 */
data class ShareMusicRequest(
    val filePath: String,
    val title: String,
    val artist: String,
    val album: String,
)

/** 分享：音频文件（FileProvider + ACTION_SEND）与纯文本。 */
interface ShareService {
    /** 分享音频文件；文件不存在时实现内部退化为分享文本。 */
    fun shareMusic(request: ShareMusicRequest)

    fun shareText(subject: String, text: String)

    /** 分享任意本地文件（备份导出等；FileProvider + ACTION_SEND）。chooserTitle 为分享面板标题。 */
    fun shareFile(filePath: String, mimeType: String, chooserTitle: String)
}

/**
 * 目录选择方式 —— 决定 `LibrarySettingsScreen` 的目录管理区块如何呈现。
 *
 * 起因：`scanDirectories` 存的是**文件系统路径**（Desktop 用作扫描根、Android 用作 MediaStore
 * 过滤前缀），但并非每个平台都能给出这样的路径。
 */
enum class DirectorySelectionMode {
    /** 不支持自定义目录：相关区块**不渲染**（iOS —— 沙箱内音乐来自 Documents，无此概念）。 */
    UNSUPPORTED,

    /** 系统目录选择器，可给出任意文件系统路径（Desktop —— JFileChooser）。 */
    ARBITRARY_PATH,

    /**
     * 从**已知文件夹**中挑选，平台无法给出任意路径
     * （Android —— SAF 的 tree Uri 转不成路径，故改为从媒体库已有文件夹中选择）。
     */
    KNOWN_FOLDERS,
}

/** 文件选择（ActivityResultContracts 的平台无关形态）。 */
interface FilePickerService {
    /** 选择图片（GetContent，MIME 为 image 全类型）：封面/头像选择。返回 Uri 字符串，取消为 null。 */
    fun pickImage(onResult: (String?) -> Unit)

    /** 选择备份文件（OpenDocument）：备份恢复入口。返回 Uri 字符串，取消为 null。 */
    fun openBackupFile(onResult: (String?) -> Unit)

    /** 本平台的目录选择方式（见 [DirectorySelectionMode]）。 */
    val directorySelectionMode: DirectorySelectionMode

    /** 选择目录（绝对路径）。仅 [DirectorySelectionMode.ARBITRARY_PATH] 下有效，其余回调 null。 */
    fun pickDirectory(onResult: (String?) -> Unit)

    /**
     * 是否提供「添加音乐文件」入口（仅 iOS —— 沙箱音乐来自 Documents，用户需选文件导入）。
     * Android 走 MediaStore、Desktop 走扫描目录，均不需要此入口。
     */
    val supportsMusicFileImport: Boolean get() = false

    /**
     * 选择音乐文件并导入到本端曲库（iOS：UIDocumentPicker → 复制进 Documents → 触发扫描）。
     *
     * 事件化而非一次性回调：**导入可能很慢**（几十首 × 每首几 MB），
     * 平台侧应把进度与失败原因都交出来，不能只回一个「成功路径列表」——
     * 那样用户看到的是「点了没反应」或「部分失败却无提示」。
     *
     * 约定：[MusicImportEvent.Progress] 可 0..N 次；[MusicImportEvent.Finished] **恰好一次**
     * （用户取消也发，`result` 为空）。仅 [supportsMusicFileImport] 为 true 时有意义。
     */
    fun pickMusicFiles(onEvent: (MusicImportEvent) -> Unit) =
        onEvent(MusicImportEvent.Finished(MusicImportResult()))
}

/**
 * 导入结果统计（[FilePickerService.pickMusicFiles] 的终态）。
 *
 * `paths` 是**已落盘**的路径（含重名跳过的），消费方用它判断「是否需要触发扫描」；
 * 计数与 `errors` 是给人看的 —— 失败不能静默。
 */
data class MusicImportResult(
    /** 成功落盘的沙箱路径（含 skipped）。 */
    val paths: List<String> = emptyList(),
    /** 用户选中的文件数。 */
    val selected: Int = 0,
    /** 实际新拷贝的数量。 */
    val copied: Int = 0,
    /** 目标已存在且大小一致 → 未覆盖（视作已导入）。 */
    val skipped: Int = 0,
    /** 失败数量。 */
    val failed: Int = 0,
    /** 失败原因（实现方可截断到前 N 条，避免 UI 溢出）。 */
    val errors: List<String> = emptyList(),
)

/** 导入事件流：进度多次，[Finished] 恰好一次。 */
sealed interface MusicImportEvent {
    /** 已处理 [done] / 共 [total] 个文件。 */
    data class Progress(val done: Int, val total: Int) : MusicImportEvent

    /** 终态（取消也是终态）。 */
    data class Finished(val result: MusicImportResult) : MusicImportEvent
}

/** 权限请求。 */
interface PermissionService {
    /** 引导页多权限请求（音频/通知等），全部授予回调 true。 */
    fun requestIntroPermissions(onResult: (allGranted: Boolean) -> Unit)

    /** 悬浮窗权限（ACTION_MANAGE_OVERLAY_PERMISSION），授权结果回调。 */
    fun requestOverlayPermission(onResult: (granted: Boolean) -> Unit)

    /** 当前是否已授予悬浮窗权限。 */
    fun hasOverlayPermission(): Boolean

    /**
     * 音乐读取权限是否已授予（Android: `READ_MEDIA_AUDIO`，缺它 MediaStore 查不到歌）。
     * 桌面 / iOS 无运行时权限体系 → 恒 `true`。
     */
    fun hasMusicReadAccess(): Boolean

    /**
     * 打开系统「应用设置」页 —— 权限被**永久拒绝**后（系统不再弹框）用户只能在此手动开启。
     * Android: `ACTION_APPLICATION_DETAILS_SETTINGS`；桌面 / iOS 无对应概念 → 空实现。
     */
    fun openAppSettings()

    /**
     * 请求对指定曲目文件的写权限（Android: RecoverableSecurityException → IntentSender 流程）。
     */
    fun requestMusicWriteAccess(musicId: Long, onResult: (granted: Boolean) -> Unit)
}

/** 音乐文件写权限请求结果（MusicTagEditService.requestMusicWriteAccess 回调）。 */
enum class MusicWriteAccessResult {
    /** 用户已授权（旧流程 Activity.RESULT_OK），可继续 SAF 写入。 */
    GRANTED,

    /** 用户拒绝授权（旧流程静默返回，无提示）。 */
    DENIED,

    /** MediaStore 中查不到该曲目文件（旧流程 music_not_found 提示场景）。 */
    NOT_FOUND,
}

/** 音乐标签编辑页平台桥：封面选图/解码 + MediaStore 写权限请求 + SAF Uri 写入（EditMusicTagsScreen 迁移引入）。 */
interface MusicTagEditService {
    /**
     * 选封面图（GetContent，MIME 为 image 全类型）：返回按旧逻辑处理（超 512KB 时解码采样压缩为 JPEG 90）的字节；
     * 取消/失败为 null。
     */
    fun pickCoverImage(onResult: (ByteArray?) -> Unit)

    /**
     * 对指定曲目文件发起写权限请求（旧 MediaStore.createWriteRequest + StartIntentSenderForResult 流程）。
     */
    fun requestMusicWriteAccess(filePath: String, onResult: (MusicWriteAccessResult) -> Unit)

    /**
     * 经 SAF 授权的内容 Uri 写入标签（旧 saveWithUri 的 MusicTagEditor.writeTags(uri, ...) 段；
     * Uri 由实现内部按 filePath 反查 MediaStore）。
     */
    fun writeTagsViaSaf(filePath: String?, tags: EditableMusicTags, onResult: (Result<Unit>) -> Unit)

    /**
     * 本端**能不能**把标签写回音频文件 —— 这是能力申报，不是"应该没问题"的猜测（D2-12）。
     *
     * 默认 true：Android 与 Desktop 都真有写实现。iOS 覆写 false，因为那侧根本没有注册写桥
     * （`MusicTagEditor.ios.kt` 在没有 bridge 时回 `UnsupportedOperationException`），
     * 于是"保存"必定失败 —— 而修前 UI 无条件把表单与主按钮摆出来，
     * 用户填完点保存只拿到一个失败弹窗，看起来像是自己填错了。
     *
     * 消费方：`EditMusicTagsViewModel` 把它放进 uiState，`EditMusicTagsScreen` 据此
     * 把表单设为只读并隐藏保存按钮。**不支持要成为可见的事实，而不是一个错误码。**
     */
    val canWriteTags: Boolean get() = true
}

/** 触觉反馈效果（对应 Android HapticFeedbackConstants）。 */
enum class HapticEffect {
    TICK, // CLOCK_TICK：微调/刻度
    VIRTUAL_KEY, // 虚拟按键
    LONG_PRESS, // 长按
    CONTEXT_CLICK, // 上下文点击
    KEYBOARD_PRESS, // 键盘按压
    CONFIRM, // 确认
    REJECT, // 拒绝/失败
    DRAG_START, // 拖拽起始
}

/** 触觉反馈（现 HapticFeedbackHelper 的平台无关形态；Desktop 空实现）。 */
interface HapticService {
    fun perform(effect: HapticEffect)
}

/** 悬浮歌词控制（Android 前台 Service；Desktop 空实现）。 */
interface FloatingLyricsController {
    /**
     * 本端是否有真实的悬浮歌词实现。
     *
     * Android 有前台 Service；Desktop/iOS 目前是空壳 → false，设置页据此隐藏「悬浮歌词」tab，
     * 避免"看起来能开、实际无效"（D4-04）。
     */
    val isSupported: Boolean get() = false

    /** 启动悬浮歌词（实现内部处理 overlay 权限检查与开关持久化之外的启动细节）。 */
    fun start()

    /** 停止悬浮歌词。 */
    fun stop()
}

/**
 * 平台服务聚合（非空、Koin 注入）。
 *
 * 说明（冻结决策）：
 * - MediaSessionController（锁屏/通知桥接）在 Android 上完全位于 core-player 服务内部，
 *   UI 无任何直接调用点，故不设组；阶段二如需暴露再按流程增补。
 * - AppLifecycleService（minimize/close）无 UI 调用点，不设组。
 */
interface PlatformServices {
    val share: ShareService
    val filePicker: FilePickerService
    val permission: PermissionService
    val musicTagEdit: MusicTagEditService
    val haptic: HapticService
    val floatingLyrics: FloatingLyricsController
}
