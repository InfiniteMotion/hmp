package com.hearablemusic.player.ui.common.util

/**
 * HarmonyOS 不支持 Skia runtime shader。
 *
 * 实测：haze 的 RUNTIME_SHADER 调用 `org.jetbrains.skia.RuntimeEffect.makeForShader`
 * 返回 null（fusionrenderer 走 OH_Drawing，不带 SkSL 编译器），随后空指针调用崩溃：
 *   #00 pc 0x0  ← NULL call
 *   #02 org.jetbrains.skia.RuntimeEffect.Companion#makeForShader
 *   #03 dev.chrisbanes.haze.RUNTIME_SHADER$2.invoke
 *
 * 为 false 后 AppRoot 不创建 HazeState，各页既有的 `hazeState == null` 分支
 * 自动退化为不透明卡片底（HMPCard 观感）。
 */
actual val hazeBlurSupported: Boolean = false
