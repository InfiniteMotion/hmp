package hmp.native

import com.hmp.data.database.AppDatabase
import com.hmp.data.database.OhosAppPaths
import com.hmp.di.initKoinOhos
import com.hmp.domain.music.MusicRepository
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * P3-5 曲库扫描入口：ArkTS 侧把文件拷进沙箱后调用，走与三端同源的
 * [MusicRepository.loadMusicFromDevice]（POSIX 扫描 → tag-parser → 封面落盘 →
 * 按 id upsert 三表，单事务），不另写一套扫描逻辑。
 *
 * 统计口径与 P3-4 `hmpScanSelfTest` 一致：数据库曲目数（[AppDatabase.musicDao] 的
 * `getMusicCount`）扫描前后差值 = 新增；发现数由 ArkTS 侧 picker 选中数给出，
 * 两侧拼起来才是完整的「发现 / 新增 / 跳过」—— `loadMusicFromDevice()` 只返回
 * `Result<Unit>`，Kotlin 侧拿不到「扫到几个文件」，不改 commonMain 契约（硬约束）。
 *
 * 判据还要「带标签入库」：扫描后逐条读回路径落在 `filesDir/music/` 的曲目，
 * 输出 title/artist/duration/bitRate/format/cover 摘要（最多 3 条），
 * 让真实音乐端到端不只是一句 count 变化。
 *
 * 依赖 `hmpStart` 已跑（Koin + filesDir）。失败返回文本而不抛：N-API 桥只认字符串。
 */
@OptIn(ExperimentalNativeApi::class)
@CName("hmpScanLibrary")
fun hmpScanLibrary(): String {
    return try {
        val koin = initKoinOhos()
        runBlocking {
            val db = koin.get<AppDatabase>()
            val musicDao = db.musicDao()
            val extraDao = db.musicExtraDao()
            val before = musicDao.getMusicCount().first()

            val scan = koin.get<MusicRepository>().loadMusicFromDevice()
            check(scan.isSuccess) { "loadMusicFromDevice failed: ${scan.exceptionOrNull()?.message}" }

            val after = musicDao.getMusicCount().first()
            val musicDir = "${OhosAppPaths.require()}/music/"
            val imported = StringBuilder()
            var importedCount = 0
            for (id in musicDao.getAllActiveIds()) {
                val m = musicDao.getMusicById(id).first() ?: continue
                if (!m.path.startsWith(musicDir)) continue
                importedCount++
                if (importedCount > 3) continue
                val e = extraDao.getExtraById(id)
                imported.append(
                    "[t=${m.title}|a=${m.artist}|d=${m.duration}|br=${e?.bitRate}|" +
                        "sr=${e?.sampleRate}|fmt=${e?.format}|cover=${m.albumArtUri.isNotEmpty()}] ",
                )
            }

            "SCAN-OK: library=$after added=${after - before} (before=$before) " +
                "importedPath=$importedCount tags=${if (imported.isEmpty()) "none" else imported.toString()}"
        }
    } catch (t: Throwable) {
        "SCAN-FAIL[${t::class.simpleName}]: ${t.message ?: t::class.simpleName}"
    }
}
