# 7.7 · UI 形态决策记录表

> **原「全局视觉校准走查清单」于 2026-11-15 作废** —— 方向从「验收 / 回归检查」改为「主动形态改造」。
> 本表是 [spec.md](spec.md) §4 决策项的**签收证据**，提交进仓库；逐项拍板后由我回填。
> [plan.md](plan.md) S0 要求 **8 项全部有结论**才能进 S1；结论为空即未定，**不得据此施工**。

## 已决策（用户 2026-11-15）

| # | 决策 | 说明 |
|---|---|---|
| 0-1 | 旧版是参考锚点，**本次决策是基准** | 不回退、不逐像素对齐；v7.2.3 大部分属于想要的形态 |
| 0-2 | **design token 体系本身可重做** | 12 档尺寸 / 9 角色字号 / 颜色 / 动效均可推翻 |
| 0-3 | **本轮只出规格 + 改造计划** | 不改代码 |

## 待决策（spec.md §4，逐项拍板）

| # | 决策项 | 可选方向 | 结论 | 决策人 | 日期 | 备注 |
|---|---|---|---|---|---|---|
| D1 | **尺寸是否随窗口档放大**（影响面最大） | a 固定不随窗口变 / b 压缩随档幅度 / c 分层：内容固定·容器随档 / d 保持现状 / **e 重划随档覆盖边界（见 spec §4 修正）** | | | | 与 D2 同批；**用户 11-15 观察：随档有间距变化但不够完善 → 非 a / 非 d** |
| D2 | **字号层级：15 槽位 vs 9 角色 × 3 档** | a 恢复 15 槽位 / b 保留 9 角色调数值 / c 取消随档保留角色 / d 保持现状 | | | | 与 D1 同批 |
| D3 | 圆角与组件尺寸 | a 恢复旧值 / b 只回退 Compact / c 保持现状 | | | | 建议先看样板页 |
| D4 | 大尺寸档 row/panel/card/hero | a 删除随档改固定 / b 收敛幅度 / c 保留 | | | | 与 D1 联动 |
| D5 | 动效时长 | a 恢复 200/400/650/3000 / b 保留 200/300/400/800 / c 只调长时长档 | | | | 建议实机听观感 |
| D6 | 颜色 / 毛玻璃是否纳入本轮 | a 不纳入 / b 借机重定主色与玻璃强度 | | | | 建议 a（数值未变） |
| D7 | 响应式新增行为 | a 全保留 / b 退回宽度三档 / c 按需取舍 | | | | 与 D1 联动 |
| D8 | 形态锚点怎么取 | a v7.2.3 代码 + 官网截图 / b 补跑 v7.2.3 补拍 / c storybook 为准 | | | | 建议 a，必要时补 b |

> 每项的可核实证据与「建议（供拍板，非既定结论）」见 [spec.md](spec.md) §4；建议可直接否掉。**D1 已补 11-15 用户观察与代码诊断，见 spec §4「D1 的实质」**。

## 施工批次（用户 2026-11-15 定稿）与阶段进度

| 阶段 | 状态 | 备注 |
|---|---|---|
| **P1 全局层** | **进行中** | 41 个 `.kt`；第 1 组施工单 [p1-worklist.md](p1-worklist.md) 已出（基础组件 4 文件 / 21 项对照），待逐处拍板；改完 Desktop(mac) 实机看效果 |
| P2 Tab 层 | 未开始 | `MainShell` 4 个 Tab：Home / Gallery / List / User |
| P3 子页面 | 未开始 | 其余 26 个 `NavigationGraph` entry |
| D1–D8 决策 | 边做边收敛 | **不再是开工前置**；P1 结束时至少给出「随档边界」结论 |
| Android 端实机 | 未开始 | S4 前必做；SDK + AVD 已具备 |
| S4 验收 | 未开始 | **硬门槛：Android 必做 + Desktop 至少一端（mac 即可）**；此时重建走查工具 |
| S5 收口 | 未开始 | |

## S4 实机门槛（硬约束，用户 2026-11-15 定稿）

- [ ] **Android 端实机验收完成（必须）**：`./gradlew :android:app:assembleDebug` + AVD / 真机装包；全部适用屏 × 亮 / 暗，另含横屏融合侧栏与系统最大字体
- [ ] **Desktop 端实机验收完成（至少一端，macOS 即可）**：☐ macOS　☐ Windows　☐ Linux；全部适用屏 × 亮 / 暗，另含 Compact / Medium / Expanded 三档
- [ ] 两端结论均来自实机观察，非代码比对 / 文档推演 / 静态守门
- [ ] Desktop 其它 OS / iOS 未覆盖项标 `—` 并写明原因，未默认通过

## 环境事实（已验证，可复用于 S4）

- **Android 基础条件（2026-11-15 实测，尚未实机跑过）**：SDK `/Users/xi/Library/Android/sdk`（`local.properties` 的 `sdk.dir` 已配）、`platform-tools/adb` 与 `emulator/emulator` 可执行、AVD `Medium_Phone`（target `android-36.1`）已装；`adb` 不在 PATH、`ANDROID_HOME` 未设。S4 前需 `./gradlew :android:app:assembleDebug` + 启动 AVD 装包确认。

- **2026-11-15**：Desktop `./gradlew :desktop:app:run` 渲染正常；`undecorated` 无边框窗口**可拖拽改宽度**；初始主题暗色。三档走查无障碍。
- **FFmpeg 阻塞已解除**：`release-assets.githubusercontent.com` 被本机 DNS 劫持到 `127.0.0.1`（`dscacheutil` 实测，代理软件所致，**非脚本缺陷**）。用户手动下载官方包 `~/Downloads/ffmpeg-9.0-macos-arm64.zip`，SHA256 `5267ef14…976c603` 与 `ffmpegArtifacts` 一致；经 vendor 通道由 Gradle 自行输出 `SHA256 校验通过` → 落地 **ffmpeg 9.0** → 指纹 `macos/arm64@9.0 sha256=5267ef…`。构建脚本改动**已整体回退**，`git diff` 为空。
- `clean` 后重建：`mkdir -p ffmpeg-vendor/macos/arm64 && cp ~/Downloads/ffmpeg-9.0-macos-arm64.zip ffmpeg-vendor/macos/arm64/ffmpeg`。
- 按 [plan.md](plan.md) §1 口径，以上属环境事实，**不记形态缺陷**。
