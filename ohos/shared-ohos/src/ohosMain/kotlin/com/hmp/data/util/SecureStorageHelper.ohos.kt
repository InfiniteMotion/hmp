package com.hmp.data.util

/**
 * Phase 1 桩。
 *
 * Phase 3 实现要点：**用 HUKS（`@kit.ArkTS` 的 `@ohos.security.huks`），不要复制 iOS 的 XOR。**
 *
 * iOS 侧现状是已知安全债（TODO R10）：XOR 伪加密 + 明文密钥落在 `Documents/.keys`
 * （与密文同目录、一起进 iCloud 备份）+ 非 CSPRNG 的 `kotlin.random.Random`。
 * ohos 从零开始，直接做对：密钥进 HUKS，不落沙箱文件。
 *
 * ⚠ 另记一条 iOS 的坑：三端密文互不可解，跨端恢复被 `runCatching` 静默吞
 * （`SettingsRepositoryImpl.desktop.kt:239`）。ohos 接入时要确认这条路径的行为。
 */
actual object SecureStorageHelper {
    actual fun encrypt(plainText: String): String =
        error("Phase 3: HUKS 加密待实现")

    actual fun decrypt(encrypted: String): String =
        error("Phase 3: HUKS 解密待实现")
}
