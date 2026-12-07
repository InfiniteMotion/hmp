// Phase 1 第 5 项：Kotlin/Native → .so → N-API 桥的导出入口
//
// 链路：Kotlin .so（独立共享库） --dlopen--> napi_init.cpp --N-API--> ArkTS
//
// 关键设计（社区验证过的做法，见 docs/harmonyos/practice.md）：
//   Kotlin .so **不进 DevEco 的 CMake 链接**，而是由 napi_init.cpp 运行时 dlopen。
//   这样 Kotlin/Native 的链接参数与 hap 的原生构建完全解耦 —— CMake 不需要知道 Kotlin 的存在。
//
// 双 ABI：ohosArm64（真机）+ ohosX64（模拟器），导出面共用 ohosMain。
//
// 产物：build/bin/{ohosArm64,ohosX64}/releaseShared/libhmpmain.so
//   → 复制到 ../HMP/entry/libs/{arm64-v8a,x86_64}/（见 prepareOhos 任务）

// Compose 的 annotation-internal 与 Room 用的 androidx.annotation 同包同名，
// 混链时 ld.lld 报 duplicate symbol（shared-ui-ohos 里已同样处理）。
configurations.configureEach {
    exclude(group = "androidx.annotation", module = "annotation")
}

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    val commonLinkerOpts = listOf(
        // Kotlin/Native 共享库不需要 main 入口；不给会报 main 未定义
        "--entry=0",
        "-lace_napi.z",
        "-luv",
        "-lhilog_ndk.z",
    )
    // 只导出 hmpHello，其余全部隐藏 —— 避免 Kotlin 内部符号变成不受控的 ABI
    val versionScript = "--version-script=${project.file("src/ohosMain/linker/shared-library.map")}"

    // 官方路线关键一步：C API export。没有它就没有 androidx_compose_ui_arkui_init(env, exports)，
    // Compose 的 napi 类（ArkUIViewControllerWrapper）不会注册到 ArkTS，
    // 于是 Compose.aboutToAppear 调 controller.getId() 时 napi_unwrap 拿到野指针 → SIGSEGV。
    val composeExport = "org.jetbrains.compose.export:export:1.12.2-0.2.0-07"

    // linkRelease 的 RemoveRedundantCallsToStaticInitializersPhase（LTO 内的静态初始化
    // 冗余调用清理）在大项目上内存爆炸：CallGraphBuilder 直接 Java heap space，
    // 30g 堆也压不住（Kotlin 官方 2.4.0 公告点名 link release 是内存大户）。
    // 该 phase 只是冗余调用清理，禁用它对产物性能无实际影响（社区同款解法）。
    val disableRedundantInitPhase =
        "-Xdisable-phases=RemoveRedundantCallsToStaticInitializersPhase"

    ohosArm64 {
        binaries.sharedLib {
            baseName = "hmpmain"
            linkerOpts(commonLinkerOpts + versionScript)
            export(composeExport)
            freeCompilerArgs += disableRedundantInitPhase
        }
    }
    ohosX64 {
        binaries.sharedLib {
            baseName = "hmpmain"
            linkerOpts(commonLinkerOpts + versionScript)
            export(composeExport)
            freeCompilerArgs += disableRedundantInitPhase
        }
    }

    sourceSets {
        // ohos 不是标准 family，ohosMain 需手动创建并接线（practice.md Phase 1 坑 6）
        val ohosMain by creating {
            dependsOn(commonMain.get())
            // Phase 2：挂 :shared-ohos —— DbSelfTest 要真的建库跑 DAO。
            // 链接 .so 时会带上 shared-ohos 的全部依赖，含 sqlite-bundled 的 native 代码
            // 与 :room-runtime-ohos（shared-ohos 的 substitution 已指向它）。
            dependencies {
                implementation(project(":shared-ohos"))
                implementation(project(":shared-ui-ohos"))
                api("org.jetbrains.compose.export:export:1.12.2-0.2.0-07")
                // Phase 4 的 UI DI 自检放独立模块（:ui-di-selftest），不进本 .so ——
                // Compose 栈与 :room-runtime-ohos 搬的 androidx.collection 同包冲突，
                // 混链会让 KLIB loader 报 duplicate unique_name / 后端 inline class lowering 崩。
            }
        }
        val ohosArm64Main by getting { dependsOn(ohosMain) }
        val ohosX64Main by getting { dependsOn(ohosMain) }
    }
}

// 方案 ⑤' 的 substitution —— 与 :shared-ohos 同款。
//
// ⚠ 为什么这里也要写一遍：Gradle 的 `dependencySubstitution` **不跨项目传播**。
// :shared-ohos 自己解析时替换生效，但 :hmp-native 依赖 :shared-ohos 后，
// 传递进来的 `androidx.room:room-runtime:2.8.5` 会在 **本项目**的 configuration
// （`ohosArm64CompileKlibraries`）里重新解析 —— 那时 :shared-ohos 的替换规则不适用，
// 而 room-runtime 无 ohos 变体，于是报 `No matching variant`。
configurations.configureEach {
    if (name.startsWith("ohosArm64") || name.startsWith("ohosX64")) {
        resolutionStrategy.dependencySubstitution {
            substitute(module("androidx.room:room-runtime"))
                .using(project(":room-runtime-ohos"))
        }
    }
}

// 把 .so 复制进 DevEco 工程的 libs —— hvigor 打包时会自动带上 libs/<abi>/
// 只复制 .so，不要 libhmpmain_api.h（那是 Kotlin 生成的符号表头文件）
val prepareOhos by tasks.registering {
    dependsOn("linkReleaseSharedOhosArm64", "linkReleaseSharedOhosX64")
    doLast {
        mapOf(
            "ohosArm64" to "arm64-v8a",
            "ohosX64" to "x86_64",
        ).forEach { (target, abi) ->
            project.copy {
                from(layout.buildDirectory.dir("bin/$target/releaseShared"))
                include("*.so")
                into(layout.projectDirectory.dir("../HMP/entry/libs/$abi"))
            }
        }
    }
}
