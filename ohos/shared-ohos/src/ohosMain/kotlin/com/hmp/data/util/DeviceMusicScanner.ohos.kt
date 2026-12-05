package com.hmp.data.util

import com.hmp.data.database.OhosAppPaths
import com.hmp.domain.music.AudioFormats
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.posix.S_IFDIR
import platform.posix.S_IFMT
import platform.posix.closedir
import platform.posix.dirent
import platform.posix.opendir
import platform.posix.readdir
import platform.posix.stat

/**
 * ohos 的 POSIX 目录遍历（**不是** expect/actual 成员，与 iOS/Desktop 同构 —— D2-10）。
 *
 * 共享抽象在 `MusicRepositoryBase.performMusicScan()`；扫描状态由仓库侧
 * （`MusicRepository.isScanning`）负责。
 *
 * 首版边界（对标 iOS R40 的起步形态）：
 * - 只扫应用沙箱 `filesDir`（[OhosAppPaths]）—— ohos 公共目录音乐要过 FilePicker /
 *   安全组件，属于 Phase 3+ 的曲库导入课题。
 * - 标签解析（时长 / 码率 / 歌词 / 封面）依赖 `AVMetadataExtractor` 桥，Phase 3 接线
 *   （见 `MusicTagParser.ohos.kt`）—— 现在 `parseMetadata` 还是会抛错的桩，**不能调**，
 *   每个文件按 fallback 元数据入库（时长读不到的 null 一律收，白名单语义见 AGENTS.md）。
 */
@OptIn(ExperimentalForeignApi::class)
object DeviceMusicScanner {

    suspend fun scanMusic(): List<ScannedMusicFile> = withContext(Dispatchers.Default) {
        val results = mutableListOf<ScannedMusicFile>()
        scanDirectory(OhosAppPaths.require(), results)
        results
    }

    /** 递归遍历。`filesDir` 里的 db / preferences / backups 都会被扩展名白名单滤掉。 */
    private fun scanDirectory(directory: String, results: MutableList<ScannedMusicFile>) {
        val dir = opendir(directory) ?: return
        try {
            while (true) {
                val entry = readdir(dir) ?: break
                val name = entry.pointed.d_name.toKString()
                if (name == "." || name == "..") continue
                val fullPath = "$directory/$name"
                if (isDirectory(fullPath)) {
                    scanDirectory(fullPath, results)
                } else {
                    createScannedMusicFile(fullPath, name)?.let { results.add(it) }
                }
            }
        } finally {
            closedir(dir)
        }
    }

    private fun isDirectory(path: String): Boolean = memScoped {
        val st = alloc<stat>()
        if (stat(path, st.ptr) != 0) {
            // d_type 为 DT_UNKNOWN / DT_LNK 时的兜底走 stat；stat 仍失败（权限/竞态）按文件处理，
            // 由扩展名白名单给出最终裁决。
            false
        } else {
            (st.st_mode.toInt() and S_IFMT.toInt()) == S_IFDIR.toInt()
        }
    }

    /**
     * 一个文件 → 一条扫描结果；不属于曲库的返回 null。
     *
     * 白名单与时长下限都走 commonMain 那一份谓词 [AudioFormats.isIncludedInLibrary] ——
     * 平台侧不自带清单（D2-09：iOS 曾自备 7 项、少 opus / wma，同文件夹两端扫出不同数量）。
     */
    private fun createScannedMusicFile(path: String, filename: String): ScannedMusicFile? {
        // duration 传 null：标签解析桥未接线前读不到时长，白名单按「null 一律收」收进来。
        if (!AudioFormats.isIncludedInLibrary(filename, null)) return null

        val fileSize: Long? = memScoped {
            val st = alloc<stat>()
            if (stat(path, st.ptr) == 0) st.st_size else null
        }

        return ScannedMusicFile(
            id = stableIdFor(path),
            title = filename.substringBeforeLast("."),
            artist = "Unknown Artist",
            album = "Unknown Album",
            duration = 0L,
            path = path,
            albumArtUri = "",
            bitRate = null,
            sampleRate = null,
            fileSize = fileSize,
            format = path.substringAfterLast(".").uppercase(),
            lyrics = null,
        )
    }
}
