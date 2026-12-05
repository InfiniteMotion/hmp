// Phase 1 风险 3 验证 —— nav3 1.1.1 → 1.12.0（跨 11 个 minor）的 API 兼容性
//
// 这是 Phase 1 最后一个架构级未知：HMP 只用 6 个 nav3 符号（实测），
// 但版本跨 11 个 minor，且 nav3-runtime 要换 groupId
// （`androidx.navigation3` 无 ohos 变体 → `org.jetbrains.androidx.navigation3`，包名不变）。
//
// 判据：若样例（照 AppRoot.kt 的真实调用形态）能编过 → 双构建可行，
// 主构建不需要升 nav3，ohos 侧也无需 fork shared-ui 源码。
// 若编不过 → 看是「签名微调」还是「API 重构」，前者机械改，后者要重新评估架构选型
// （主构建升 nav3 / fork 源码 / 抽象层隔离）。

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    ohosArm64()
    ohosX64()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.animation)
            implementation(libs.compose.material3)
            implementation(libs.nav3.runtime)
            api(libs.nav3.ui)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.lifecycle.viewmodel.navigation3)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines)
        }
    }
}
