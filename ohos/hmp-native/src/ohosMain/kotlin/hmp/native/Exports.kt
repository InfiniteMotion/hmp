package hmp.native

import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName

/**
 * Phase 1 第 5 项的最小导出面 —— 只为证明
 * `Kotlin/Native .so → dlopen → N-API → ArkTS` 这条链路能跑通。
 *
 * Phase 2 起这里会换成真实的入口（挂载 shared-ui 的 Compose 页面）。
 *
 * ⚠ 导出符号名必须与 `src/ohosArm64Main/linker/shared-library.map` 的 `global:` 列表
 * 一致，否则 version-script 会把它隐藏掉，dlsym 拿不到。
 */
@OptIn(ExperimentalNativeApi::class)
@CName("hmpHello")
fun hmpHello(): String = "Hello from Kotlin/Native on ohosArm64"
