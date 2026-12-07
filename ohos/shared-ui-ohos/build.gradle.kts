// Phase 4：shared-ui 的 ohos 源集 —— 只读引用真实 shared-ui/commonMain，
// 本目录提供 9 个 expect 宿主 / 12 处声明的 ohos actual + 三件平台接口实现 + DI 装配。
//
// ⚠ 主构建的 shared-ui 目录一行不改（双构建硬约束，docs/harmonyos/plan.md §3.1）。

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    ohosArm64()
    ohosX64()

    compilerOptions {
        freeCompilerArgs.addAll(listOf("-Xexpect-actual-classes"))
    }

    sourceSets {
        commonMain {
            kotlin.srcDir("../../shared-ui/src/commonMain/kotlin")
            // composeResources 不再走 src/commonMain 软链，改由下方 compose.resources.customDirectory 指到主仓

            dependencies {
                api(project(":shared-ohos"))
                implementation(libs.kotlinx.coroutines)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.koin.core)
                implementation(libs.koin.compose.multiplatform)
                implementation(libs.koin.compose.viewmodel)

                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                implementation(libs.compose.material3)
                implementation(libs.compose.ui)
                implementation(libs.compose.animation)
                implementation(compose.components.resources)

                implementation(libs.nav3.runtime)
                api(libs.nav3.ui)
                implementation(libs.lifecycle.viewmodel.compose)
                implementation(libs.lifecycle.viewmodel.navigation3)

                implementation(libs.coil.compose.kmp)
                implementation(libs.haze)
                implementation(libs.haze.materials)
                api(libs.kermit)
            }
        }

        val ohosMain by creating { dependsOn(commonMain.get()) }
        val ohosArm64Main by getting { dependsOn(ohosMain) }
        val ohosX64Main by getting { dependsOn(ohosMain) }

        // Phase 4 DI 图静态校验（对标 desktop KoinGraphVerificationTest）
        val ohosArm64Test by getting {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.koin.test)
                implementation(libs.ktor.core)
            }
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.hearablemusic.player.ui.generated.resources"
    // 资源目录直接指向主仓，不建软链（Windows 上 git 检出软链会退化成文本文件）。
    // customDirectory 就是 PrepareComposeResources 读取的 userComposeResourcesDir，
    // 也就是资源访问器生成的数据来源 —— 早先记的「resources.srcDir 不触发访问器生成」是用错 API。
    customDirectory(
        sourceSetName = "commonMain",
        directoryProvider = providers.provider {
            layout.projectDirectory.dir("../../shared-ui/src/commonMain/composeResources")
        },
    )
}

// ── annotation 冲突排除（Phase 4）──
// Compose 1.12.2 带 org.jetbrains.compose.annotation-internal:annotation（包名 androidx.annotation），
// 与 room-runtime-ohos 用的 androidx.annotation 真 ohos 变体 duplicate symbol
// （ld.lld: duplicate symbol androidx.annotation.AnyThread#<init> 等）。
// Room runtime 源码只用注解声明，Compose 那份 API 兼容，故排除独立 artifact 统一用 compose 的。
configurations.configureEach {
    exclude(group = "androidx.annotation", module = "annotation")
}

// ── Room substitution（与 shared-ohos 同款，docs/harmonyos/plan.md §4）──
// ⚠ Phase 4 判据在独立模块跑，不与 hmp-native 的 .so 混链：
// Compose 栈带的 org.jetbrains.compose.collection-internal:collection 与
// :room-runtime-ohos 搬的 androidx.collection 源码同包同名，混链会触发
// KLIB loader duplicate unique_name / 后端 inline class lowering 崩溃。
// dependencySubstitution 不跨项目传播：shared-ui-ohos 传递进来的 room-runtime
// 会在本模块的 configuration 里重新解析，必须自己写一遍。
configurations.configureEach {
    if (name.startsWith("ohosArm64") || name.startsWith("ohosX64")) {
        resolutionStrategy.dependencySubstitution {
            substitute(module("androidx.room:room-runtime"))
                .using(project(":room-runtime-ohos"))
        }
    }
}
