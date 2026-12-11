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

import org.gradle.api.tasks.Sync
import java.security.MessageDigest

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
//
// 链接模式由 `HMP_OHOS_LINK_MODE` 决定（默认 debug）：
//   debug   —— 实测可用（x64 约 3min，产物 ~172MB 未 strip）
//   release —— 全程序优化；曾 OOM（Java heap space），已用上面的
//              `-Xdisable-phases=RemoveRedundantCallsToStaticInitializersPhase` 抑制
//              冗余调用清理 phase，但 **本机尚未验证 release 能过**，故不作默认。
//
// 用法：`./gradlew :hmp-native:prepareOhos -PHMP_OHOS_LINK_MODE=release`
val linkMode = (providers.gradleProperty("HMP_OHOS_LINK_MODE").orNull ?: "debug")
val linkTask = if (linkMode == "release") "linkReleaseShared" else "linkDebugShared"

// Compose 资源必须与 .so 里的访问器同源。
//
// 为什么必须有这一步：Compose Resources 的字符串**不是按 key 查表**，而是按
// 字节区间读 cvr（`ResourceItem(path, offset, size)` 的 offset/size 烘在生成的
// 访问器里，见 :shared-ui-ohos 的 build/generated/.../String*.commonMain.kt）。
// 改了 `strings.xml` → Gradle 重新生成访问器与 cvr；若 DevEco 工程里的
// `entry/src/main/resources/rawfile/composeResources` 还是旧副本，运行时就按新
// offset 去切旧字节 → 切出坏 base64 → 首帧白屏（`Invalid symbol '<c>' at index N`）。
// 2026-12-09 复现过一次，详见 docs/harmonyos/practice.md「资源同步」一节。
val sharedUiOhosProject = project(":shared-ui-ohos")
val composeResourcesSource = sharedUiOhosProject.layout.buildDirectory.dir(
    "generated/compose/resourceGenerator/preparedResources/commonMain/composeResources",
)
val composeResourcesRawfile = layout.projectDirectory.dir(
    "../HMP/entry/src/main/resources/rawfile/composeResources/com.hearablemusic.player.ui.generated.resources",
)
val syncOhosComposeResources by tasks.registering(Sync::class) {
    dependsOn(":shared-ui-ohos:prepareComposeResourcesTaskForCommonMain")
    from(composeResourcesSource)
    into(composeResourcesRawfile)
}

// 只读校验：不依赖 syncOhosComposeResources，才能发现「只跑 hvigor、没跑 Gradle 同步」的陈旧 rawfile。
// Compose 字符串按烘进访问器的 offset/size 切 cvr 字节，副本一旦不同源就会首帧白屏。
val checkOhosComposeResourcesSync by tasks.registering {
    group = "verification"
    description = "校验 DevEco rawfile 与 Gradle preparedResources 同源（不自动同步）"
    doLast {
        val sourceDir = composeResourcesSource.get().asFile
        val rawDir = composeResourcesRawfile.asFile
        if (!sourceDir.isDirectory) {
            throw org.gradle.api.GradleException(
                "Compose preparedResources 不存在：${sourceDir.absolutePath}。先运行 :hmp-native:prepareOhos。",
            )
        }
        if (!rawDir.isDirectory) {
            throw org.gradle.api.GradleException(
                "DevEco rawfile 不存在：${rawDir.absolutePath}。先运行 :hmp-native:prepareOhos。",
            )
        }
        fun digestTree(root: java.io.File): Map<String, String> =
            root.walkTopDown()
                .filter { it.isFile }
                .associate { file ->
                    val digest = MessageDigest.getInstance("MD5")
                        .digest(file.readBytes())
                        .joinToString("") { "%02x".format(it) }
                    file.toRelativeString(root).replace('\\', '/') to digest
                }

        val expected = digestTree(sourceDir)
        val actual = digestTree(rawDir)
        if (expected != actual) {
            val missing = expected.keys - actual.keys
            val extra = actual.keys - expected.keys
            val changed = expected.keys.intersect(actual.keys).filter { expected[it] != actual[it] }
            throw org.gradle.api.GradleException(
                buildString {
                    appendLine("DevEco rawfile 与 Gradle preparedResources 不同源，可能只跑了 hvigor。")
                    appendLine("先运行 :hmp-native:prepareOhos 同步资源，再打包 HAP。")
                    if (missing.isNotEmpty()) appendLine("缺失：${missing.sorted().take(10).joinToString()}")
                    if (extra.isNotEmpty()) appendLine("多余：${extra.sorted().take(10).joinToString()}")
                    if (changed.isNotEmpty()) appendLine("内容不同：${changed.sorted().take(10).joinToString()}")
                },
            )
        }
        logger.lifecycle("ohos compose resources in sync: ${expected.size} files")
    }
}

val prepareOhos by tasks.registering {
    dependsOn(syncOhosComposeResources)
    dependsOn("${linkTask}OhosArm64", "${linkTask}OhosX64")

    doLast {
        mapOf(
            "ohosArm64" to "arm64-v8a",
            "ohosX64" to "x86_64",
        ).forEach { (target, abi) ->
            project.copy {
                from(layout.buildDirectory.dir("bin/$target/${linkMode}Shared"))
                include("*.so")
                into(layout.projectDirectory.dir("../HMP/entry/libs/$abi"))
            }
        }
    }
}
