package com.hmp.platform

import kotlinx.cinterop.ExperimentalForeignApi
import platform.posix.setenv
import platform.posix.tzset
import kotlin.concurrent.Volatile

/**
 * ohos 平台上下文的唯一入口：启动注入的时区 ID 与系统语言。
 *
 * 与 [com.hmp.data.database.OhosAppPaths] 同模式：ohos 沙箱没有可猜的
 * 「系统默认值」—— 时区与语言都由 ArkTS 侧（`i18n.getTimeZone().getID()` /
 * `i18n.getSystemLanguage()`）经 N-API 桥传入，Kotlin 侧只持有点名值。
 *
 * **TZ 同源（本阶段技术核心，D1）**：注入时同步 `setenv("TZ", ...)`。
 * P3-0 探针已验证 musl 读 `/etc/zoneinfo/tzdata`，IANA ID（如
 * `Asia/Shanghai`）直接可用 —— Kotlin 侧 `localtime_r` 与 bundled SQLite
 * `localtime` 逐值同源（D5-01 HourBucketParity 判据），**无需打包 tzdata**。
 *
 * 消费者（P3-2 填充）：`DateFormats.ohos` / `WallClock.ohos` / `Lang.ohos`。
 * 未注入就取值会 `error()` —— fail fast，宁可显式失败不静默 UTC 漂移。
 */
object OhosPlatformContext {
    /** IANA 时区 ID（ArkTS `i18n.getTimeZone().getID()`，如 `Asia/Shanghai`）。 */
    @Volatile
    private var tzId: String? = null

    /** 系统语言 tag（ArkTS `i18n.getSystemLanguage()`，如 `zh-CN`）。 */
    @Volatile
    private var lang: String? = null

    /**
     * 启动注入（`hmpStart` 调，幂等）。TZ 必须先于任何日期计算注入 ——
     * musl 每次 `localtime_r` 都会重读 `TZ` 并在变化时重解析，晚注入也能
     * 纠偏，但已算出的值不回溯。
     */
    @OptIn(ExperimentalForeignApi::class)
    fun inject(tzId: String, lang: String) {
        this.tzId = tzId
        this.lang = lang
        if (tzId.isNotEmpty()) {
            setenv("TZ", tzId, 1)
            // 显式刷新 musl 时区状态（localtime_r 也会惰性重读，这里消除首读时序疑虑）
            tzset()
        }
    }

    /** 未注入（`hmpStart` 没跑）即 fail fast。 */
    fun requireTzId(): String = checkNotNull(tzId) {
        "ohos 时区未注入 —— 必须由应用层（ArkTS i18n.getTimeZone()）经 N-API 桥传入"
    }

    fun requireLang(): String = checkNotNull(lang) {
        "ohos 系统语言未注入 —— 必须由应用层（ArkTS i18n.getSystemLanguage()）经 N-API 桥传入"
    }
}
