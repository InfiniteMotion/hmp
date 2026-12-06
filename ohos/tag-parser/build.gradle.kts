// P3-4 纯 Kotlin 音频标签解析器。
//
// 设计约束（docs/harmonyos/plan.md Phase 3 / 批准计划 D3）：
//  - 纯 Kotlin、零平台依赖 —— 文件读入在消费方（shared-ohos 的 ohosMain，POSIX fread）。
//  - host 单测：macosArm64() 在本机跑（`./gradlew :tag-parser:macosArm64Test`），
//    解析器单测不依赖模拟器。
//  - ohosArm64/ohosX64：给 shared-ohos 消费的 klib（MusicTagParser.ohos 按扩展名分发）。
//  - 不进主构建：主构建 settings.gradle.kts 一行不动（双构建硬约束）。
//
// 测试放 macosArm64Test 源集而不是 commonTest：commonTest 会给 ohosArm64/ohosX64
// 也解析 kotlin("test") 依赖，而 fork 是否发布 kotlin-test 的 ohos 变体未验证 ——
// 收窄到 host target 后这条路不存在。

plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    macosArm64()
    ohosArm64()
    ohosX64()

    sourceSets {
        val macosArm64Test by getting {
            dependencies {
                implementation(kotlin("test"))
            }
        }
    }
}
