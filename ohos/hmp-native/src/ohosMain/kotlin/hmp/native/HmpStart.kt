package hmp.native

import com.hmp.data.database.AppDatabase
import com.hmp.data.database.OhosAppPaths
import com.hmp.di.initKoinOhos
import com.hmp.domain.backup.BackupFileRepository
import com.hmp.domain.music.MusicRepository
import com.hmp.domain.playlist.PlaylistRepository
import com.hmp.domain.setting.SettingsRepository
import com.hmp.platform.OhosPlatformContext
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Phase 2 DI 入口：ArkTS 侧启动时先调它，再做别的。
 *
 * 四步冒烟（返回字符串给 ArkTS 展示，失败也返回文本而不是抛 —— N-API 桥只认字符串）：
 * 1. 记录沙箱目录（后续 DataStore / 备份 / 应用库全靠它）
 * 2. Phase 3 P3-1：注入平台上下文（tzId / lang → [OhosPlatformContext]，
 *    含 `setenv("TZ", ...)` —— Kotlin 侧 `localtime_r` 与 SQLite `localtime`
 *    同源的开关）
 * 3. Koin 装配（sharedModule + ohosPlatformModule，幂等）
 * 4. 关键 bean 解析 + DataStore 读写回环（真写 `player_preferences.preferences_pb`，
 *    证明 okio ohos 变体在**运行期**可用 —— 编译通过不等于行为正确）
 *
 * `userName` 写入后立即恢复原值：不留测试脏数据。
 */
@OptIn(ExperimentalNativeApi::class)
@CName("hmpStart")
fun hmpStart(filesDir: String, tzId: String, lang: String): String {
    return try {
        OhosAppPaths.filesDir = filesDir
        OhosPlatformContext.inject(tzId, lang)
        val koin = initKoinOhos()

        runBlocking {
            val settings = koin.get<SettingsRepository>()
            val previous = settings.userName.first()
            settings.saveUserName("hmp-ohos")
            val roundTripped = settings.userName.first()
            check(roundTripped == "hmp-ohos") { "DataStore roundtrip failed: got '$roundTripped'" }
            settings.saveUserName(previous)
        }

        // 解析冒烟：AppDatabase factory（Guard + BundledSQLiteDriver）与三个平台仓库
        koin.get<AppDatabase>()
        koin.get<MusicRepository>()
        koin.get<PlaylistRepository>()
        koin.get<BackupFileRepository>()

        "DI OK: koin started, dataStore roundtrip OK, appDatabase + 3 repos resolved, tz=$tzId lang=$lang"
    } catch (t: Throwable) {
        "hmpStart failed: ${t.message ?: t::class.simpleName}"
    }
}
