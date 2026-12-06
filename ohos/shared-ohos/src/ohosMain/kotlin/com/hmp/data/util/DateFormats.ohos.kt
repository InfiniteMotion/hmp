package com.hmp.data.util

import com.hmp.data.database.currentTimeMillis
import com.hmp.platform.OhosPlatformContext

/**
 * DateFormats 的 ohos actual —— POSIX 实现（P3-2，10 函数全依赖本地时区）。
 *
 * 时区口径（P3-0 尖刺结论 + D1 设计）：`localtime_r` / `mktime` 读进程
 * `TZ`（`OhosPlatformContext.inject` 注入的 IANA ID），与 bundled SQLite
 * `localtime` **同一 musl、同一 TZ** —— D5-01 HourBucketParity 判据成立，
 * `localHourOfDay` 与 SQL `strftime('%H', ..., 'localtime')` 逐值同源。
 * 不引入 kotlinx-datetime（消除 stdlib 版本风险，四端各一口：Desktop 用
 * java.time、iOS 用 Foundation、ohos 用 POSIX）。
 *
 * 契约要点（桩注释继承）：
 * - TZ 未注入（hmpStart 没跑）即 fail fast —— 宁可显式失败不静默 UTC 漂移。
 * - [localDayRange] 返回 null 时调用方**不要**退回 `strftime`（D5-11）。
 * - [localDayOfWeekIso] 是 ISO（1=周一…7=周日），`tm_wday` 是 0=周日，已换算。
 * - 跨零点归属（[localDayStartMs] / [localDateString]）此前按 UTC 日界切的
 *   教训不再重演。
 */

/** TZ 注入门（hmpStart 已跑才有值；requireTzId 自带 fail-fast 报错）。 */
private fun tzInjected() {
    OhosPlatformContext.requireTzId()
}

actual fun todayDateString(): String {
    tzInjected()
    return ohosDateString(ohosLocalFields(ohosNowEpochSec()))
}

actual fun parseDateToMillis(date: String): Long? {
    tzInjected()
    val (y, m, d) = ohosParseYmd(date) ?: return null
    val sec = ohosLocalMktime(y, m, d)
    // -1 = mktime 失败；本域数据（听歌日期/播放历史）都在 1970 后，负值视为非法
    if (sec < 0) return null
    return sec * 1000L
}

actual fun currentHour(): Int {
    tzInjected()
    return ohosLocalFields(ohosNowEpochSec()).hour
}

actual fun millisUntilNextLocalMidnight(): Long {
    tzInjected()
    val nowMs = currentTimeMillis()
    val f = ohosLocalFields(nowMs / 1000)
    // 次日本地 00:00：mktime 归一化 day+1 溢出进位，DST 由 isdst=-1 判定（同 desktop plusDays(1)）
    val nextMidnightMs = ohosLocalMktime(f.year, f.month, f.day + 1) * 1000L
    return nextMidnightMs - nowMs
}

actual fun formatMmddFromMillis(epochMs: Long): String {
    tzInjected()
    val f = ohosLocalFields(epochMs / 1000)
    return "${ohosPad2(f.month)}-${ohosPad2(f.day)}"
}

actual fun localHourOfDay(epochMs: Long): Int {
    tzInjected()
    return ohosLocalFields(epochMs / 1000).hour
}

actual fun localDateString(epochMs: Long): String {
    tzInjected()
    return ohosDateString(ohosLocalFields(epochMs / 1000))
}

actual fun localDayRange(date: String): Pair<Long, Long>? {
    tzInjected()
    val (y, m, d) = ohosParseYmd(date) ?: return null
    val startSec = ohosLocalMktime(y, m, d)
    val endSec = ohosLocalMktime(y, m, d + 1)
    if (startSec < 0 || endSec <= startSec) return null
    return startSec * 1000L to endSec * 1000L
}

actual fun localDayOfWeekIso(epochMs: Long): Int {
    tzInjected()
    return ohosIsoWeekday(ohosLocalFields(epochMs / 1000).wday)
}

actual fun localDayStartMs(epochMs: Long): Long {
    tzInjected()
    val f = ohosLocalFields(epochMs / 1000)
    val sec = ohosLocalMktime(f.year, f.month, f.day)
    check(sec >= 0) { "mktime 失败: $f" }
    return sec * 1000L
}
