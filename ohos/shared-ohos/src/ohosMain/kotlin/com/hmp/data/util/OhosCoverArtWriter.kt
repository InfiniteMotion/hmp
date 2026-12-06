package com.hmp.data.util

import com.hmp.data.database.OhosAppPaths
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import platform.posix.S_IFDIR
import platform.posix.S_IFMT
import platform.posix.access
import platform.posix.F_OK
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite
import platform.posix.mkdir
import platform.posix.stat

/**
 * 封面落盘（POSIX 实现 [CoverArtWriter]）：`filesDir/covers/<内容指纹>.jpg`。
 *
 * 命名走 commonMain 的 [CoverArtStore.fileNameFor]（内容指纹，D2-16/D2-17 的单源）；
 * 与 Desktop 的 `~/.hmp/covers` 同构，Android 除外（它的封面是 content uri，不落盘）。
 */
@OptIn(ExperimentalForeignApi::class)
internal class OhosCoverArtWriter : CoverArtWriter {

    override fun write(fileName: String, bytes: ByteArray): String? = try {
        val dir = "${OhosAppPaths.require()}/covers"
        ensureDir(dir)
        val target = "$dir/$fileName"
        // 内容指纹命名下"同内容同名"，存在即跳过是幂等的（见 CoverArtStore.kt 注释）
        if (access(target, F_OK) != 0) {
            writeFile(target, bytes)
        }
        target
    } catch (_: Exception) {
        null // 写不进保留 null，调用方抹成空串（CoverArtStore.store 契约）
    }

    private fun ensureDir(path: String) = memScoped {
        val st = alloc<stat>()
        if (stat(path, st.ptr) == 0) {
            if ((st.st_mode.toInt() and S_IFMT.toInt()) != S_IFDIR.toInt()) error("不是目录: $path")
        } else {
            if (mkdir(path, 448u) != 0) error("mkdir 失败: $path") // 448 = 0700
        }
    }

    private fun writeFile(path: String, bytes: ByteArray) = memScoped {
        val f = fopen(path, "wb") ?: error("fopen 失败: $path")
        try {
            bytes.usePinned { pinned ->
                val n = fwrite(pinned.addressOf(0), 1u, bytes.size.toULong(), f).toInt()
                if (n != bytes.size) error("fwrite 只写了 $n/${bytes.size}")
            }
        } finally {
            fclose(f)
        }
    }
}
