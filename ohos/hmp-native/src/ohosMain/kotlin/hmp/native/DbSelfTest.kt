package hmp.native

import com.hmp.data.database.OhosAppPaths
import com.hmp.data.database.Playlist
import com.hmp.data.database.getDatabaseBuilder
import com.hmp.data.database.getRoomDatabase
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import platform.posix.remove

/**
 * Phase 2 数据层自测 —— 验证方案 ⑤' 在**运行期**真的可用。
 *
 * 编译通过不等于行为正确，所以这里端到端跑一遍 Room 的关键语义：
 *   1. 建库 —— 18 张表 + 17 索引由 `AppDatabase_Impl` 的 `RoomOpenDelegate` 创建
 *   2. `@Insert` + `autoGenerate` 主键回填（`insertAndReturnId` 走 `last_insert_rowid()`）
 *   3. `@Query` 结果映射（含可空字段、`Boolean` / `Int` / `Long` 转换）
 *   4. **Flow invalidation** —— `TriggerBasedInvalidationTracker` 用 SQL trigger + 临时表，
 *      写入后应触发第二次发射。这是 plan.md §7 原本最担心的一项。
 *
 * 失败不抛异常而是把原因拼进返回串 —— N-API 侧只拿到字符串，便于直接看日志。
 */
@OptIn(ExperimentalNativeApi::class)
@CName("hmpDbSelfTest")
fun hmpDbSelfTest(dbDir: String): String {
    val log = StringBuilder()
    return try {
        runBlocking {
            OhosAppPaths.filesDir = dbDir
            // 独立自测库 + 先删旧文件（含 WAL/SHM）：`hdc install -r` 保留应用数据，
            // 用无参 getDatabaseBuilder() 会开应用真库 music_database.db，
            // 既有污染应用库的问题，也有跨装机残留导致断言错乱的问题（insert1=3 即此因）
            val dbPath = "$dbDir/db_selftest.db"
            remove(dbPath)
            remove("$dbPath-wal")
            remove("$dbPath-shm")
            val db = getRoomDatabase(getDatabaseBuilder(dbPath))
            log.append("open=ok; ")

            val dao = db.playlistDao()

            // 1. 插入 —— 验证 autoGenerate 主键回填
            val id1 = dao.insert(Playlist(name = "smoke-a", createdAt = 100L, updatedAt = 100L))
            log.append("insert1=$id1; ")
            if (id1 <= 0L) error("autoGenerate 主键未回填（id=$id1）")

            // 2. 查询 —— 验证类型映射与可空字段
            val got = dao.getPlaylistByName("smoke-a")
                ?: error("按名查不到刚插入的行")
            if (got.id != id1) error("主键不一致：${got.id} != $id1")
            if (got.createdAt != 100L) error("Long 映射错：${got.createdAt}")
            if (got.isPinned) error("Boolean 默认值错：isPinned 应为 false")
            if (got.coverUri != null) error("可空字段应为 null，实际 ${got.coverUri}")
            log.append("query=ok(id=${got.id},pinned=${got.isPinned},cover=${got.coverUri}); ")

            // 3. Flow 初始发射
            val initial = dao.getAllPlaylistsFlow().first()
            log.append("flow0=${initial.size}; ")
            if (initial.size != 1) error("Flow 初始发射应有 1 行，实际 ${initial.size}")

            // 4. Flow invalidation —— 写入应触发第二次发射
            val sizes = mutableListOf<Int>()
            val collector = launch {
                dao.getAllPlaylistsFlow().take(2).collect { sizes.add(it.size) }
            }
            // 让 collect 先启动并完成初始发射
            delay(200)
            dao.insert(Playlist(name = "smoke-b", createdAt = 200L, updatedAt = 200L))
            collector.join()
            log.append("flowSizes=$sizes; ")
            if (sizes.size < 2) error("Flow 未因写入重新发射（trigger invalidation 失效）：$sizes")
            if (sizes.last() != 2) error("第二次发射应有 2 行，实际 ${sizes.last()}")

            // 5. UPDATE 语义
            dao.renamePlaylist(id1, "smoke-a-renamed", 300L)
            val renamed = dao.getPlaylistById(id1)
            if (renamed?.name != "smoke-a-renamed") error("UPDATE 未生效：${renamed?.name}")
            log.append("update=ok; ")

            db.close()
            log.append("ALL-OK")
            // 显式 toString()：`log.append(...)` 返回 StringBuilder，
            // 不写会推成 CharSequence，与函数返回类型 String 不符。
            log.toString()
        }
    } catch (e: Throwable) {
        "$log FAIL[${e::class.simpleName}]: ${e.message}"
    }
}
