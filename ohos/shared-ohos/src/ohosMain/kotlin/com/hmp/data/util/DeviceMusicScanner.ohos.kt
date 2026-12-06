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
 * P3-4 起接入纯 Kotlin 标签解析器（`MusicTagParser` → `:tag-parser`）：
 * 标签/时长/码率/采样率/歌词/封面全量入库；封面按内容指纹落
 * `filesDir/covers/`（[OhosCoverArtWriter]）；解析出的时长交给
 * [AudioFormats.isIncludedInLibrary] —— 5 秒下限从此真正生效。
 */
@OptIn(ExperimentalForeignApi::class)
object DeviceMusicScanner {

    private val coverArtWriter = OhosCoverArtWriter()

    suspend fun scanMusic(): List<ScannedMusicFile> = withContext(Dispatchers.Default) {
        val results = mutableListOf<ScannedMusicFile>()
        scanDirectory(OhosAppPaths.require(), results)
        results
    }

    /** 递归遍历。`filesDir` 里的 db / preferences / backups / covers 都会被扩展名白名单滤掉。 */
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
            // stat 失败（权限/竞态）按文件处理，由扩展名白名单给出最终裁决。
            false
        } else {
            (st.st_mode.toInt() and S_IFMT.toInt()) == S_IFDIR.toInt()
        }
    }

    /**
     * 一个文件 → 一条扫描结果；不属于曲库的返回 null（D2-09）。
     *
     * 白名单与时长下限都走 commonMain 那一份谓词 [AudioFormats.isIncludedInLibrary] ——
     * 平台侧不自带清单（D2-09：iOS 曾自备 7 项、少 opus / wma，同文件夹两端扫出不同数量）。
     * 封面名字由内容指纹决定（D2-17），与 Desktop 同构。
     */
    private fun createScannedMusicFile(path: String, filename: String): ScannedMusicFile? {
        val metadata = MusicTagParser.parseMetadata(path)
        if (!AudioFormats.isIncludedInLibrary(filename, metadata?.duration)) return null

        val fileSize: Long? = memScoped {
            val st = alloc<stat>()
            if (stat(path, st.ptr) == 0) st.st_size else null
        }

        val albumArtUri = metadata?.albumArt?.let { CoverArtStore.store(it, coverArtWriter) } ?: ""

        return ScannedMusicFile(
            id = stableIdFor(path),
            title = metadata?.title ?: filename.substringBeforeLast("."),
            artist = metadata?.artist ?: "Unknown Artist",
            album = metadata?.album ?: "Unknown Album",
            duration = metadata?.duration ?: 0L,
            path = path,
            albumArtUri = albumArtUri,
            bitRate = metadata?.bitRate,
            sampleRate = metadata?.sampleRate,
            fileSize = fileSize,
            format = metadata?.format ?: path.substringAfterLast(".").uppercase(),
            lyrics = metadata?.lyrics,
        )
    }
}
