// shared 的 ohos 源集 —— 引入**真实** shared 源码 + Room 生成的 DAO 实现
//
// commonMain：shared/src/commonMain/kotlin（197 文件，含 domain/agent 19.5k 行）
// ohosMain  ：本目录的 14 个 expect actual + Room 生成的 19 个 `*_Impl.kt`
//
// 覆盖：18 张表 + **19 个 DAO**（185 处 @Query / 32 处 @Insert / 3 处 @Upsert /
// 29 处 @Transaction / 16 处 Flow / 6 个 @TypeConverter / 5 个投影类）。
//
// 演进：Phase 1 Step 3 曾只纳入「纯 Room」文件（15 个）并用 :room-api-stub 顶替 Room；
// Phase 2 改为全部纳入 + 方案 ⑤'（:room-runtime-ohos 移植 Room runtime 源码 + 复用生成代码）。
//
// ⚠ 主构建的 shared 目录**只读引用**，一行不改（双构建硬约束）。

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    // @Serializable 的 serializer() 靠它生成 —— 与主构建 shared 的插件集对齐
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    ohosArm64()
    ohosX64()

    compilerOptions {
        // 与主构建 shared/build.gradle.kts 对齐。expect/actual classes（含 object / annotation）
        // 仍是 Beta，不加会刷 10 条 "'expect'/'actual' classes are in Beta" 警告。
        freeCompilerArgs.addAll(listOf("-Xexpect-actual-classes"))
    }

    sourceSets {
        commonMain {
            // Phase 1 Step 4：引入**全部** shared commonMain（含 domain/agent 19.5k 行）。
            // 不再排除任何文件 —— 14 个 expect 宿主文件已在 ohosMain 补齐 actual。
            kotlin.srcDir("../../shared/src/commonMain/kotlin")

            dependencies {
                // 与主构建 shared/build.gradle.kts 的 commonMain 依赖保持一致
                implementation(libs.koin.core)
                implementation(libs.kotlinx.serialization.json)
                // 真 room-runtime（无 ohos 变体）—— 靠文件末尾的 substitution 换成 stub
                implementation("androidx.room:room-runtime:2.8.5")
                implementation(libs.androidx.sqlite.bundled)
                implementation(libs.androidx.datastore.preferences.core)
                implementation(libs.ktor.core)
                implementation(libs.ktor.content.negotiation)
                implementation(libs.ktor.serialization.json)
                implementation(libs.ktor.logging)
                implementation(libs.kotlinx.coroutines)
                api(libs.kermit)
                // P3-4：纯 Kotlin 标签解析器（mp3/m4a/flac/ogg/opus/wav）
                implementation(project(":tag-parser"))
            }
        }

        // ohos 不在 KMP 默认层级模板里 —— `ohosMain` 不会被自动创建，
        // 必须手动建并接线到两个 target，否则 ohosArm64Main / ohosX64Main 拿不到 commonMain。
        val ohosMain by creating {
            dependsOn(commonMain.get())

            // Phase 2 方案 ⑤'：复用 Room **自己生成的** 19 个 `*_Impl.kt`（10,392 行）。
            // 用 iOS 版（K/N，无 javax.annotation.processing.Generated）。
            //
            // ⚠ 必须在 **ohosMain** 而不是 commonMain：生成目录里除了 `*_Impl.kt` 还有
            // `AppDatabaseConstructor.kt`，它是 commonMain `expect object` 的 **actual** ——
            // 放 commonMain 会报 `'expect' and corresponding 'actual' are declared in the same module`。
            //
            // ⚠ 这是**主构建的 KSP 产物**，不在 git 里 —— ohos 构建前必须先跑一次主构建的
            // KSP 任务（如 `./gradlew :shared:kspIosSimulatorArm64Kotlin`），否则目录不存在。
            // 好处是 SQL / 绑定 / 映射与三端**同源**，Room 升级自动同步。
            kotlin.srcDir("../../shared/build/generated/ksp/iosSimulatorArm64/iosSimulatorArm64Main/kotlin")

            dependencies {
                // createHttpClient 的 engine —— Ktor 默认引擎无 ohos 构建
                implementation(libs.ktor.curl)
            }
        }
        val ohosArm64Main by getting { dependsOn(ohosMain) }
        val ohosX64Main by getting { dependsOn(ohosMain) }
    }
}

// ── 方案 ⑤' 的核心机制（docs/harmonyos/plan.md §4）──
// room-runtime 无 ohos 变体（`room-runtime-ohosarm64` artifact 为 0 个；
// room-runtime-2.8.5.module 的 variants 无 ohosArm64 / ohosX64），
// 所以只在 ohos configuration 上把它替换成 :room-runtime-ohos（Room runtime 源码的 ohos 移植）。
// 主构建的三端不受影响，仍解析真 room-runtime —— 这是「三端零改动」的关键。
//
// 只匹配 ohosArm64* / ohosX64* configuration：
// 若全局替换，会把 metadata compilation 也换掉，丢掉真 Room 的 commonMain API。
configurations.configureEach {
    if (name.startsWith("ohosArm64") || name.startsWith("ohosX64")) {
        resolutionStrategy.dependencySubstitution {
            substitute(module("androidx.room:room-runtime"))
                .using(project(":room-runtime-ohos"))
        }
    }
}
