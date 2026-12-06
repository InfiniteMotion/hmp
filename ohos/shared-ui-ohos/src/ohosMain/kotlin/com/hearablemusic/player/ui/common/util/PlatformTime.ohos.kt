package com.hearablemusic.player.ui.common.util

import com.hmp.data.database.currentTimeMillis

/**
 * Phase 4 actual：POSIX 口径（TZ 由 hmpStart 注入，与 DateFormats.ohos / WallClock.ohos 同源）。
 * 详见 [uiLocalFields] 注释：不复用 shared-ohos 的 internal 助手，避免跨 module 可见性问题。
 */
actual fun epochMillisToYearMonth(epochMillis: Long): Pair<Int, Int> {
    val f = uiLocalFields(epochMillis / 1000)
    return f.year to f.month
}

actual fun nowEpochMillis(): Long = currentTimeMillis()

actual fun formatEpochMillis(epochMillis: Long, pattern: String): String =
    uiFormatFields(uiLocalFields(epochMillis / 1000), pattern)
