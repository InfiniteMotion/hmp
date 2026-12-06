package com.hmp.domain.agent.runtime.i18n

import com.hmp.platform.OhosPlatformContext

/**
 * Lang 的 ohos actual（P3-2）—— 系统语言经启动注入（hmpStart），holder 取值。
 *
 * 归一规则与三端同口径（iOS `NSLocale.preferredLanguages` / Android & Desktop
 * `Locale.getDefault().language`）：`zh*` → [Lang.ZH]、其余 → [Lang.EN]。
 * ArkTS 侧 `i18n.getSystemLanguage()` 给的是 BCP-47 tag（如 `zh-Hans`、`en-US`）。
 */
actual fun detectSystemLang(): Lang {
    val lang = OhosPlatformContext.requireLang().lowercase()
    return if (lang.startsWith("zh")) Lang.ZH else Lang.EN
}
