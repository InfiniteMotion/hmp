package com.hmp.domain.agent.runtime.i18n

/**
 * Phase 1 桩：返回安全默认值。
 *
 * Phase 3 实现要点：走 `@ohos.i18n` 取系统语言（经 N-API 桥），
 * 按 `zh*` → [Lang.ZH]、其余 → [Lang.EN] 归一，与 iOS 的 `NSLocale.preferredLanguages` 同口径。
 */
actual fun detectSystemLang(): Lang = Lang.EN
