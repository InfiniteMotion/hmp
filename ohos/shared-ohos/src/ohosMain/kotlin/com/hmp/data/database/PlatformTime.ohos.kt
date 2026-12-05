package com.hmp.data.database

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import platform.posix.gettimeofday
import platform.posix.timeval

/**
 * Unix epoch 毫秒（POSIX `gettimeofday`，无平台桥依赖）。
 *
 * 为什么现在就实现而不留桩：整个 DI 图都在调它 —— `MusicRepositoryBase.performMusicScan`
 * 的 `date` 回填、`PlaylistRepositoryImpl` 的 `createdAt/updatedAt`、Agent 的 T1 配额日界，
 * 桩会把这些全部变成启动期 `error(...)`。POSIX 实现零成本且无歧义。
 *
 * 教训（iOS 侧踩过）：必须是 **Unix epoch 毫秒**。iOS 曾误用
 * `timeIntervalSinceReferenceDate`（自 2001 起算），落库时间少约 31 年、
 * `strftime(..., 'unixepoch')` 永不命中、跨端备份后排序错乱 —— 见 `PlatformTime.ios.kt`。
 */
@OptIn(ExperimentalForeignApi::class)
actual fun currentTimeMillis(): Long = memScoped {
    val tv = alloc<timeval>()
    gettimeofday(tv.ptr, null)
    tv.tv_sec * 1000L + tv.tv_usec / 1000L
}
