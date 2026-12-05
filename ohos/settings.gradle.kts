// HMP 鸿蒙（OpenHarmony）独立构建根 —— B 线工具链
//
// 约束（见 docs/harmonyos/plan.md §3）：
//   1. 双构建：本文件与主构建 settings.gradle.kts 完全独立，主构建一行不动。
//   2. eazytec 私仓必须置最前 —— 顺序错了会静默回落官方 Kotlin，
//      表现为 `Could not find method ohosArm64()`。
//   3. 禁止在主构建的 shared / shared-ui 里加 ohosArm64()。

pluginManagement {
    repositories {
        maven { url = uri("https://maven.eazytec-cloud.com/nexus/repository/maven-public/") }
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        maven { url = uri("https://maven.eazytec-cloud.com/nexus/repository/maven-public/") }
        google()
        mavenCentral()
    }
}

rootProject.name = "hmp-ohos"

// Phase 1 Step 3：引入真实 shared 源码（Phase 2 起含 Room 生成的 19 个 _Impl.kt）
include(":shared-ohos")

// Phase 1 风险 3：nav3 1.1.1 → 1.12.0 API 兼容性
include(":shared-ui-smoke")

// Phase 1 第 5 项：Kotlin/Native → .so → N-API 桥（产物进 ../HMP/entry/libs/arm64-v8a/）
include(":hmp-native")

// Phase 2 方案 ⑤'：Room runtime 源码的 ohos 移植
// （Phase 1 的 :room-api-stub / :stub-smoke 已被它取代，2026-12-05 删除）
include(":room-runtime-ohos")
