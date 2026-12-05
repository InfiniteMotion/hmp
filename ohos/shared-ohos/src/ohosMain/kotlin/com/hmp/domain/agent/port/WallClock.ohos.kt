package com.hmp.domain.agent.port

/**
 * Phase 1 桩。
 *
 * Phase 3 实现要点：
 * - `hourOfDay` 必须是**本地时区**小时（0-23）。D5-01 的教训：SQL 侧
 *   `strftime('%H', ..., 'localtime')` 与 Kotlin 侧 UTC 取值曾差一个时区偏移，
 *   判据是 `HourBucketParityTest` 要求两侧取同一值。
 * - `dayOfWeek` 是 ISO（1=周一 … 7=周日）。Foundation 的 weekday 是 1=周日，
 *   ohos 侧同样要显式换算，别照抄。
 * - OpenHarmony 沙箱**无 `/usr/share/zoneinfo`**，时区须从 `@ohos.i18n` 取 IANA ID
 *   并回退内置 TZDB（见 docs/harmonyos/plan.md §4.3）。
 */
actual fun currentLocalMoment(): LocalMoment = LocalMoment(
    hourOfDay = 0,
    dayOfWeek = 1,
)
