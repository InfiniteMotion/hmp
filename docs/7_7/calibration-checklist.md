# 7.7 · 人工校准进度清单

> **用途**：追踪 UI 人工校准（实机视觉走查）进度。与 §8 静态/编译验证分开记，本领域只看眼睛看到的东西。
> **建立**：2026-11-21　**当前焦点**：**音乐库 / Gallery（`GalleryScreen.kt`）— 校准中**
> 上一焦点：AI 主页（`HomeScreen.kt`）——外观改动已完成，实机项仍待确认（见台账 P1）。
> **覆盖维度**（依据 [spec §8](spec/hmp-proportional-layout.md#8-验证记录与硬门槛) 硬门槛）：每个对象须在 **Android 手机/平板 × 竖/横** 与 **Desktop mac** 上看过 **亮/暗**；未覆盖标 `—` 并写原因，不默认通过。
> **记录纪律**：只写实机观察到的现象，不写代码推演。清单只记「是否看过 / 有无问题」，问题细节进 §3 台账。校准中发现的形态缺陷登记后按 spec 硬性规则 R1–R15 判归属。

## 状态符号

| 符号 | 含义 |
|---|---|
| ⬜ | 未校准 |
| ◐ | 校准中（当前正在看） |
| ✅ | 已通过（覆盖维度内无问题） |
| ⚠ | 有问题（见 §3 台账编号） |
| — | 不适用（须在「覆盖记录」写原因） |

「覆盖记录」列用简写记已看维度，例：`Android 手机竖/横·亮 已看；mac·亮暗 已看；平板、暗色 待`。

---

## 1. 主要页面

### Tab 主屏

| 页面 | 文件 | 状态 | 覆盖记录 | 备注 |
|---|---|---|---|---|
| AI 主页 | `library/pages/HomeScreen.kt` | ⚠ | 本轮外观改动完成 | 玻璃/家族色改动见台账 P1，实机待确认；焦点已移走 |
| **音乐库 / Gallery** | `library/pages/GalleryScreen.kt` | **◐** | | **当前焦点**；滚动列表页，检查项见 §4 |
| 音乐列表 | `library/pages/ListScreen.kt` | ⬜ | | |
| 我的 | `settings/pages/UserScreen.kt` | ⬜ | | |

### library 子页

| 页面 | 文件 | 状态 | 覆盖记录 | 备注 |
|---|---|---|---|---|
| 专辑详情 | `AlbumScreen.kt` | ⬜ | | |
| 歌手详情 | `ArtistScreen.kt` | ⬜ | | |
| 搜索 | `SearchScreen.kt` | ⬜ | | 首个内容级迁移页 |
| 自定义分类 | `CustomScreen.kt` | ⬜ | | |
| 编辑标签 | `EditMusicTagsScreen.kt` | ⬜ | | iOS 入口隐藏 |
| 推荐列表 | `RecommendListScreen.kt` | ⬜ | | |
| 歌曲详情 | `SongDetailScreen.kt` | ⬜ | | |

### settings 子页

| 页面 | 文件 | 状态 | 覆盖记录 | 备注 |
|---|---|---|---|---|
| 设置 | `settings/pages/SettingScreen.kt` | ⬜ | | 滚动页策略验证页（横 `w()` / 纵 `em()`） |
| 个人资料 | `ProfileSettingsScreen.kt` | ⬜ | | |
| 备份 | `BackupSettingsScreen.kt` | ⬜ | | |
| 曲库设置 | `LibrarySettingsScreen.kt` | ⬜ | | |
| 听歌数据 | `UserUsageDataScreen.kt` | ⬜ | | 含图表/热力图 |
| 音效 | `AudioEffectsScreen.kt` | ⬜ | | 仅 Android 有入口 |

### agent 子页

| 页面 | 文件 | 状态 | 覆盖记录 | 备注 |
|---|---|---|---|---|
| 对话 | `agent/chat/ChatScreen.kt` | ⬜ | | |
| AI 配置 | `agent/config/AIScreen.kt` | ⬜ | | 注意：这是配置页，非「AI 主页」 |
| Agent 配置 | `agent/config/AgentConfigScreen.kt` | ⬜ | | |
| 审计日志 | `agent/monitor/AuditLogScreen.kt` | ⬜ | | |
| Agent 看板 | `agent/monitor/AgentMonitorScreen.kt` | ⬜ | | |

### player / 其它

| 页面 | 文件 | 状态 | 覆盖记录 | 备注 |
|---|---|---|---|---|
| 播放页 | `player/pages/PlayerScreen.kt` | ⬜ | | 无底栏场景（inset 2%） |
| 歌词页 | `player/pages/LyricsScreen.kt` | ⬜ | | 无底栏场景 |
| 歌单 | `playlist/pages/PlaylistScreen.kt` | ⬜ | | |
| 歌单管理 | `playlist/pages/PlaylistManageScreen.kt` | ⬜ | | |
| 启动页 | `common/pages/IntroScreen.kt` | ⬜ | | |
| 库版本过新 | `common/pages/DatabaseTooNewScreen.kt` | ⬜ | | |

**容器基类**（随各页一起看，不单列状态）：`common/pages/base/SubScreen.kt`（两级作用域）、`TabScreen.kt`（两级作用域）。

---

## 2. 主要组件

按模块分组。组件随宿主页面一起看，状态记「是否在任一宿主页确认过比例表现」。

| 组件 | 文件 | 状态 | 覆盖记录 | 备注 |
|---|---|---|---|---|
| 卡片容器 | `common/components/base/HMPCard.kt` | ⬜ | | 全站基础 |
| 标题组件 | `common/components/base/TitleWidget.kt` | ⬜ | | 标题下间距 `em` |
| 按钮组（4 个） | `common/components/base/MyButton.kt` | ⬜ | | PlayControlButtonTwo / Back / Search / NewPlaylist |
| 输入框 | `common/components/base/HMPTextField.kt` | ⬜ | | 高度改 `em(BAR)`，控件高度口径未决 |
| 空/错/载状态 | `DefaultEmpty / DefaultError / DefaultLoading.kt` | ⬜ | | |
| 加载态包装 | `LoadStateContent.kt` | ⬜ | | |
| 头像 / 图标 | `Avatar.kt` / `SharedLabelIcon.kt` | ⬜ | | |
| 分段控件 | `common/components/SegmentedControl.kt` | ⬜ | | |
| 胶囊 | `Capsule.kt` | ⬜ | | |
| Tab 指示器 | `TabPageIndicator.kt` | ⬜ | | |
| 区块头 | `SectionHeader.kt` | ⬜ | | |
| 封面 | `library/pages/components/AlbumCover.kt` | ⬜ | | |
| 入口行 | `library/pages/components/FeatureEntryRow.kt` | ⬜ | | 卡间距 `cardGap` 显式传值 |
| 电台卡 | `library/pages/components/RadioCard.kt` | ⬜ | | 正方形 + 宽封顶 |
| 列表横幅 | `library/pages/components/ListBanner.kt` | ⬜ | | |
| 音乐列表三件套 | `musiclist/MusicList.kt` / `MusicListItem` / `MusicListHeader` | ⬜ | | 含索引条 / 滚动条 / 编辑工具条 |
| 迷你播放条 | `player/components/MiniPlayerBar.kt` | ⬜ | | |
| 电台入口卡 | `player/components/RadioEntryCard.kt` | ⬜ | | |
| 圆点分页器 | `player/components/DotPager.kt` | ⬜ | | |
| 听歌图表 | `settings/components/ListeningChart.kt` | ⬜ | | |
| 热力图 | `settings/components/ListeningHeatmap.kt` | ⬜ | | |
| **Hello 卡族（13 文件）** | `agent/cards/HelloCard*.kt` | ⚠ | | R 未迁项：`maxCardHeightDp = 520f` 固定上限仍在；形状一致性待实机判定（见 §4） |
| 底栏四件套 | `agent/shell/BottomFusionBar.kt` / `CompanionCapsule.kt` / `RadioConsole.kt` / `FusionSidebar.kt` | ⬜ | | 按 R15 恒 48dp、**不缩放**；宽屏占比偏小是已知接受项 |

---

## 3. 问题台账

只登记实机观察到的现象。编号在 §1/§2 状态列引用。

| # | 对象 | 场景/主题 | 现象 | 根因/处置 | 状态 |
|---|---|---|---|---|---|
| P1 | AI 主页搜索框 / 电台卡 / 今日·私人推荐 / 探索入口卡 | 待实机 | 统一视觉：这几处卡片与底栏融合栏一样带毛玻璃，播放时显现 | `HMPCard` / `HMPTextField` 加 `hazeState` 参数（默认 null 零影响其它页面），主页 4 处传 `LocalAppHazeState.current`；复用底栏 `hazeStyleForIntensity()` / `hazeTintAlpha()`。**Hello 卡族按用户决策不做** | 已改代码，`compileKotlinDesktop` + design-token 守门通过；待实机确认 |

### 本次改动明细（2026-11-21）

- `common/components/base/HMPCard.kt`：新增 `hazeState: HazeState?`，非 null 时 `hazeEffect` + 半透明 surface 底色；默认 null 保持原样。
- `common/components/base/HMPTextField.kt`：同上，`innerBox` 走玻璃。
- 主页透传链：`HomeScreen` 的 `SearchSection`→`HomeSearchBar`、`RecommendSection`→`RadioCard` + `RecommendEntryCard`、`ExploreSection`→`FeatureEntryRow` 均读 `LocalAppHazeState.current`；`RadioCard` / `FeatureEntryRow` 加同名参数透传到 `HMPCard`。
- **规范口径待确认**：`hmp-design.md` §7.1 现写「内容区卡片不用毛玻璃」，本次通过开关在 4 处内容卡开启，属新视觉决策，尚未改规范文本。
- 非播放态无 `DynamicBackground`，玻璃下为纯色底 → 视觉收益主要在播放态（用户已知悉接受）。

### 本次改动明细（2026-11-21 · 二）—— ANCHOR / RADIO_STATUS 卡

用户决策：这两张 Hello 卡**单独解禁**玻璃，去掉封面取色渐变，无播放时与其它卡片一致的纯色底。

- `agent/cards/HelloCardAnchor.kt` / `HelloCardRadioStatus.kt`：删除 `paletteColors` 取色 + `animateColorAsState` 渐变（原 0.95/0.90 alpha）；底色改 `surfaceContainer 15%`（无 haze）/ `surface + hazeTintAlpha()`（有 haze）；卡片自身读 `LocalAppHazeState.current` 并加 `hazeEffect` + `.background(color, RoundedCornerShape(pSection))`。全部硬编码 `Color.White` 文字/进度条改 `MaterialTheme.colorScheme.onSurface` 系（主题自适应，浅底不再白字）。
- 透传链未改：两张卡在内部读 CompositionLocal，不逐层传参（HomeScreen / Coverflow / FamilyDispatch 零改动）。
- 保留：`AdvancedLyrics` 内部本就用 `onSurface`，无需改；封面图、指示器、文案不变。
- 验证：`compileKotlinDesktop` ✅（首轮缺 `MaterialTheme` import 已修）、design-token 274 文件 8 规则 0 违规。
- 待实机：播放态玻璃效果、浅色主题下 onSurface 文字对比、切歌不再有封面渐变过渡是否符合预期。

### 本次改动明细（2026-11-21 · 三）—— 家族色纯色（推翻上一轮纯色取值）

用户细化：不播放时要「跟其它 Hello 卡类似的一种纯色」，且 ANCHOR / RADIO_STATUS **各自独立固定色**（像 Greeting 琥珀 / Narrative 紫各有身份色）。上一轮的 `surfaceContainer 15%` 太淡、不像家族卡，本轮改掉。

- `HelloCardPalette.kt`：删除 `CoverFallback`（已无引用），新增 `Anchor`（靛蓝 #3F51B5/#303F9F）与 `RadioStatus`（玫红 #D81B60/#AD1457）两组固定家族色；文件头「七类」改「各家族」。
- 两张卡底色：`surfaceContainer 15%` / `surface+hazeTintAlpha()` → 各自家族色 `Start`，`alpha=1f`（无 haze 时纯色）/ `0.75f`（有 haze 时留出 25% 让玻璃透出）。删 `hazeTintAlpha` 引用。
- 文字：上一轮改的 `onSurface` **改回 `Color.White`** —— 家族色是深色实底，浅色主题下 onSurface 为深色会看不清；白字在靛蓝/玫红上对比安全。
- 验证：`compileKotlinDesktop` ✅、design-token 274 文件 8 规则 0 违规。
- 待实机：0.75 alpha 下家族色是否够"纯"、播放态玻璃透出比例、白字对比。alpha 是唯一需实机微调的参数（`*_GLASS_ALPHA`）。

### 本次改动明细（2026-11-21 · 四）—— 播放态纯玻璃（最终口径）

用户澄清："播放时不用留 25% 透出，播放时纯玻璃"。**推翻上一轮的 0.75 半透明方案**。

- 判据改为**播放态驱动**（非 hazeState 是否存在——它在 AppRoot 恒非 null）：
  `glassHaze = LocalAppHazeState.current?.takeIf { isPlaying && currentPlayingMusic != null }`
  与 `DynamicBackground` 的显示条件（`isPlaying && currentMusic != null`）一致，保证玻璃底下必有动态背景。
- **播放中**：`containerColor = Color.Transparent` + `hazeEffect` → 纯玻璃，家族色不参与。
- **未播放**：`containerColor = 家族色 Start` 实底，无 hazeEffect → 与 Greeting/Discover 等其它 Hello 卡一致。
- 两张卡各自注入 `PlaybackController`（ANCHOR 复用已有实例，RADIO 新增），`collectAsState` 读 `isPlaying` / `currentPlayingMusic`。
- 已删除 `ANCHOR_GLASS_ALPHA` / `RADIO_GLASS_ALPHA` 常量；用 `takeIf` 避免 R11 禁用的 `!!` 与"condition always true"警告。
- 验证：`compileKotlinDesktop` ✅（无新增警告）、design-token 274 文件 8 规则 0 违规。
- 待实机：播放态纯玻璃下白字/歌词对比、切歌瞬间玻璃↔家族色切换是否突兀。

### 本次改动明细（2026-11-21 · 五）—— 玻璃态补回卡片轮廓

用户实机反馈：上一轮播放态 `Color.Transparent` + haze 后「没有卡片的行了，全透明」——玻璃 tint 太淡且无描边，卡片融进动态背景看不出形状。

- 玻璃态底色：`Color.Transparent` → `surface.copy(alpha = hazeTintAlpha())`（与底栏/HMPCard 玻璃态同款淡 tint）。
- 玻璃态加细描边：`border(metrics.stroke.hairline, onSurface.copy(alpha=0.14f), RoundedCornerShape(pSection))` —— 与底栏胶囊 `onBackground 14% hairline` 同构，勾出卡片轮廓。
- 非播放态不变：家族色实底、无 haze、无描边。
- 验证：`compileKotlinDesktop` ✅ 无新增警告、design-token 274 文件 8 规则 0 违规。
- 待实机：轮廓是否足够（描边 alpha 0.14f 可调）、淡 tint 下家族身份色是否还需保留一丝。

---

## 4. 当前焦点：音乐库 / Gallery 检查项

`GalleryScreen.kt` 是**滚动列表页**（`TabScreen` + `MusicList`，内容高度无界），与主页「一屏不滚动」的样板屏不同。按 spec §3 滚动页策略（横 `w()` + 纵 `em()`、**禁用 `h()`**）派生检查项，不是新增规格。

| # | 检查点 | 判据 / 已知结构 | 结果 |
|---|---|---|---|
| G1 | 标题栏 | `TabScreen` 两级作用域；标题栏水平 padding `w(0.04)`、间距 `em(COZY)` | ⬜ |
| G2 | 列表头部（筛选/排序） | `HeaderConfig.Full`；横屏 `singleRowFilter=true` 收成单行，竖屏两行 | ⬜ |
| G3 | 列表项 `ItemVariant.Gallery` | 索引 `showIndex`、复选框、菜单入口三者的间距与对齐 | ⬜ |
| G4 | 横屏双列 | `columns = if (isLandscape) 2 else 1`；双列下项宽/间距是否协调 | ⬜ |
| G5 | 索引跳转条 | `indexJumpConfigForOrderBy` 生成的侧边索引条位置/触达 | ⬜ |
| G6 | 滚动到底呼吸区 | `bottomSpacerHeight = pRow`（`em(ROW)`），末项不被底栏压住 | ⬜ |
| G7 | 长按进入编辑态 | `enableLongPressToEnterEdit` + `EditConfig`，编辑 toolbar 占位是否正确 | ⬜ |
| G8 | 播放中项高亮 | `CurrentPlayingConfig(index, autoScrollToCurrent=false)` 的视觉标记 | ⬜ |
| G9 | 弹窗玻璃 | `ConfirmDialog`（单项/批量移除）、`PlaylistPickerDialog`（带 haze）在亮/暗下表现 | ⬜ |
| G10 | 亮/暗 + 最大字体 | 两主题、系统最大字体下列表项文字不溢出、索引条不重叠 | ⬜ |

结果列用 `✅` / `⚠ #台账号` / `— 原因`。

### 4a. 上一焦点：AI 主页检查项（待实机）

`HomeScreen.kt` 样板屏的检查项，改动见台账 P1，仍未实机确认，暂保留供回查。

| # | 检查点 | 判据 / 已知参数 | 结果 |
|---|---|---|---|
| C1 | 三套场景拓扑 | 竖屏单列 4 区块 / 紧凑横屏融合侧栏两栏、省略两标题但留全部入口 / 非紧凑横屏两栏完整 | ⬜ |
| C2 | Hello 卡族形状一致性 | 列表卡填满、专辑卡内部留边是否协调（spec §8 明确待判定） | ⬜ |
| C3 | 平板横屏左栏邻卡裁切幅度 | 斜倚卡外缘是否被 clip 得不自然 | ⬜ |
| C4 | 竖屏探索卡偏矮 | 入口卡文字是否被压（紧凑横屏曾因此从 20%→24%） | ⬜ |
| C5 | 系统最大字体溢出 | `baseFont` 已剔除 fontScale；超大字体下固定高度分区是否仍拥挤 | ⬜ |
| C6 | 搜索框圆角 | `RoundedCornerShape(percent = 36)`，矮框上不得变胶囊 | ⬜ |
| C7 | 卡片间距一致性 | 推荐区横 / 推荐卡纵 / 探索区横三处统一 `CARD_GAP_EM = 1em` | ⬜ |
| C8 | 标题下间距一致性 | 「为你推荐」「探索」统一 `TITLE_CONTENT_GAP_EM = 1em` | ⬜ |
| C9 | 底部呼吸区对齐 | 根容器统一 `bottom = em(1.5)`，两栏底部须齐 | ⬜ |
| C10 | 亮/暗主题 | 两主题下卡片、玻璃、文字对比一致 | ⬜ |

---

### Gallery 本轮改动（2026-11-21）—— Sticky 玻璃顶栏

用户诉求：列表上方 header 带 haze，列表项上滑钻到 header 底下被模糊。

- `MusicList.kt`：外层 `Column` → `Box`；header/编辑栏从同层上一个改为 `align(TopCenter)` overlay 在列表之上，带 `hazeEffect` + `surface(hazeTintAlpha)` 淡 tint + `onSurface 14% hairline` 描边（与底栏玻璃同构）。列表用 `config.copy(contentPadding = 原值 + top: HeaderBarTotalHeight + pBase)` 让位，初始不遮挡。
- `MusicListHeader.kt`：`HeaderBarTotalHeight` 改 `internal`，供列表算让位高度。
- 索引条/滚动条 `fillMaxHeight().padding(top=headerTop)`，顶部让开玻璃区。
- **共享组件**：影响所有用 `MusicList` 的页面（Gallery / List / Album / Artist / Search / Playlist / 歌单区等），不只 Gallery——统一视觉。
- haze 采样：列表项与 DynamicBackground 都在 AppRoot 根 `hazeSource` 内，能被 header 玻璃模糊；非播放态底下是纯色。
- 验证：`compileKotlinDesktop` ✅（首轮 calculateStartPadding / Alignment.Top 两处已修）、design-token 274 文件 8 规则 0 违规。
- **待实机**：① 列表项钻入 header 的模糊效果；② 编辑态 toolbar 高度（bar）≠ header（base+block+micro），切换瞬间缝隙；③ `autoScrollToCurrent` 的居中 offset 未计 headerTop，可能偏上；④ 索引条顶部是否与玻璃对齐；⑤ 亮/暗主题玻璃对比。

### Gallery 本轮改动（2026-11-21 · 二）—— 抛弃 TabScreen，自定制一整条玻璃顶栏

用户诉求：当前 MusicListContent 往上的所有部分（含状态栏）合成**一整条连续玻璃**，状态栏也有动态背景。采用**渐进式**：只 Gallery 自定制，List/User 仍用 TabScreen。

- `WindowSizeClass.kt`：新增 `LocalTopInset`（状态栏高度，默认 0dp）。
- `AppRoot.kt`：去掉整页 `.statusBarsPadding()`，改为计算 `WindowInsets.statusBars.getTop()` 并 provide `LocalTopInset`；平台悬浮标题栏 `LocalTitleBarInset` 仍由 Root 统一处理。
- `TabScreen.kt`：内部 Column 加 `.padding(top = LocalTopInset.current)`，List/User 视觉不变。
- `GalleryScreen.kt`：**抛弃 TabScreen**，自定制顶栏——`ProportionalBox` 内 Box 布局：列表层 + `align(TopCenter)` 玻璃栏。玻璃栏从上到下 = 状态栏让位区（`LocalTopInset`）+ 标题「曲库」+ 搜索按钮 + `MusicListHeader`（排序/筛选/播放）。带 `hazeEffect` + `surface(hazeTintAlpha)` + `onSurface 14% hairline`，从屏幕顶延伸到列表。
- `MusicList` 传 `config.copy(header=None, contentPadding.top=玻璃栏高度)`，不再渲染自己的 header；左右 padding 保留原 config。
- **编辑按钮**：Gallery 定制栏 `showEditButton=false`（编辑态状态在 MusicList 内部拿不到）；入口靠列表长按（`enableLongPressToEnterEdit=true`），不渲染死按钮（R12）。
- `LocalTabHeaderContent`（AppRoot provide）全仓无人消费，是死代码——本轮未动，可后续清理。
- 验证：`compileKotlinDesktop` ✅、design-token 274 文件 8 规则 0 违规、ktlint 0 问题。
- **待实机**：① 玻璃是否真的画进状态栏区（Android 已 edge-to-edge + 透明状态栏）；② `glassBarHeight` 是近似（titleRowHeight 用 `titleGap*2+BLOCK`），标题行/header 间是否有缝或重叠；③ 列表项钻入玻璃的模糊效果；④ 编辑态：长按进编辑后，编辑 toolbar 在 MusicList 内部（玻璃栏下方），与定制顶栏的关系；⑤ `autoScrollToCurrent` offset 未计玻璃栏高度；⑥ indicator（门面页顶部横条）本轮未做——与 Gallery 不同页。

### Gallery 本轮改动（2026-11-21 · 三）—— 修复毛玻璃不生效

用户实机反馈：玻璃栏能画进状态栏（穿透成功），但「列表是全透在下方的」——列表项在玻璃下没被模糊。

**根因**：Gallery 页在 `NavDisplay` + `HorizontalPager` 内，页面被 graphicsLayer 包裹，玻璃栏的 `hazeEffect` 采样不到 `AppRoot` 最外层的 `hazeSource`（底栏在 Scaffold 外、不受 pager 包裹，所以底栏 haze 一直生效）。之前 ANCHOR/RADIO 卡在首页 pager 内 haze 弱，同源。

**修复**（照 `AgentMonitorScreen` 范式）：
- `GalleryScreen.kt` 本页 `rememberHazeState()` 建局部 state；
- 列表层包 `Box(Modifier.hazeSource(state = hazeState))`，列表项成为采样源；
- 玻璃栏 `.hazeEffect(state = hazeState, hazeStyleForIntensity())` + 半透明 surface 底，三者同处本页 layout 树，绕过跨 pager 采样。
- 局部 haze 只采本页列表项；动态背景（在全局 source 下）靠半透明底自然透出，不是 haze 采的对象。
- 验证：`compileKotlinDesktop` ✅、design-token 0 违规、ktlint 0 问题。
- **待实机**：列表项钻入玻璃的模糊是否可见；`hazeStyleForIntensity()` 在局部 state 下强度是否合适（可调设置页强度）。

### 状态栏 padding 回归修复（2026-11-21）—— 逐页消费 LocalTopInset

用户反馈「首页的状态栏 padding 丢失」。根因：全局下放 `statusBarsPadding` 后，只有 `TabScreen`（List/User）和 Gallery 自定制栏消费了 `LocalTopInset`，Home 与所有子页没人消费 → 内容顶到状态栏。用户决策：**不恢复全局 padding**，逐页补。

- `HomeScreen.kt`：根 Column 的 `top = scope.h(TOP_PADDING)` → `LocalTopInset.current + ...`。
- `SubScreen.kt`：子页基类顶部 `padding(top = em(COZY))` → `LocalTopInset.current + ...`（一改覆盖 Album / Artist / Search / 设置 等所有子页）。
- **未处理**：Player / Lyrics / CompanionChat / Intro 等全屏沉浸页——它们本就 edge-to-edge，可能故意不留状态栏 padding，未确认前不动。若实机发现也顶状态栏，同法补 `LocalTopInset.current`。
- 验证：`compileKotlinDesktop` ✅、design-token 0 违规、ktlint 0 问题。

### Gallery 微调（2026-11-21 · 四）—— 标题字阶

用户实机反馈「音乐库 title 偏小」。

- `GalleryScreen.kt` 标题 `typo.title`（22/24/26sp）→ `typo.display`（28/31/34sp，TypeScale「播放器歌名」档）。
- `glassBarHeight` 的 `titleRowHeight` 估算用 `BLOCK=2.32em`（≈35dp），display 行高 28sp×1.25≈35dp，仍吻合，暂不调。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题。
- 待实机：标题与搜索按钮的垂直对齐（display 字高变大后 SearchButton 是否需居中微调）。

### Gallery 微调（2026-11-21 · 五）—— 顶栏间距对称

用户实机反馈：title 与下方控制栏间距偏大；控制栏到分割线应有一段与之前相等的间距。

- `GalleryScreen.kt` 新增统一间距 `barGap = em(COMPACT)`（0.56em，原标题底部是 `titleGap=COZY` 1.12em，减半）。
- 标题 Row：`padding(vertical=titleGap)` → `padding(top=titleGap, bottom=barGap)`（顶部到状态栏区仍用 titleGap，底部收窄）。
- 控制栏下方新增 `Spacer(height=barGap)` → 控制栏↔底部分割线的间距 = 标题↔控制栏的 barGap，两段对称。
- `glassBarHeight` 同步：`... + titleRowHeight + barGap + HeaderBarTotalHeight + barGap`（原末尾是 titleGap，现两段 barGap）；`titleRowHeight` 去掉一个 titleGap（标题 Row 现在只有顶部 titleGap）。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题。
- 待实机： MusicListHeader 内部自带固定 token 垂直 padding，两段"可见间距"可能仍有细微差异；如不等，微调 barGap 或给 header 加 padding 开关。

### Gallery 微调（2026-11-21 · 六）—— 索引条被顶栏盖住

用户实机反馈：索引条被顶部玻璃覆层盖住。

- 根因：Gallery 自定制顶栏后传 `header=None` → `MusicList` 内 `headerTop=0`，索引条/滚动条的 `padding(top=headerTop)` 变成 0，没让位；玻璃栏高度在 `config.contentPadding.top` 里，索引条没跟。
- `MusicList.kt`：索引条与滚动条的让位 `headerTop` → `config.contentPadding.calculateTopPadding() + headerTop`（与列表内容 `listContentPadding.top` 完全一致）。用 header 的页：contentPadding.top 通常为 0，行为不变；Gallery：跟随玻璃栏高度。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题。
- 待实机：索引条顶部与玻璃栏底边的对齐、索引条点击热区是否仍正确。

### 顶部 indicator 移除（2026-11-21）—— 底部导航栏已承担切换

用户决策：「顶部 indicator 全部移除，底部有导航栏」。

- 删除 `common/components/TabPageIndicator.kt`（全仓唯一使用点是 AppRoot）。
- `AppRoot.kt`：删 indicator 定义块（total/page/tabHeader）、`AnimatedVisibility` 浮层整块、`LocalTabHeaderContent provides` 那一层 CompositionLocalProvider、2 个 import、相关注释。
- `TabScreen.kt`：删死代码 `LocalTabHeaderContent`（全仓无人消费）+ 对应 import。
- `MainShell.kt`：更新注释。
- ktlint format 自动清理缩进（删 provider 层后整块少 4 空格）与未用 `fillMaxWidth` import。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件（原 274，删了 1 文件）8 规则 0 违规。Tab 切换现仅靠底部导航栏。

### Gallery 微调（2026-11-21 · 七）—— 玻璃栏与列表背景色差

用户实机反馈：无列表项滑入时，顶部玻璃栏背景色与下方列表背景色不一致。

- **根因（两层 surface 叠加）**：① hazeStyleForIntensity 的 `backgroundColor=surface`（文档定义"画在模糊内容后的不透明底色"）；② Gallery 又叠 `.background(surface.copy(alpha=hazeTintAlpha()))`。无源时玻璃栏渲染成 surface 混色，列表区是纯 background（根 349 行），故有色差。播放/有列表项时色差被模糊内容淹没。
- **修复**（用户选"去掉额外 background"）：删除 Gallery 玻璃栏的 `.background(...)`；并把 `hazeStyleForIntensity().copy(backgroundColor = Color.Transparent)` —— 无源时透出根 background，与列表一致；有源（列表项滑入）时照常模糊 + 自带 tint。
- 注意：只改 Gallery 的 style 副本，不动全局 hazeStyleForIntensity（其它组件不受影响）。
- ktlint format 清理了未用 `background` / `hazeTintAlpha` import。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。
- 待实机：无色差是否达成；有源时玻璃是否仍够明显（backgroundColor 透明可能让模糊略淡，可在设置页调 haze 强度）。

### Gallery 微调（2026-11-21 · 八）—— 溢出列表项模糊增强

用户实机反馈：列表项上滑溢出到顶部玻璃栏后面时「有模糊但太淡」。

- `GalleryScreen.kt` 玻璃栏 haze style 副本追加 `blurRadius = 36.dp`（全局默认 20dp，仅本栏覆盖，不影响底栏/弹窗）。
- 与上一轮的 `backgroundColor=Transparent` 配合：无色差 + 强模糊。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题。
- 待实机：36dp 是否过糊（列表内容辨识度）；如偏弱/偏强调此单值即可。

### Gallery 微调（2026-11-21 · 九）—— 模糊太淡的根因修复

用户反馈：blurRadius 调到 36dp 后「没啥变化」。

- **根因**：上一轮（七）为消色差把 `backgroundColor` 改成 `Color.Transparent`。但 haze 文档明确 backgroundColor 是「画在模糊内容后的底色，理想不透明」——透明了就没有对比基底，模糊被原背景冲淡，blurRadius 再大也显不出来。
- **修复**：`backgroundColor` 从 `Color.Transparent` → `MaterialTheme.colorScheme.background`（与列表区同色、不透明）：无源时无色差，有源时作模糊打底、模糊清晰。blurRadius 36dp 保留。
- **教训**：消色差不能简单改 Transparent——会破坏 haze 的模糊打底。正确做法是用与周边同色的不透明底色。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题。
- 待实机：模糊是否明显起来；无源时 background 打底与列表是否真无色差。

### Gallery 顶部改造（2026-11-22 · 十）—— 从 haze 改为歌词式内容模糊

用户决策：haze 的问题是「整块糊（内容+背景一起），与周边背景反差大」，不是歌词那种「内容糊、背景清晰」的离焦质感。改用歌词方案。

**为什么不继续调 haze**：haze 原理决定它模糊覆盖区的全部像素（内容+背景），调 blurRadius/backgroundColor 只改变糊块观感，改不了「整块糊」本质。歌词用 `Modifier.blur` 糊内容自身、背景不动——才是要的质感。

**代价（已与用户确认接受）**：`Modifier.blur` 以组件为单位 → 列表项「整项糊」，做不到只糊进入顶栏的那部分；滚动时逐项测位置有性能开销。

- `MusicListConfig.kt`：新增 `TopBlurConfig(barBottomY, blurRadius)` + `LocalTopBlur` CompositionLocal（默认 null = 不启用）。
- `MusicListItem.kt`：读 LocalTopBlur + `onGloballyPositioned` 测自身 `positionInWindow().y`，顶部越过 `barBottomY` 即整项 `Modifier.blur(radius.dp)`。用 `takeIf`+`let` 消除恒真警告。
- `GalleryScreen.kt`：移除局部 hazeState/hazeSource/hazeEffect；顶栏改普通 `background` + 描边 + `onGloballyPositioned` 测 `boundsInWindow().bottom` 下发；用 `CompositionLocalProvider(LocalTopBlur provides TopBlurConfig(...))` 包列表。新增 `TOP_BLUR_RADIUS_DP=4f`（歌词正文 2.5dp，列表略强）。PlaylistPickerDialog 的 haze（LocalAppHazeState）保留不动。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。
- **待实机**：① 整项糊的分界是否可接受；② 4dp 强度；③ 滚动性能（逐项 onGloballyPositioned + blur），掉帧则用 derivedStateOf 或改只糊封面层；④ 顶栏 background 实色是否重新引入与列表色差（歌词式下顶栏不透明反而应无此问题）。

### Gallery 微调（2026-11-22 · 十一）—— 顶栏全透明

用户决策：列表项已自身模糊（歌词式），顶栏不需要实色底，「定栏可以全透明」。

- `GalleryScreen.kt`：顶栏去掉 `.background(colorScheme.background)`，只保留底部 hairline 描边作分隔线；底下内容（含糊掉的列表项）自然透出。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。
- 待实机：全透明下标题/搜索文字对比（底下是列表项时是否够清晰，必要时给文字加 alpha 小底或阴影）；分隔线是否够辨识。

### Gallery 微调（2026-11-22 · 十二）—— 模糊半径

用户「可以再糊一点」。`TOP_BLUR_RADIUS_DP` 4f → 7f（歌词正文 2.5 的近 3 倍）。编译通过。待实机确认强度。

### Gallery 微调（2026-11-22 · 十三）—— 去掉分隔线

用户「边界感觉不需要了」。顶栏去掉底部 hairline `.border()`，现在完全透明、无描边，与列表融为一体。编译 ✅、ktlint 0 问题、design-token 0 违规。

### Gallery 微调（2026-11-22 · 十四）—— 离焦项禁用点击

用户「进入下方就不应该能够被点击，现在还可以」。

- `MusicListItem.kt`：提取 `isBlurred = topBlur?.let { itemTopY < it.barBottomY } ?: false`（模糊判断复用）。
- `onRowClick` 改 `when`：`isBlurred -> no-op`（不播放/不选）；否则原编辑/播放逻辑。
- `onLongClick` 加 `!isBlurred` 条件：离焦项不触发「长按进编辑」。
- clickable modifier 保留（维持尺寸/ripple 结构），仅 onClick/onLongClick 变 no-op。
- 编辑态 checkbox 是子组件独立点击，模糊主要发生在浏览态，未处理。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。

### Gallery 微调（2026-11-22 · 十五）—— 触发缓冲

用户「进入顶栏下方多一点再触发，加一点缓冲」——避免 item 刚碰到顶栏底边就糊。

- `MusicListConfig.kt`：`TopBlurConfig` 加 `triggerOffsetPx: Float = 0f`（触发缓冲 px）。
- `MusicListItem.kt`：`isBlurred` 判断 `itemTopY < barBottomY - triggerOffsetPx`。
- `GalleryScreen.kt`：新增常量 `TOP_BLUR_TRIGGER_BUFFER_DP = 32f`（约半 item 高），用 `LocalDensity` 转 px 传入；加 `LocalDensity`/`dp` import。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。
- 待实机：32dp 缓冲是否合适（偏小则加大常量，偏大则减小）。

### Gallery 微调（2026-11-22 · 十六）—— 模糊半径

用户「模糊半径可以进一步加大」。`TOP_BLUR_RADIUS_DP` 7f → 12f。编译通过。待实机确认强度与性能。

### Gallery 微调（2026-11-22 · 十七）—— 修复「糊—清晰—糊」断续

用户诊断（正确）：**blur 没有作用到 item 之间的 16dp 空白带上**。

- **根因**：`Modifier.blur` 的图形层只覆盖它**右侧（内层）**的绘制内容。原链中 `.padding(vertical = pMicro)` 在 blur **左侧（外层）**，blur 图层只包住内容区（约 64dp），item 之间的 16dp 留白不在图层内 → 不被模糊 → 呈现清晰带。
- **修复**：把垂直 padding 从 `rowVisualModifier`（blur 外层）移到 blur **之后**（内层）。blur 图层覆盖整行高度，模糊把内容颜色向上下留白扩散，相邻 item 的糊块自然接续。
- 同时**撤销**前几轮两个错招：① 模糊态填 `background` 纯色（纯色模糊后仍是纯色，无视觉作用）；② 模糊态 padding 归零（会改变布局高度导致滚动抖动）。
- 布局不变（`height(height)` 外 + padding 内，内容区尺寸一致），仅改变 blur 图层范围。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。
- **待实机**：糊块是否连续；如仍有细缝，可加大 `TOP_BLUR_RADIUS_DP`（扩散范围随半径增大）。

### Gallery 编辑入口恢复（2026-11-22 · 十八）

用户反馈「列表编辑入口没了」。实际丢失两层：① 顶栏编辑按钮（当时设 `showEditButton=false`）；② **编辑态工具栏整个不渲染**——因为 `MusicList` 把 header 与 EditToolbar 包在同一个 `if (hasHeader)` 分支里，Gallery 传 `header=None` 就整块跳过。

- `MusicList.kt`：新增受控参数 `state: MusicListState = rememberMusicListState()`（类注释本就写了「内部或受控模式」）；删除内部自建 state；外层条件 `if (hasHeader)` → `if (hasHeader || showEditToolbar)`；非编辑分支加 `else if (hasHeader)` 守卫，避免 header=None 时误渲染空 header。
- `GalleryScreen.kt`：`rememberMusicListState()` 持有状态并传给 MusicList；`EditConfig(enabled=true, showToolbar=false)` 由本页渲染；顶栏按 `isEditMode` 切换 `MusicListEditToolbar`（全选/退出/批量删除）↔ `MusicListHeader(showEditButton=config.edit.enabled, onEditClick=enterEditMode)`。
- 高度对齐：`EditToolbarTotalHeight = Compact.bar = 48dp`，`HeaderBarTotalHeight = base+block+micro = 48dp`，切换不跳。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。
- **待实机**：编辑按钮出现、点击进编辑、工具栏全选/退出/批量删除、退出后回到排序栏。

### 平板横屏 item 文字被裁（2026-11-22 · 十九）

用户反馈：平板横屏下音乐列表 item 的歌名/艺术家/专辑三行，末行（专辑名）底部显示不全。

- **根因**：item 行高写死 `HMPMetricTokens.Compact.row = 80dp`，而内容的 padding/封面走 `em`（随窗口档 `baseFont` 放大）、文字走 sp（随档位 + fontScale 放大）。平板横屏档位更大 → 三行内容实际高度 > 80dp → 末行被裁。
- **用户决策**：固定 height 不动，只调字号。
- **实现**（`MusicListItem.kt` GalleryRow）：新增本地扩展 `TextStyle.tightened(factor)`（fontSize/lineHeight 同比缩，字阶层级不变）；横屏 `itemTextScale = 0.85f`（竖屏 1f 不缩）；三行 title/artist/album 统一套用。
- 撤销了中途试过的 `heightIn(min)`（改行高会破坏固定行高的整齐度）与「title 降档到 footnote」（会丢层级）。
- 验算：Medium 档三行 57.9dp × 0.85 = 49.2 < 可用 53.6 ✅；Expanded 档 62.05 × 0.85 = 52.7 > 可用 50.1（差 2.6dp，若实机仍裁则把系数降到 0.82）。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。

### 控制栏歌曲数量换行（2026-11-22 · 二十）

用户反馈：控制栏上的歌曲数量换行，要求单行显示。

- **根因**：`MusicListHeader` 里数量 `Text` 用 `Modifier.width(CountLabelWidth)`，`CountLabelWidth = Compact.block = 32dp`。平板横屏字号放大后，4 位数字（如 1250）超出 32dp，Text 默认 `softWrap=true` 会逐字符换行。
- **修复**（`MusicListHeader.kt` SimpleHeader + FullHeader 两处）：`width` → `widthIn(min = CountLabelWidth)`（保底对齐、内容多则自然变宽）+ `maxLines = 1` + `softWrap = false` 硬性单行。
- 删除不再使用的 `width` import。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。
- 待实机：大数字（4-5 位）是否单行且与其它按钮间距正常。

### 长按进入编辑模式恢复（2026-11-22 · 二十一）

用户要求把长按 item 进入编辑模式的逻辑加回来。

- **根因**：受控 state 改造后，`MusicListItem` 长按只调 `callbacks.onEnterEditMode()`（业务空回调），真正切编辑态的 `state.enterEditMode()` 只在 header 的 `onEditClick` 里调——长按从来没真正进过编辑态（老版本靠内部 state，改造后断了）。
- **修复**：给 `MusicListItem` 加 `onLongPressToEdit: () -> Unit` 参数，长按改调它；`MusicListContent` 三处调用点（多列/单列/Fixed）传 `onLongPressToEdit = { state.enterEditMode(); config.callbacks.onEnterEditMode() }`，与 header 编辑按钮行为一致。
- 保留 `!isBlurred` 守卫（离焦项仍不可长按）。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。
- 待实机：长按进编辑、离焦项长按无效。

### 离焦项去掉按压效果（2026-11-22 · 二十二）

用户「离焦项现在点击不生效，我们想不可点击，起码不能有按压效果」。

- **根因**：离焦项虽是 no-op 点击，但仍挂着 `clickable` → 有 ripple 按压反馈。
- **修复**（`MusicListItem.kt`）：`rowClickModifier` 改 `when`，`isBlurred -> Modifier`（不挂任何 clickable，无 ripple、不消费点击）；其余分支照旧。删掉 `onRowClick` 里冗余的 isBlurred no-op 分支。
- 内部独立按钮（更多/checkbox）仍有各自按压态，未处理（离焦项主要交互是整行）。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。

### 离焦项内部按钮禁用（2026-11-22 · 二十三）

用户「按钮的点击事件还在」——整行 clickable 去掉了，但 item 内部按钮仍能点。

- **修复**（`MusicListItem.kt`）：
  - `GalleryRow` 加 `interactionEnabled: Boolean = true` 参数，4 个 IconButton（pin/remove/menu×2）加 `enabled = interactionEnabled`，调用处传 `!isBlurred`。
  - `RingCheckbox` 加 `enabled` 参数，`.clickable(enabled=enabled)`，主项调用传 `!isBlurred`。
  - 只改 GalleryRow —— 其它页 isBlurred 恒 false，FullRow/CompactRow 不受影响。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。

### 编辑态选中数量样式对齐常态（2026-11-22 · 二十四）

用户「进入编辑模式后，选中音乐数量的文字要跟通常模式下的音乐总数样式一致」。

- **差异**（原本三处都不同）：常态 `MusicListHeader` 数量用 `typo.subtitle` / `onBackground` / 单行 / `Compact.block(32dp)`；编辑态 `MusicListEditToolbar` 用 `typo.footnote` / `onSurface 0.7f` / 无单行 / `Compact.section(24dp)`。
- **修复**（`MusicListEditToolbar.kt`）：数量 Text 改 `typo.subtitle` + `onBackground` + `maxLines=1` + `softWrap=false` + `widthIn(min=32dp)`；`EditToolbarCountLabelWidth` 从 `Compact.section` 改 `Compact.block`（注释声称"与头部一致"但实际一直是 24dp，历史 bug）；去掉多余 Box 包裹。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。

### 编辑态选中数量改用主题色（2026-11-22 · 二十五）

用户「颜色用主题色吧」→「只编辑选中用」。仅编辑态选中数量用 `primary` 强调，常态歌曲数量保持 `onBackground` 不变。

- `MusicListEditToolbar.kt`：选中数量 Text color `onBackground` → `primary`（其余 subtitle/单行/32dp 保持与常态一致）。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题。

### 弹窗/播放导致列表滚动位置重置（2026-11-22 · 二十六）

用户：开关音乐、唤起弹窗会把列表位置重置到最初；「之前没有这个问题，这次改页面布局弄出来的」。

- **根因**：`GalleryScreen` 改用 `ProportionalBox`（内部 `BoxWithConstraints` = SubcomposeLayout）。`MusicList` 未传 `listState`，用的是默认参数 `rememberLazyListState()`——它在 `ProportionalBox` 的 content lambda 内。SubcomposeLayout 在尺寸重新测量/重组时会重新 subcompose content，lambda 内的 `remember`（含 `rememberSaveable` 的 LazyListState）随之重建，滚动位置归零。弹窗与播放状态变化都会触发这条链。
- **修复**（`GalleryScreen.kt`）：`val scrollState = rememberLazyListState()` 提升到 `ProportionalBox` **之外**（页面函数体），显式传给 `MusicList(listState = scrollState)`。变量改名区分：编辑态 `musicListState`、滚动 `scrollState`。
- 补充确认：`autoScrollToCurrent = false`（不会自动滚到当前项）；LazyColumn item key 用 `music.id`（稳定）；Scrollbar/IndexStrip 均接收外部 state，无第二处自建。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。
- 待实机：滚动到中部 → 开关播放 / 开弹窗 → 位置应保持。

### 歌单页弃用 SubScreen、改 Gallery 骨架（2026-11-22 · 二十七）

用户「不再使用 SubScreen」，参照 Gallery 改造歌单列表页。

- **结构**（`PlaylistScreen.kt`）：
  - `SubScreen` → `ProportionalBox` + `Box`；顶栏改为自定制 overlay：状态栏让位 + 返回 + 歌单名（`typo.display`）+ 「编辑歌单信息」gearshape + 控制栏（排序/随机/加歌/进编辑）。
  - 列表层：`Column(nestedScroll).padding(top = topBarHeight)` → 封面折叠区（`AnimatedVisibility`，保留）+ `MusicList`。
  - 控制栏内容改用页面内构造的 `HeaderConfig.Simple`，`MusicList` 的 config 设 `header = None`、`edit = EditConfig(enabled, showToolbar = false)`。
  - 编辑态受控：`rememberMusicListState()`，顶栏按 `isEditMode` 切换 `MusicListEditToolbar` ↔ `MusicListHeader`；编辑入口与工具栏都由顶栏渲染。
  - 顶栏内尺寸统一取 `pageScope.em(...)`（弃用 SubScreen 后函数体顶部的 `LocalProportionalScope` 可能为 null）；删除顶部已失效的 `pBlock/pCozy/pSection`。
  - 补回 `navigationBarsPadding()`（原 SubScreen 基类职责）；页面转场由 NavDisplay 的 fade+scale 承担，无需 SubScreen 的 fade。
  - 新增常量 `PLAYLIST_H_PADDING = 0.04f`。
- **未做离焦**：封面折叠 + 列表都在顶栏下方的 Column 内（`padding(top = topBarHeight)`），item 不会钻入顶栏区域，`Modifier.blur` 无触发场景。若后续要离焦，需把封面改成列表首项。
- 影响面：`SubScreen` 仍被 18 个页面使用，文件保留，仅本页弃用。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。
- **待实机**：顶栏与封面/列表的让位是否精确；封面折叠手感；编辑工具栏切换；底部导航栏留白。

### 歌单页重构：去掉封面折叠，改列表首项（2026-11-22 · 二十八）

用户「重构，都不要封面折叠区了」。封面从「顶部固定 + nestedScroll 折叠动画」改为**列表的第一个 item**，随列表自然滚出，交互与 Gallery 统一。

- **MusicList 扩展**（`MusicListConfig.kt` / `MusicListContent.kt`）：新增 `listHeaderContent: (@Composable () -> Unit)? = null`，在 LazyColumn 首项以 `key="list-header"` 渲染；`FixedMusicListContent` 同样支持。
- **索引偏移**（`MusicList.kt` / `MusicListIndexStrip.kt`）：首项占一个 index，`autoScrollToItem(currentIndex + listHeaderItemCount)`；IndexStrip 新增 `itemOffset`，跳转 `+ itemOffset`、高亮 `(firstVisible - itemOffset) * columns`。Scrollbar 用绝对索引，无需改。
- **PlaylistScreen**：删除 `headerCollapseOffsetPx` / `isMusicListAtTop` / `shouldCollapseHeader` / `nestedScrollConnection` / 折叠 `LaunchedEffect` / `AnimatedVisibility`；列表改 `fillMaxSize` + `contentPadding.top = topBarHeight`；封面区放进 `listHeaderContent`。
- **离焦补齐**：页面层 `topBarBottomY` 测量 + `LocalTopBlur` 下发；封面首项不在 `MusicListItem` 内，单独包 `Box` 实现同款 blur（同一套 `blurRadius` / `triggerOffsetPx`）。
- **离焦禁用按钮补齐**（`MusicListItem.kt`）：`FullRow` / `CompactRow` 加 `interactionEnabled`，两组共 8 个 IconButton 加 `enabled`，调用处传 `!isBlurred`（此前只做了 GalleryRow，歌单页用 Full 变体会漏）。
- 新增常量 `PLAYLIST_BLUR_RADIUS_DP = 12f` / `PLAYLIST_BLUR_TRIGGER_BUFFER_DP = 32f`。
- 验证：`compileKotlinDesktop` ✅（无警告）、ktlint 0 问题、design-token 273 文件 0 违规。
- **待实机**：封面随列表滚出、滚入顶栏时整块糊；首项索引偏移后索引条跳转（歌单 >10 首且启用索引时）；编辑态按钮禁用。

### 歌单页封面区域整体移除（2026-11-22 · 二十九）

用户澄清「我的意思是把这个封面区域移除掉」——不是改成列表首项，而是整块不要。

- **移除**（`PlaylistScreen.kt`）：`PlaylistHeader`（封面 + 统计 + 描述）、`PlaylistStatItem`、`HEADER_COVER_SIZE_DP` / `HEADER_CORNER_RADIUS_DP` 常量，以及封面专用的离焦包裹（`headerTopY` + `blur`）。
- **回退本次为封面加的通用扩展**（已无使用方，不留死代码）：
  - `MusicListConfig.listHeaderContent` 字段删除；
  - `MusicListContent` 两处首项渲染删除；
  - `MusicList` 的 `listHeaderItemCount` 与 `autoScrollToItem(currentIndex + offset)` 回退；
  - `MusicListIndexStrip` 的 `itemOffset` 参数及跳转/高亮偏移回退。
- **保留**：顶栏结构（返回/歌单名/编辑歌单信息/控制栏）、编辑态受控、离焦（`topBarBottomY` + `LocalTopBlur`，作用于歌曲项）、`navigationBarsPadding`。列表 `contentPadding.top = topBarHeight`，首项直接是歌曲。
- 文件 590 → 444 行。
- 验证：`compileKotlinDesktop` ✅（本文件无警告）、ktlint 0 问题、design-token 273 文件 0 违规。
- **待实机**：无封面后首屏即为歌曲列表；歌曲项滚入顶栏下方整块糊；编辑态切换。

### 歌单名居中（2026-11-22 · 三十）

- `PlaylistScreen.kt` 顶栏标题行由 `Row` 改为 `Box` 叠加：`Text` 用 `align(Center) + fillMaxWidth + textAlign(Center)`，左右各让出 `barBlock + titleGap` 宽度（长标题省略号，不压按钮）；`Row` 层只放 `BackButton` 与右侧 gearshape。
- 顶栏高度仍按 `titleGap + barBlock` 计算，不变。
- 验证：编译 ✅、ktlint 0 问题、design-token 0 违规。

### SubScreen 改造：标题栏 overlay + 页级 haze 离焦（2026-11-22 · 三十一）

用户指出「item 自测自 blur」方案无法推广到一般页面，要求改造 SubScreen 验证 haze 路线。

- **方案切换**：离焦方向由「内容感知顶栏」改为「顶栏采样内容」（backdrop blur）。`Modifier.blur` 只能糊自己，糊不了背后，所以通用方案必须采样背板 → 用 haze。
- **关键点：页级 HazeState**。此前 haze 会连背景一起糊，是因为 `hazeSource` 挂在 AppRoot 根（含静态/动态背景）。SubScreen 内新建 `remember { HazeState() }`，只把**内容层**注册为 source，标题栏 `hazeEffect` 采样该 state → 只糊内容，背景保持清晰。
- **结构**（`SubScreen.kt`）：由「Column 上下分割」改为「内容铺满 + 标题栏 overlay」：
  - `Box(fillMaxSize)` → 内容层 `hazeSource(pageHaze)` + 标题栏 `height(headerHeight).hazeEffect(pageHaze, style = HazeStyle(backgroundColor = Transparent, tints = emptyList(), blurRadius = 12.dp, noiseFactor = 0f))`。
  - 标题栏高度改为确定值 `topInset + headerGap + em(BLOCK)`（不靠测量，避免首帧闪烁）。
  - 新增 `LocalSubScreenHeaderHeight`（默认 0.dp）+ 参数 `contentOverlapsHeader`：`false`（默认）由基类自动让位，18 个既有页面零改动；`true` 时内容铺满，页面自行消费该高度设 `contentPadding.top`，条目可钻入栏下。
- **顺手修 bug**：原 `trailingContent?.let { content -> }` 是空实现，右侧操作按钮从未渲染（`PlaylistManageScreen` 的编辑入口一直缺失）。
- **验证页**：`PlaylistManageScreen` 开 `contentOverlapsHeader = true`，去掉 `Box.padding(pCozy)`（会裁掉 LazyColumn bounds 使条目无法滚出），改由 `contentPadding(start/end = pCozy, top = headerHeight + pCompact)` 让位。
- 验证：`compileKotlinDesktop` ✅、ktlint 0 问题、design-token 273 文件 0 违规。
- **待实机（决定是否推广）**：
  1. haze 对**透明像素**的采样表现——内容层透明（背景在 source 之外），模糊后不应出现灰/黑脏边；
  2. Desktop(Skia) 与 Android 的模糊质量一致性；
  3. 若透明采样脏，退路是把内容层底色设为 `background`（顶栏显示背景色的模糊，不再透出动态背景）。
- **推广路径**：验证通过后，Gallery / 歌单页改用同一套（去掉 `LocalTopBlur` / `TopBlurConfig` / item 自测 blur），最终抽成 `OverlayHeaderScaffold`。

### SubScreen 离焦强度校准（2026-11-22 · 三十三）

用户反馈「模糊效果不够，参考音乐库，当前文字还很明显」。

- **量纲差异**：音乐库用 `Modifier.blur(8.dp)`；haze 的 `blurRadius` 与之不同量纲，12dp 明显更弱。
- **调整**（`SubScreen.kt`）：`SUBSCREEN_HEADER_BLUR_DP` 12 → **32**，并加 `inputScale = HazeInputScale.Fixed(0.5f)`（先降采样再模糊，抹掉字形细节、同时更省）；需 `@OptIn(ExperimentalHazeApi::class)`。
- 保留 `backgroundColor = Transparent` / `tints = emptyList()`（不遮背景）。
- 验证：编译 ✅、ktlint 0 问题、design-token 0 违规。
- **若仍不够**：两条后手 —— ① 继续加大 blurRadius（40–48）；② 加极淡 `fallbackTint`/`tints`（会轻微遮背景，但能压掉文字对比）。

## 5. 进度统计

| 项 | 已通过 | 校准中 | 有问题 | 未校准 | 合计 |
|---|---|---|---|---|---|
| 主要页面 | 0 | 0 | 1（AI 主页，改动待实机） | 27 | 28 |
| 主要组件（组） | 0 | 0 | 1 | 22 | 23 |
| Gallery 检查项 | 0 | 0 | 0 | 10 | 10 |
| AI 主页检查项 | 0 | 0 | 0 | 10 | 10 |

> 统计仅在状态列变更后手工更新。校准焦点转移时，改 §4 标题与 §1 对应行状态。
