package com.hmp.data.util

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.posix.localtime_r
import platform.posix.mktime
import platform.posix.time
import platform.posix.time_tVar
import platform.posix.tm

/**
 * ohos 侧 POSIX 时间助手（P3-2）—— DateFormats / WallClock / 平台自测共用。
 *
 * 时区来源是**进程环境变量 TZ**（musl `localtime_r` 读它；P3-0 尖刺已验证
 * app 可读 `/etc/zoneinfo/tzdata`，IANA ID 直接可用）—— 与 bundled SQLite
 * `localtime` 同源，D5-01 HourBucketParity 判据因此成立。TZ 由
 * `OhosPlatformContext.inject`（hmpStart）注入，**不引入 kotlinx-datetime**。
 *
 * ⚠ memScoped 纪律：`tm` / `time_tVar` 的内存只在作用域内有效，本文件所有
 * 助手都在作用域内完成读取、把字段**拷贝**成 Kotlin 值再带出。
 */

/** 从 `localtime_r` 拷出的本地时间字段（出口安全的纯 Kotlin 快照）。 */
internal class OhosLocalFields(
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Int,
    val minute: Int,
    val second: Int,
    /** `tm_wday` 原样：0=周日 … 6=周六（ISO 换算在调用方做）。 */
    val wday: Int,
    val isdst: Int,
)

/** 当前 epoch 秒（`time(null)`，秒精度；毫秒精度走 `currentTimeMillis`）。 */
@OptIn(ExperimentalForeignApi::class)
internal fun ohosNowEpochSec(): Long = time(null)

/** epoch 秒 → 本地时间字段（`localtime_r`）。 */
@OptIn(ExperimentalForeignApi::class)
internal fun ohosLocalFields(epochSec: Long): OhosLocalFields = memScoped {
    val epochRef = alloc<time_tVar>()
    epochRef.value = epochSec
    val t = alloc<tm>()
    check(localtime_r(epochRef.ptr, t.ptr) != null) { "localtime_r 失败: epochSec=$epochSec" }
    OhosLocalFields(
        year = t.tm_year + 1900,
        month = t.tm_mon + 1,
        day = t.tm_mday,
        hour = t.tm_hour,
        minute = t.tm_min,
        second = t.tm_sec,
        wday = t.tm_wday,
        isdst = t.tm_isdst,
    )
}

/**
 * 本地日历字段 → epoch 秒（`mktime`）。`isdst = -1` 交给 musl 判定 DST，
 * 与 desktop `atStartOfDay(zone)` 的 DST 处理同口径；`mktime` 自带字段
 * 归一化 —— `day + 1` 溢出月尾会自动进位到次月（"次日本地 00:00" 常用）。
 */
@OptIn(ExperimentalForeignApi::class)
internal fun ohosLocalMktime(
    year: Int,
    month: Int,
    day: Int,
    hour: Int = 0,
    minute: Int = 0,
    second: Int = 0,
): Long = memScoped {
    val t = alloc<tm>()
    t.tm_year = year - 1900
    t.tm_mon = month - 1
    t.tm_mday = day
    t.tm_hour = hour
    t.tm_min = minute
    t.tm_sec = second
    t.tm_isdst = -1
    mktime(t.ptr)
}

/** 两位补零。 */
internal fun ohosPad2(n: Int): String = if (n < 10) "0$n" else n.toString()

/** yyyy-MM-dd（`listeningDuration.date` 存储格式）。年份按 desktop `yyyy` 口径补足 4 位。 */
internal fun ohosDateString(f: OhosLocalFields): String =
    "${f.year.toString().padStart(4, '0')}-${ohosPad2(f.month)}-${ohosPad2(f.day)}"

/** `tm_wday`（0=周日…6=周六）→ ISO 星期序号（1=周一…7=周日）。 */
internal fun ohosIsoWeekday(wday: Int): Int = if (wday == 0) 7 else wday

/**
 * 严格解析 `yyyy-MM-dd`（对齐 desktop `LocalDate.parse` + `ofPattern` 的严格性）：
 * 长度 10、第 5/8 位是 `-`、全数字、月日范围合法（含闰年）。失败返回 null。
 */
internal fun ohosParseYmd(date: String): Triple<Int, Int, Int>? {
    if (date.length != 10 || date[4] != '-' || date[7] != '-') return null
    val y = ohosDigits(date, 0, 4) ?: return null
    val m = ohosDigits(date, 5, 7) ?: return null
    val d = ohosDigits(date, 8, 10) ?: return null
    if (m !in 1..12) return null
    if (d !in 1..ohosDaysInMonth(y, m)) return null
    return Triple(y, m, d)
}

private fun ohosDigits(s: String, from: Int, until: Int): Int? {
    var v = 0
    for (i in from until until) {
        val c = s[i]
        if (c < '0' || c > '9') return null
        v = v * 10 + (c - '0')
    }
    return v
}

private fun ohosDaysInMonth(year: Int, month: Int): Int = when (month) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if (ohosIsLeapYear(year)) 29 else 28
    else -> 31
}

private fun ohosIsLeapYear(year: Int): Boolean = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
