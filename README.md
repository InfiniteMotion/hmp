# Hearable Music Player

一款现代化的跨平台本地音乐播放器，基于Jetpack Compose、Compose Multiplatform和SwiftUI构建，支持Android、Desktop和iOS三大平台。

## 🎯 项目介绍

Hearable Music Player是我个人开发的一款专注于本地音乐播放的跨平台应用，致力于提供简洁优雅的用户界面和流畅的播放体验。应用采用最新的技术栈开发，支持音乐文件扫描、播放控制、播放列表管理以及 AI 驱动的音乐推荐与 Agent 能力。

作为个人项目，我希望通过这个应用探索跨平台开发的最佳实践，学习 Jetpack Compose、Compose Multiplatform、Media3 和 Kotlin Multiplatform 等新技术，同时为用户提供一个实用的音乐播放工具。

### 项目现状

- 已完成模块化架构设计
- 已实现核心音乐播放功能
- 已接入 OpenAI 兼容 LLM API（内置 DeepSeek / OpenAI 预设，可自填端点与模型）驱动 AI 推荐与 Agent
- 已实现 UI 与交互，**三端共用一套 Compose UI**（`shared-ui`，v7.1 起 iOS 亦切换至共享层）
- 已支持 Android、Desktop 和 iOS 三平台
- 已完成：AI 功能 Agent 化（方向 B；**F1–F14 的代码随 v7.2.0 合入，首个可下载的安装包是 v7.2.1**，F10 语音会话挂起；设计资料见 [docs/archive/7_x/7_2/](docs/archive/7_x/7_2/)）
- 已完成：AI Agent 运行时状态治理与稳定性加固（P2 / 7.6.0，开发阶段收口；三轮复审与提示注入防护已收口，未发行，见 [复审合集](docs/7_6/review-agent-2026-11-14.md)）

## ✨ 核心功能

### 已实现功能

- **本地音乐扫描**：自动扫描设备中的音乐文件，读取ID3标签信息
- **播放控制**：提供播放、暂停、上一首、下一首、快进、快退等基本控制
- **播放列表管理**：创建、重命名、删除自定义播放列表，列表内置顶排序与从列表移除单曲，支持智能播放列表生成
- **AI 驱动推荐**：由 AI 标签与听歌偏好生成每日推荐；模型接入统一走 OpenAI 兼容 API，内置 DeepSeek / OpenAI 预设，也可自填端点与模型
- **AI 音乐 Agent**：自然语言对话与曲库问答、歌单生成与播放控制、AI 电台（播完基于上下文自动续队列）、听歌报告与用户认识画像，破坏性操作经 UI 确认与权限分级护栏
- **每日推荐刷新**：启动时检查，跨天与时段变化自动补跑（由 Hello Agent 驱动）
- **歌词显示**：支持滚动歌词显示，独立歌词页面及参数配置
- **标签展示**：显示音乐文件的详细标签信息
- **音乐标签编辑**：Android / Desktop 支持编辑 ID3 标签（标题、艺术家、专辑、年份、流派、音轨、歌词、封面）；iOS 未申报写入能力，入口隐藏
- **用户界面**：个性化用户主页，听歌统计与热力图，歌曲详情页，动态背景风格
- **暗色/亮色主题**：支持系统主题自动切换
- **音频效果**：Android 支持均衡器、低音增强、环绕音等调节（Desktop / iOS 暂未提供，入口已隐藏）
- **睡眠定时**：支持定时关闭音乐播放
- **国际化**：UI 字符串支持多语言
- **专辑浏览**：支持按专辑分类浏览音乐
- **音乐分享**：支持将音乐文件分享到其他应用
- **毛玻璃效果**：支持毛玻璃视觉效果和动态背景

### 计划实现功能

- **桌面小组件**：支持桌面音乐控制小组件
- **手势操作**：支持滑动切换歌曲、调节音量等手势操作

## 🛠️ 技术栈

### 核心技术

- **开发语言**：Kotlin（UI + 业务逻辑）, Swift（iOS 原生壳 / 平台桥接）
- **跨平台框架**：Kotlin Multiplatform (KMP) + Compose Multiplatform
- **UI框架**：Compose Multiplatform —— Android / Desktop / iOS 三端共用 `shared-ui` 一套 UI
- **架构模式**：MVVM
- **依赖注入**：Koin (跨平台，已从 Hilt 迁移)
- **数据存储**：
  - Room KMP (跨平台本地数据库，支持 Android/iOS)
  - DataStore KMP (跨平台偏好设置)
  - SQLite Bundled (跨平台 SQLite 驱动)
- **媒体播放**：
  - Android: AndroidX Media3 (ExoPlayer)
  - Desktop: FFmpeg + JNA 自研音频引擎
  - iOS: AVFoundation
- **网络请求**：Ktor Client (跨平台，Android 使用 OkHttp 引擎，iOS 使用 Darwin 引擎)
- **JSON解析**：Kotlinx Serialization (跨平台)
- **音乐标签解析**：Jaudiotagger (Android / Desktop) / AVAsset (iOS)
- **AI 集成**：统一 OpenAI 兼容 API（内置 DeepSeek / OpenAI 预设，可自填端点与模型）
- **安全存储**：API 密钥加密存储（Android / Desktop；iOS 当前为本地混淆存储，Keychain 迁移见 TODO R10）
- **导航系统**：Navigation 3 (类型安全导航) — 三端共用（shared-ui）
- **构建工具**：Gradle 9.x, CocoaPods (iOS)

### 模块化架构

项目采用模块化架构，划分为以下核心模块：

- **shared**：跨平台共享模块，包含业务逻辑（domain）与数据层（data）
- **shared-ui**：跨平台共享 UI 模块，Android / Desktop / iOS 三端共用一套 Compose 页面与 ViewModel
- **shared-ios**：iOS 聚合框架，把 `shared` + `shared-ui` 链接为单一 `sharedIos.framework` 接入 CocoaPods
- **android/app**：Android 应用入口模块，包含 MainActivity 和 Application 类
- **android/core-player**：Android 播放核心模块，包含 Media3 服务和播放控制逻辑
- **desktop/app**：Desktop 应用入口模块，包含窗口管理和应用生命周期
- **desktop/core-player**：Desktop 播放核心模块，包含 FFmpeg 音频引擎
- **ios**：iOS 应用模块，Swift 原生壳（22 个 Swift 文件）+ 共享 Compose UI（v7.1 起）
- **storybook**：组件展示与文档模块 (Kotlin/Wasm)，当前已移出构建（源码保留）

## 📱 系统要求

### Android
- Android 13 (API 33) 及以上
- 存储空间权限
- 网络权限 (用于推荐功能)

### Desktop
- macOS 14+ / Windows 10+ / Ubuntu 22.04+
- 存储空间权限
- 网络权限 (用于推荐功能)

### iOS
- iOS 26.3 及以上（`ios/HMP/project.yml` 的 deploymentTarget；shared 模块本身最低 16.0）
- 存储空间权限
- 网络权限 (用于推荐功能)

## 🚀 安装与使用

### 环境要求

#### Android
- Android Studio（需支持 AGP 9.1.1；Ladybug 2024.2.1 是早期记录）
- Kotlin 2.3.21 或更高版本（必须走 2.3 线：navigation3 全系 iOS klib 是 2.3 ABI，降回 2.2 会断 iOS）
- Gradle 9.0 或更高版本
- Android SDK 37

#### iOS
- Xcode 26.0 或更高版本
- Swift 6.0 或更高版本
- CocoaPods 1.16.0 或更高版本
- macOS 14.0 或更高版本

#### Desktop
- JDK 21 或更高版本
- Gradle 9.0 或更高版本
- FFmpeg（构建时自动下载）

### 安装步骤

#### Android
1. 克隆项目代码
   ```bash
   git clone https://github.com/InfiniteMotion/HMP.git
   ```

2. 使用Android Studio打开项目

3. 构建并运行到您的设备或模拟器

4. 首次启动时，应用会请求存储权限用于扫描本地音乐文件

5. 扫描完成后，您可以在主界面浏览和播放音乐

#### iOS
1. 克隆项目代码（如果尚未克隆）
   ```bash
   git clone https://github.com/InfiniteMotion/HMP.git
   ```

2. 生成聚合框架与 podspec（`:shared-ios` 把 `shared` + `shared-ui` 链成单一 `sharedIos` framework）
   ```bash
   cd HMP && ./gradlew :shared-ios:generateDummyFramework && ./gradlew :shared-ios:podspec
   ```

3. 安装CocoaPods依赖
   ```bash
   cd ios && pod install
   ```

4. 使用Xcode打开工作空间
   ```bash
   open HMP.xcworkspace
   ```

5. 构建并运行到您的iOS设备或模拟器

6. 首次启动时，应用会请求存储权限用于扫描本地音乐文件

7. 扫描完成后，您可以在主界面浏览和播放音乐

#### Desktop
1. 克隆项目代码
   ```bash
   git clone https://github.com/InfiniteMotion/HMP.git
   ```

2. 运行桌面应用
   ```bash
   cd HMP && ./gradlew :desktop:app:run
   ```

3. 首次启动时，在设置中选择音乐扫描目录

4. 扫描完成后，您可以在主界面浏览和播放音乐

## 🎨 界面展示

- **主界面**：音乐分类和推荐内容
- **列表界面**：显示所有歌曲和播放列表
- **播放界面**：专辑封面、歌词和播放控制
- **个人中心**：用户听歌统计和设置

## 📖 使用指南

### 基本操作

- **播放音乐**：点击歌曲列表中的任意歌曲即可开始播放
- **控制播放**：在播放界面或通知栏中使用播放、暂停、上一首、下一首按钮
- **创建播放列表**：在列表界面点击"新建播放列表"按钮，输入名称后添加歌曲
- **查看歌词**：在播放界面点击歌词区域即可显示滚动歌词
- **单实例运行**（桌面端）：同一时间只允许一个实例。重复启动时第二个进程会静默退出，不会开新窗口，也不会把已开窗口带到前台——这是预期行为，不是启动失败

### 高级功能

- **AI 推荐**：基于 AI 生成的标签与听歌偏好进行推荐；模型统一走 OpenAI 兼容 API
- **AI 配置**：在 AI 配置页选择 DeepSeek / OpenAI 预设，或自填兼容端点、模型与 API Key
- **每日推荐**：由 AI 伙伴按天生成并缓存，跨天自动补跑
- **主题切换**：在设置界面中选择暗色或亮色主题
- **听歌统计**：在个人中心查看您的听歌时长和偏好统计

## 📚 项目文档

- **[ROADMAP](ROADMAP.md)** — 版本历史、功能状态（已完成/计划中）、技术演进与变更日志（**以 ROADMAP 为准**）
- **[DEVELOP](DEVELOP.md)** — 技术架构、模块划分、开发流程与关键实现
- **[TODO](TODO.md)** — 可执行任务列表与优先级
- **[AGENTS](AGENTS.md)** — AI 协作者须知（**唯一真源**）：硬约束、常用命令、模块拓扑、跨平台机制、已知地雷、版本与分支策略
- **[CLAUDE](CLAUDE.md)** — Claude Code 入口指针，内容已并入 `AGENTS.md`；**改动请只改 AGENTS.md**
- **[docs/README](docs/README.md)** — **文档索引**与各文档职责说明（含历史版本方案与当前 Agent 设计资料）
- **[docs/spec/hmp-design.md](docs/spec/hmp-design.md)** — 设计系统：色彩 / 字体 / 间距 / 组件规范
- **[docs/release](docs/spec/hmp-release.md)** — 版本号格式、bump 时要同步的 9 处声明、两个 CI 工作流与产物清单
- **[Room KMP 配置](docs/room-kmp-setup.md)** — Room 跨平台数据库配置经验总结

## 📝 开发日志

完整版本历史与变更日志见 **[ROADMAP](ROADMAP.md)**。最新发布版本：**v7.2.3**（2026-10-07 发布，GitHub Release 标 Latest）—— **Android 播放修复**：退到后台后当前歌曲播完不再中断、播放控制与服务生命周期解耦；桌面端与 iOS 端不受影响，产物矩阵与上一版相同。上一版 **v7.2.2**（2026-09-28 发布）是工程与发版链路的一版：版本号声明从 9 处手工抄写收敛为根目录 `release.toml` 一处 + 脚本同步，产物收集与齐全断言由同一份配置驱动，缺任一平台直接拒绝发布。**v7.2.0 的代码已在 master，但未产出安装包**（发版通道当时的桌面打包故障），其功能随 v7.2.1 分发。**v7.3.0（架构加固期）已作为开发阶段收口、不发行**：无 tag 无安装包，期间的界面（设计体系重构）与稳定性变化随下一个发行版分发，发行前将完成一次设计校准；**7.4 期已完成 ktlint 代码风格门禁**（[规划与施工记录](docs/7_4/plan.md)），**7.5 期 P1 已完成应用所有页面的 UDF 单向数据流改造**（[正式规划](docs/7_5/plan.md)，2026-11-11 收口并做一笔只标注 `bump: 7.5.0`、不发行；因体量由 7.4.1 升为独立 minor 期）；工作分 **P1 页面体系 = 7.5.0 / P2 Agent 运行时 = 7.6.0** 两部分，先后推进，后者 [独立规划](docs/7_6/plan.md) 已于 2026-11-13 收口，2026-11-14 完成三轮复审与提示注入防护（[复审合集](docs/7_6/review-agent-2026-11-14.md)）并做一笔只标注 `bump: 7.6.0`、不发行；设计校准与 Android/Desktop 手动回归仍为正式发行前置。**后续待做：方向 C 播放增强（C1–C9 未排期）、F10 语音会话（挂起）；后续按需扩展 macOS x86_64 / Linux arm64 产物**。

## 🤝 贡献指南

作为个人项目，我欢迎任何形式的贡献和反馈。如果您有任何建议或问题，请随时联系我。

### 贡献方式

1. 提交Issue报告bug或提出功能建议
2. 提交Pull Request修复bug或添加新功能
3. 提供使用反馈和改进建议

### 代码规范

- 遵循Kotlin官方代码风格指南
- 使用Jetpack Compose的最佳实践
- 保持代码简洁、可读性强
- 添加必要的注释和文档

## 📄 许可证

该项目使用MIT许可证 - 详情请查看LICENSE文件

---

© 2026 Hearable Music Player | Developed by WLYB