// Room runtime 的 ohos 移植（方案 ⑤'）
//
// 背景（docs/harmonyos/plan.md §4）：
//   androidx.room 无 ohos 变体，但 Room **自己生成的** 19 个 `*_Impl.kt`（10,392 行）
//   只依赖 ~14 个 Room 运行时符号 + androidx.sqlite（**有真 ohos 变体**）。
//   所以不手写 220 个 DAO 方法，而是把 Room runtime 源码搬到 ohos target 上编译，
//   直接复用生成代码 —— SQL、参数绑定、结果映射、INSERT OR REPLACE、主键回填、
//   trigger-based Flow invalidation 全部与三端**同源**。
//
// 源码来源：Gradle 缓存的 `room-runtime-*-sources.jar` 与 `room-common-*-sources.jar`（2.8.3，
// 与主构建 roomVersion 一致），Apache 2.0，文件头保留。
//   commonMain  ← room-common commonMain(41) + room-runtime commonMain(37) + collection(6)
//   ohosMain    ← room-common nativeMain(1) + room-runtime nativeMain(8)
//                 + room-runtime jvmNativeMain(11) + collection nonJvm/native/unix/linux(5)
//
// 为什么搬 androidx.collection：Room 的 `RelationUtil.recursiveFetchLongSparseArray`
// 与 `ConnectionPoolImpl` 用 `LongSparseArray` / `CircularArray`，且**生成代码会传
// LongSparseArray**（签名不能改）。私仓的 `collection-ohosarm64` 依赖 kotlin-stdlib
// `2.2.21-1.0.0`（A 线），与 B 线 2.4.21 混用有 klib ABI 风险，所以搬源码而非依赖。
//
// 与 Phase 1 的 `:room-api-stub` 的关系：stub 只提供编译期标记注解（24 个符号），
// 本模块是它的**运行时超集**（含 room-common 全部注解 + Room 运行时）。
// 方案 ⑤' 落地后 stub 已删除（2026-12-05），生成代码不再需要「先编译过再换实现」这一步。

plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    ohosArm64()
    ohosX64()

    compilerOptions {
        // Room 有 expect/actual classes（RoomDatabase / InvalidationTracker / TableInfo …）
        freeCompilerArgs.addAll(
            listOf(
                "-Xexpect-actual-classes",
                // collection 的 Lock.native.kt 用 createCleaner；LockImpl.unix.kt 用 cinterop
                "-opt-in=kotlin.experimental.ExperimentalNativeApi",
                "-opt-in=kotlinx.cinterop.ExperimentalForeignApi",
                // collection 的 RuntimeHelpers / LockExt / Lock.native.kt 用 contract {}
                "-opt-in=kotlin.contracts.ExperimentalContracts",
            ),
        )
    }

    sourceSets {
        commonMain {
            // Phase 5 实验：androidx.collection 改由 compose 的 collection-internal 提供
            // （与 Compose 混链时两者同包同名，源码版会导致 IrPropertySymbolImpl already bound）
            kotlin.exclude("**/androidx/collection/**")

            dependencies {
                // 消费方（shared-ohos 的 DAO 实现 / 生成代码）要直接看到这些类型
                api(libs.androidx.sqlite)
                api(libs.androidx.annotation)
                api(libs.kotlinx.coroutines)
                // 替代源码版 collection（B 线编译，stdlib 2.3.20，可被 2.4.21 覆盖）
                api("org.jetbrains.compose.collection-internal:collection:1.12.2-0.2.0-07")
            }
        }

        // ohos 不是标准 family，不在 KMP 默认层级模板里 —— 必须手动建并接线
        val ohosMain by creating {
            dependsOn(commonMain.get())
            // 同上：collection 的 ohos actual 也跟着让位
            kotlin.exclude("**/androidx/collection/**")
        }
        val ohosArm64Main by getting { dependsOn(ohosMain) }
        val ohosX64Main by getting { dependsOn(ohosMain) }
    }
}
