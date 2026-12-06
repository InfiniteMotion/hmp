package com.hearablemusic.player.ui.common.util

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.posix.localtime_r
import platform.posix.time_tVar
import platform.posix.tm

/**
 * Phase 4：UI 侧 POSIX 时间助手。
 *
 * 不复用 shared-ohos 的 `ohosLocalFields`（`internal`，跨 module 不可见；为 UI 去改
 * Phase 3 已验证的代码不在本阶段范围）。这里直接用 musl `localtime_r`，
 * 与 DateFormats.ohos 同源（TZ 由 hmpStart 注入），只是各自持有一份 tm 字段快照。
 *
 * memScoped 纪律：tm / time_tVar 内存只在作用域内有效，字段**拷贝**成 Kotlin 值带出。
 */
internal data class UiTmFields(
    val year: Int,
    val month: Int, // 1..12
    val day: Int,
    val hour: Int,
    val minute: Int,
    val second: Int,
)

@OptIn(ExperimentalForeignApi::class)
internal fun uiLocalFields(epochSec: Long): UiTmFields = memScoped {
    val ref = alloc<time_tVar>()
    ref.value = epochSec
    val t = alloc<tm>()
    check(localtime_r(ref.ptr, t.ptr) != null) { "localtime_r failed: $epochSec" }
    UiTmFields(
        year = t.tm_year + 1900,
        month = t.tm_mon + 1,
        day = t.tm_mday,
        hour = t.tm_hour,
        minute = t.tm_min,
        second = t.tm_sec,
    )
}

/** Java SimpleDateFormat 常用 token → 值；未知 token 原样保留。 */
internal fun uiFormatFields(f: UiTmFields, pattern: String): String {
    val map = listOf(
        "yyyy" to f.year.toString().padStart(4, '0'),
        "MM" to f.month.toString().padStart(2, '0'),
        "dd" to f.day.toString().padStart(2, '0'),
        "HH" to f.hour.toString().padStart(2, '0'),
        "mm" to f.minute.toString().padStart(2, '0'),
        "ss" to f.second.toString().padStart(2, '0'),
    )
    var out = pattern
    for ((token, value) in map) out = out.replace(token, value)
    return out
}
