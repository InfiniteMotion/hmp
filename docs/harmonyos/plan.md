# HMP 鸿蒙（HarmonyOS / OpenHarmony）适配计划

| 项 | 值 |
|---|---|
| 开发线 | `feature/harmonyos`（本地分支，未 push） |
| base | `b9e2b764` — `Merge pull request #49 from InfiniteMotion/release/7.7.1` |
| 路线 | **B 线**（HarmonyOS Kotlin `2.4.21-0.2.0-03` + Compose `1.12.2-0.2.0-07`） |
| 进度 | Phase 0-6 ✅ · Phase 7 未开始（测试发现 → 分析 → 修复）· **Phase 5 收口 + 补齐 + 补齐二 + 白屏根治**：上屏 / 播放引擎 / AVSession 命令回调 / EOS 自动切歌 / 平台层接口全面接线 / 多文件导入反馈（进度 + 结果 + 失败原因，上限 200）/ **Compose 资源自动同步（rawfile 生成物已移出 git）**；主构建 Desktop 编译 + ohos x64 链接 + 打包 + **模拟器装机上屏已过**（2026-12-09，hdc 恢复，cvr 810 行与 accessor 同源，日志无 composition 异常）；**arm64 链接已完成（HAP 仍 x86_64 only）；待验：release 链接、真实曲目重跑 ctrl/avSession 自测、导入反馈 UI 交互、通知栏真实点击 / 分享面板 / 触觉人工项、真机签名与装机回归** |
| 实践记录 | [practice.md](practice.md) |
| 关联 | [AGENTS.md](../../AGENTS.md) §九分支策略、[docs/README.md](../README.md) 文档约定 |

## 0. 两份文档的分工

| 文档 | 内容 | 变更频率 |
|---|---|---|
| **plan.md**（本文） | 路线决策、硬约束、数据层方案、阶段划分与判据、工作量、风险 | **稳定** —— 只在路线 / 方案 / 阶段判据变更时改 |
| [practice.md](practice.md) | 实测方法、证据、踩坑、可复现命令 | **持续追加** —— 每完成一个 Phase 追加一节，已记录的坑不删 |

本文不写实测过程与证据；需要「为什么这么判」时去 practice.md 查。

## 1. 目标与范围

### 目标

在不动现有三端（Android / Desktop / iOS）构建与行为的前提下新增鸿蒙端，优先复用 `shared`（含 AI Agent 子系统）与 `shared-ui`。

### 明确不做

- **不做云同步 / 账号 / 社交**——产品边界见 [AGENTS.md](../../AGENTS.md) §一。
- **不 bump 版本号**：`release.toml` 保持 `7.7.1`；开发线不参与发版链，`release/` 前缀的分支名会触发 `checkVersion` 必红。
- **不做 F10 语音会话**：既有挂起项，与本线解耦。
- **不 push / 不建 PR / 不合并**：按 [AGENTS.md](../../AGENTS.md) §一第 4 条，交回用户。
- **不改 `docs/archive/**`**：归档只进不改。

## 2. 路线决策：B 线

### 2.1 供应链实况（A / B 同源，不是两个发行版）

| 环节 | 实际归属 |
|---|---|
| 运营落地 | **卓易信息**（A 股 688258）负责鸿蒙 KMP 公版的研发、销售、推广、技术支持 |
| 社区共建 | **开放原子开源基金会** CPF-KMP-CMP SIG，仓库在 AtomGit |
| 官方背书 | 华为开发者官网发布《KMP&CMP 社区首版本开启 Beta》《KMP&CMP 鸿蒙首版本正式发布》 |
| 制品分发 | **企业私仓** `maven.eazytec-cloud.com/nexus/repository/maven-public/`，非 Maven Central |
| IDE 支持 | Android Studio 插件市场 `KMP OHOS Support` |

**界定**：华为背书的是 CPF 这条链，**不是 KMP 本身**——华为开发者官网另一篇回答仍写「标准 KMP 不提供 HarmonyOS 原生编译目标」。**JetBrains 官方至今没有 ohos target。**

同一体系的两条版本基线：`2.2.21` 线（社区已审批次集中，锁 Gradle 8.14.x）与 `2.4.21` 线（本线采用，支持 Gradle 9.x）。

### 2.2 为什么选 B 线

| | A 线（2.2.21） | **B 线（2.4.21）** |
|---|---|---|
| Gradle | 必须 8.14.x（不支持 9.x） | **9.x 可用**，与本仓 9.3.1 同大版本 |
| Kotlin | 2.2.21 —— **读不了 nav3 1.1.1 的 2.3 ABI klib** | 2.4.21 |
| Compose | 1.9.2（比本仓 1.11.1 旧两代） | 1.12.2（代差小） |
| 生态成熟度 | 高（社区已审批次几乎全钉此线） | 低（使用者多被 kotlinx 2.4 元数据逼上去） |

**代价**：生态更薄、踩坑样本少，社区明确「两条工具链线的经验不能互相套用」。**A 线保留为退路**（Phase 0/1 未发现 B 线硬墙，优先级已降低）。

### 2.3 B 线钉版矩阵

Phase 1 已按此矩阵验证通过。**核查制品必须看 `.module` 的 variants**——新线不发布独立 `<artifact>-ohosarm64`，只搜 artifact 名会漏判（详见 practice.md Phase 0）。

| 项 | HMP 现用 | B 线钉版 |
|---|---|---|
| Kotlin Multiplatform | 2.3.21 | **`2.4.21-0.2.0-03`** |
| Compose（runtime / foundation / ui / animation / material3 / components-resources） | 1.11.1 / material3 1.11.0-alpha07 | **`1.12.2-0.2.0-07`** |
| nav3-ui / nav3-runtime | `androidx.navigation3` + `org.jetbrains.androidx.navigation3` 1.1.1 | **`org.jetbrains.androidx.navigation3` `1.12.0-0.1.0-27`**（**必须换 groupId**，包名不变所以 import 不用改） |
| lifecycle-viewmodel-compose / -navigation3 | 2.11.0-beta01 | **`2.11.0-0.2.0-07`** |
| Koin（core / compose / compose-viewmodel） | 4.2.2 | **`4.2.2-0.1.0-01`**（唯一版本完全匹配的依赖） |
| Ktor（curl engine） | 3.1.1 | **`3.5.1-0.1.0-01`**（默认引擎无 ohos） |
| kotlinx-coroutines | 1.10.1 | **`1.11.0-0.1.0-07`** |
| kotlinx-serialization-json | 1.7.3 | **`1.11.0-0.1.0-07`** |
| Coil3 | 3.3.0 | **`3.5.0-0.1.0-01`** |
| Haze | 1.7.2 | **`1.7.2-1.1.0-01`**（不升 2.0.0-alpha03：本仓 11 处用实验 API） |
| Kermit | 2.1.0 | **`2.1.0-1.2.0-01`**（唯一双 ABI 齐全的版本） |
| androidx.sqlite-bundled | 2.6.1 | **`2.7.0-0.1.0-03`** |
| androidx.datastore-preferences-core | 1.1.7 | **`1.3.0-0.1.0-02`** |
| **androidx.room** | 2.8.3 | **无 ohos 变体** —— 由 `:room-runtime-ohos`（源码移植）顶替，见 §4 |
| Gradle | 9.3.1 | 9.3.1（已验证） |
| JDK | — | **21**（JDK 25 会让 Kotlin 在 `JavaVersion.parse` 处抛异常） |
| 目标 | — | `ohosArm64()`（真机）+ `ohosX64()`（模拟器） |
| 仓库 | — | eazytec 双仓**必须置最前**（顺序错了静默回落官方 Kotlin） |
| DevEco / SDK | — | DevEco **26.0.0+**；**HarmonyOS SDK 26.0.1 Release**（`26.0.1.130`，API 26）。已装在外部磁盘 `/Volumes/F`，环境变量见 [ohos/env-deveco.sh](../../ohos/env-deveco.sh) |
| HAP 的 sdk 字段 | — | `compileSdkVersion` / `targetSdkVersion` = **`26.0.1`**；`compatibleSdkVersion` = **`6.1.1(24)`** —— 后者**不跟最新**：API 6.1.1(24) 占存量设备 84.93%，API 26 仅 4.65% |

### 2.4 决策的已知代价

1. **单点供应链**：Kotlin/Native ohos target、Compose 鸿蒙渲染后端、skiko ohos 变体、kotlinx ohos 制品全部来自「卓易 + CPF SIG」一条链，**无第二条可选**。
2. **分发在企业私仓**：可用性与访问策略不由社区决定，需自建制品镜像（见 §8）。
3. **版本碎片**：同仓并存 `0.3.0` / `0.4.0` / `1.0.0` / `1.1.0` / `2.4.21-0.2.0-03` 等多条基线，Gradle 配套不一致。
4. **商业公司依赖**：发行方是上市公司，把 KMP 公版当战略产品；服务模式可能变化。

## 3. 硬约束（动手前必读）

1. **双构建，主构建一行不动。** B 线与主构建**无法共存于一个 Gradle 构建**。**禁止**在现有 `shared` / `shared-ui` 加 `ohosArm64()`。做法是独立构建根 `ohos/`（自持 `settings.gradle.kts` / `libs.versions.toml` / wrapper），主构建的 [settings.gradle.kts](../../settings.gradle.kts) 与 [libs.versions.toml](../../gradle/libs.versions.toml) **不改**。`shared` / `shared-ui` 源码**只读引用**（`kotlin.srcDir("../../shared/src/commonMain/kotlin")`）。
   > **⚠ 2026-12-09 例外（用户明确授权）**：为补齐多文件导入反馈，改了 `shared-ui` 的 commonMain（`FilePickerService.pickMusicFiles` 事件化 + 设置页进度 / 结果 UI + 三个字符串键）与 iosMain（保留旧桥的兼容适配）。这是**唯一一处**主构建改动，详见 [practice.md](practice.md) 「Phase 5 补齐二」。新增的 ohos 侧代码仍在 `ohos/` 内。
2. **eazytec 私仓置最前。** 顺序错了会静默回落到官方 Kotlin，表现为 `Could not find method ohosArm64()`。
3. **版本号不动。** [release.toml](../../release.toml) 保持 `7.7.1`；不跑 `syncVersion`。
4. **不 push / 不建 PR / 不合并。**
5. **产品边界不破。** 纯本地、不引入账号与云端中转，AI 只用用户自填的 OpenAI 兼容 API。
6. **新增文档要同步索引。** 按 [docs/README.md](../README.md) 搬家清单；本次用户已决定**索引留到本线收口时统一补**，故当前 [docs/README.md](../README.md) 与实际文件不一致，属**已知且已授权的临时状态**。**改 [AGENTS.md](../../AGENTS.md) 前必须先得到用户明确同意。**
7. **静态闸门照旧**：ktlint / `check-udf.py` / `checkDesignTokens`。鸿蒙侧源集是否纳入，Phase 6 决定。
8. **ohos 工程的插件与层级配置**（Phase 1 踩坑所得，详见 practice.md）：
   - KMP 插件必须在 `ohos/build.gradle.kts` 用 `apply false` 声明一次，否则 sibling 子项目各自加载会让 `KotlinNativeBundleBuildService` 落在不同 classloader。
   - `ohosMain` **不在 KMP 默认层级模板**（ohos 不是标准 family），必须 `by creating` + 手动 `dependsOn`，并设 `kotlin.mpp.applyDefaultHierarchyTemplate=false`。
   - 依赖 `shared` 的模块必须补齐 `kotlinx-serialization` 编译器插件，否则 `@Serializable` 的 `serializer()` 全部 unresolved。
9. **验证必须 `--rerun-tasks`。** 改依赖后 Gradle 可能判 `UP-TO-DATE`（substitution 生效时 classpath 等价），造成假绿；且要用 `dependencies --configuration <实际名>` 确认解析结果。
10. **Compose 资源必须由 Gradle 同步后再打包。** `entry/src/main/resources/rawfile/composeResources` 是 `:hmp-native:syncOhosComposeResources` 从 `:shared-ui-ohos` 的 preparedResources 生成的**构建产物**（已 gitignore，不再入库）。改 `strings.xml` 等 Compose 资源后，务必先跑 Gradle（`prepareOhos` 或 `syncOhosComposeResources`）再 `hvigor assembleHap`；只跑 hvigor 会用旧副本，运行时按新 `offset/size` 切旧字节 → 首帧白屏（`Invalid symbol ... at index N`）。2026-12-09 复现并根治，见 [practice.md](practice.md) 变更记录。

## 4. 数据层方案：方案 ⑤'（已决策并验证）

### 4.1 决策与理由

`androidx.room` **确证无 ohos 变体**（Phase 0 证据见 practice.md），是全路线唯一「不能过」的依赖。

原定方案 ⑤ 是在 ohosMain **手写** 19 个 DAO / 220 个方法。Phase 2 开工前的调查推翻了「必须手写」这个前提：

1. Room **自己生成的**实现代码就在 `shared/build/generated/ksp/`（19 个 `*_Impl.kt`，10,392 行），它们对 Room 运行时的依赖只有 **~14 个符号**，而 `androidx.sqlite` 侧（`SQLiteStatement` / `SQLiteConnection` / `execSQL`）**全部有真 ohos 变体**。
2. Room runtime 源码总量只有 **7,351 行**（commonMain 5,618 / jvmNativeMain 1,328 / nativeMain 405），且 `commonMain` 部分是纯 Kotlin + androidx.sqlite。
3. **`InvalidationTracker` 用的是 `TriggerBasedInvalidationTracker`（SQL trigger + 临时表），不是 native sqlite update hook** —— Flow invalidation 不需要 cinterop。

所以改为 **⑤'：把 Room runtime 源码搬到 ohos target 编译，直接复用 Room 生成的 DAO 实现**。

| 方案 | 三端改动 | SQL / 绑定 / 映射 | 行为一致性 | 结论 |
|---|---|---|---|---|
| ① 自建 Room ohos 切片（fork 编译器） | 不动 | 零改动 | 保留 | **否决**——要 fork `room-compiler` 并处理 KSP |
| ② RDB C API 直连自写 DAO | **打破**（`MusicRepositoryBase` 大量 DAO 逻辑在基类） | 手工迁移 | 保留 | 代价高 |
| ③ 换 SQLDelight | 打破 | 改写 `.sq` | **丢失** | 代价最高 |
| ④ DAO 接口抽象 | **要改三端** | 复制 | 保留 | 实体层 `@Entity` 躲不掉，会引入 19 组 expect/actual |
| ⑤ 手写 19 个 DAO / 220 方法 | 不动 | 手写 | **风险最高**——编译能过但行为不一致 | **被 ⑤' 取代** |
| **⑤' 移植 Room runtime 源码 + 复用生成代码** | **不动** | **Room 自己生成** | **同源** | **采用** |

⑤' 与被否决的 ① 的区别：① 是 fork **room-compiler**（注解处理器，复杂且要处理 KSP）；⑤' 只搬 **runtime 源码**，编译器仍用官方 —— 三端的注解处理一行不动。

### 4.2 机制

**① 按 target 替换依赖**（`ohos/shared-ohos/build.gradle.kts` 与 `ohos/hmp-native/build.gradle.kts` 各写一遍）：

```kotlin
configurations.configureEach {
    if (name.startsWith("ohosArm64") || name.startsWith("ohosX64")) {
        resolutionStrategy.dependencySubstitution {
            substitute(module("androidx.room:room-runtime"))
                .using(project(":room-runtime-ohos"))
        }
    }
}
```

⚠ **必须每个消费方都写**：`dependencySubstitution` **不跨项目传播**。`hmp-native` 依赖 `shared-ohos` 后，传递进来的 `room-runtime` 会在 `hmp-native` 自己的 configuration（`ohosArm64CompileKlibraries`）里重新解析，那时 `shared-ohos` 的替换规则不适用 —— 报 `No matching variant`。

**② `:room-runtime-ohos` 是 Room runtime 源码的 ohos 移植**（包名保持 `androidx.room`）：

| 来源 | 文件数 | 去向 |
|---|---|---|
| room-common `commonMain`（纯注解） | 41 | `commonMain` |
| room-common `nativeMain` | 1 | `ohosMain` |
| room-runtime `commonMain` | 37 | `commonMain` |
| room-runtime `jvmNativeMain`（iOS/Desktop 共用的 `actual`） | 11 | `ohosMain` |
| room-runtime `nativeMain` | 8 | `ohosMain` |
| androidx.collection（见 §4.3） | 12 | `commonMain` 6 / `ohosMain` 6 |

**③ 直接复用 Room 生成代码**（`ohosMain` 的 srcDir）：

```kotlin
kotlin.srcDir("../../shared/build/generated/ksp/iosSimulatorArm64/iosSimulatorArm64Main/kotlin")
```

⚠ 必须在 **`ohosMain`** 而不是 `commonMain`：生成目录里的 `AppDatabaseConstructor.kt` 是 commonMain `expect object` 的 **actual**，放 commonMain 会报 `'expect' and corresponding 'actual' are declared in the same module`。

⚠ 这是**主构建的 KSP 产物**，不在 git 里 —— ohos 构建前必须先跑一次主构建的 KSP 任务。好处是 SQL / 绑定 / 映射与三端**同源**，Room 升级自动同步。

**④ 建表零手写**：`AppDatabase_Impl` 的 `RoomOpenDelegate` 自己建 18 张表 + 17 个索引，**不需要从 `11.json` 提取 DDL**（原方案 ⑤ 需要）。

**⑤ 不需要 Migration**：ohos 是首版、无存量库，`user_version` 直接是 11。但 `addMigrations(*ALL_MIGRATIONS)` 仍与三端逐行对齐保留（理由见三端同处注释：宁可打不开也不静默清库）。

### 4.3 为什么搬 androidx.collection

Room 的 `RelationUtil.recursiveFetchLongSparseArray` 与 `ConnectionPoolImpl` 用 `LongSparseArray` / `CircularArray`，且**生成代码会传 `LongSparseArray`**（签名不能改）。

私仓的 `collection-ohosarm64` 依赖 `kotlin-stdlib 2.2.21-1.0.0`（**A 线**），与 B 线 2.4.21 混用有 klib ABI 风险 —— 所以搬源码（12 个文件，含 POSIX mutex 锁）而非依赖。

`androidx.annotation` 则**用真 ohos 变体**（`1.10.0-0.1.0-03`）：它的 `ohosArm64Api` variant **无依赖**（纯注解元数据），不存在 ABI 风险。

### 4.4 验证结果（Phase 2 已达成）

`hmpDbSelfTest` 在**模拟器上端到端跑通**（不是只编译）：

```
open=ok; insert1=1; query=ok(id=1,pinned=false,cover=null);
flow0=1; flowSizes=[1, 2]; update=ok; ALL-OK
```

| 验证项 | 结果 |
|---|---|
| 建库（18 表 + 17 索引，`RoomOpenDelegate` 自动创建） | ✅ |
| `@Insert` + `autoGenerate` 主键回填（`last_insert_rowid()`） | ✅ `insert1=1` |
| 类型映射（`Long` / `Boolean` / 可空 `String`） | ✅ `pinned=false, cover=null` |
| **Flow invalidation**（trigger-based） | ✅ `flowSizes=[1, 2]` —— 写入后第二次发射 |
| `UPDATE` 语义 | ✅ |

**这消掉了原方案 ⑤ 的最大风险**：「220 个方法编译能过但行为不一致」—— 现在 SQL、绑定、映射全部由 Room 自己生成，与三端同源。

### 4.5 未来合并路径

Room 出 ohos 变体后：**删 `:room-runtime-ohos` 模块 → 删 substitution → 删生成代码的 srcDir**。commonMain 与三端从头到尾没动过，合并是「删代码」而非「改代码」。

⚠ 唯一需要跟进的是 **Room 版本同步**：`:room-runtime-ohos` 的源码是 2.8.3 的快照，主构建升 Room 时要重新搬一次（脚本化即可）。

## 5. 阶段划分与判据

原则：**先证伪，再投入**。

### Phase 0 — 依赖制品核查 ✅ 已完成

**判据**：产出「能过 / 不能过 / 需自建」三态清单，每项附解析证据。**已达成**。
**结论**：UI 复用路线成立；Room 是唯一致命阻塞；依赖树需整体升一代；nav3-runtime 需换 groupId。
**证据与过程**：[practice.md](practice.md) Phase 0。

### Phase 1 — 工具链 spike ✅ 已完成

| 判据 | 状态 |
|---|---|
| 1. `ohos/` 工程能配置通过 | ✅ |
| 2. commonMain 能在 ohos 编译（风险 1+2） | ✅ **双 ABI**，197 文件含 Agent 19.5k 行 |
| 3. shared-ui 双工具链兼容（风险 3） | ✅ **排除**——HMP 用法与 nav3 1.12.0 兼容，同一份源码两边可用 |
| 4. stub + substitution（方案 ⑤ 地基） | ✅ 真依赖 + substitution + 真实代码 |
| 5. 空 Compose 页面走通 `.so` → N-API → HAP → `hdc` | ✅ **安装 + 运行日志验证通过**（双 ABI） |

**已排除的三个架构级风险**：stub + substitution 机制、ohos variants 缺 `MetadataElements`、nav3 跨 11 个 minor 的双工具链兼容。

**交付链路已定型**：Kotlin `.so` **不进 CMake 链接**，由 `napi_init.cpp` 运行时 `dlopen` + `dlsym` 加载；version-script 控制导出面（实测只导出 `hmpHello`）。两侧完全解耦——`hmp-native` 不需要知道 DevEco，`build-profile.json5` 也不需要配 Kotlin 产物。

**签名**：模拟器**不需**签名（实测未签名 HAP 直接 `hdc install` 成功）；真机需 DevEco 自动签名。

**证据与 12 个坑**：[practice.md](practice.md) Phase 1。

### Phase 2 — 数据层落地（✅ 完成，2026-12-06）

**已完成**（方案 ⑤'，见 §4）：

- Room runtime + room-common + androidx.collection 源码移植到 ohos（`:room-runtime-ohos`，110 个文件 / 11,262 行）
- 复用 Room 生成的 19 个 `*_Impl.kt`（10,392 行，**零改动**）
- `DatabaseBuilder.ohos.kt`（`getDatabaseBuilder` / `getRoomDatabase`，与三端逐行对齐）+ `databaseFileExists`（posix `access`）
- **DataStore 真实现**（`createWithPath` + okio ohos 变体）+ `PlatformTime`（POSIX `gettimeofday`）+ `DeviceMusicScanner`（POSIX 遍历 + `AudioFormats` 白名单；标签解析 P3-4 起已接 `:tag-parser` 纯 Kotlin 解析器）
- **Repository 第 4 份镜像**：`MusicRepositoryImpl` / `SettingsRepositoryImpl` / `BackupFileRepositoryImpl`（R47 风险 +1，逐文件标注）
- **Koin DI**：`OhosModules.kt`（`ohosPlatformModule` + 幂等 `initKoinOhos`，Koin 4 无 `GlobalContext`，实例由模块持有）
- **`hmpStart`（`@CName`）**：沙箱目录 → Koin 装配 → DataStore roundtrip → AppDatabase + 3 仓库解析
- **运行期验证全绿**：`hmpDbSelfTest`（机制级）+ `hmpDaoSelfTest`（**18 DAO 业务级**，独立 `dao_selftest.db`）+ `hmpStart` 三段模拟器端到端 ALL-OK

**deprecation 处置（修正原计划）**：`readUTF8Line` / Kermit `withTag` **不迁移** —— ohos fork 的 API 新于主构建（ktor 3.1.1 / kermit 2.1.0 无 `readLine` 与 throwable-first overload），commonMain 迁移会弄断三端；留编译警告，主构建升级时一并做。

（`:room-api-stub` / `:stub-smoke` 已于 2026-12-05 删除——被 `:room-runtime-ohos` 取代。）

**判据**：18 张表可建库（✅）；DAO 行为与 Room 一致（✅ 机制 + 18 DAO 业务级验证 ALL-OK）。

**证据与坑**：[practice.md](practice.md) Phase 2 两节。

### Phase 3 — `shared` 平台层

**动作**：把 Phase 1 的 14 个 actual 桩换成真实实现（`DateFormats` 10 个本地时区函数 / `WallClock` / `MusicTagParser` 走纯 Kotlin 解析器 / `SecureStorageHelper` 走 HUKS / `DataStoreFactory` 由应用层传路径 / `currentTimeMillis` 用 Unix epoch）。

**判据**：expect 四端 1:1:1:1 无孤儿（14 个宿主文件 / 26 处声明）。

**✅ 已完成（2026-12-06）**：P3-0 尖刺（时区无需打包 tzdata；HUKS 平台 klib 免 def）；P3-1 `hmpStart(filesDir, tzId, lang)` 五处同步；P3-2 时区/语言全家 + `hmpPlatformSelfTest` 装机 `PLATFORM-SELFTEST-OK`；P3-3 HUKS `SecureStorageHelper`（AES-256-GCM、密钥不出 HUKS、getentropy 随机 IV、**跨进程解密**）；P3-4 纯 Kotlin `:tag-parser`（7 格式 28 host 单测）+ 扫描接线，装机 `SCAN-SELFTEST-OK 8 tracks`；**P3-5 最简导入**：`documentViewPicker` 多选 → fs 拷进 `filesDir/music/`（手工 offset 循环 + size 校验）→ 新 `@CName("hmpScanLibrary")` 走同源扫描链路，装机 `SCAN-OK: library=9 added=1 ... importedPath=1 tags=[t=Mp3 Title|a=Mp3 Artist|d=5004|br=128|sr=44100|fmt=MP3|cover=true]`；**P3-6 收尾**：`MusicTagEditor` 按 iOS 同策略 `Result.failure` + `PlatformLog` 落 hilog。全部证据与坑见 [practice.md](practice.md) Phase 3 一节。

**注意**：R47（三端整文件镜像零防护）会从 3 份变 4 份，本阶段未做 commonMain 下沉（硬约束：不动主构建）；列为后续债。

### Phase 4 — `shared-ui` 平台层（主体完成，判据运行期受限）

**动作**：`:shared-ui-ohos` 只读引用 193 个 commonMain 文件 + composeResources 软链；9 宿主 / 12 声明的 ohos actual（时区/文件/路径/图片/触觉/底栏/状态栏/ScrimDialog）；三件平台接口实现（`OhosPlaybackController` 空桩 / `OhosAlbumArtPixelsLoader` skiko / `OhosPlatformServices` 闭包桥）；`ohosUiModule` DI 装配。

**判据**：DI 图在鸿蒙端可启动（对标 `KoinGraphVerificationTest`）。
**状态**：编译期 ✅（双 ABI 编译通过；`OhosKoinGraphVerificationTest` 源码编译通过）；运行期 ⚠ 阻塞——test 二进制链接缺 full skiko native 符号（见 §7）。Phase 3 的 .so/HAP 全判据回归无回退。

### Phase 5 — ArkTS 壳与桥接

**动作**：对标 22 个 Swift 文件 / 2,937 行，做 ArkTS 壳 + N-API 桥；播放引擎（`AVPlayer`）与媒体会话（`AVSession`）。

**判据**：播放、暂停、切歌、seek、通知栏控制可用。

**状态（2026-12-09）**：UI 上屏 ✅ + 播放引擎 ✅ + AVSession ✅ + **命令回调与 EOS ✅（本轮收口）**。
- UI：`AppRoot` 全屏渲染音乐库页，真实曲目、滚动、导航、主题、字体正常。
- 播放：K/N 直连 NDK `OH_AVPlayer`（K/N 自带 `platform.MediaKit.AVPlayer` 绑定，无需 cinterop def）；
  `OhosAvPlayerEngine` + `OhosPlaybackController` 实现队列/模式/切歌/seek/进度轮询。
  装机 `CTRL-SELFTEST-OK playing=true pos=312->760 duration=270106 title=喜欢你 pause=true resume=true seek=30005`。
- AVSession：`OH_AVSession_Create` + MetadataBuilder + PlaybackState，通知栏会话激活（`avsession=true`）。
- **命令回调（本轮）**：`OH_AVSession_RegisterCommandCallback` 逐条注册
  PLAY / PAUSE / STOP / PLAY_NEXT / PLAY_PREVIOUS + `RegisterSeekCallback`（进度条）+
  `RegisterForwardCallback` / `RegisterRewindCallback`（快进快退）。
  回调是 `staticCFunction` 函数指针，只做投递（控制器内部自己 `scope.launch`）；
  **`userData` 传 null —— 不需要 `StableRef`**（状态全在 object 单例里）。
  未注册的命令（收藏 / 循环模式 / 音量）通知栏不显示对应控件（这些能力在 ohos 本就是空桩）。
- **EOS 自动切歌（本轮）**：`OH_AVPlayer_SetOnInfoCallback` 的 `AV_INFO_TYPE_EOS` → 控制器
  `onPlaybackEnded()`（切回播放协程）→ 按模式重播当前曲或切下一首；每次新建 player 都要重挂回调。
- **状态回写（本轮）**：`playOrResume` / `seekTo` / `clearPlaylist` / EOS 都回写
  `OH_AVSession_SetPlaybackState` + `SetPlaybackPosition`（命令来源可能就是通知栏，不回写系统会停在旧值）。
- 自测入口：`hmpAvSessionSelfTest` —— 直接调用注册给 C API 的 **真实函数指针**（pause/play/seek/next/prev），
  验证「指针有效 + 分发链路通 + 控制器真的执行」；四处桥面已同步（map / `napi_init.cpp` / `Index.d.ts` / `Index.ets`）。
- **已验证**：`shared-ui-ohos` + `hmp-native` 的 `ohosX64` 编译、`linkDebugSharedOhosX64` 链接成功，
  `llvm-nm -D` 确认 `hmpAvSessionSelfTest` 已导出。
- **待验**：① `ohosArm64` 编译链接（代码与 x64 同源，无平台分支，预期一致）；
  ② 装机跑 `hmpAvSessionSelfTest` 的 **OK 判定**（需真实曲目；合成样本无音频帧，见 practice.md 验证表）；③ release 链接（见 §7）。
  装机启动与 UI 上屏已验证通过（2026-12-09，见下「白屏根治」）。
- 仍不做：标签写入 / 悬浮歌词 / 音效（与 iOS 降级同策略：`canWriteTags=false` / `isSupported=false` / `audioEffectsSupported=false`，UI 已按能力隐藏入口）。

**补齐（2026-12-09，点检后）**：见 [practice.md](practice.md) 「Phase 5 补齐」一节。
- **收藏 / 标签 / 歌词 / 定时器** 从空桩改真实现：新增 `OhosPlaybackDeps` 启动注入点（`SettingsRepository` / `ManagePlaylistUseCase` / `CurrentPlaybackUseCase`），收藏 = 心动歌单增删（与 Android 同款），标签 / 歌词从库读，定时器本地倒计时到点暂停。
- **分享 / 选图 / 备份文件 / 封面选图** 四个死入口接通：`OhosPlatformServicesBridge` 升级为通用请求队列，导出换成 `hmpTakeRequest` / `hmpPostRequest`，ArkTS 新增 `RequestUtil.ets`。
- **后台播放**：`module.json5` 补 `backgroundModes: ["audioPlayback"]` + `KEEP_BACKGROUND_RUNNING` / `VIBRATE` 权限；`EntryAbility` 补长时任务与沉浸式。
- **触觉**：`OhosHaptics` 直连 NDK `OH_Vibrator_PlayVibration`。
- **启动顺序**：`hmpComposeDemo()` 从字段初始化器移到 `hmpStart` 之后（消除 `OhosAppPaths.require()` 的隐式时序依赖）。
- 新增验收自测 `hmpPlatformBridgeSelfTest`（deps 注入 + 请求桥闭环 + 收藏落库 + 定时器）。
- ✅ **已实测（2026-12-09，x86_64 模拟器 / debug）**：x64 编译 + 链接通过；hvigor 打包 BUILD SUCCESSFUL（`EntryAbility` 的 wantAgent / 长时任务与 `RequestUtil` 的三个 picker / 隐式 Want 全部编译通过）；装机 `BRIDGE-SELFTEST-OK`（deps / 请求桥闭环 / 收藏真落库 / 定时器四段全绿）、AVSession `callbacks=true` + `cmds=5`（五条命令全送达）、后台播放锁已获取。详见 practice.md 验证状态表。
- ⚠ **仍待验**：arm64 与 release 链接；通知栏真实点击 / 分享面板 / 触觉实感的人工项；`ctrlSelfTest` / `avSessionSelfTest` 的 OK 判定需导入**真实曲目**（合成样本无音频帧，AVPlayer 播不了）；多文件导入反馈的 UI 交互（进度条 / 结果提示 / 200 首上限）。

**白屏根治（2026-12-09，装机验证已过）**：补齐二改了 `strings.xml` 后，Gradle 重新生成 810 条 cvr 与访问器，但 DevEco 工程 rawfile 仍是旧 807 条副本 —— 运行时按新 `offset/size` 切旧字节，切出坏 base64，首帧 `Invalid symbol '<c>' at index 8` 白屏。与 12-07 的 CRLF 坑同源。根治：新增 `:hmp-native:syncOhosComposeResources` 自动同步（挂到 `prepareOhos`），rawfile 改为构建产物移出 git（见 §3 第 10 条）。**验证**：删 rawfile 后 5s 重建；重编 + 打包 + 装机恢复上屏（首页/推荐/探索/底栏全渲染），cvr 810 行 LF，日志无 `Invalid symbol` / `captured in composition`。证据见 practice.md「白屏根治」一节。

**注意**：7.7 比例布局体系与底栏恒 48dp 不依赖 Android 专有 API，对鸿蒙 UI 有利。

### Phase 6 — 资源、发版链与门禁（✅ 收口，2026-12-11）

**已完成**：

- **资源**：`syncOhosComposeResources` 自动同步 rawfile 的机制保留；新增只读任务 `:hmp-native:checkOhosComposeResourcesSync`，比较 preparedResources 与 HAP 工程 rawfile 的相对路径与 md5，专门拦「只跑 hvigor、没跑 Gradle 同步」造成的首帧白屏。实测同源 154 文件通过，人为改坏一个 rawfile 文件会失败并提示 `prepareOhos`。
- **静态闸门**：`scripts/check-design-tokens.py` 默认根扩到非 vendored 的 ohos Kotlin 源（不含 `:room-runtime-ohos` 这份上游快照）；ktlint 已覆盖 `ohos/**/*.kt`，本轮自动修复存量风格违规并给 vendored Room 快照加窄豁免（不在上游源码上跑 formatter）。`checkDesignTokens` 与 `ktlint check` 均绿。
- **Room 版本**：新增 `scripts/check-ohos-room-version.py --check`，校验 `gradle/libs.versions.toml` 的 `roomVersion`、`:room-runtime-ohos` 快照注释与 `:shared-ohos` 依赖字面量一致；当前统一为 `2.8.3`。自动解包 Gradle 缓存不做（构建机路径不同且不应静默覆盖 vendored 源码），手动刷新步骤记在 practice.md。
- **发版链**：决议**不扩展** —— 不改 `release.toml` / `sync-release.py` / 站点 / CI；鸿蒙保持独立版本（`app.json5` 为 `1.0.0` / `1000000`），与 iOS 一样源码自构建、无预编译 HAP。
- **文档索引**：按 [docs/README.md](../README.md) 搬家清单补入 `harmonyos/plan.md` 与 `practice.md` 的三层入口，根目录 README 项目文档段同步。

**判据**：文档索引已同步；本机 `prepareOhos` 双 ABI 链接与 hvigor `assembleHap` 已通过（unsigned HAP，仅 x86_64 打包，HAP 内 154 个 compose rawfile 与本地逐字节同源），装机因 `hdc list targets` 为空未执行，见 practice.md。release 链接、真机签名、真实曲目自测、导入反馈交互与人工项不在本期判据内。

### Phase 7 — 测试发现、分析与修复（未开始，2026-12-11 立项）

**目标**：以 Phase 6 的 x86_64 unsigned HAP 为基线做一轮完整测试；每个问题按「复现 → 定位 → 修复 → 回归」闭环，不允许把未定位的现象直接标成“已修”。本阶段只增补 plan，实测证据留到执行时在 practice.md 逐项追加。

**测试范围（按优先级）**：

1. **T1 装机与首帧**：`hdc list targets` 非空后 `hdc install -r` + `aa start`；截图确认首页/推荐/探索/底栏渲染，日志无 `Invalid symbol` / `captured in composition`。Phase 6 只完成构建，未装机。
2. **T2 核心行为**：导入真实曲目 → db / dao 18/18 / TZ / HUKS / PLATFORM / SCAN 自测 → `ctrlSelfTest` / `avSessionSelfTest` 的 OK 判定。先 `hdc uninstall` 保证干净沙箱，避开 `importSelfTest` 与队列残留造成的假失败。
3. **T3 导入反馈 UI**：多文件选择时进度条、结果行（新增/跳过/失败）、失败原因、200 首上限；确认 IO 不跑在 UI 线程、导入中按钮禁用。
4. **T4 人工项**：通知栏真实点击、分享面板能否拉起、触觉实感、后台持续播放；真机可用时再验 arm64 HAP 与 DevEco 自动签名，不扩大 Phase 6「不进发版链」决议。
5. **T5 构建边界（按需）**：仅当 T1–T4 需要时复现 release 链接 OOM 并找绕行；默认仍走 debug，不作为交付前提。

**问题台账字段**：ID / 环境（模拟器或真机、ABI、debug 或 release）/ 复现步骤 / 期望 vs 实际 / 根因 / 修复 / 回归证据 / 状态。修复不得只凭“看起来好了”，必须附截图、日志或自测输出。

**判据**：T1–T3 全部有证据；T4 的人工项逐条标注“已验 / 阻塞原因 / 后续条件”；每个已修问题都有根因与回归证据，未解项留进 §7 / §8，不塞进“已修”。

## 6. 工作量量级

**估算，非承诺**。单人量级：

| 阶段 | 估算 | 实际 |
|---|---|---|
| Phase 0 制品核查 | 1–2 周 | **1 天**（脚本化核查） |
| Phase 1 工具链 spike | 1–2 周 | **1 天**（5/5 完成） |
| Phase 2 数据层 | 3–6 周+ | **2 天**（完成：机制 + DI + 18 DAO 业务验证全绿） |
| Phase 3 `shared` 平台层 | 2–3 周 | **2 天完成**（P3-0 ~ P3-6 全绿：双探针 / hmpStart / 时区语言 / HUKS 跨进程 / 标签解析器 / 导入 + 扫描真实链路 / 收尾） |
| Phase 4 `shared-ui` 平台层 | 2–3 周 | **主体 1 天完成**（193 文件 + 12 actual + 三接口 + DI 双 ABI 编译通过；运行期 DI 图判据受 skiko test 链接阻塞，见 §7） |
| Phase 5 ArkTS 壳与桥接 | 3–4 周 | **主体完成**（UI 上屏 / 播放引擎 / AVSession / 命令回调 / EOS） |
| Phase 6 资源与发版链 | 1–2 周 | **1 天收口**（索引 / 静态闸门 / Room 版本检查；发版链决议不扩展） |
| Phase 7 测试发现与修复 | 视发现量 | 未开始（装机 / 真实曲目 / 导入反馈 / 人工项） |

Phase 0/1 远快于估算，因为核查与 spike 都是脚本化 + 最小样例驱动。Phase 2 仍是最大变量。

## 7. 剩余风险

| 项 | 说明 | 处置 |
|---|---|---|
| ~~Room 语义复刻~~ | ~~220 个 DAO 方法；编译能过但行为不一致~~ | ✅ **已消除**——方案 ⑤' 直接复用 Room 生成的实现，与三端同源 |
| ~~Flow invalidation~~ | ~~16 处，需复刻 `InvalidationTracker`~~ | ✅ **已消除**——`TriggerBasedInvalidationTracker` 是纯 SQL trigger，实测 `flowSizes=[1, 2]` |
| ~~Room 版本同步~~ | `:room-runtime-ohos` 是 Room 2.8.3 源码快照；主构建升 Room 时要重新搬 | ✅ **Phase 6 已加 `scripts/check-ohos-room-version.py --check`**；漂移会红，手动刷新步骤见 practice.md；自动解包不做 |
| ~~生成代码依赖主构建~~ | ohos 构建依赖 `shared/build/generated/ksp/`（不在 git 里），需先跑主构建的 KSP 任务 | ✅ **Phase 6 已固化前置命令**：主构建 `:shared:kspIosSimulatorArm64Kotlin` → `ohos/` 构建；见 practice.md |
| ~~2 个 deprecation~~ | ~~`readUTF8Line`（Ktor 3.5.1）、Kermit `withTag`~~ | ✅ **结论：不迁移** —— ohos fork 新于主构建（ktor 3.1.1 / kermit 2.1.0 无新 API），commonMain 迁移会弄断三端；留警告，主构建升级时一并做 |
| **交付链路** | ~~`.so` → C ABI / N-API → ArkTS → HAP 签名 → `hdc`~~ | ✅ **Phase 1 已跑通**（双 ABI，含装机与运行日志） |
| **沙箱语义** | 无 `/usr/share/zoneinfo`，时区须走 `@ohos.i18n` + 内置 TZDB；路径必须应用层传 | Phase 3 |
| ~~CI 纳管范围（Phase 6 决议）~~ | 现有两个 workflow 均不跑单测、不编译 iOS（[TODO.md](../../TODO.md) R44），鸿蒙会重演同一处境 | ✅ **维持 R44「CI 先放着」**：不新增 workflow/job；只在本地静态闸门纳入 ohos，不改 `.github/workflows/**` |
| ~~sysroot 与 SDK 小版本差异~~ | ~~`sysroot-ohos-26.0.0.38` vs SDK `26.0.1.130`~~ | ✅ **已降级**——链接、打包、运行全通过，无需指定 DevEco NDK |
| **真机签名** | 模拟器不需签名（已实测）；真机需 DevEco 自动签名（登录华为账号） | Phase 6 决议：不进发版链、不产出签名 HAP；真机验证仍需用户手工签名 |
| **供应链单点** | 见 §2.4 | §8 未决问题 2 |
| **release 链接 OOM（Phase 5）** | `linkReleaseSharedOhos*` 抛 `Java heap space`（K/N 链接器跑在 Gradle 进程内；mac 上试到 10g 堆仍崩，当时未禁 phase） | 已加 `-Xdisable-phases=RemoveRedundantCallsToStaticInitializersPhase` + 新增 `ohos/gradle.properties`（`-Xmx6g`）；**`prepareOhos` 改为默认走 debug**（`HMP_OHOS_LINK_MODE=release` 才走 release）。release 本身 **未验证能过**，不作为交付前提 |
| **分享面板依赖系统应用（Phase 5 补齐）** | 分享走隐式 Want（本 SDK 无 systemShare）；面板能否拉起取决于系统有无可承接应用 | 模拟器可能没有；失败只记日志（`request failed type=SHARE_*`）。真机验证后再定要不要补 `@ohos.share` 路径 |
| **自测互相干扰（Phase 5 补齐）** | `importSelfTest` 把样本拷进 `filesDir/music/` 后，`SCAN-SELFTEST` 计数从 8 变 9；`ctrlSelfTest` 的队列残留会让 `avSessionSelfTest` 的 `idx` 偏移 | 验收时先 `hdc uninstall` 再装（干净沙箱）；或让自测各自清队列 |
| **Compose/Room 包冲突（Phase 4 新增）** | Compose 1.12.2 带的 `collection-internal` / `annotation-internal` 与 `:room-runtime-ohos` 源码移植的 `androidx.collection` / Room 用的 `androidx.annotation` **同包同名** → 混链报 KLIB duplicate unique_name / ld.lld duplicate symbol | 已用 `exclude` 解决编译期；两者不进同一链接产物（UI 不进 .so） |
| **skiko fork 制品 ABI 错配（Phase 4 新增，项目侧无解）** | `shared-ui-ohos` test 二进制链接失败，**根因不是缺库而是 ABI 签名不匹配**：Compose runtime 1.12.2 要 `SkRegion::getBoundaryPath(SkPath*)`（mangled `...P6SkPath`），full skiko `0.150.2-0.2.0-03` 的 `libskia.a` 提供的是 `getBoundaryPath()`（`...Ev`）—— fork 的 runtime 与 skiko 版本错配。fusionrenderer 变体是新 ABI 但不带 Skia core 静态库 | 已证伪全部项目侧修法（详见 practice.md Phase 4 坑 6）。判据降级为编译期 DI 完整性。真要跑运行期校验需 fork 侧对齐 skiko ABI + 修 skikoOverlay。**⚠ 这意味着 UI 尚未在真机/HAP 运行过（HAP 内无 skiko 库），Phase 5 必须正面处理** |
| **测试覆盖缺口（Phase 6 遗留）** | x86_64 HAP 已构建且资源逐字节同源，但装机、真实曲目自测、导入反馈 UI、人工项未验 | **Phase 7** 按问题台账逐项验证并修复 |

## 8. 未决问题

1. **私仓镜像**：是否在本仓 CI / 本机做 eazytec 制品镜像？单点供应链风险，建议做，需决定放哪（构建机本地缓存 / 仓内 git-lfs / 独立制品库）。
2. **鸿蒙端功能范围**：第一版是「与三端对齐」还是「最小可用」（先砍音效、Live Activity 对位、悬浮歌词）？

**Phase 6 已决议（不再挂账）**：文档索引已按 `docs/README.md` 搬家清单同步；鸿蒙不进发版链（`release.toml` / `sync-release.py` / 站点 / CI 均不动，源码自构建、无预编译 HAP）；静态闸门仅在本地纳入 ohos，维持 TODO R44 的「CI 先放着」决议。

## 9. 变更记录

| 日期 | 变更 |
|---|---|
| 2026-12-05 | 初版。基于可行性调查定路线 B，建 `feature/harmonyos`（base `b9e2b764`）。 |
| 2026-12-05 | Phase 0 完成。修订钉版矩阵，Room 确证无 ohos。 |
| 2026-12-05 | Phase 1 完成 4/5。三个架构级风险全部排除；数据层定方案 ⑤；新增硬约束 8、9。 |
| 2026-12-05 | **拆分为 plan.md（计划，稳定）+ practice.md（实践，持续追加）**。本文不再承载实测过程与证据。 |
| 2026-12-05 | DevEco 26.0.0 + HarmonyOS SDK **26.0.1 Release** 装于外部磁盘 `/Volumes/F`；环境变量写入 `~/.zshrc`（备份 `~/.zshrc.bak-before-deveco`，配置源 [ohos/env-deveco.sh](../../ohos/env-deveco.sh)）。定 HAP 的 sdk 字段：compile/target = `26.0.1`，compatible = `6.1.1(24)`。 |
| 2026-12-05 | **Phase 1 收口（5/5）**。搭 `ohos/HMP/` 宿主工程（Bundle `com.hearablemusic.hmp`）；交付链路定型为 `dlopen` + version-script；双 ABI `.so` 链接、HAP 打包、`hdc install` + 运行日志全部验证通过。风险表：交付链路与 sysroot/SDK 小版本差异两条**已降级**，新增「真机签名」。未决问题删去第 1 项（已收口）。 |
| 2026-12-05 | **方案 ⑤ → ⑤'（重大变更）**。Phase 2 开工前发现 Room 生成的 19 个 `*_Impl.kt`（10,392 行）只依赖 ~14 个 Room 运行时符号，且 `InvalidationTracker` 是 trigger-based（不需 native hook）、Room runtime 源码仅 7,351 行 —— 于是**改为移植 runtime 源码 + 复用生成代码**，不再手写 220 个 DAO 方法。§4 整节重写。 |
| 2026-12-05 | **Phase 2 数据层机制跑通**。`:room-runtime-ohos`（110 文件 / 11,262 行，含 room-common / room-runtime / androidx.collection）双 ABI 编译通过；`shared-ohos` 接入生成代码；`hmpDbSelfTest` 在模拟器端到端验证通过（建库 / 主键回填 / 类型映射 / **Flow invalidation `flowSizes=[1, 2]`** / UPDATE）。风险表：Room 语义复刻与 Flow invalidation 两条**已消除**，新增「Room 版本同步」「生成代码依赖主构建」。 |
| 2026-12-05 | 删除已被取代的 `:room-api-stub` / `:stub-smoke`（Phase 1 产物）。`ohos/` 现存 4 个模块：`:shared-ohos` / `:shared-ui-smoke` / `:hmp-native` / `:room-runtime-ohos`；删除后重新编译验证通过。未决问题删去「清理已被取代的模块」。 |
| 2026-12-06 | **Phase 2 收口**。`hmpStart`（Koin DI + DataStore roundtrip + AppDatabase + 3 仓库解析）、`hmpDbSelfTest`、`hmpDaoSelfTest`（18 DAO 业务级）三段模拟器端到端全绿。新交付：DataStore / PlatformTime / DeviceMusicScanner 真实现、Repository 第 4 份镜像、`OhosModules`（Koin 4 无 `GlobalContext`，实例由模块持有）、`HmpStart`。风险表：deprecation 条目收口为「不迁移」（主构建版本更旧，commonMain 迁不动）。 |
| 2026-12-06 | **Phase 3 P3-0 ~ P3-4 完成**（详见 practice.md）：双探针 / `hmpStart` 注入 / 时区语言 `PLATFORM-SELFTEST-OK` / HUKS 跨进程解密 / `:tag-parser` 7 格式 28 单测 + 扫描接线 `SCAN-SELFTEST-OK 8 tracks`。 |
| 2026-12-06 | **Phase 3 P3-5 完成**：`documentViewPicker` 多选 → `MusicImport.ets` 手工 offset 循环 + size 校验拷进 `filesDir/music/` → `@CName("hmpScanLibrary")` 走同源扫描；四处桥面同步（map / napi_init.cpp / Index.d.ts / Index.ets）；装机 `SCAN-OK: library=9 added=1 importedPath=1 tags=[t=Mp3 Title\|a=Mp3 Artist\|d=5004\|br=128\|sr=44100\|fmt=MP3\|cover=true]`（重跑时 `saved=false added=0` 验证幂等）。 |
| 2026-12-06 | **Phase 3 P3-6 收口，Phase 3 完成**：`MusicTagEditor.ohos` 按 iOS 同策略 `Result.failure(UnsupportedOperationException)`（不提供入口后再报错）；`PlatformLog.ohos` 由 Kermit 桩改 `OH_LOG_PrintMsg` 落 hilog；双 ABI 重编译 + 重链 + 打包装机全链路复跑绿（db/dao 18/18、平台自测、扫描自测、`importResult` 均无回退）。 |
| 2026-12-06 | **Phase 4 主体完成**。新增 `:shared-ui-ohos`：只读引用 193 个 commonMain 文件 + composeResources 软链（插件只认标准路径）；9 宿主/12 声明 ohos actual；三接口 + `ohosUiModule`；双 ABI 编译通过。发现 Compose 栈与 Room 移植栈的包冲突（`collection-internal`/`annotation-internal` 同包同名），用 exclude 解决编译期。深挖 DI 图运行期校验阻塞：**根因是 fork 的 skiko ABI 错配**（runtime 1.12.2 要带 `SkPath*` 的符号，skiko 提供无参版本），非缺库；已证伪全部项目侧修法，记为 §7 风险。**注意：HAP 内无 skiko 库，UI 代码尚未在真机运行过**，Phase 5 须正面处理。Phase 3 .so/HAP 回归全绿。 |
| 2026-12-09 | **Phase 5 收口（命令回调 + EOS）**。`OhosAvSession` 逐条注册 PLAY/PAUSE/STOP/PLAY_NEXT/PLAY_PREVIOUS + Seek + Forward/Rewind 回调（`staticCFunction`，`userData` 传 null，**不需要 StableRef**）；`OhosAvPlayerEngine` 接 `OH_AVPlayer_SetOnInfoCallback` 的 `AV_INFO_TYPE_EOS` → 控制器自动切歌/重播；`playOrResume` / `seekTo` / `clearPlaylist` / EOS 全部回写会话状态。新增 `hmpAvSessionSelfTest`（直调真实 C 函数指针）并同步四处桥面 + 手工维护的 `libhmpmain_api.h`。`prepareOhos` 改默认 debug 链接（新增 `HMP_OHOS_LINK_MODE`），新增 `ohos/gradle.properties`（`-Xmx6g`）。**已验证**：`ohosX64` 编译 + `linkDebugSharedOhosX64` + `llvm-nm` 导出符号；**待验**：arm64、装机、release 链接。 |
| 2026-12-09 | **Phase 5 补齐（平台层接口全面接线）**。点检发现五类缺口并全部修完：死入口（分享/选图/备份/封面）、假实现（收藏/定时器）、壳配置（后台播放/沉浸）、触觉、启动顺序。新增 `OhosPlaybackDeps` / `OhosHaptics` / `RequestUtil.ets` / `hmpPlatformBridgeSelfTest`；导出由 pick 专用对换成通用 `hmpTakeRequest` / `hmpPostRequest`（五处桥面同步）。**未编译未装机**，详见 practice.md 同名一节。 |
| 2026-12-09 | **Phase 5 补齐二：多文件导入反馈**。主构建接口事件化（经用户同意破例改 `shared-ui`）：`pickMusicFiles` 改 `MusicImportEvent`（Progress/Finished），设置页加进度条/结果/失败原因，上限 50→200。三端零行为变化（Android/Desktop 走默认，iOS 旧桥回退）。已验证主构建 Desktop 编译 + ohos x64 链接 + 打包；装机验证当日晚些时候完成（见下条）。 |
| 2026-12-09 | **Phase 5 白屏根治 + 装机验证闭环**。补齐二的字符串改动导致 cvr 810 条与 rawfile 旧 807 副本错位 → 首帧 `Invalid symbol ... at index 8` 白屏。新增 `:hmp-native:syncOhosComposeResources` 自动同步（挂到 `prepareOhos`），rawfile 移出 git 改为构建产物，§3 加硬约束 10。**验证**：删 rawfile 后 5s 重建、md5 与 preparedResources 一致、HAP 内 810 行 LF、装机 UI 全渲染且日志无 composition 异常。Phase 5「装机待验」状态就此闭合；剩余待验收敛为 arm64/release/真实曲目自测/导入反馈交互/人工项。 |
| 2026-12-11 | **Phase 6 收口**。按用户选择只做最小文档索引（未动 `AGENTS.md` / `ROADMAP.md` / `DEVELOP.md`）；`checkDesignTokens` 纳入 ohos 非 vendored 源，ktlint 存量违规自动修复、vendored Room 快照窄豁免；新增 `:hmp-native:checkOhosComposeResourcesSync` 与 `scripts/check-ohos-room-version.py --check`（room 字面量订正为 2.8.3）；决议鸿蒙不进发版链、CI 维持 R44「先放着」。HAP 构建回归与未决项见 practice.md。 |
| 2026-12-11 | 追加 **Phase 7 — 测试发现、分析与修复**：独立阶段承接 Phase 6 未验项，定义 T1–T5 测试范围、问题台账字段与“复现 → 定位 → 修复 → 回归”判据；本轮只改 plan，不动 practice。 |
