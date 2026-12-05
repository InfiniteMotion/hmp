package com.hmp

import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity

/**
 * Phase 1 桩：沿用 Kermit（`kermit-ohosarm64` 有 ohos 变体）。
 *
 * Phase 3 待办：鸿蒙的日志落点应改为 hilog（`@ohos.hilog` 经 N-API 桥），
 * Kermit 只作为格式化与分级门面。参考 docs/harmonyos/plan.md §5.4。
 */
actual fun platformLog(severity: Int, tag: String, message: String) {
    val s = severityFromInt(severity)
    when {
        s >= Severity.Error -> Logger.e(null, tag) { message }
        s >= Severity.Warn -> Logger.w(null, tag) { message }
        s >= Severity.Info -> Logger.i(null, tag) { message }
        else -> Logger.d(null, tag) { message }
    }
}
