# 7.7 期 · UI 形态调整改造计划

> **版本归属**：7.7 期主线 = **7.7.0**，当前唯一活跃版本线，目录 `docs/7_7/`；7.3–7.6 均已收口、不发行。
> **范围决议（用户 2026-11-15，取代 11-14 口径）**：**主动把 UI 调整成想要的形态**，不是校准 / 验收 / 回归检查。改造前版本（v7.2.3）**是参考锚点、不是基准**；**以本次决策为基准**；design token 体系**本身可重做**。
> **本轮产出**：目标形态规格 [spec.md](spec.md) + 本计划，**不改代码**。
> **状态**：**P1 全局层起步**（施工三批见 §2.1），D1–D8 边做边收敛，改造未开工。
> **bump 节奏**：`release.toml` 开工不动（现仍 **7.6.0**）；收口后补一笔 `bump: 7.7.0` 只标注提交（`sync --write` 同步派生点；无 tag / 无包 / 无 push、不发行），对齐 7.5 / 7.6 先例。正式发行另需 Android / Desktop 手动回归，不与本线互相代替。
> **边界**：归档 `docs/archive/**` 只进不改；文档与代码冲突时以代码为准；功能回归属 [../7_4/residuals-7.3.md](../7_4/residuals-7.3.md) §六 实机池。
> **台账**：[spec.md](spec.md)＝目标形态规格；[checklist.md](checklist.md)＝形态决策记录；[walkthrough.html](walkthrough.html) 按旧校准口径生成，**已作废，S4 重建**。

---

## 1. 口径变更（11-14 旧版作废项）

| 作废 | 取代 |
|---|---|
| 「全局视觉校准 / 设计体系迁移遗留收口」 | 「UI 形态调整 / 主动改造」 |
| 基准＝迁移后现状，找偏差、修回可接受 | 基准＝**本次决策**；旧版只作审美参考 |
| 判据「有没有变坏」「档位合理、整体协调」 | 判据「**是不是想要的**」＝逐项对照规格 |
| B0–B8 九批次人工走查 | **P1/P2/P3 三批施工**（§2.1）：全局层 → Tab → 子页面，规则从改动里长出来 |
| 归因纪律「Compact 可接受、M/E 变差才归本轮」 | 不设归因门槛，任何屏不符规格即改 |
| P2「留白偏大只记观察、不阻塞」 | 规格写了就是要求 |
| 签收＝P0 / P1 清零 | 签收＝**决策齐 + 规格全覆盖 + 逐屏验收通过** |
| `storybook/`「失真、不得作依据」 | 分层：**可作改造前数值旁证**，不可作尺寸 / 字体 / 响应式依据（spec D8） |

## 2. 收口与验收阶段（施工顺序以 §2.1 三批为准）

> S0 决策收敛已降级为「边做边收敛」，**不再是开工前置**；本表只定义验证与签收节点。

| 阶段 | 输入 | 动作 | 产出 | 完成判据 | 谁做 |
|---|---|---|---|---|---|
| S0 决策收敛（边做边收敛） | [spec.md](spec.md) §4 的 D1–D8 | 随 P1 改动逐项收敛，P1 结束前给出「随档边界」结论 | [checklist.md](checklist.md) 决策记录 | **不要求开工前填满** | 用户 / 我 |
| **S1 形态规格定稿** | S0 结论 | 写跨屏形态规则 + 逐屏适配表；选 1 屏做样板 | `spec.md` §5 落地、样板页定义 | 规则可机械执行；样板页范围明确 | 我起草 / 用户确认 |
| **S2 token 层改造** | 定稿规格 | 按结论改 12 档 / 9 角色 / 动效 / 档位判据；**体系可重做** | 代码 + 守门规则同步 | `compileAll` + `testUi` + iOS 两目标 + `checkDesignTokens`；改守门前先 `--self-test` | 我 |
| **S3 逐屏落地** | 规格 + 新 token | 按对象清单分批改，每批编译 | 逐屏改动 | 每批 `compileAll` 绿、`ktlint` 0 处 | 我 / 用户看效果 |
| **S4 验收** | 规格 + 改造结果 | **Android 必做 + Desktop 至少一端（mac 即可）实机**逐屏核；Desktop 三档 × 亮暗，Android Compact + 横屏 + 最大字体；**此时才重建走查工具** | 验收记录 | 逐项符合规格；**两端实机门槛达成**（§4） | 用户实机 / 我记录 |
| **S5 收口** | 验收通过 | 核销活跃文档「设计校准仍待做」表述；补 `bump: 7.7.0` 只标注 | 收口提交 | 文档无失真；与 Android / Desktop 手动回归分别签收 | 我 / 用户 |

## 2.1 施工顺序（用户 2026-11-15 定稿，**以此为准**）

**不再等 D1–D8 全部拍板才动代码**。按影响面从大到小分三批，每批改完即在 **Desktop(mac) 实机看效果**，规则从真实改动里长出来 —— 对齐 7.5 期「取消开工前的契约 / 批次前置设计，按页面顺序逐个改」的施工方式决议。

| 批 | 对象 | 规模 | 为什么这个顺序 |
|---|---|---|---|
| **P1 全局层** | 通用页面 + 全局组件 + 弹窗 + 全局壳 + 根容器 | **41 个 `.kt`** | 改一次，Tab 与全部子页面继承；形态在这里定下来 |
| **P2 Tab 层** | `MainShell` 的 Home / Gallery / List / User | 4 屏 | 复用 P1 规则，只处理 Tab 特有布局 |
| **P3 子页面** | 其余 `NavigationGraph` entry | 26 屏 | 最后收口，按已定规则逐屏适配 |

**P1 实际清单**（`shared-ui/.../ui/` 下，2026-11-15 实测）：

| 组 | 文件 |
|---|---|
| 通用页面 `common/pages/` | `IntroScreen`、`DatabaseTooNewScreen`、`IntroViewModel`；`base/TabScreen`、`base/SubScreen`、`base/DynamicBackground` |
| 全局组件 `common/components/` | `Avatar` / `Capsule` / `SectionHeader` / `SegmentedControl` / `SharedLabelIcon` / `TabPageIndicator` |
| 基础组件 `common/components/base/` | `HMPCard` / `MyButton` / `HMPTextField` / `TitleWidget` / `DefaultEmpty` / `DefaultError` / `DefaultLoading` / `LoadStateContent` |
| 弹窗 `common/dialogs/` | `CreatePlaylistDialog` / `MusicDetailDialog` / `MusicPickerDialog` / `MusicScanDialog` / `PlaylistPickerDialog` / `TimerDialog`；`base/`：`ConfirmDialog` / `InputDialog` / `MessageToast` / `ScrimDialog`；`controller/DialogManager`；`viewmodel/*` 4 个 |
| 全局壳 `agent/shell/` | `BottomFusionBar` / `CompanionCapsule` / `FusionSidebar` / `AgentNoticeBar` / `RadioConsole`（+ Controller / ViewModel） |
| 根与主题 | `AppRoot.kt` / `MainShell.kt` / `design/theme/*` |

**P1 内部按依赖顺序**：基础组件（`HMPCard` → `MyButton` → `HMPTextField` → `TitleWidget` / 空态族）→ 弹窗底座（`ScrimDialog` → `ConfirmDialog` / `InputDialog` / `MessageToast` → 业务弹窗）→ 全局壳（`BottomFusionBar` → `FusionSidebar` → `AgentNoticeBar`）→ 通用页面（`TabScreen` → `SubScreen` → `IntroScreen`）→ 根容器。

**每批固定动作**：读该批当前值 → 对照 v7.2.3 旧值（[spec.md](spec.md) §2）→ 列出**具体到文件 / 行 / 数值**的差异 → 逐处改 → `compileAll` → **Desktop(mac) 实机看** → 记录结论 → 再进下一批。

**P1 第 1 组施工单已出**：[p1-worklist.md](p1-worklist.md) —— 基础组件 4 个文件、**21 项逐处对照**，待拍板「改 / 不改」。

**顺序约束（取代原 S0 前置门槛）**：P1 未看实机效果不得进 P2；D1–D8 **不再是开工前置**，改为边做边收敛（P1 结束时至少要给出「随档边界」的结论）。Android 端实机验证可在 P1 期间并行准备，**S4 前必须完成**。

## 3. 对象清单（复用，以代码为准）

`Routes.kt` + `NavigationGraph.kt`（**26 个 entry**）、`MainShell.kt`（**4 个 Tab 子屏**）：

| 组 | 屏 |
|---|---|
| 主干 | `Main.Tabs`（MainShell）、`Player.Player`、`Custom.Custom` |
| Tab 子屏 | `HomeScreen` / `GalleryScreen` / `ListScreen` / `UserScreen`（`MainShell.kt:47-61`） |
| 音乐库 | `Search` / `SongDetail` / `EditMusicTags` / `Artist` / `Album` |
| 歌单 | `Playlist` / `CustomPlaylist` / `UserPlaylistManage` |
| 设置 | `Setting` / `ProfileSettings` / `BackupSettings` / `LibrarySettings` / `LyricsSettings` / `AuditLog` / `AgentMonitor` |
| 播放器 | `Lyrics` / `AudioEffects` |
| AI / 数据 | `AI` / `AgentConfig` / `UserUsageData` / `Chat` / `Recommend.Daily` / `Recommend.Private` |

**非路由**：底栏三颗胶囊（折叠 / 展开 / 5 秒复位）、迷你播放条、悬浮歌词窗、桌面自绘标题栏与托盘、手机横屏 80dp 融合侧栏、动态背景三风格；`common/dialogs/` 下 7 个 `hazeEffect` 弹窗 + D-8 例外组。

> `Recommend.Daily` / `Recommend.Private` 共用 `RecommendListScreen`；`Playlist` / `CustomPlaylist` 共用 `PlaylistScreen`。逐屏适配表按**实际渲染文件**去重。

## 4. 环境与覆盖（S4 用，用途已改）

E1–E9 矩阵保留，但从「找偏差」改为「**验收覆盖**」。

**最低门槛（用户 2026-11-15 定稿，硬约束）**：**Android 端必做**；**Desktop 端至少一端必做，macOS 即可**（不要求 Windows / Linux）。**两端缺一不得签收**，不得仅凭静态规则 / 代码比对 / 文档推演判定。Desktop(mac) 已具备条件（已实机启动、可拖三档、ffmpeg 9.0 已落地）；Android 基础条件已具备（SDK + AVD `Medium_Phone`）但**尚未实机跑过**，S4 前需 `assembleDebug` + 启动 AVD 装包确认。E1–E9 是「可选覆盖清单」，不是「九项全做」的门槛；Desktop 其它 OS 与 iOS 未覆盖项标 `—` 写明原因、不得默认通过。详见 [spec.md](spec.md) §6。

| # | 平台 | 档 / 主题 | 覆盖 |
|---|---|---|---|
| E1 | Desktop macOS | Compact / Medium / Expanded × 亮暗 | **全部页面**（主力） |
| E2 | Desktop macOS | Expanded 宽 × Compact 高（矮横窗） | 主干 |
| E3 | Desktop Windows | Compact / Expanded × 亮暗 | 主干 + 弹窗（Haze / 标题栏 / 托盘） |
| E4 | Android | Compact × 亮暗 | 全部页面 |
| E5 | Android | 横屏且高 <480 | 主干 + 播放页（融合侧栏） |
| E6 | Android | Compact + **系统最大字体** | 主干 + 表单 |
| E7 | iOS | Compact × 亮暗 | 播放页 + 弹窗（运行期毛玻璃 / 动态取色） |
| E8 | Desktop | Expanded + **动态主题** | 播放页 / 迷你条 / 动态背景 |
| E9 | Desktop | Expanded + 毛玻璃 **0 / 0.6 / 1.0** | 底栏 / 弹窗 |

- 断点 600 / 840dp，高度 480 / 900dp；桌面初始 1200×800dp（Expanded 宽 + Medium 高）。
- **桌面无边框窗口可拖拽改宽度已实机确认**（2026-11-15），三档走查无障碍。
- 启动：`./gradlew :desktop:app:run`（FFmpeg 9.0 已落地、Gradle 完整 SHA 校验通过）；Android `./gradlew :android:app:assembleDebug`。

## 5. 验收判据（S4 前重写）

旧七类判据（L 布局 / T 排版 / S 尺度 / C 颜色 / M 动效 / G 毛玻璃 / A 无障碍）是**校准口径的占位**，其具体阈值随 S0 结论重写 —— 例如 D1 若定「固定不随档」，S 类判据就从「跨档节奏可辨」改成「跨档尺寸一致」。**不得直接沿用旧阈值。**

验收动作：逐屏对照 S1 规格逐项核，结论只分 **符合 / 不符合**（不设「观察」逃逸口）；不符合即回 S3 修。

## 6. 签收

- [ ] D1–D8 全部有结论，决策记录已提交
- [ ] S1 规格覆盖 §3 全部对象，无未定义屏
- [ ] S2 改过代码的全套验证绿（`compileAll` / `testUi` / iOS 两目标 / `checkDesignTokens` / `ktlint`）
- [ ] **实机门槛达成**：**Android 必做** + **Desktop 至少一端（mac 即可）**，两端各自跑完规格全部适用屏 × 亮暗（Desktop 另含三档），非纸面判定
- [ ] E1–E9 中未覆盖项已标 `—` 并写明原因；已覆盖项无「不符合」残留
- [ ] 活跃文档「设计校准仍待做」表述核销（`docs/archive/**` 不动）
- [ ] 与 Android / Desktop 手动回归**分别签收**

| 项 | 内容 |
|---|---|
| 执行人 | |
| 日期 | |
| 结论 | ☐ 通过，转正式发行前置剩余项　☐ 不通过，返工 |

## 7. 风险与缺口

| 风险 | 说明 | 缓解 |
|---|---|---|
| **形态锚点不精确** | v7.2.3 基线自身截图未找到；官网截图是 v5.10 / v6.10（2026-05） | D8 决策；必要时本机补跑 v7.2.3 补拍 |
| **token 体系可重做 → 影响面大** | 89 文件引用 `LocalHmpMetrics`、73 文件引用 `LocalHmpTypo` | S1 先用样板页验证规则，再铺开 |
| **守门与改造冲突** | 当前 `checkDesignTokens` 0 违规；若改造引入固定值或新体系，守门规则须同步 | S2 先 `--self-test`，再改规则，最后跑全套 |
| **旧版 89 文件裸值** | 参考的是「实际写死值」，不是旧 token 数列；两者不同 | spec §2.3 已区分，逐屏适配表按实际渲染文件取旧值 |
| iOS 运行期未验 | `D8.md:216` 明列 | E7 必做；无 macOS+Xcode 环境则记未完成，**不得默认通过** |
| storybook 双轨 | 可作旧数值旁证，但页面失真、不在构建图 | D8 限定用途；本轮不改代码 |
