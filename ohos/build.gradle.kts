// HMP 鸿蒙构建根脚本
//
// 关键：KMP 插件必须在根脚本用 `apply false` 声明一次，子项目再各自 apply。
// 否则每个 sibling 子项目各自加载插件，会让 KotlinNativeBundleBuildService
// 落在不同 classloader，报：
//
//   Cannot set the value of task ':shared-ohos:compileKotlinOhosArm64' property
//   'kotlinNativeBundleBuildService' ... using a provider of type ...
//   loaded with InstrumentingVisitableURLClassLoader(... project-room-api-stub(export))
//   This can be caused by a plugin being applied to two sibling projects and then
//   using a shared build service.
//
// （上面是报错原文；触发它的 :room-api-stub 已于 2026-12-05 删除，被 :room-runtime-ohos 取代，
//   但「根脚本 apply false」这条约束对剩下的 sibling 项目依然成立。）
//
// 主构建的根 build.gradle.kts 同理 —— 本文件与它完全独立（双构建硬约束）。

plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
