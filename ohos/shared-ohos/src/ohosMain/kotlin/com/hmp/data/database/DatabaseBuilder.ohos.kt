package com.hmp.data.database

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

/**
 * ohos 的数据库路径来源。
 *
 * ⚠ 与 iOS / Android / Desktop 的关键差异：**ohos 沙箱没有"默认目录"可猜**。
 * iOS 用 `NSDocumentDirectory`、Android 用 `context.filesDir`、Desktop 用用户目录，
 * 都是平台 API 直接给；而 ohos 的应用沙箱路径必须由 ArkTS 侧（`context.filesDir`）
 * 经 N-API 桥传进来 —— 不能在 Kotlin 侧假设 POSIX 约定在沙箱里成立。
 *
 * Phase 3 接桥时由 `hmp-native` 的导出函数设置；未设置就明确报错，不静默回退。
 */
object OhosDatabasePath {
    // K/N 上 `@Volatile` 需显式 kotlin.concurrent.Volatile（HMP 自己的
    // com.hmp.platform.Volatile 是 JVM 语义的空注解，这里要的是真可见性保证）。
    @kotlin.concurrent.Volatile
    var directory: String? = null

    fun require(): String = requireNotNull(directory) {
        "ohos 数据库目录未设置 —— 必须由应用层（ArkTS context.filesDir）经 N-API 桥传入"
    }
}

/** 与三端同名的路径函数（各端 `hmpDatabasePath()` 都在自己的 DatabaseBuilder.*.kt 里）。 */
fun hmpDatabasePath(): String = OhosDatabasePath.require() + "/music_database.db"

/**
 * 与 iOS / Android / Desktop 同构。
 *
 * 降级守卫（`AppDatabaseGuard.enforce`）保留：ohos 虽是首版无存量库，但守卫的语义是
 * 「库比代码新就分流到提示页」，未来 ohos 升级 schema 后同样需要 —— 不因为首版就省掉。
 */
fun getDatabaseBuilder(): RoomDatabase.Builder<AppDatabase> {
    val dbFilePath = hmpDatabasePath()
    AppDatabaseGuard.enforce(dbFilePath)
    return Room.databaseBuilder<AppDatabase>(
        name = dbFilePath,
    )
}

/**
 * 与三端**逐行一致**（`DatabaseBuilder.{android,desktop,ios}.kt` 同）。
 *
 * `addMigrations(*ALL_MIGRATIONS)` 在 ohos 不会被触发（首版无存量库，`user_version` 直接是 11），
 * 但保留它与三端对齐，且不写 `fallbackToDestructiveMigration` —— 理由见三端同处注释：
 * 宁可打不开也不静默清库。
 */
actual fun getRoomDatabase(builder: RoomDatabase.Builder<AppDatabase>): AppDatabase = builder
    .addMigrations(*AppDatabase.ALL_MIGRATIONS)
    .setDriver(BundledSQLiteDriver())
    .setQueryCoroutineContext(Dispatchers.Default)
    .build()
