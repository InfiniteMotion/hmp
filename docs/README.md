# Hearable Music Player — 项目文档索引

本索引覆盖 `docs/` 目录与仓库根目录下的全部文档，说明各自职责与当前状态。

> **维护约定**：新增 / 移动 / 删除文档时同步本索引。文档与代码冲突时**以代码为准**，改文档。

## 📌 一句话分工

| 想知道什么 | 去哪儿 |
|---|---|
| 项目是什么、怎么装、怎么用 | 根目录 [README.md](../README.md) |
| **版本历史与功能状态（单一事实来源）** | 根目录 [ROADMAP.md](../ROADMAP.md) |
| 现在要做什么、优先级 | 根目录 [TODO.md](../TODO.md)（v7.3 施工分解已归档，见 [archive/7_x/7_3/domain-baseline.md](archive/7_x/7_3/domain-baseline.md)；[7.4 期规划](7_4/plan.md)已收口；**[7.5 期 UDF 规划](7_5/plan.md) P1 已收口（2026-11-11）**；P2 见 [7.6 期规划](7_6/plan.md)（已收口 2026-11-13，台账 [7_6/progress.md](7_6/progress.md)）） |
| 技术架构、模块划分、开发流程 | 根目录 [DEVELOP.md](../DEVELOP.md) |
| 给 AI 协作者的项目速查（**唯一真源**） | 根目录 [AGENTS.md](../AGENTS.md) |
| 版本号规范 / 发版流程 / 分支策略 / CI 与产物现状 | [spec/hmp-release.md](spec/hmp-release.md) |
| **7.4 期规划与施工记录（只做 ktlint，已收口）** | [7_4/plan.md](7_4/plan.md) |
| **7.5 期正式规划（P1 页面体系 UDF，已收口 2026-11-11）** | [7_5/plan.md](7_5/plan.md)（含 P1 / P2 两部分边界；**P2 Agent 运行时 = 7.6.0**，独立规划见 [7_6/plan.md](7_6/plan.md)，已收口 2026-11-13、11-14 复审收口） |
| **7.6 期正式规划（P2 Agent 运行时状态所有权）** | [7_6/plan.md](7_6/plan.md)（actor 形态、实测基线、四条台账债、验收判据；不共用 P1 批次与判据）；施工台账 [7_6/progress.md](7_6/progress.md) |
| 代码风格门禁（ktlint）落地方案（**7.4 已落地**） | [ktlint-integration.md](ktlint-integration.md) |
| 历史版本的开发方案（已完成，备查） | 本目录 `archive/`（两层：<家族>/<版本>；`7_1` 共享 UI 提取线 / `7_2` Agent 体系 / `7_3` 架构加固期） |
| 日志门面与 Tag 规范 | [spec/hmp-log.md](spec/hmp-log.md) |
| **端侧音频方向调研合集（未立项）** | [audio-analysis/](audio-analysis/) — 三份：[总调研](audio-analysis/research.md) / [逐字歌词时间戳](audio-analysis/lyrics-timing.md) / [实时氛围渲染](audio-analysis/audio-reactive-visuals.md) |

***

## 📂 活跃文档（随开发同步维护）

位于仓库根目录与 `docs/` 顶层，是日常查阅的一线文档。

| 文档 | 位置 | 用途 |
|------|------|------|
| **README** | [../README.md](../README.md) | 项目概览、功能简介、安装与使用、贡献说明 |
| **ROADMAP** | [../ROADMAP.md](../ROADMAP.md) | **单一事实来源**：版本历史、功能状态（已完成 / 计划中）、技术演进、未来方向 |
| **TODO** | [../TODO.md](../TODO.md) | 可执行任务列表与优先级，按版本阶段组织 |
| **DEVELOP** | [../DEVELOP.md](../DEVELOP.md) | 技术架构、模块划分、开发流程、测试与构建、关键实现说明 |
| **AGENTS** | [../AGENTS.md](../AGENTS.md) | **AI 协作者须知的唯一真源**：硬约束 / 常用命令 / 模块拓扑 / 跨平台机制 / 三端引擎差异 / Agent 子系统 / 已知地雷 / 版本与分支策略。跨工具（Claude Code、Codex、Cursor、Qoder）都读它 |
| **CLAUDE** | [../CLAUDE.md](../CLAUDE.md) | Claude Code 入口指针：`@AGENTS.md` 导入 + Claude 专属差异（Skill 清单、`.claude/settings.local.json`）。**不承载正文**，改动一律落到 `AGENTS.md` |
| **spec/hmp-release** | [spec/hmp-release.md](spec/hmp-release.md) | 版本号格式（MAJOR.MINOR.PATCH）、何时升级哪一位、真源分层与发版检查清单、CI/CD 流水线现状与已知问题（原独立的 `ci-pipeline-diagnosis.md` 已并入本文件） |
| **7.4 期规划与施工记录** | [7_4/plan.md](7_4/plan.md) | **范围：只做 ktlint，已收口**。含两处改判（T2 全量格式化纳入、T7 改本机三验）、对落地方案的逐条改判、提交级施工顺序与验收 |
| **7.5 页面状态盘点** | [7_5/state-audit.md](7_5/state-audit.md) | 把「UDF 做到哪个限度」定量化：全 UI 层 174 处 `remember` 状态逐条分类为进 VM 45 / 留 UI 91 / 灰区 38，含白名单词条与隐式状态机清单 |
| **7.5 期 UDF 正式规划（P1）** | [7_5/plan.md](7_5/plan.md) | **范围：应用所有页面**（用户 2026-11-05 决议；覆盖台账「agent 区 VM 化」的收窄口径）。**工作分两部分**：P1 页面体系 = **7.5.0**（完整 UDF，已收口）、P2 Agent 运行时状态所有权 = **7.6.0**（actor 形态，[独立规划](7_6/plan.md) 已收口 2026-11-13、11-14 复审收口），先后推进；因体量由 7.4.1 升为独立 minor 期。含两部分边界、现状基线、UiState 共通模板、简化后的三步施工方式（模板 → 逐页改 → 最后收口）与验收缺口 |
| **7.6 期施工台账（P2）** | [7_6/progress.md](7_6/progress.md) | 逐债判定与施工记录：R3 / R4 / R5 / R6 + D6-08 + C 类 `CapabilitySnapshot` 全部结案，R7 / R9 于 11-14 结案；含三轮复审、验证状态、边界与提交拆分的历史思路 |
| **7.6 期 Agent 复审合集** | [7_6/review-agent-2026-11-14.md](7_6/review-agent-2026-11-14.md) | 三轮复审（运行时并发 / 服务可用性 / 上下文-配额-配置-持久化）与 LLM 不可用决策表的合并版；24 条问题已全部修复，含验证记录、残留与未覆盖项 |
| **ktlint 融入开发流程** | [ktlint-integration.md](ktlint-integration.md) | 代码风格门禁落地方案（**7.4 已落地**；7.4 范围内的改判以 plan.md 为准）：`.editorconfig` 成品、包装脚本、三道闸门、存量收敛顺序；含全仓实测数据 |
| **spec/hmp-design** | [spec/hmp-design.md](spec/hmp-design.md) | 设计系统：色彩 / 字体 / 间距 / 组件规范（2026-09-28 已按统一格式重写并改正 8 处与代码不符的现状描述；token 强制与白名单仍按 TODO **R49** 做）。**7.7 起为存量体系**：已接入 `ProportionalBox` 的页面改读下一行 |
| **spec/hmp-proportional-layout** | [spec/hmp-proportional-layout.md](spec/hmp-proportional-layout.md) | **7.7 当前生效，样板屏 + 规范已收口（2026-11-15）**：比例布局规范（场景拓扑 / 容器比例 / 字号比例链 / 15 条硬性规则 / 样板屏参数 / 与 hmp-design 的口径切换 / 未做项 / 实机硬门槛）。首页样板屏已通过编译、Desktop(mac) 与 Android 手机/平板横竖屏 4 态实机验证；**体系已全量铺开**（23 页面 / 30 组件 / 9 弹窗，直接引用 364 → 11） |
| **room-kmp-setup** | [room-kmp-setup.md](room-kmp-setup.md) | Room KMP 跨平台数据库配置经验总结 |
| **spec/hmp-log** | [spec/hmp-log.md](spec/hmp-log.md) | 日志门面（`LogTag` / `HmpLog`）、Tag 层级与 `MemLogWriter` 使用规范 |
| **灵感 / 候选项日志** | [ideas.md](ideas.md) | 不排期、不承诺的灵感与候选项（💡灵感 / 🔶待评估 / ✅已立项），非事实源 |
| **端侧音频调研合集** | [audio-analysis/](audio-analysis/) | 三份未立项调研，共享「项目不商用 + 完全离线」前提：① [research.md](audio-analysis/research.md) 音频理解——MIR 模型产出标签/特征，首选 Essentia、CLAP 对照；② [lyrics-timing.md](audio-analysis/lyrics-timing.md) 逐字歌词——渲染已就位、缺真实时间戳，用 MFA/HubertFA 离线对齐替换估算；③ [audio-reactive-visuals.md](audio-analysis/audio-reactive-visuals.md) 实时氛围——DSP 提特征 + shader 渲染、模型只做离线/后台。均含现状基线、候选评估、集成点、风险与 PoC 建议 |
| **Google Play 上架手册** | [google-play-publish-guide.md](google-play-publish-guide.md) | Android 上架全流程指导 |
| **shared-ios** | [../shared-ios/README.md](../shared-ios/README.md) | iOS 聚合框架模块说明（shared + shared-ui → `sharedIos.framework`） |

***

## 🗂️ 历史版本开发方案（已完成，备查）

按版本号分目录存放，记录每个版本**当时的**设计方案与实施计划。**这些是历史存档，不再更新**——需要了解"某个版本为什么这么设计"时回查，不要据此判断当前状态（以 ROADMAP / 代码为准）。

| 目录 | 版本 | 文档 | 内容 |
|------|------|------|------|
| `5_9/` | v5.9 | [code_organization_optimization_plan.md](archive/5_x/5_9/code_organization_optimization_plan.md) | 代码组织优化：多模块拆分（app / feature-ui / core-*）与 Hilt 引入 |
| | | [file_migration_table.md](archive/5_x/5_9/file_migration_table.md) | 文件迁移对照表（旧位置 → 新位置） |
| `5_10/` | v5.10 | [ios-adaptation-design.md](archive/5_x/5_10/ios-adaptation-design.md) | iOS 适配技术设计：KMP 共享核心层 + iOS 原生 UI + Monorepo 双平台维护 |
| | | [ios-adaptation-plan.md](archive/5_x/5_10/ios-adaptation-plan.md) | v5.10 实施计划（P0–P7 全部阶段） |
| | | [ios-android-ui-diff.md](archive/5_x/5_10/ios-android-ui-diff.md) | iOS vs Android UI 层实现差异对照（原生能力可简化处） |
| `6_1/` | v6.1 | [desktop-ui-adaptation-plan.md](archive/6_x/6_1/desktop-ui-adaptation-plan.md) | 桌面端 UI 适配与优化（App Shell / Tab 页 / 播放器 / 子页） |
| | | [desktop-ui-optimization-plan.md](archive/6_x/6_1/desktop-ui-optimization-plan.md) | 桌面端播放页面与子页面优化 |
| `6_12/` | v6.12 | [viewmodel-refactor-plan.md](archive/6_x/6_12/viewmodel-refactor-plan.md) | ViewModel 作用域改造（`single` → 按目的地作用域）与职责划分 |

***

## 📂 版本线资料：`archive/` 与收口工作目录（7_7 为活跃线）

`docs/` 顶层只放两类东西：**长期规范**（`spec/`）与**当前版本线的工作目录**（顶层那个 `7_<minor>/`）。版本线一收口，整个目录搬进 `archive/7_x/7_<minor>/`。
**当前状态**：**v7.7.1 已于 2026-12-05 正式发行** —— iOS 本地音乐文件导入、Android 曲库扫描收敛、AI 富化流程三态与额度下调、iOS 底栏与构建稳定性优化随该版分发；此前 **v7.7.0 于 2026-12-01 发行**，7.7 期比例布局全页面迁移、顶栏离焦与播放/用户页视觉收敛随该版分发。7.3 期（架构加固）已于 2026-11-05 收口且不发行，目录已归档；**`7_5/` 已收口**（[7.5 期正式规划](7_5/plan.md) 的 P1 页面体系 UDF 于 2026-11-11 闭环，同日补一笔只标注 `bump: 7.5.0`、不发行）；**`7_6/` 已收口** —— [7.6 期正式规划](7_6/plan.md) 对应 **P2 Agent 运行时状态所有权 = 7.6.0**，2026-11-13 结案、2026-11-14 完成三轮复审 + R7 提示注入并做一笔只标注 `bump: 7.6.0`（不发行），逐项记录见 [7_6/progress.md](7_6/progress.md) 与 [复审合集](7_6/review-agent-2026-11-14.md)；**`7_7/` 为当前活跃版本线**（2026-11-15 立项，主线＝比例布局体系重构；规范真源 [spec/hmp-proportional-layout.md](spec/hmp-proportional-layout.md)，已全页面迁移并随 v7.7.0 发行；`docs/7_7/` 顶层含作废草案与视觉优化记录）；`7_4/` 为已收口线，保留 7.4 施工记录与跨阶段的 [7.3 残余台账](7_4/residuals-7.3.md)。

```
docs/
├── spec/                          长期规范（跨版本，随开发修订）
│   ├── hmp-release.md              版本号格式 / 发版流程 / 分支策略 / CI 与产物现状
│   ├── hmp-log.md                  日志门面与 Tag 层级
│   ├── hmp-design.md               设计系统（存量 7.3 期 token 体系；含 7.7 口径切换声明）
│   └── hmp-proportional-layout.md  7.7 比例布局规范（当前生效）
├── ktlint-integration.md          ktlint 落地方案（7.4 已落地，见上表）
├── 7_4/                           7.4 线（已收口；保留施工记录与跨阶段台账）
│   ├── plan.md                    7.4 期规划与施工记录（只做 ktlint，已收口）
│   └── residuals-7.3.md           7.3 残余任务台账（实机池 / CI 发版链 / 各域未结项 + 主线归口映射）
├── 7_5/                           7.5 期（已收口；P1 页面体系 UDF）
│   ├── plan.md                    7.5 期正式规划（全应用页面；含 P1/P2 边界）
│   ├── progress.md                逐屏判定台账（§十四 收口落定与版本口径订正）
│   └── state-audit.md             页面状态盘点（174 处 remember 逐条分类，定 UDF 限度）
├── 7_6/                           7.6 期（已收口；P2 Agent 运行时状态所有权）
│   ├── plan.md                    7.6 期正式规划（actor 形态；2026-11-13 收口）
│   ├── progress.md                施工台账（逐债结案、11-14 复审与验证状态）
│   └── review-agent-2026-11-14.md 三轮复审合集 + LLM 不可用决策表（24 条已修复 + R7）
├── 7_7/                           7.7 期（当前唯一活跃线；比例布局体系重构）
│   └── draft-2026-11-15/          早期草案（全部作废，仅历史参考）
├── room-kmp-setup.md / google-play-publish-guide.md / ideas.md
├── audio-analysis/                端侧音频方向调研合集（未立项，3 份）
│   ├── research.md                音频理解：MIR 模型选型、许可证、集成点与 PoC 建议
│   ├── lyrics-timing.md           逐字歌词：对齐模型替换估算时间戳（渲染层已就位）
│   └── audio-reactive-visuals.md  实时氛围：DSP + shader，模型只做离线/后台
├── README.md                      本索引
└── archive/                       已收口的版本线，两层：<家族>/<版本>
    ├── 5_x/5_9, 5_x/5_10
    ├── 6_x/6_1, 6_x/6_12
    └── 7_x/
        ├── 7_1/                   共享 UI 提取线（v7.0 → v7.1）
        ├── 7_2/                   AI Agent 体系（方向 B，F1–F14）
        │   ├── review-7.2.md       合入前审查报告 + 处置记录
        │   ├── design/             设计资料（`agent.md` 为单一事实来源）
        │   └── taskbook/           推进计划（f1–f14 一章 + t2 待译清单）
        └── 7_3/                   架构加固期（2026-09-30 → 2026-11-05，收口不发行）
            ├── domain-baseline.md  工作分解入口（九域定义 / 109 条发现）
            ├── domain/             D1..D9.md + X.md（域分片，含施工结果）
            ├── plan.md             施工计划（收口改判注记见 §二 / §六 / §十一）
            ├── v10-migration.md    v10 迁移设计（已施工）
            ├── taskbook/           施工条目（为空）
            ├── review-7.3-architecture.md / review-7.3-code.md   历史证据
            └── design-token-audit.md / smart-playlist-design.md  专项设计稿
```

**`7_2/` 内部 design 与 taskbook 的分工**：

| | `design/` | `taskbook/` |
|---|---|---|
| 回答什么 | 要建成什么样 | 做到哪了 |
| 组织方式 | 按主题（子系统） | 按阶段族 `f1`–`f14` |
| 变更频率 | 决策时才动 | 每阶段推进都动 |
| 冲突时 | `agent.md` 单一事实来源 | 以实际提交与验收为准 |

### 目录与命名约定

> **版本线目录**：活跃线放 `docs/7_<minor>/`，收口后整体搬进 `docs/archive/7_x/7_<minor>/`。**活跃区顶层永远只有一条版本线目录**，避免"一半在 `7_x/` 里、一半在外面"。**`7_7/` 是当前唯一活跃版本线**（7.3 已归档，7.4 / 7.5 / 7.6 均已收口）。5 与 6 已全部收口，所以只在 `archive/` 下出现。
> **版本目录命名**：`<major>_<minor>`（`7_1`、`7_2`、`7_3`），家族目录 `<major>_x`（`5_x`、`6_x`、`7_x`）。历史上用过 `<字母> <名称>/`（`A shared-ui`、`B agent-build`），**已废弃** —— 项目线代号只留在文字叙述里，不进目录名：代号会随版本线合并而失效，版本号不会。
> **规范文件命名**：`spec/` 下统一 `hmp-<主题>.md`（`hmp-release` / `hmp-log` / `hmp-design` / `hmp-proportional-layout`），刻意避开与 `release.toml`、站点 changelog、`docs/` 顶层"变更记录"类文件撞名；`docs/` 顶层的单文件用 kebab-case（`room-kmp-setup.md`、`ktlint-integration.md`）。
> **`archive/` 只进不改**：归档正文是历史记录，**除路径引用外不重写内容**。旧结论事后证明错了，另开新文档说明，不在归档里追改（`ROADMAP.md` 的【未发布】标记是唯一例外，它按发版规则维护）。
> **不留待整理的散稿**：一次性方案稿与实施计划在落地后整合进所属版本线的 `design/` 或 `taskbook/`，原稿删除。

### 搬家清单（新增 / 移动 / 删除文档时逐条过，缺一条就是埋雷）

1. 本索引（三层都要：一句话分工、活跃文档表、版本线目录树）；
2. 根目录 `README.md` / `AGENTS.md` / `CLAUDE.md` / `DEVELOP.md` / `ROADMAP.md` 的文档索引段；
3. **源码与 Swift 注释里的 `docs/...` 路径串** —— 这一项历史上漏过两轮，且**不在任何 md 链接检查的覆盖范围内**，只能靠按 `docs/` 前缀全仓 grep；`CLAUDE.md` / `AGENTS.md` 的字面引用同理（现在是指针关系而非两份正文，漏扫就会指回已被掏空的 `CLAUDE.md`）；
4. `skills/**` 与 `docs/spec/hmp-release.md` 里指向规范的路径（含 `build.gradle.kts` 错误消息里的路径 —— 它会直接显示给用户）；
5. 复跑一遍 md 链接解析 + `docs/` 路径串扫描，确认 0 断链、0 指向不存在文件。

***

## 🔗 推荐阅读顺序

- **新成员 / 贡献者**：README → DEVELOP → ROADMAP
- **查功能是否已做 / 版本历史**：ROADMAP
- **排期与任务**：TODO
- **查架构与实现细节**：DEVELOP
- **AI 协作者 / 新成员速查**：AGENTS（`CLAUDE.md` 只是它的入口指针）
- **了解 Agent 体系设计**：`archive/7_x/7_2/design/README.md`
- **端侧音频方向调研合集**：[audio-analysis/](audio-analysis/)（未立项，三份：音频理解 [research.md](audio-analysis/research.md) / 逐字歌词 [lyrics-timing.md](audio-analysis/lyrics-timing.md) / 实时氛围 [audio-reactive-visuals.md](audio-analysis/audio-reactive-visuals.md)）
- **查 7.3 期（架构加固）做了什么**：`archive/7_x/7_3/plan.md`（施工顺序 §三–§五、收口改判注记 §二/§六/§十一）→ 域章节 `archive/7_x/7_3/domain/D{n}.md` / `X.md`（各条目带「施工结果」）。该线已收口归档，**不再更新**；**未结项的活跃清单**见 [7_4/residuals-7.3.md](7_4/residuals-7.3.md)，[7.4 期规划](7_4/plan.md)已收口（范围仅 ktlint）；**[7.5 期 UDF 正式规划](7_5/plan.md) P1 已收口**（2026-11-11，范围为应用所有页面），P2 见 [7_6/plan.md](7_6/plan.md)（已收口 2026-11-13，台账 [7_6/progress.md](7_6/progress.md)），设计校准延后

***

*文档索引最后更新：2026-12-14（新增 [audio-analysis/](audio-analysis/) 三份未立项调研合集；`7_4/` / `7_5/` / `7_6/` 均为已收口线；**`7_7/` 为当前活跃版本线** —— 比例布局体系重构，规范见 [spec/hmp-proportional-layout.md](spec/hmp-proportional-layout.md)，已全页面迁移；v7.7.0 于 2026-12-01、v7.7.1 于 2026-12-05 正式发行，承载 P1=7.5.0 / P2=7.6.0 与 7.7 期的变化）*

***

© 2026 Hearable Music Player | Developed by WLYB
