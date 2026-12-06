package com.hmp

import co.touchlab.kermit.Severity
import kotlinx.cinterop.ExperimentalForeignApi
import platform.PerformanceAnalysisKit.HiLog.LOG_APP
import platform.PerformanceAnalysisKit.HiLog.LOG_DEBUG
import platform.PerformanceAnalysisKit.HiLog.LOG_ERROR
import platform.PerformanceAnalysisKit.HiLog.LOG_INFO
import platform.PerformanceAnalysisKit.HiLog.LOG_WARN
import platform.PerformanceAnalysisKit.HiLog.OH_LOG_PrintMsg

/**
 * P3-6：鸿蒙日志落点 = hilog（系统日志），Kermit 仍是 commonMain 的格式化门面。
 *
 * 用非变参的 `OH_LOG_PrintMsg`（since 18）而非 `OH_LOG_Print` —— 后者是 C 变参，
 * cinterop 映射不确定（P3-0 尖刺实证）。平台 klib 免 def：eazytec Konan 工具链
 * 自带 `platform.PerformanceAnalysisKit.HiLog`，直接 import 即可。
 *
 * severity 映射沿用 [severityFromInt] 的 0/1/2/3 契约，转成 hilog 的 LOG_* 常量。
 * domain 固定 0x3200（与 napi_init.cpp / ProbeHuks 同域，便于 `hilog -x | grep`）。
 */
@OptIn(ExperimentalForeignApi::class)
actual fun platformLog(severity: Int, tag: String, message: String) {
    val level = when (severityFromInt(severity)) {
        Severity.Error -> LOG_ERROR
        Severity.Warn -> LOG_WARN
        Severity.Info -> LOG_INFO
        else -> LOG_DEBUG
    }
    OH_LOG_PrintMsg(LOG_APP, level, 0x3200u, tag, message)
}
