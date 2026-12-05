package com.hmp.data.repository

import com.hmp.data.database.OhosAppPaths
import com.hmp.domain.backup.BackupFileRepository
import com.hmp.domain.backup.BackupPathPolicy
import com.hmp.domain.backup.UserBackupSnapshot
import com.hmp.log.HmpLog
import com.hmp.log.LogTag
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import platform.posix.localtime_r
import platform.posix.time
import platform.posix.time_tVar
import platform.posix.tm

/**
 * ohos 备份仓库（对标 iOS / Desktop 版，第 4 份镜像，R47 风险 +1）。
 *
 * 与 iOS（NSFileManager）/ Desktop（java.io.File）的关键差异：文件 IO 走 **okio**
 * （B 线 ohos 变体 `3.17.0-0.1.0-07`，DataStore 同款底座，运行期已验证的路径），
 * 时间戳走 POSIX `localtime_r`（K/N 无 `java.time`，`String.format` 也不存在于 native ——
 * 用 `padStart` 手工补零，见 [timestamp]）。
 */
@OptIn(ExperimentalForeignApi::class)
class BackupFileRepositoryImpl(
    private val json: Json,
) : BackupFileRepository {

    private val fileSystem: FileSystem = FileSystem.SYSTEM

    /** 备份根目录：沙箱 `filesDir/backups`（iOS 是 Documents/backups，Desktop 是 ~/.hmp/backups）。 */
    private val backupDir: Path by lazy {
        val dir = (OhosAppPaths.require() + "/backups").toPath()
        if (!fileSystem.exists(dir)) fileSystem.createDirectories(dir)
        dir
    }

    /**
     * 只认备份目录**直属**的文件（D7-05）。判断交给三端共用的 [BackupPathPolicy]；
     * 这里只有字符串折叠（与 iOS 同款：ohos 无 `canonicalPath` 等价物）—— 符号链接能
     * 绕过这一层，残余记在 D7.md，不假装做到了。
     */
    private fun ownedPath(filePath: String): String? {
        val normalized = BackupPathPolicy.normalize(filePath)
        return if (BackupPathPolicy.isDirectChildOf(normalized, backupDir.toString())) normalized else null
    }

    /**
     * `yyyyMMdd-HHmmss`（本地时区，与 Desktop `LocalDateTime.now()` / iOS `NSDateFormatter` 同口径）。
     *
     * OpenHarmony 沙箱可能没有 TZ 数据库（`localtime_r` 静默回退 UTC，见 `DateFormats.ohos.kt`
     * 的 Phase 3 注记）—— 备份文件名上差几小时可接受；**数据口径**的时间函数不在此实现。
     * K/N native 无 `String.format`，用 `padStart` 补零。
     */
    private fun timestamp(): String = memScoped {
        val t = alloc<time_tVar>()
        t.value = time(null)
        val tmv = alloc<tm>()
        localtime_r(t.ptr, tmv.ptr)
        // alloc<T>() 返回 T 本体（非 CPointer）—— struct 字段直访，无 .pointed
        val year = (tmv.tm_year + 1900).toString().padStart(4, '0')
        val month = (tmv.tm_mon + 1).toString().padStart(2, '0')
        val day = tmv.tm_mday.toString().padStart(2, '0')
        val hour = tmv.tm_hour.toString().padStart(2, '0')
        val minute = tmv.tm_min.toString().padStart(2, '0')
        val second = tmv.tm_sec.toString().padStart(2, '0')
        "$year$month$day-$hour$minute$second"
    }

    /** 同秒内多次导入不覆盖前一份：`-2`、`-3`… 取第一个空位（与 Desktop 同款）。 */
    private fun freeImportedFile(): Path {
        val base = "${BackupFileRepository.IMPORTED_PREFIX}-${timestamp()}"
        var candidate = backupDir / "$base.json"
        var n = 2
        while (fileSystem.exists(candidate)) {
            candidate = backupDir / "$base-$n.json"
            n++
        }
        return candidate
    }

    // `Dispatchers.IO` 在 K/N 上 internal（见 iOS 版注释），Default 是唯一现成的后台池。
    override suspend fun saveBackup(snapshot: UserBackupSnapshot, filePrefix: String): Result<String> = withContext(Dispatchers.Default) {
        try {
            val filename = "$filePrefix-v${snapshot.version}-${timestamp()}.json"
            val filePath = backupDir / filename

            val jsonString = json.encodeToString(UserBackupSnapshot.serializer(), snapshot)
            fileSystem.write(filePath) { writeUtf8(jsonString) }
            Result.success(filePath.toString())
        } catch (e: Exception) {
            HmpLog.e(LogTag.DataBackup, e) { "💾 ohos: failed to save backup" }
            Result.failure(e)
        }
    }

    override suspend fun loadBackup(filePath: String): Result<UserBackupSnapshot> = withContext(Dispatchers.Default) {
        try {
            val owned = ownedPath(filePath) ?: return@withContext Result.failure(
                IllegalArgumentException("拒绝读取备份目录之外的文件：$filePath"),
            )
            if (!fileSystem.exists(owned.toPath())) {
                return@withContext Result.failure(Exception("Backup file not found"))
            }
            val jsonString = fileSystem.read(owned.toPath()) { readUtf8() }
            val snapshot = json.decodeFromString(UserBackupSnapshot.serializer(), jsonString)
            Result.success(snapshot)
        } catch (e: Exception) {
            HmpLog.e(LogTag.DataBackup, e) { "💾 ohos: failed to load backup" }
            Result.failure(e)
        }
    }

    override suspend fun getBackups(): Result<List<String>> = withContext(Dispatchers.Default) {
        try {
            val files = fileSystem.listOrNull(backupDir)
                ?.filter { BackupFileRepository.isBackupFileName(it.name) }
                ?.sortedByDescending { fileSystem.metadataOrNull(it)?.lastModifiedAtMillis ?: 0L }
                ?.map { it.toString() }
                ?: emptyList()
            Result.success(files)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteBackup(filePath: String): Result<Unit> = withContext(Dispatchers.Default) {
        try {
            val owned = ownedPath(filePath) ?: return@withContext Result.failure(
                IllegalArgumentException("拒绝删除备份目录之外的文件：$filePath"),
            )
            if (!fileSystem.exists(owned.toPath())) {
                return@withContext Result.failure(Exception("File not found"))
            }
            fileSystem.delete(owned.toPath())
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * ohos 版导入的入参语义：`documentViewPicker`（copy 模式）选完文件后拷进沙箱缓存目录的路径
     * （Phase 3 接 FilePicker 时保证），复制进备份目录后才可被读取 —— 与 iOS 的
     * `UIDocumentPicker(asCopy: true)` 同构。幂等：已在备份目录内的路径直接原样返回。
     */
    override suspend fun importExternalFile(filePath: String): Result<String> = withContext(Dispatchers.Default) {
        try {
            // 幂等：列表里点"恢复"传进来的就是目录内路径，不该再复制一份。
            ownedPath(filePath)?.let { return@withContext Result.success(it) }

            val source = BackupPathPolicy.normalize(filePath).toPath()
            if (!fileSystem.exists(source)) {
                return@withContext Result.failure(Exception("Backup file not found: $filePath"))
            }
            val target = freeImportedFile()
            // okio FileSystem 无 copy API —— read + write 全量复制（备份 JSON 都是小文件）
            fileSystem.write(target) { writeAll(fileSystem.source(source)) }
            Result.success(target.toString())
        } catch (e: Exception) {
            HmpLog.e(LogTag.DataBackup, e) { "💾 ohos: failed to import backup" }
            Result.failure(e)
        }
    }
}
