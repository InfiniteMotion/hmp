# Hearable Music Player 待办事项

> 只保留未完成任务。已完成条目见 git 历史与 [ROADMAP](ROADMAP.md)。
> 每条格式：现状 → 动作 → 判据。**条目里的行号是书写当天的坐标，动手前先按符号名 grep。**

## 一、安全

> 会泄露或篡改用户数据，优先级最高

- [ ] **R10** iOS 密钥仍是 XOR 伪加密 + 明文密钥文件落在 `Documents/.keys`（与密文同目录、一起进 iCloud 备份），且用的是非 CSPRNG 的 `kotlin.random.Random` → 换 Keychain（`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`），Desktop 的 `KEYSTORE_PASSWORD` 硬编码另计。同时把 README「API 密钥加密存储」的口径改准。**判据**：`grep -r SecItem shared/src/iosMain` 命中且 key 不落沙箱文件；旧库能平滑迁移。**2026-11-14 进展**：README 的「API 密钥加密存储」口径已改为分平台说明，代码侧未动
- [ ] **R10 追加两条**（iOS 密钥，既有项扩账）：① `ios/HMP/project.yml:43` 开着 `UIFileSharingEnabled: true`，而密钥就在 `Documents/.keys`（`SecureStorageHelper.ios.kt:17-25`）→ 关文件共享或把密钥彻底移出 Documents；② 算法实际是 `xor`（`:57-70`）却把密钥文件命名为 `.aes_key`，属误导性命名，换 Keychain 时一并纠正。另记：三端密文互不可解，跨端恢复被 `runCatching` 静默吞（`SettingsRepositoryImpl.desktop.kt:239`）

## 二、正确性

> 用户可感知的缺陷或死组件

- [ ] **R11** 首轮对话在 `viewModelScope`(Main) 同步跑「画像就绪 + 全库快照 + 使用统计」→ 挪 `withContext(Dispatchers.Default)`，或首轮不阻塞（用旧画像异步刷新）。**判据**：首轮期间主线程无库级聚合（systrace / 日志埋点计时）
- [ ] **R12** 画像刷新的 `musicLabel` 聚合仍把全表 + 全量已删曲目拉进内存 groupBy（注释称「已改 SQL GROUP BY」的方法恰是漏改的那个）→ 换成已有的 `getTopLabelsSince` 一类 SQL 聚合。**判据**：该方法调用栈里不再有全表 `getAll`
- [ ] **R16** 撤销链路从未实装：审计只存 `argsHash`（不存参数与旧值）→ 数据层面无法还原「改了哪个列表、原内容是什么」；`AgentNoticeBar.onUndo` 全仓未传入、`AppRoot` 唯一分支 `showUndo=false`（挂载但永不显示的死组件）；`DialogConfirmGateAdapter` 的 STRONG_CONFIRM 二次确认是死代码。**另加一条本次修复留下的账**：修复前已写进白名单的不可逆工具项，策略上已被忽略，但设置页仍显示为「总是允许」→ 接出撤销列表时一并清掉。**判据**：删歌单后可从审计页一步还原；设置页显示的可撤销项与 PolicyGuard 实际生效项一致
- [ ] **R40** iOS 的扫描目录设置整体是空壳：`SettingsRepositoryImpl.ios.kt:189-190` = `flowOf(ScanDirectoryConfig())` + 空函数体的 save；`DeviceMusicScanner.ios.kt:28-42` 写死扫 Documents；`MusicRepositoryImpl.ios.kt:174-176` 构造时不接 `settingsRepository`（Android/Desktop 都真消费）→ 实装，或先在 iOS 撤下入口并共享侧按平台隐藏。**判据**：iOS 改扫描目录→重启→扫描结果随之变化，或该入口在 iOS 不可见

## 三、i18n

> 机械但量大，可与架构线并行

- [ ] **R13** i18n 三件事：① 泰语 **444/801** 条与默认英文逐字节相同（2026-11-14 实测；原记 454/789）→ 全量重译；② `shared-ui/src/androidMain/res/values*` 是 composeResources 的旧平行副本，未并入本轮新键且 12 语言缺 `karaoke_lyrics` → 收拢或删除；③ **f14 承诺的键集合校验脚本在仓库里根本不存在**，唯一的 `LangTest` 只测 LLM 词表不读 XML → 把「键集合一致 / 占位符逐条 / 未译率阈值」做成单测并挂 CI。**判据**：故意删一个键或写错 `%1$s`，CI 就红
- [ ] **R14** 中文直供 UI 收尾：电台 `actionText`/`phase`、Hello 的兜底模板与 60 条 `HelloGreetingProfiles` 保底文案、`HelloCardNarrative` 报告卡标题，都是 shared 侧拼好中文字符串经端口上屏（非中文用户在「建库」阶段整程见中文；LLM 未配置时兜底串必然命中）→ 端口传枚举或 `UiText.Res`，文案进 strings。**判据**：`grep` agent 子树无非注释中文字面量，且切到 en/th 后电台状态卡跟着翻
- [ ] **R25** `plurals` 未实现（实测 `plurals name=` 定义 **0 个**）而有 **57 处** `%1$d` 模板（2026-11-14 实测；原记 47）如 `songs_count`、`timer_minutes`，ru/ar 等语法必然错 → 引入 plurals 并迁移这批键。**判据**：`grep -c 'plurals name='` > 0 且这批键在 ru/ar 下按数量选对形式

## 四、架构

> 结构调整，需成批做，单笔收益低

- [ ] **R21** 注释与口径漂移（**taskbook 的打勾不可信，动手前以代码为准**）：~~`ToolNames` 注释「29 个」、`ToolCatalog`「34 实例=26+8DJ」~~（2026-11-11 已校准为 **38 = 30 基础 + 8 能力控制**；`ToolCatalog` 基础 29 + `capability_status` + 8 控制）、`SharedModules` 称 iOS 未提供 `AgentKeepAlivePort`（其实 `IosModules` 已提供）、`f12` 验收表四个 DAO 聚合零调用方却打 ✅、`f8` §7 的 W-T5/W-T6 未实装仍记完成、`f6` M6-T2 `PresenceEvent.SkipDetected` 与 `CloudQuotaExhausted` 零 emit、`f11` L1「三端启动即初始化」实为仅 Android → 逐条改文档或补实现，并把「工具数 / DAO 消费方」加进断言防回归
- [ ] **R22** 大文件拆分：`MasterAgent.kt`（本次修完 A1 后 1760 行，六职责混装，`init` 里还 `runBlocking` 读 DataStore）、`EnrichSubAgent.runLoop`（167 行 / 31 分支）、`RadioSubAgent.startRadio`（113 行 / 4 处队列写入，且 494 行处有 R-Phase 3 重做计划）、`HelloCardCoverflow`（283 行 / 45 分支）→ 优先拆 Master 的三套 SubAgent 生命周期管理
- [ ] **R24** 断点两套机制并存（`LocalWindowSizeInfo` 五页 vs `RadioConsole`/`HelloCardCoverflow` 自算 `BoxWithConstraints`），且 `AgentNoticeBar` 两档宽度同值 520.dp（分支退化）→ 统一到 `LocalWindowSizeInfo`。**判据**：agent 相关页只有一处断点来源
- [ ] **R28** 测试盲区：生命周期并发重入、`AgentScheduler` 仲裁循环、`ToolCallExecutor` 之外的 CE 吞没点（agent 域 `catch (Exception)`/`runCatching` 共 184 处，仅 4 处复抛 CE）、Hello 有效行为（现 4 例全是「零依赖构造不崩」）、`pauseResume_transitionsRunState` 把错误语义锁进了断言。**本次新增的两条 A1 用例只断言「不超时」，没断言旧实例确实被收摊；enrich/hello 同形改动也无等价用例** → 补这三块
- [ ] **R47** 三端镜像内容漂移零防护：32/29 两种正则口径下的 expect 声明都**文件级 1:1:1 配对无孤儿**（23 个 expect 宿主文件，android/desktop/ios 各 23 个 actual 宿主文件），问题是**整文件镜像**——`PlaylistRepositoryImpl.{desktop,ios}` 逐行 diff≈0、`SettingsRepositoryImpl.{desktop,ios}` 各 ~500 行、`getRoomDatabase`/`createJson` 三端各写一份迁移列表（漏一端就是单端升级崩溃）；平台源集 `.kt` 共 **107** 个（shared 20/20/23、shared-ui 15/13/16），其中 `*Impl*.kt` **12** 个只有 **2** 个有同名测试（都在 desktopTest），`shared/src` 无 androidHostTest / 无 iosTest → androidMain、iosMain 覆盖 **0**。已发生样本：`17d9d61`（A3 `enabled` 不落盘，修复需 3×4 行同步）→ `commonTest` 加源集扫描断言（每个 expect 名在三端各有含 `actual` 的同名文件）+ 把"三端刻意差异"收成 commonMain 白名单常量。**判据**：某端删掉一个 actual 文件即红；白名单外的"三端逐字相同"被识别为可下沉候选。 **2026-11-05 进展**：已下沉第一例 —— `stringToPinyinSortKey` 三端逐字相同，合进 commonMain 并删 3 个 actual（判据落在 `PinyinSortKeyTest` 5 例）；`shared` 的 `androidHostTest` 也已开启（X-06，10 例）。**自动闸门仍未做**：白名单比对与"逐字相同"检测都还没有脚本。**真正的下沉**（Settings/Playlist/Backup 抽 base）单列，见审查报告「刻意不做」
- [ ] **R51** 构建拓扑平铺：1582 行 build 脚本 / 无 convention plugin；root `build.gradle.kts` 540 行里发版链 **285 行（53%）**、`checkVersion` 自带 git shim 62 行、24 个自定义 task 中 **11 个** `notCompatibleWithConfigurationCache`（全仓 13）。实测重复只集中在 **3 段**：android JVM21+proguard 逐字 2 份（`android/app:73-83` vs `core-player:29-38`）、desktop targets+测试源集 4 份、`settings.gradle.kts:5-15` vs `22-32` 的仓库声明镜像 2 份 → 只值得抽这 ~60 行，其余发版 task 外迁脚本。**判据**：抽取后 `tasks --all` 与产物清单不变。**代价先写清**：build-logic 里失去 `libs.` 访问器；且抽象会掩盖"iOS target 集刻意不一致"（`shared:26-36` vs `shared-ios:27-41`）这类有意差异
- [ ] **R52** 三套构建图互不一致：`settings.gradle.kts:38-56` 用 `HMP_BUILD_TARGET` 条件 include，立论注释靠"configure-on-demand 下不配置该模块"，但 `gradle.properties:15-16` 已停用 COD → desktop 分支仍全量配置 `:android:core-player`，CI 能过只因 runner 预装 Android SDK；`build.gradle.kts:34-37` 的 `maybeDepends` 在错目标下静默丢依赖 → 本地(无 env)/CI(有 env)/IDE 三图取并集校验，或收敛成单一全图 + 任务级过滤。**最小可复现场景（当判据用）**：`export HMP_BUILD_TARGET=desktop` 后跑 `./gradlew testAndroid` **必绿**，而该任务实际零工作
- [ ] **R53** 发版真源链路的结构边界：① `sync-release.py` **写与核共用同一套正则** → 锚点位移类错误能同时骗过 `--check`，无独立 oracle；② `site/js/config.js` 取**首个** `version:`、`pbxproj` 全量替换 `MARKETING_VERSION`、ROADMAP 生成块内手改被无警告覆盖；③ 真源集不全：iOS build number 恒 `1`（`project.yml:51`）、部署目标三源（26.3 / 16.0 / 文档）、三套包名空间、`dmgPackageVersion="1"` → 引入独立 oracle（从产物侧读回真实版本比对），并决定 `pbxproj`/`Info.plist` 是否收敛成一份 `.xcconfig`（与 **R38** 同批）。**判据**：故意把某个派生点的锚点位移，核对会报错而不是静默通过
- [ ] **R54** 文档真值失真已影响对外：审查确认 **14 条失真**（逐条见审查报告 §四），其中一条**已随 v7.2.2 进入公开 Release Notes**——ROADMAP 写着"`release.toml` 已修正 README/CLAUDE/DEVELOP 版本口径与 Kotlin 2.3.21"，实际 `DEVELOP.md:273` 仍写 Kotlin 2.2.21 / `:276` 仍写 AGP 9.0.0（真值 2.3.21 / 9.1.1）、`CLAUDE.md:7` 与 `README.md:219` 仍写"最新 v7.2.1 / 下一版 v7.2.2 未开工"（v7.2.2 已发布）、`CLAUDE.md:296` 仍写 72001、`DEVELOP.md:473` 说 release 组 8 个（实为 10）、`CLAUDE.md:85,88` 教的 `:shared-ui:testDebugUnitTest` 任务不存在（应为 `testAndroidHostTest`）、`README.md:83` 说 17 个 Swift 文件（实为 22）、`TODO` 的 I2 待删文件已删 → **与 R36 合并执行**：硬计数改脚本生成，散文只在标记段断言等值。**判据**：故意把 README 的版本改错，`sync --check` 或 pr-check 能红。**⚠ 2026-09-29 部分订正，判据仍未达成故不结案**：借建 `AGENTS.md` 之机，上列失真已按实物逐条改准（`CLAUDE.md` 掏空为 `@AGENTS.md` 指针、`README.md` 开发日志段版本口径、`DEVELOP.md` 全档 **24 处** —— 含 Kotlin/AGP/Gradle/SDK 版本、ktlint 三物不存在、JUnit 实为 `kotlin.test`、Git Flow 与 `develop-*` 分支不存在、版本号真源已移 `release.toml`、AppImage 已移除、任务数 26→27、release 组 8→10、Release Notes 不再取 ROADMAP、五个不存在的类名 `MusicScanner`/`ID3Parser`/`PlayControlViewModel`/`MediaSessionManager`/`MusicViewModel`）。**残留**：①「最新发布版本」这句散文**至今没有任何机器核对**，下次 bump 还会漂（这才是本条判据，归 **R36** 做）；② `DEVELOP.md` 学习资源段仍列 SwiftUI 文档与教程，而项目只剩 1 个 SwiftUI 文件；③ `docs/ktlint-integration.md` 的 `ci.yml` 前提失效已随 **R50**（7.4 结案）订正。**2026-11-14 再次校准**：README / AGENTS / DEVELOP / ROADMAP / docs/README 的版本与阶段段已跟随 7.6.0（含本轮复审与 bump），并校正 README 的 Swift 文件数 17→22、Android SDK 36→37、音乐标签编辑状态，以及 AGENTS §八 的静态闸门与测试源集口径；但「机器核对」判据仍未达成，本条继续挂账。**2026-12-01 v7.7.0 正式发行**：`README.md` / `ROADMAP.md` / `DEVELOP.md` / `docs/README.md` / `docs/spec/hmp-release.md` / `docs/google-play-publish-guide.md` 的版本与阶段段再同步到已发行口径（`AGENTS.md` 因改前须用户明确同意本次未动）；发版 skill 已补手工同步文档清单，但机器核对判据依旧未达成，本条继续挂账。**2026-12-05 v7.7.1 正式发行**：`README.md` / `ROADMAP.md` / `DEVELOP.md` / `docs/README.md` / `docs/spec/hmp-release.md` / `docs/google-play-publish-guide.md` 的版本与阶段段再同步到 v7.7.1 已发行口径（`AGENTS.md` 因改前须用户明确同意未动）；机器核对判据依旧未达成，本条继续挂账
- [ ] **R56** 依赖矩阵无人守：Coil2 与 Coil3 并存（`shared-ui:70-73`）、coroutines 主库 1.10.1 vs 测试 1.9.0、`koin-compose` 别名**只存在于注释里**（活雷）、alpha/beta 进生产、`android/app:7` 与 `core-player:5` 绕过 alias 硬编码版本、KSP 在两模块 apply 却零 processor → 加一条 catalog 使用率与一致性断言。**判据**：定义未用 / 使用未定义 / 同库多版本即红

## 五、发版链

> 与下一次 bump 同批做最省

- [ ] **R36** 门禁仍管不到 Markdown 叙述：`release.toml` → `syncVersion` 已接管**可机器判定**的派生点（`gradle.properties` / 站点 `config.js` + JSON-LD / iOS 三处 / `Anchor.kt` / 归档条目存在性），但 **README / CLAUDE 里「最新发布版本」这类自然语言没人核** —— 本轮就抓到三处漂移（DEVELOP 版本片段停在 7.2.0、CLAUDE 概述停在 7.1.0、README 写着"v7.2.1 发布中"而它早已发布）。**动作**：给 `sync-release.py` 加一个"版本号出现处"检查（只在明确标记的段落里断言等值，别去解析整篇散文），或约定这两处由 release-prep Skill 的第 ⑧ 步交给人改。**判据**：故意把 README 的版本改错，`sync --check` 或 pr-check 能红
- [ ] **R37** 发布**之后**的公开面核对还没自动化：本期做到"发布前预览 + CI 把最终正文打进日志"，但合并之后没人比对"线上 Notes 是否等于 `sync-release.py notes` 的输出""三端产物是否真的齐""站点是否已随本次发布部署"。**动作**：加 `verify-published` 子命令（拉 `gh release view` 的 body 与 assets 与 `release.toml` 比对），挂进 `release.yml` 发布后一步或 deploy-site 之后；也可做成 `release-ship` Skill，但那是"给 agent 的工序"，判据仍应落在脚本里。**判据**：手动把线上 Notes 改一个字，检查会红
- [ ] **R38** iOS 三处首次由脚本改写的验证缺口：`scripts/sync-release.py` 现在直接文本替换 `project.yml` / `Info.plist` / `project.pbxproj`（本机 Windows 只能做源码级核对）。**动作**：下次 bump 时在 macOS 上跑一次 `xcodegen generate` + 模拟器构建，确认 pbxproj 的 `MARKETING_VERSION` 改动没有被工程重载写回；通过后再决定是否按原 R34 的想法收敛成一份 `.xcconfig`（那能同时消掉 `Info.plist` 与 `pbxproj` 两处重复）。**判据**：`git diff` 里这三处与 `release.toml` 一致，且 Xcode 构建产物 `defaults read .../Info CFBundleShortVersionString` 等于版本号
- [ ] **R46** 生成的 podspec 入库且被 Windows 写成反斜杠：`shared-ios/shared_ios.podspec` 是被 track 的生成物（`shared/build.gradle.kts:29` 每次 cocoapods 任务重写它），当前工作树 `:45` 为 `spec.resources = ['build\compose\cocoapods\compose-resources']`（本地未提交改动），`spec.version` 恒 `1.0.0`，`.gitattributes` 无 `*.podspec` 规则 → 出库加 `.gitignore` / 入库补 `text eol=lf` / 改由 `pod lib lint` 现场生成，三选一并纠正反斜杠。**判据**：macOS `pod install` + 构建能取到 compose-resources（与 **R38** 同批实机验证）。**2026-09-29 扩账（订正 DEVELOP 时新发现的同类）**：仓库里其实有**两份**被 track 的生成 podspec —— 除 `shared-ios/shared_ios.podspec`（`baseName = "sharedIos"`，Podfile 真正集成的那份），还有 `shared/shared.podspec`（`:shared` 自己的 cocoapods 块生成，`baseName = "shared"`、`homepage` 是占位的 `github.com/hmp/shared`、`source` 为空）。后者**没有任何消费方**，属第三个"生成物入库"实例，处置方案与上面三选一同样适用；顺带 `spec.version` 两处都恒 `1.0.0`

## 六、挂起

> 不排期：待决策 / 待实机 / 已决议暂缓 / 功能增强

- [ ] **R17** 产品决策：`playlist_delete` 这类不可逆工具，当前实现 = **永远逐次确认**（A2 之后白名单不再放行）。要不要给「本次会话内免确认」这类介于一次性与永久性之间的折中档，需要你先定，再谈实现
- [ ] **R20** 死代码（**2026-11-14 收窄**：原记四条，实测两条已不成立）—— 已核销：`ToolRegistryView` **不是**死抽象，它被 `SubAgent` 基类持有、由 `Enrich`/`Radio`/`Hello`/`Master` 四个构造点传入并按前缀白名单实际过滤（`isToolVisible`/`allTools`/`find`/`llmSpecs` 均有调用）；`Capability.start/stop` 已随 P2 的 `CapabilitySnapshot` 整体删除。**仍欠两条**：① `continueRadio()` 全仓无外部调用（仅注释提及），`RadioSubAgent.kt:605` 是活代码里的死方法；② `ToolNames.ALL_BATCH_B` 零引用。**动作**：删 `ALL_BATCH_B`；`continueRadio()` 要么接进 Master 的续歌触发、要么删（当前续歌由 `ReActLoop` 内的 pool 重建路径承担，见 `:1058` 注释）。**判据**：两处删除后 `compileAll` / `testAll` 绿，且电台续歌行为不变
- [ ] **R29** 发版前必做的实机核验：① **A4 之后降级库的表现完全没测过** —— 三端都去掉了 destructive 兜底且没注册 `RoomDatabase.Callback`，拿一个 `user_version=10` 的库在三端各跑一次，按结果决定要不要加「库版本较新，请升回新版本或恢复备份」的提示；② `iosMain` 的 A3/A4 分支此前只做源码级核对（当时本机无 macOS 工具链；**现在已有 Xcode 27，可直接编译验证**）；③ F11 后台存活真机核验、iOS 锁屏 / Live Activity 交互核验（原 P7.46–P7.49）、三端首启引导实操
- [ ] **R44** 合入前闸门**不编译、不测试**（**2026-11-14 复测仍成立**：`pr-check.yml` 只有 `:65` 一处 `gradlew checkVersion checkReleaseConsistency`，另有 ktlint / `check-udf.py` / `sync --check` / FFmpeg 资产检查，**无任何 compile/test 任务**；`release.yml` validate 同样，三个 build job 全是打包，**CI 里没有 iOS job**）。**状态：用户 2026-09-30 决议「CI 先放着」→ 挂账不施工**，本条保留为判据备查 → pr-check 加 `HMP_BUILD_TARGET=desktop ./gradlew compileAll` + `:android:app:assembleDebug`；再加一个 macOS 编译 job。**关键省力点**：`shared/build.gradle.kts:86-91` 的 KSP iOS target 已配齐，`:shared:compileKotlinIosArm64` 是**零新代码**的 iOS 闸门；`commonTest` 依赖（`:77-83`）全是完整 KMP 构件，故 `:shared:iosSimulatorArm64Test` 能直接跑现有 commonTest。**判据**：故意提交一个语法错的 PR 会红。**注意**：落这条时必须给 job 加挂钟超时（`testAll` 曾出现同步死循环拖死 build，R31 已修根因，超时是通用防护）
- [ ] **C1** 播放速度：`PlaybackController` 扩 `speed` + 三端实现（Media3 `setPlaybackSpeed` / FFmpeg `atempo` / AVPlayer `rate`）+ shared-ui 控件。**判据**：三端 0.5×–2× 可播且时长显示随之校正
- [ ] **C2** 格式白名单统一到 commonMain 常量；iOS 补 opus（现 7 种 vs Desktop 9 种）。**判据**：三端读同一常量，无平台私有列表
- [ ] **C3** Gapless：Android 走 Media3 原生、Desktop 预加载下一曲、iOS 靠 AVPlayer 衔接。**判据**：连续专辑切歌无间隙
- [ ] **C4** Desktop 音效系统：FFmpeg avfilter 做 EQ / 低音 / 环绕，接共享 `AudioEffectViewModel`（Android/iOS 已有，Desktop 是空白）。**判据**：三端同一套 UI 与持久化参数
- [ ] **C5** ReplayGain：扫描器读标签 + 播放端应用增益（三端）。**判据**：开启后响度专辑间趋于一致
- [ ] **C6** 交叉淡入淡出（切歌 fade，三端引擎）
- [ ] **C7** Desktop 放行 DSD(DSF/DFF) / APE / WV（FFmpeg 原生可解）。**判据**：白名单 + 标签解析都不报错
- [ ] **C8** 待评估：bit-perfect 输出（Windows WASAPI 独占等，发烧友向）
- [ ] **C9** 待评估：桌面小组件（Android Glance / iOS WidgetKit）与手势操作 —— README 既定承诺
- [ ] **I1**（2026-09-29 按实物缩窄）技术元数据与内嵌歌词**已实装**：`MusicMetadataParserBridge.swift:75-130` 用 `estimatedDataRate` 供 bitRate、`CMAudioFormatDescriptionGetStreamBasicDescription` 供 sampleRate，歌词走 `commonMetadata` + 全格式二次扫描（`©lyr` / `USLT` / `UNSYNCEDLYRICS`）+ FLAC Vorbis comment 三次扫描。**仍缺**：① **同名 `.lrc` 文件查找**（现只有 `domain/lyrics/LrcParser.kt` 解析内容，没有去曲库目录找侧车文件）；② 年份 / 流派 / 音轨号 / 封面 四项在桥里传 `nil`。**判据**：iOS 详情页与歌词页字段与 Android 对齐，侧车 LRC 能加载
- [ ] **F10** 语音会话（`RealtimeVoiceTransport`）—— 方向 B 里唯一真正新增的传输层，需真实端点验证，与主线解耦、未开工；端点不可用即整体延期，v1 完整性不依赖语音

***

© 2026 Hearable Music Player | Developed by WLYB