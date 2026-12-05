# AGENTS.md

> **改本文件前必须先得到用户明确同意。** 改它等于改所有 AI 协作者的行为，不自行编辑、不"顺手订正"。

面向 Claude Code / Codex / Cursor / Qoder 等所有 AI 协作者的**入口速查**：深入浅出讲清项目是什么、怎么搭、怎么跑、哪里不能碰。不是项目百科——架构细节去 `DEVELOP.md`，版本与功能状态去 `ROADMAP.md`，待办去 `TODO.md`，其余去 `docs/README.md` 的索引。`CLAUDE.md` 只是本文件的导入指针，不要往那边抄内容。

## 项目一句话

Hearable Music Player：纯本地跨平台音乐播放器，Android / Desktop / iOS 三端共用一套 Compose UI（`shared-ui`），播放引擎各端自研，AI 推荐与 Agent 是重心。**当前活跃线 = 7.7 比例布局体系重构**。

**产品边界**：纯本地。不做云同步、不引入账号、不做社交；AI 只用用户自填的 OpenAI 兼容 API。改动若突破这条线，停下问用户。

## 一、硬约束

1. **版本只改根目录 `release.toml`。** `gradle.properties`、iOS 三处（`project.yml` / `Info.plist` / `project.pbxproj`）、`site/js/config.js`、JSON-LD、`Anchor.kt`、ROADMAP 与站点 changelog 都是 `scripts/sync-release.py` 的派生点，禁止手改；改完跑 `./gradlew syncVersion`。
2. **文档与代码冲突时以代码为准。** 文档叙述无机器断言，只有版本派生点有。
3. **行号会过期。** 报告里的 `file.kt:123` 是当日坐标，动手前按符号名 grep。
4. **不要自己 `push` / 建 PR / 合并。** 发版流程见 `skills/release-prep/SKILL.md`，这几步交回用户。
5. **CI 不跑测试、不编译 iOS**，唯一守门人是本机 `preflight`；小改动不跑全量测试与门禁，那是发布前用的（见 §二）。
6. **`docs/archive/**` 只进不改**，是带日期的审查证据。
7. **UDF 只到页面层**：不要把 `UiState` / `onXxx` / `reduce` 推进 Agent 运行时（见 `docs/7_6/plan.md` §1.1）。

## 二、常用命令

```bash
./gradlew :android:app:assembleDebug          # Android Debug
./gradlew :desktop:app:run                    # Desktop 调试
./gradlew :shared-ui:compileKotlinDesktop     # 只编 UI
```

`HMP_BUILD_TARGET=android|desktop|all` 控制纳入哪些模块（默认 `all`）。

**测试用 `gradlew-smart` 包装脚本**，它按可用内存自动选堆档（`high` / `balanced` / `low` / `rescue`）；不能裸跑 `gradlew`，因为堆大小与并行度是 Gradle 启动期属性。需要固定档位用 `HMP_MEM_PROFILE=rescue` 之类的环境变量。

| 改动范围 | 要跑时跑哪个 |
|---|---|
| Domain / Agent | `./gradlew-smart.bat testCore` |
| UI | `./gradlew-smart.bat testUi` |
| 公共 API | `./gradlew-smart.bat compileAll`（**不编译 iOS 目标**） |
| UI 视觉 / 尺寸色值 | `./gradlew-smart.bat checkDesignTokens`（裸 `.dp/.sp`、硬编码色、M3 typography、动效裸值一律红） |
| `iosMain` / expect-actual | `./gradlew-smart.bat :shared:compileKotlinIosSimulatorArm64 :shared-ui:compileKotlinIosSimulatorArm64` |
| 全量 / 发版 | `testAll` / `preflight` —— **发布前或用户明确要求时才跑** |

`shared-ui` 的测试任务是 `testAndroidHostTest`（`testDebugUnitTest` 不存在）。测试报告在被依赖的底层任务目录：`build/reports/tests/<任务>/index.html`。

```bash
./gradlew syncVersion     # release.toml → 所有派生点
./gradlew preflight       # checkVersion + checkReleaseConsistency + checkDesignTokens + checkKtlint + testAll
./gradlew release         # 产物进 releases/
```

`sync-release.py` 子命令：`inspect` / `sync --write|--check` / `notes` / `version` / `assets` / `collect` / `mark-void`。注意 `sync --check` 只证明"抄对了"，不证明"写得对"——发版前读一遍 `notes` 输出，逐条找反证。

## 三、架构鸟瞰

```
shared/          KMP 业务层（domain + data），com.hmp
shared-ui/       Compose Multiplatform UI + ViewModel，三端共用
shared-ios/      iOS 聚合框架（shared + shared-ui → sharedIos）
android/app + android/core-player      Media3 ExoPlayer
desktop/app + desktop/core-player      FFmpeg + JNA 自研引擎
ios/             Swift 原生壳 + CocoaPods
storybook/       设计沙盒，不在构建图
```

依赖方向：`shared-ui → shared`；各端 app → `shared` + `shared-ui`；`ios → shared-ios`。

**分层**：UI（三端共享 commonMain）→ ViewModel（`koinViewModel()` + StateFlow）→ Domain（UseCase + 领域模型）→ Data（Repository + Room + Ktor）→ 播放引擎（各端）。DI 全端 Koin，UI 的 `viewModel {}` 集中在 commonMain 的 `di/UiViewModelModule.kt`（单一真源），新增 / 拆分 VM 只改这一处。

## 四、当前重点：比例布局（7.7）

核心判据：**布局由设备场景决定、尺寸由父容器比例决定、字号同在比例链上；窗口宽度只判场景，不直接乘到任何尺寸上。**

- 规范真源：`docs/spec/hmp-proportional-layout.md`（14 条硬规则 + 三套场景 + 样板参数）。
- `hmp-design.md` 是 7.3 存量体系，对已接入 `ProportionalBox` 的页面不适用；但颜色 / 动效 / 毛玻璃 / 9 角色语义命名 / 零硬编码判据仍生效。
- 此前的「校准 / 形态调整」规格整体作废，只有 `docs/7_7/draft-2026-11-15/` 存档，不得作为依据。
- 底栏四件套恒 48dp，不接入比例体系。
- 验收硬门槛：Android 必做 + Desktop 至少一端（mac 即可），两端缺一不签收。

## 五、跨平台机制

`expect`/`actual` 按文件级 1:1:1 配对，三端无孤儿。平台差异在 UI 侧收口到 `ui/platform/` 的接口（`PlaybackController` 已冻结 / `AlbumArtPixelsLoader` / `PlatformServices`）。

- **`DeviceMusicScanner` 不是 expect/actual**：共享抽象是 `MusicRepositoryBase.performMusicScan()`，各端的 `object DeviceMusicScanner` 只是平台内助手。别把"三端对称"当保留理由。
- **iOS 是双桥**：Kotlin 侧 `IosPlaybackController` 持 StateFlow 状态面，Swift 侧 `PlaybackBridge.swift` 送命令 / 推状态。
- **聚合框架**只编 `iosArm64` + `iosSimulatorArm64`（`navigation3-ui` 无 `ios_x64` 构件，Intel 走 Rosetta）。
- 写 `iosMain` 不能凭 JVM 直觉：Foundation 的类方法与属性在 K/N 里是 category 扩展，必须单独 import。

### 三端播放引擎差异（改播放功能前先看）

| 能力 | Android | Desktop | iOS |
|---|---|---|---|
| 引擎 | Media3 ExoPlayer（裸 `Service` + `MediaSession.Builder`） | FFmpeg 子进程 + `SourceDataLine` | AVPlayer |
| 时长探测 | Media3 | `ffmpeg -f null -` 解码整首 | AVAsset |
| seek | 原生 | 杀进程重启 `-ss` | 原生 |
| gapless | — | 无 | 无 |
| 音效 | Equalizer / BassBoost / Virtualizer / Reverb | 空桩 | 部分 |
| 封面取像素 | Coil | Skia 采样 | Skia |
| 标签解析 | JAudioTagger | JAudioTagger | AVAsset 经 Swift 桥 |
| 锁屏 / 媒体键 | 有 | 仅托盘菜单 | 有 + Live Activity |

Android 的音乐扫描在 `:shared`（不在 core-player）。Linux 只发 DEB。macOS app image 无 `bin` 目录，`injectFFmpeg` 归一化到 `java.home`。

## 六、AI Agent 子系统

这是项目重心，不是附加功能。设计资料见 `docs/archive/7_x/7_2/design/agent.md`。

- **编排**：`MasterAgent` 是门面，ReAct 引擎是 `runtime/ReActLoop.kt`（只服务 Master 主对话）。循环无步数上限，退出靠最终回答 / 调用失败 / 配额拒绝 / StopSignal；配额耗尽风险见类注释。下游：`LlmCallExecutor` + `ToolCallExecutor` + `PolicyGuard` + `ConfirmGate` + `AuditLogPort` + `PresenceBus` + `StopSignal` + `TokenMeter`。
- **健康门控**：`AgentHealthChecker` 查 LLM 配置 / 配额、曲库非空、记忆开关，`AgentHealth` 按 master / radio / enrich / hello 分桶判额度；冷启动、配置变化、曲库变化、回前台四个节点重检。
- **子 Agent**：`HelloSubAgent` / `RadioSubAgent` / `EnrichSubAgent`（后者绕过 ReActLoop 走单次 LLM），契约见 `runtime/sub/shared/SubAgent.kt`。三个 `runLoop` 都有 `try/finally` 终态出口，Master 消费终态做清账审计、不自动重开。
- **工具**：`tool/spec/ToolNames.kt` 声明全部工具名，能力控制工具（`radio_*` / `enrich_*`）在 `initialize()` 动态注册。数量和注册真值以代码为准。
- **LLM**：单一 OpenAI 兼容契约 `LlmTransport.streamChat(): Flow<LlmEvent>`，全程 SSE。设置页给 DeepSeek / OpenAI 预设，端点模型可自填但必须兼容 OpenAI 协议。
- **状态所有权**：单一写者 / 不可变出口 / 事件单消费 / 终态可恢复，四条约见 `docs/7_6/plan.md` §3.1。
- **F10 语音会话挂起**，别顺手实现。

## 七、数据层

- Room KMP，`exportSchema = true`；迁移集中在 `AppDatabase.ALL_MIGRATIONS`，三端 `DatabaseBuilder.*` 统一 `addMigrations(*ALL_MIGRATIONS)`，**不得逐端手抄名单**（漏一端就是单端升级崩溃）。改 schema 必须同时补迁移 + 重导 schema json + 同步测试版本常量。三端都去掉了 destructive 兜底：忘了写迁移 = 线上硬失败。
- 降级有守卫但**没有 Room 回调**：`AppDatabaseGuard` 在 build 前探 `PRAGMA user_version`，库比代码新就分流到提示页。
- `music.isDeleted` 有两个成因（用户移除 / 扫描未见），用户意图单独记在 `userInfo.removedByUser`；恢复走 `RestoreToLibraryUseCase`。
- **排序只有一个入口、键是枚举**：`MusicRepository.getAllMusicInfoAsList(MusicSortKey, SortDirection)`，实现只在 `MusicRepositoryBase` 一份。
- **音频白名单与时长下限只有一份**：`domain/music/AudioFormats.kt`。`MIN_TRACK_DURATION_MS` 只挡碎片，"读不到时长"的 null 一律收。能扫进来和能播不是同一个集合。
- 封面文件名是内容指纹（`CoverArtStore.fileNameFor`），不要按路径命名；曲目 id 的 `stableIdFor` 保持有符号 Long。
- 仓库接口：`MusicRepository` / `PlaylistRepository` / `SettingsRepository` / `BackupFileRepository`，实现按平台三份镜像（基于 `MusicRepositoryBase.kt`）。
- Ktor 只用于用户自填的 AI API，无网络取曲；DataStore 存偏好，`SecureStorageHelper` 存 API Key。

## 八、已知地雷（写代码前必读）

完整台账在 `TODO.md`；这里只列不知道就会踩的：

- **测试源集**：`shared-ui` 的 `androidHostTest` + `desktopTest` 都要挂，`commonTest` 同时进两者。挂了测试任务不等于它有内容——看 `build/test-results/<任务>/TEST-*.xml`。
- **`maybeDepends` 在错目标下静默丢依赖**：`HMP_BUILD_TARGET=desktop` 跑 `testAndroid` 必绿且零工作。
- **新增 NavKey 动三处**：`Routes.kt` 声明、`HmpNavBackStack.kt` 的 `subclass`、`NavigationGraph.kt` 的 `entry<>`。`NavRegistrationGateTest` 守这道关；4 个 Tab key 由 pager 承载，是显式豁免名单。
- **DI 图校验只覆盖必传依赖**，带默认值的构造参数被当可缺省；新加 `single` 还要本机跑一次启动。
- **批量写事务自己包**：导入走 `TransactionRunner`，歌单走 `PlaylistItemDao` 的 `@Transaction`；设置走 DataStore，进不了 Room 事务。
- **版本号读不到会静默回落错误值**；`copyToReleases` 找不到产物只 `println` 不失败。
- **两套同名枚举**（domain 与 DAO 实体）：混进同一个 `mapOf` 会推成 `Any`，编译过、查找永不命中。
- **静态闸门**：ktlint / `check-udf.py` / `checkDesignTokens`；没有 detekt / spotless / git hooks。
- 平台待办：iOS 扫描目录是空壳（R40）、歌词设置双存储（R42）、iOS 密钥是 XOR 伪加密（R10）、iOS 密钥 / podspec 生成物等见 `TODO.md`。

## 九、版本与分支

- 真源 `gradle/libs.versions.toml` 与 `release.toml`；技术栈快照见 `DEVELOP.md`。
- 包名：Android `com.hearablemusic.player` / Shared `com.hmp` / iOS `com.hearablemusic.HMP`。
- `master` 保护分支，只经 `release/X.Y.Z` 的 PR 合入；开发线 `feature/<线>` 长期存在；`release/*` 必须三段式，**开发线别取 `release/` 开头**（会触发 `checkVersion` 必红）。无 `develop-*` 分支。
- 发版链：`feature/<线>` → `release/X.Y.Z` → 改 `release.toml` → `syncVersion` → 本机 `preflight` → PR → 合并触发 `release.yml`。

## 十、文档索引

| 想知道什么 | 去哪儿 |
|---|---|
| 项目介绍、安装使用 | `README.md` |
| 版本历史与功能状态 | `ROADMAP.md` |
| 现在做什么、优先级 | `TODO.md` |
| 技术架构与开发流程细节 | `DEVELOP.md` |
| 本文档的扩展索引 | `docs/README.md` |
| 版本号规范 / 发版清单 | `docs/spec/hmp-release.md` |
| 发版工序（agent 执行） | `skills/release-prep/SKILL.md` |
| 比例布局规范 | `docs/spec/hmp-proportional-layout.md` |
| 设计系统 / 日志规范 / Room 配置 | `docs/spec/hmp-design.md` / `hmp-log.md` / `docs/room-kmp-setup.md` |
| 归档材料（只进不改） | `docs/archive/` |
