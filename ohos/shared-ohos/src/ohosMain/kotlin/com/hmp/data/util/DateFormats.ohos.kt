package com.hmp.data.util

/**
 * Phase 1 桩 —— DateFormats 的 10 个本地时区函数。
 *
 * Phase 3 实现要点（**10 个全部依赖本地时区**，错一个就是数据口径漂移）：
 *
 * - OpenHarmony 沙箱**无 `/usr/share/zoneinfo`**，默认会静默回退 UTC ——
 *   必须从 `@ohos.i18n` 取 IANA 时区 ID 并回退内置 TZDB（docs/harmonyos/plan.md §4.3）。
 * - D5-01 的教训：`localHourOfDay` 必须与 SQL 侧
 *   `strftime('%H', ..., 'localtime')` 取**同一值**，判据是 `HourBucketParityTest`。
 *   早期 Kotlin 侧用 `(epochMs / 3_600_000) % 24`（那是 UTC），UTC+8 上差 8 小时，
 *   「夜猫子」判定整段错位。
 * - D5-11：`localDayRange` 返回 null 时调用方**不要**退回 `strftime` ——
 *   那会把两套口径又并存一次；按「查不到」处理。
 * - `localDayOfWeekIso` 是 ISO（1=周一 … 7=周日）。Foundation 的 weekday 是 1=周日，
 *   ohos 侧同样要显式换算，别照抄。
 * - `localDayStartMs` / `localDateString` 用于跨零点归属：此前按 UTC 日界切，
 *   跨零点那一小时被算进相邻两天。
 */
actual fun todayDateString(): String = error("Phase 3: 本地时区日期待实现")

actual fun parseDateToMillis(date: String): Long? = error("Phase 3: 本地时区解析待实现")

actual fun currentHour(): Int = error("Phase 3: 本地时区小时待实现")

actual fun millisUntilNextLocalMidnight(): Long = error("Phase 3: 距下一个本地零点待实现")

actual fun formatMmddFromMillis(epochMs: Long): String = error("Phase 3: MM-dd 待实现")

actual fun localHourOfDay(epochMs: Long): Int = error("Phase 3: 必须与 SQL strftime localtime 同口径")

actual fun localDateString(epochMs: Long): String = error("Phase 3: yyyy-MM-dd 待实现")

actual fun localDayRange(date: String): Pair<Long, Long>? = error("Phase 3: 当日区间待实现")

actual fun localDayOfWeekIso(epochMs: Long): Int = error("Phase 3: ISO 星期序号待实现")

actual fun localDayStartMs(epochMs: Long): Long = error("Phase 3: 当日 00:00 待实现")
