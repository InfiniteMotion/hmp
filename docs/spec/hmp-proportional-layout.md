# HMP 比例布局规范（7.7 · 当前生效）

> **状态**：**样板屏 + 本规范已收口（2026-11-15）；UI 层体系已全量铺开**（23 页面 + 30 组件 + 9 弹窗换台阶，见 §9）；仍未做：Hello 卡族 13 文件、旧 token 清退、守门脚本「禁错层」重写、Android 全量验收，见 §7｜**建立**：2026-11-15｜**归属**：7.7 期主线
> **生效范围**：**已接入 `ProportionalBox` 的页面及其子树**。未接入的存量页面继续按 [hmp-design.md](hmp-design.md) 的 12 档 / 9 角色 × 3 档体系，两套体系并存、按页面边界切换。
> **关系**：本文件是 7.7 起新增代码的**尺寸与布局判据**；`hmp-design.md` 的颜色 / 动效 / 毛玻璃 / 字阶角色命名仍然生效，其「随窗口档查表」部分对已迁移页面不再适用（见 §6）。
> **路径约定**：下文代码路径均相对仓库根目录。
> **判据来自实物**：本规范的规则来自 `library/pages/HomeScreen.kt` 样板屏的落地结果，以及 Desktop(mac) + Android 四态实机验证（含两处缺陷的处置，见 §8）；**未验证的部分一律列在 §7，不写成结论**。

---

## 0. 一句话判据

> **布局由设备场景决定，尺寸由父容器比例决定，字号也在同一条比例链上；窗口宽度只用来判场景，不直接乘到任何尺寸上。**

旧体系的病根是把「设备场景」「容器可用空间」「窗口宽度」三件事压进一个 `widthSizeClass`，拿尺寸缩放冒充响应式布局 —— 拓扑没变，只有间距/字号在 600 / 840dp 跳，看起来像同一张排版被拉伸。

## 1. 为什么换（可核实的证据）

| 事实 | 证据 |
|---|---|
| 改造前 v7.2.3（`1acef811`，2026-10-07）页面 89/168 文件写死裸值（`8.dp`×215、`16.dp`×214），只有 24 个文件用 `LocalHMPDimens` → 页面尺寸固定、窗口变大不放大 | `git grep` 实测 |
| design 体系落地（`abf6aff0`，2026-11-04）后 89 文件全收编 12 档 → 页面随档放大 **1.40×**，字号仅 ≈1.20× | `hmp-design.md` §4.3 / §5.3 |
| 样板屏改造前 `HomeScreen.kt` 曾手写 `when(widthDp)` 三档组间距、硬编码右栏固定项 344dp、靠安全余量防 `verticalScroll` 溢出 | 改造前的 `:155-167` 注释，现已整段删除 |
| 18 项色值、毛玻璃参数在两版之间**未变** —— 不是形态差异来源 | 逐项比对 |

**结论**：跳变与「不够完善」不是档值大小问题，是**参照物用错**。该连续的量（空间分配）被查表，不该跟窗口变的量（节奏值）被绑到宽度上。

## 2. 三层模型

| 层 | 判据 | 规则 | 离散 / 连续 |
|---|---|---|---|
| **0 场景** | 宽 / 高 / 横竖 / 平台 | 决定**布局配置**：拓扑、区块比例、显隐。至少三套：紧凑竖屏、紧凑横屏、非紧凑横屏 | **离散**（结构事件，可预期可走查） |
| **1 容器** | 父容器可用空间 | 区块划分用 `weight` / `fillMax*(f)`；页面 padding 用 `scope.w/h`；组件内部间距用 `scope.em` | **连续**，无跳变 |
| **2 字号** | 语义角色（9 角色 × 3 窗口档） | **本轮不叠第二层缩放**：`ProportionalBox.scaleTypography` 默认 `false`。字号继续走既有字阶；`em()` 的基准 `baseFont` **剔除 fontScale**（见下） | 随窗口档跳档（既有行为） |

### 2.1 比例基准自上而下

**组件不得查询自己的宽高来决定布局。** `onSizeChanged` 拿到的是布局*之后*的尺寸，有一帧延迟；`padding = 自身宽 × k` 在布局上是自引用循环（尺寸由内容 + padding 决定，padding 又依赖尺寸）。正确形态是父容器在**测量阶段**把已确定的约束 provide 下来，子节点只写比例、全程不知道具体数值。

`weight` 是这套的主力：父分配剩余空间，零额外重组，仓库已有 43 文件在用。`fillMaxWidth(f)` / `fillMaxHeight(f)` 表达「占父约束 f」；`w/h/em` 只用于 `padding` / `size` / `spacedBy` 这类只收 `Dp` 的 API —— **比例是语义，Dp 只是落点**。

### 2.2 场景判据（当前实现）

来自 `common/layout/WindowSizeClass.kt`：

| 场景 | 判据 | 拓扑 |
|---|---|---|
| 紧凑横屏 | `useFusionSidebar = isLandscape && heightSizeClass == Compact`（即 `isPhoneLandscape`） | 两栏；**左栏用与竖屏相同的非 3D pager**；**省略两个区块标题**（装饰可省、入口卡保留）；探索区压缩保留（24%） |
| 非紧凑横屏 | `isLandscape = widthDp > heightDp`，且非上者 | 两栏完整版 |
| 竖屏 | 其余 | 单列 4 区块 |

**Android 实机已确认（2026-11-15）**：手机（融合侧栏 + 无底栏）与平板（底部胶囊）各自的横 / 竖屏共 4 态，判据全部走对 —— 手机横屏进紧凑横屏、平板横屏进非紧凑横屏、两台设备的竖屏都进单列。三套场景不是推测，是实测分支。

**已知省略（不预支结论）**：非紧凑竖屏（平板竖屏）暂归竖屏拓扑；矮横窗（Expanded 宽 × Compact 高）的归属未单独定。三套是下限，不是终局。

**场景判据只决定布局配置（拓扑 / 比例 / 显隐）**，不得直接乘到尺寸或字号数值上 —— 这是与旧 `scaleWidthClassFor` 最本质的区别。

### 2.3 链顶边界

整条比例链唯一允许出现的绝对量，在 `ProportionalScope.kt` 链顶出现一次：

```
textScale = (min(容器宽, 容器高) / 720f).coerceIn(0.80f, 1.25f)
```

`720f` 是设计基准短边；clamp 防止超宽屏文字无限放大、超窄窗缩到不可读。**其余任何位置不得写绝对 Dp**。区块划分用 `weight`（原生比例），间距用 `scope.w/h/em`。

`fontScale` **不进入** `ProportionalScope.baseFont`：`baseFont = typo.body.fontSize.toDp() / fontScale`，即布局基准只随窗口档变。

- **理由**：间距 / 图标 / 内边距属于布局节奏，不该跟无障碍字体膨胀。若含 fontScale，最大字体下内容放大 30%、而区块高度由 `weight` 分配**不变**，必然把文字挤出去（2026-11-15 实机确认）。
- **效果**：`fontScale = 1.0` 时完全无变化；`1.3` 时间距/图标/内边距回到正常值，只有文字变大 —— 空间会更紧，但不会因「间距也膨胀」而撑破。
- **残留风险（已接受）**：固定高度分区 + 超大字体仍可能局部拥挤（文字占位变多而容器不变）。这是「不滚动分区」的固有矛盾，也是行业通病 —— **2026-11-15 用户确认接受，不为此额外加自适应逻辑**（不为少数极端配置牺牲常规布局的确定性）。若后续要为某区块单独处理（如小高度时隐藏次要文字），按区块立项，不改全局基准。

## 3. 基础设施 API（真实坐标）

| 符号 | 文件 | 职责 |
|---|---|---|
| `ProportionalScope` | `common/layout/ProportionalScope.kt` | `w(f)` 相对容器宽 / `h(f)` 相对容器高 / `em(f)` 相对基准字号；另带 `textScale` |
| `ProportionalBox` | 同上 | `BoxWithConstraints` 测量一次并 provide scope；同时把 9 角色按 `textScale` 等比缩放后 provide `LocalHmpTypo` |
| `LocalProportionalScope` | 同上 | **默认 `null`** —— 未接入的子树回退旧 token，渐进迁移的前提 |
| `ShellInsets` / `LocalShellInsets` | 同上 | 全局壳层的底部让位契约（`bottomFraction`） |
| `LocalShellInsets provides …` | `AppRoot.kt` | **按场景 + 实际高度**声明：有底栏时 `80 / heightDp`（底栏恒定 80dp = 内容 48 + padding 8×2 + 底 16），clamp `0.06–0.22`；无底栏场景（融合侧栏 Tab 页 / 播放·歌词·对话页）只留 `0.02`。**不可用 `metrics.row` 估算** —— 它是 80/96/112 三档，平板横屏会多留 16–19dp |
| `ProportionalSteps` | 同上 | 组件内部节奏值的 **12 级台阶**：`HAIR 0.2 / MICRO 0.4 / COMPACT 0.7 / BASE 1.1 / COZY 1.4 / SECTION 2.1 / BLOCK 2.9 / BAR 4.3 / ROW 7.1 / PANEL 10.7 / CARD 17.9 / HERO 28.6`（逐级 ≈ 旧 12 档 ÷ 11.2dp） |

**组件层迁移台阶**：`ProportionalSteps` 是「旧 12 档 → 相对基准字号」的桥。迁移时把 `metrics.cozy` 换成 `scope.em(COZY)` 即可：大窗口下与旧档位吻合，且不再按窗口宽度跳。**新增组件只允许取这些台阶，不得手写任意系数**，否则组件之间的节奏会重新散开。

> **档间偏差（2026-11-15 已校正）**：台阶系数按 **Compact 档 body 14dp** 为基点（`旧值 ÷ 14`），因此在 Compact 档逐级复刻旧值 —— 12 级误差全部 **≤0.5dp**（实测：COZY 15.68 vs 16、BAR 48.16 vs 48、ROW 79.52 vs 80）。
>
> **代价**：旧 12 档在宽窗下是**超线性**的（Compact→Expanded 时 `cozy` 16→24 即 1.5×，而 body 只 14→17 即 1.21×），单一比例系数无法同时匹配三档。所以 **Medium / Expanded 会比旧档位小约 15–20%**。取舍理由：手机与平板竖屏都落在 Compact 档，且「偏大」比「偏小」更刺眼（实机反馈「平板上异常偏大」即由此而来）。桌面端若觉得偏紧，再对 `ProportionalSteps` 整体加一档系数，不逐处改。

**覆盖范围（2026-11-15 全量迁移后）**：全仓 `metrics.<档位>` 直接引用从 **364 处降到 11 处**，只剩三类合理保留：

| 保留项 | 原因 |
|---|---|
| `AppRoot` 的 inset 换算与侧条 padding | 壳层真源，本就没有页面级 scope；换算本身即壳层职责 |
| `FloatingLyricsOverlay`（8 处） | 悬浮歌词是**独立窗口**，不继承页面 composition，拿不到 scope |
| `DynamicBackground` 的 blur 半径 | 背景特化视觉参数，不属布局节奏 |

其余页面（23 个）/ 组件（30 个）/ 弹窗（9 个）全部走 `proportional?.em(STEP) ?: metrics.xxx`，**scope 为空时逐项回退，行为与改造前一致**。

**兜底作用域**：`AppRoot` 在 `navContent()` 外包一层 `ProportionalBox(scaleTypography = false)`，覆盖不经过 `SubScreen` / `TabScreen` 的页面（播放 / 歌词 / 启动 / 推荐列表 / 用户）。**字号缩放不开在兜底层** —— 否则手机竖屏下 `textScale` clamp 到 0.8，全应用字号会整体缩 20%；字号只由页面容器（`SubScreen` / `TabScreen` / `ProportionalBox` 默认参数）决定。

**弹窗**：`Dialog` 的内容虽继承父 composition，但可能挂在页面 scope 之外 → `ScrimDialog` 在 `Dialog` 内用 `ProportionalBox(fillMaxSize, scaleTypography = false)` 重建，弹窗字号保持旧档位。

**滚动页策略（原 `SettingScreen` 验证，该页已于 2026-11-30 删除）**：`verticalScroll` / `LazyColumn` 页面高度无界，`h()` 会退化为宽度基准 → **只用横向 `w()` + 纵向 `em()`，禁用 `h()`**。横向 padding 取 `w(0.04)`（与 `SubScreen` 标题栏对齐），纵向间距取 `em(SECTION)` / `em(COZY)`；`isLandscape` 的两列排布属内容流，保留不动。这条策略不需要新机制，只靠规则约束即可迁移全部滚动页；现存滚动页（如 `LibrarySettingsScreen` / `BackupSettingsScreen`）沿用同一口径。

**已知未统一点**：控件自身高度（`HMPTextField` 的 `metrics.bar`，48/60/72 三档）本批未迁 —— 它该由字号定（`em(BAR)`、横竖屏一致）还是由视口定，与首页用 `weight` 分配是两套逻辑，需要单独决策。

**两级作用域范例（`SubScreen`）**：外层 `ProportionalBox` 供标题栏（`pageScope`），内层 `ProportionalBox(scaleTypography = false)` 供内容区 —— 内容区已扣掉标题栏，基准更准。**嵌套作用域必须传 `scaleTypography = false`**，否则 9 角色会被缩两次。`SubScreen` 的标题栏水平 padding 由旧三档（`bar` / `block` / `cozy`）改为 `pageScope.w(0.04)`，在 1200 / 800 / 360dp 下分别约 48 / 32 / 14.4dp，与旧档位基本一致。

**第一个内容级迁移页面（`SearchScreen`）**：不滚动（`Column + weight` 撑满），视口高度确定，纵向比例可用；读 `LocalProportionalScope.current` 后逐项换成台阶并保留回退。**控件自身高度（如搜索框 `metrics.bar`）本批未迁** —— 它属于「叶子控件该由字号还是视口定高」的未决问题，与滚动页面的纵向策略一并处理（见 §7）。

`ProportionalBox(scaleTypography = false)` 用于**嵌套作用域**：字阶已由上层缩放过，不重复乘。需要「组件相对自己所在区块」时，在区块内再包一层。

组件侧用 `fillContainerHeight: Boolean`（默认 `false`）渐进迁移：`HMPTextField.kt` / `RadioCard.kt` / `FeatureEntryRow.kt` 已支持，`true` 时改 `fillMaxHeight()`、不再用 `aspectRatio` 从宽度反推高度；`false` 时行为与改造前一致，其它页面零影响。

## 4. 硬性规则

| # | 规则 | 可判定信号 |
|---|---|---|
| R1 | **已迁移页面只用一页**：不得用 `verticalScroll` 兜「装不下」 | 页面作用域内出现 `verticalScroll` / `rememberScrollState` 即违规 |
| R2 | 区块高度只用 `weight` / `fillMax*(f)`，不写绝对 Dp | `Modifier.height(数字.dp)` 或 `LayoutConstraints.*` 固定高度 |
| R3 | 组件不得用 `aspectRatio` 从宽度反推高度 | 组件内 `aspectRatio` 用于决定自身高度 |
| R4 | 比例基准自上而下；组件不得读自身尺寸决定布局 | `onSizeChanged` / `onGloballyPositioned` 结果参与尺寸计算 |
| R5 | 页面 padding 用 `scope.w/h`；组件内部**间距用 `scope.em`**，**圆角等相对自身尺寸的值用 `RoundedCornerShape(percent)`**；都不得用 `h()`（矮横窗下只剩几 dp；固定 Dp 圆角在矮控件上会变成胶囊） | 比例作用域内出现裸 `数字.dp`；叶子尺寸用视口高比例；输入框圆角写固定 Dp |
| R6 | 场景判据只定布局配置（拓扑 / 比例 / 显隐），不乘尺寸/字号 | `widthDp` / `widthSizeClass` 出现在尺寸表达式里 |
| R7 | **场景间距（顶栏 + 底栏让位）统一读 `LocalShellInsets`，不写成页面自己的 padding**：`topInset` = 系统状态栏 + 平台壳悬浮栏（Desktop 标题栏 40dp，由壳层在 AppRoot 外写入，AppRoot 再叠加状态栏），`bottomInset` = 融合底栏 + 导航栏（已按场景算好的 Dp），`bottomFraction` = 同值的视口比例（仅用于 weight 分配）。所有页面（含自绘顶栏的 Tab 页、SubScreen、沉浸式页）都从该契约读顶部让位；根层不得再统一 padding，否则内容画不进顶栏区、离焦镜像无从覆盖。一般组件间距仍走 `scope.em`，与本契约正交 | 页面里为播放条写 `padding(bottom=…)`；用 `LocalTitleBarInset` / `LocalTopInset` 自算顶部让位；AppRoot 根层再套一层 `padding(top=…)` |
| R8 | 留空区**不随播放条显隐释放**（否则整页重排）；但**按场景有无底栏**由契约给出不同值 —— 场景切换本就是离散重排，无底栏场景不得凭空留一块；**页面底部呼吸区只能加在根容器的统一 padding 上**（`em`），不得放进某一栏内部，否则最后一个区块够不到栏底、两栏底部对不齐 | 播放态切换导致区块比例重算；无底栏场景仍留 6–18%；某一栏内部还有 `TAIL` 尾留白 |
| R12 | **任何场景都不得以「精简」为由隐藏唯一功能入口**。融合侧栏只有 4 个 Tab，不含探索三入口；省略探索区会造成功能不可达。**可省略的是标题 / 装饰，入口与内容不可省** —— 紧凑横屏关掉两个区块标题、保留全部入口卡，就是这条边界 | 场景拓扑里删除某区块前未核对其入口是否有其它触达点；把「省标题」扩大成「省区块」 |
| R13 | **同屏同类间距必须来自同一个值**（不得两处各写一个数）：卡与卡之间用 `CARD_GAP_EM`；**标题与内容之间也必须同值、且用 `em` 而非 `weight`**（区块高度不同，同样比例会算出完全不同的绝对像素）；**约定形状的卡片不用 `weight + fillMaxHeight` 硬拉伸** —— 正方形卡用 `aspectRatio(…, matchHeightConstraintsFirst = true)`，宽度由行高反推 | 推荐区横向 / 推荐卡纵向 / 探索区横向出现不同间隙；「为你推荐」与「探索」的标题下间距不同；电台卡被拉成非正方形 |
| R14 | **环形 / 无限循环的组件在元素数为 1 时必须退化为单例渲染**，不得渲染自身副本；按容器算的尺寸必须再用另一维封顶 | 单卡时出现上下重复卡；卡片比容器还宽、被裁剪 |
| R15 | **底栏统一 48dp，不允许缩放**（用户 2026-11-15 复核确认）：`BottomFusionBar` / `CompanionCapsule` 一律用 `HMPMetricTokens.Compact.*` 静态值（高 48 / 圆角 32 / 图标 24 / 外边距 12 / 底 padding 16 / 间距 8），**不接 `em()` / `w()`，也不做 `LocalDensity` 缩放**。代价是宽屏上占屏比例偏小 —— 明确接受。壳层只承担 inset 换算（80dp 实高 + 系统导航栏） | 底栏出现 `scale` 参数、`LocalDensity` 包裹或 `em()` 尺寸；高度 / 圆角 / 图标偏离 48 / 32 / 24 |
| R9 | 全局壳层让位只有一个真源（`AppRoot` provide），Tab 页统一读契约 | 多个页面各自算底栏高度 |
| R10 | 滚动容器（内容高度无界）**不适用高度比例** | 对 `LazyColumn` / 无限高 `Column` 用 `scope.h()` |
| R11 | 渐进迁移：`LocalProportionalScope == null` 时必须回退旧 token；新增布尔开关默认 `false` | 作用域内直接解引用 `!!` |

**R6 已有机械守门（2026-11-15）**：`scripts/check-design-tokens.py` 第 8 条规则「场景值进尺寸（R6）」—— 检测 `widthDp` / `heightDp` / `widthSizeClass` / `heightSizeClass` 在同一行落入尺寸表达式（`.dp` / `.sp` / `padding(` / `.size(` / `.height(` / `.width(`）。

- 已自检：写入 `widthDp.dp` 能立刻被抓到，删除后恢复 0 违规；
- `toDp()`（`LocalWindowInfo.containerSize` → Dp 的测量源头）已排除，不算违规；
- 当前 274 文件 0 违规 —— 迁移时把三处 `when (widthSizeClass) { … -> metrics.xx }` 都换成了比例，存量本就干净，这条规则的作用是**防回归**。

## 5. 样板屏当前值（**非规范结论**）

下表是 `HomeScreen.kt` 里 `Portrait` / `Wide` / `Compact` 三个 object 的当前 `weight`，**属可调设计参数，不是本规范规定的数值**。用户 2026-11-15 实机反馈「效果还可以，需要细节调整」—— 细节调整即改这些常量。

| 区块 | 紧凑竖屏 | 紧凑横屏（右栏） | 非紧凑横屏（右栏） |
|---|---:|---:|---:|
| 搜索 | 6.5% | 12% | 10% |
| Hello 卡 | 42.5% | 左栏 50% | 左栏 44% |
| 为你推荐 | 26% | 52% | 44% |
| 探索 | 15% | 24% | 28% |
| 区块间空白 | 各 2.5% | 各 4% | 各 4% |
| 左栏 / 右栏宽度 | — | 50% / 47% | 50% / 47% |

**尾部一律 0**：底部留白只由 `LocalShellInsets` 承担，页面不再叠 `TAIL` —— 叠了会让最后一个区块够不到栏底，横屏两栏的卡片底部因此不对齐（2026-11-15 实机指认）。

**2026-11-15 细节调整（用户实机指认，九轮）**：① 竖屏搜索框 `9% → 6.5%`（原来绝对高度约 55dp，明显过高），释放的高度给 Hello 卡 `40% → 42.5%`；② 紧凑横屏左栏 `40% → 50%`，改用与竖屏相同的**非 3D pager**（`CardStackTuning.Portrait`：一次一张、邻卡越出视口），3D 斜倚 coverflow 只留给非紧凑横屏；③ 搜索框圆角改为 **`RoundedCornerShape(percent = 36)`**（相对自身高度）：先试 `em(1.6f)` 的固定 18dp，在 30dp 高的矮框上变成胶囊、与卡片圆角割裂；④ 紧凑横屏探索区 `20% → 24%`、尾部 `8% → 4%`，探索标题下间隙单独取 3%（原与推荐区共用 8%），否则入口卡被压到放不下文字；⑤ **电台卡保持正方形**（`aspectRatio(1f, matchHeightConstraintsFirst = true)`，不给 `weight`，宽度由行高反推、剩余宽度全给推荐卡列）；**推荐区横向 / 推荐卡纵向 / 探索区横向三处卡间距统一为 `CARD_GAP_EM = 1em`**，由 `FeatureEntryRow(cardGap = …)` 显式传值保证相等，不靠两处各写一个数；⑥ **三套布局的 `TAIL` 全部删除**（`0.025 / 0.10 / 0.04 → 0`），最后一个区块直接到栏底；⑦ 手机横屏 **start padding 收到 2%**（`FUSION_SIDEBAR_START_PADDING`）—— 侧栏已提供视觉分隔，再按 5% 会叠成双份；⑧ 底部呼吸区改为**根容器统一 `bottom = em(1.5)`**（不恢复栏内 `TAIL`，否则两栏底部不齐）；⑨ **两个区块标题下间距统一为 `TITLE_CONTENT_GAP_EM = 1em`**，从 `weight` 改为 `em` —— 区块高度不同，同样比例会差数倍；⑩ 紧凑横屏高度不足 → **省略「为你推荐」「探索」两个标题**（`showTitle = false`，标题与它的间距一起省，约 66dp 全给卡片），入口卡全部保留（R12）；⑪ 非紧凑横屏：**左栏 `44% → 50%`**（右栏 `53% → 47%`）；横屏卡片宽度**必须再用容器宽封顶**（`coerceAtMost(maxWidth / aspect)`）—— 原来只按容器高算卡宽，窄栏里卡片比栏还宽、左右被 clip 裁掉，观感像「比例偏小」；**单卡时只渲染中心卡**，否则 `step in -2..2` 会把本卡复制到上下邻卡位（R14）。

页面 padding：水平 `scope.w(0.05)`（**融合侧栏场景 start 收到 `0.02`** —— 侧栏已提供视觉分隔，再按 5% 会叠成双份留白）、顶部 = `LocalShellInsets.topInset`（系统状态栏，场景间距）+ `scope.h(0.03)`（一般间距）、**底部 `scope.em(1.5)`**（横竖屏一致的呼吸区，加在根容器统一 padding 上）；壳层让位统一读 `LocalShellInsets`：`bottomInset`（已算好的 Dp，含导航栏）/`bottomFraction`（有底栏 6–18%，无底栏 2%，仅供 weight）。标题栏 inset 是平台壳层装饰（Desktop 40dp），由桌面壳写入 `ShellInsets.topInset`，AppRoot 叠加系统状态栏后下发；所有页面从契约读，根层不再单独 padding。

**紧凑横屏的探索区已在 2026-11-15 Android 实机后恢复**（原按「高度不足」省略，实测融合侧栏无这三个入口、且全仓无其它触达点 → 属功能不可达）。现在三套场景是**同拓扑、不同比例**，不再靠隐藏区块做特化；特化只允许发生在内容结构真的改变时。

## 6. 与 `hmp-design.md` 的口径切换

| 章节 | 对已迁移页面 | 说明 |
|---|---|---|
| §3 颜色、§6 动效、§7 毛玻璃 | **仍生效** | 与尺寸体系无关，两版数值本就未变 |
| §4.1 / 4.2 / 4.4–4.6 字阶结构、**9 角色语义命名** | **仍生效** | 保留 9 角色；`ProportionalBox` 只是整体缩放角色样式 |
| §4.3 9 角色 × 3 窗口档 | **不适用** | 已迁移页面字号走 `textScale` 连续缩放；存量页面继续用 |
| §5.1 / 5.2 / 5.5–5.7 尺寸结构与组件预设 | 存量生效 | 已迁移页面不新增 `LocalHmpMetrics` 消费点 |
| §5.3 12 档 × 3 窗口档 | **不适用** | 同上 |
| §2.2 / §5.4 共用档位判据 `scaleWidthClassFor` | **不适用** | 场景判据只定拓扑；「跳变时机同步」这条硬要求随之失效 |
| §8.1 / §8.2 布局分支只经 `AppWindowSizeInfo` | **仍生效** | 场景判据继续读它，不另设断点 |
| §9 守门脚本 | 机械规则仍生效 | 新增比例类规则待补，见 §4 / §7 |
| 开篇判据①「业务代码零硬编码」 | **仍生效** | 新体系同样不写裸 `.dp/.sp` |

`hmp-design.md` 正文是 7.3 期体系的定义与历史证据，**不重写、不删**；口径以本文件为准。

## 7. 未验证 / 未做（明确不预支）

| 项 | 现状 |
|---|---|
| 底栏四件套 | **统一 48dp、不缩放**（见 R15，用户已复核接受其宽屏占比较小）；inset 按 80dp + 系统导航栏换算 |
| Hello 卡片族 13 个文件 | 未改。`HelloCardCoverflowTuning.kt` 的 `maxCardHeightDp = 520f` 固定上限仍在 |
| 旧 token 层清退、`MetricScaleTest` / `TypeScaleTest` 重写 | 未做。`LocalHmpMetrics` 仍作为回退源保留 |
| `check-design-tokens.py` 守门重写（禁「用错层」） | 未做（仍无「比例作用域内用旧 token」规则）；但已新增第 8 条「场景值进尺寸 / R6」门禁，现共 8 条规则，见 §4 |
| 全局组件（41 个 `.kt`） | **已全部接入**（含 `MyButton`、列表三件套、Hello 卡片族）；底栏四件套按 R15 为静态 48dp、**不接入比例**，见 §3 保留项 |
| 其它 3 个 Tab 页、26 个子页面 | **已全部接入**（容器两级作用域 + 内容层逐项换台阶） |
| 三套还是四套场景、展示型字号是否单独 fluid、特化门槛 | 待更多样板屏后定 |
| 非紧凑竖屏 / 矮横窗归属 | 见 §2.2 已知省略 |
| Desktop Retina / 4K 上字号是否偏小 | 未实测（`Main.kt:100-101` 关掉了 Java2D DPI 缩放） |
| Android 端**全量**验收 | 首页手机 + 平板横竖屏 4 态已实机查看；规格全部适用屏 × 亮/暗、系统最大字体、分屏仍**未跑** |

## 8. 验证记录与硬门槛

**样板屏验证（2026-11-15）**：

| 项 | 结果 |
|---|---|
| `./gradlew --no-configuration-cache compileAll` | ✅ |
| `:shared-ui:compileKotlinDesktop` | ✅ |
| `bash ktlint check` | 0 处（`./ktlint` 无执行权限，用 `bash` 调） |
| `check-design-tokens.py --quiet` / `--self-test` | `274 文件 / 0 违规 / 例外 7 行` · 20/20 |
| `check-udf.py` | 通过 |
| Desktop(mac) 实机 | 用户反馈「效果还可以，思路已验证」；逐项观察未逐条记录 |
| `:android:app:assembleDebug` | ✅ 24s，`app-debug.apk` 80 MB |
| Android 实机（手机 + 平板，各横 / 竖） | 4 态截图已查看，**三套场景判据全部走对**；发现并处置两处缺陷，见下 |

**Android 实机发现与处置（2026-11-15）**：

| # | 观察 | 根因 | 处置 |
|---|---|---|---|
| 1 | 手机横屏右下约 1/4 屏空白 | 该场景用融合侧栏、**不渲染底栏**，但 `LocalShellInsets` 仍按 `metrics.row / heightDp` 留 6–18%（矮横窗下命中上限），又叠加 `Compact.TAIL 10%` | `AppRoot` 按「是否渲染底部悬浮壳层」给契约值，无底栏场景降到 `0.02`；`Compact.TAIL` 降到 8% |
| 2 | 手机横屏看不到「聊聊 / Agent 配置 / Agent 看板」 | 融合侧栏只有 4 个 Tab；全仓除 `FeatureEntryRow` 外仅 `SearchScreen.kt:88` 有 `Companion.Chat` 入口 → 省略探索区 = 功能不可达 | 紧凑横屏按 20% 恢复探索区，新增 R12 |

**仍未从截图判定、需下一轮实机确认**：Hello 卡族不同卡片在同一区块里形状不一致（列表卡填满、专辑卡内部留边）、平板横屏左栏邻卡裁切幅度、竖屏探索卡偏矮、系统最大字体是否溢出。这些属于 §7 未做项，不写成已修结论。

**签收硬门槛（用户 2026-11-15 定，不变）**：Android 端**必做**、Desktop 至少一端（mac 即可），两端缺一不签收；该端须覆盖规格全部适用屏 × 亮/暗，未覆盖项标 `—` 写明原因、不默认通过；只跑一屏 / 只看截图 / 只跑静态守门均不算满足。本门槛**不替代** Android / Desktop 功能手动回归（另一发行前置，分别签收）。

E1–E9 环境矩阵是可选覆盖清单，不是「九项全做」的门槛。

## 9. 修订记录

| 日期 | 变更 |
|---|---|
| 2026-11-15 | 建立。依据首页样板屏（`ProportionalScope` + `HomeScreen` 三套拓扑）落地结果与 Desktop(mac) 实机验证；只写已验证规则，比例数值标为可调参数，未做项全部列入 §7 |
| 2026-11-15（二改） | 依据 Android 手机 + 平板横竖屏 4 态实机：① §2.2 补判据实测确认；② 底部留空契约改为按场景给值（R8 重写）；③ 紧凑横屏恢复探索区、三组比例定稿，新增 R12「不得隐藏唯一功能入口」；④ §7 / §8 更新未做项与验证记录 |
| 2026-11-15（三改） | 用户实机指认三处细节：竖屏搜索框压高、圆角改 `em` 基准（R5 强化）、手机横屏左栏改非 3D pager 且加宽到 50%；§2.2 / §5 同步 |
| 2026-11-15（四改） | 二次实机（手机横屏）暴露：搜索框固定 18dp 圆角在 30dp 高框上变胶囊 → 改 `percent = 36`；探索区入口卡被压到只剩图标 → 探索 `20%→24%`、尾部 `8%→4%`、标题间隙单独 3%；组内卡间距由 `w(0.012)` 改 `em(1.0)`（窄右栏下原只有 4dp） |
| 2026-11-15（五改） | 用户指认：电台卡恢复正方形（`matchHeightConstraintsFirst`，宽度由行高反推）；推荐区横 / 纵、探索区横三处卡间距统一为 `CARD_GAP_EM = 1em`，并给 `FeatureEntryRow` 加显式 `cardGap` 入参，避免两处各写一个数 |
| 2026-11-15（六改） | 用户指认左右栏卡片底部不对齐：根因是页面 `TAIL` 与壳层 inset 双重留白 → 三套布局 `TAIL` 全部删除（R8 补充），最后一个区块到栏底；§5 表格去尾部行并加说明 |
| 2026-11-15（七改） | 用户指认手机横屏卡片区域左侧空白：卡片本身填满左栏（`cardWidth = maxWidth`），空白来自页面 5% start padding 与融合侧栏叠加 → 有侧栏时 start 收到 2%（`FUSION_SIDEBAR_START_PADDING`） |
| 2026-11-15（八改） | 用户指认底部仍需呼吸区：不恢复栏内 `TAIL`，改为根容器统一 `bottom = scope.em(1.5)` —— 两栏同时上收、底部仍对齐（R8 改为「只在根容器统一 padding」）；§5 页面 padding 说明同步 |
| 2026-11-15（九改） | 用户指认「为你推荐」与「探索」的标题下间距不一致：两处原来都用 `weight`，但两区块高度差很大（52% vs 24%），同样比例算出的绝对像素差数倍 → 统一改为 `scope.em(TITLE_CONTENT_GAP_EM = 1.0)`，删 `EXPLORE_TITLE_GAP`；R13 补充「标题与内容间距同理」 |
| 2026-11-15（十改） | 用户定：紧凑横屏高度不足 → 省略两个区块标题（`showTitle = false`，标题与其间距一起省给卡片），入口卡全部保留；R12 补充「可省标题 / 装饰，不可省入口」；§2.2 场景表同步 |
| 2026-11-15（十一改） | 用户指认 Wide 横屏：① 单卡时上下出现本卡副本 → 渲染循环 `n == 1` 只保留中心卡（新增 R14）；② 左侧观感偏小 → 根因是横屏卡宽只按容器高算、未按容器宽封顶，窄栏里被裁；补 `coerceAtMost(maxWidth / aspect)`，并把左栏 `44% → 50%` |
| 2026-11-15（收口） | 用户确认「差不多了」。**样板屏 + 本规范收口**：`compileAll` / ktlint / design-token（274 文件 0 违规、自测 20/20）/ UDF 全绿；`release.toml` 仍 7.6.0 **未 bump**（7.7 期未完成，铺开后再补只标注提交）。体系铺开、底栏四件套、旧 token 清退、守门重写、Android 全量验收均未做，见 §7 |
| 2026-11-15（铺开第一批） | 新增 `ProportionalSteps` 8 级台阶（旧 12 档 Compact ÷ 基准字号）；`HMPCard` / `TitleWidget` / `DefaultEmpty` / `DefaultError` / `DefaultLoading` 接入比例并在 scope 为空时回退旧 token。这一批**刻意让未迁移页面外观零变化**，是为页面迁移做准备；首页因组件默认值被调用方覆盖，视觉亦基本不变 |
| 2026-11-15（铺开第二批） | `ProportionalSteps` 补全 12 级；`SubScreen` 接入**两级作用域**（页面级供标题栏 / 内容级 `scaleTypography = false`），26 个子页容器层一次覆盖，标题栏水平 padding 旧三档 → `w(0.04)`；`SearchScreen` 作为第一个内容级迁移页面（不滚动、`weight` 撑满），逐项换台阶并保留回退 |
| 2026-11-15（铺开第三批） | `SettingScreen` 验证**滚动页策略**（横向 `w()` + 纵向 `em()`、禁用 `h()`），并作为「不包容器、只换尺寸」的子页迁移范式（该页 2026-11-30 删除，策略由其它滚动页承接）；`MyButton` 四个按钮组件（`PlayControlButtonTwo` / `BackButton` / `SearchButton` / `NewPlaylistButton`）接入比例，两播放按钮间距由固定 `CoverHeightSmall 160dp` 改 `w(0.12)` |
| 2026-11-15（最大字体） | 实机确认最大字体溢出：根因是 `baseFont` 含 `fontScale`，间距/图标/内边距随字体放大 30% 而区块高度不变。改为 `toDp() / fontScale`，布局基准只随窗口档；字号仍完整跟 fontScale |
| 2026-11-15（R6 门禁） | `scripts/check-design-tokens.py` 新增第 8 条规则「场景值进尺寸」，R6 从「靠 code review」变为机械门禁；自检（`widthDp.dp` 必被抓）通过，存量 274 文件 0 违规 |
| 2026-11-15（底栏定调） | 用户复核历史后确认：**底栏统一 48dp、不允许缩放**（诞生 56 → 2026-08-28 定 48 → 此后再无放大）。R15 由「不参与比例化」改为明确禁令（禁 `scale` 参数 / `LocalDensity` 包裹 / `em()` 尺寸），宽屏占比偏小的代价明确接受 |
| 2026-11-15（台阶校正） | 实机「平板偏大」定位到台阶基点错误：系数按 11.2dp 反推、`baseFont` 实际 14dp → Compact 档整体大 22–25%。改为 `旧值 ÷ 14`，12 级误差 ≤0.5dp；Medium/Expanded 因此偏小 15–20%（旧档位超线性），已在 §3 写明取舍 |
| 2026-11-15（壳层纠错） | 批量迁移误伤了「恒定 48dp 体系」的壳层组件（`BottomFusionBar` / `CompanionCapsule`）—— 它们在 `AppRoot` 层渲染、拿不到 scope，比例分支是死代码，已还原并新增 R15；同时修正 inset 估算：`metrics.row`（80/96/112）→ 底栏实际 80dp，clamp 上限 0.18 → 0.22 |
| 2026-11-15（字号回退） | 发现 `SubScreen` / `TabScreen` 打开字号缩放会让手机竖屏全部子页字号缩 20%（`textScale` clamp 0.8）→ `ProportionalBox.scaleTypography` **默认改为 `false`**，字号继续走 9 角色 × 3 档，比例链只管尺寸。开关保留给逐屏验证后再启用 |
| 2026-11-15（全量迁移） | UI 层比例化收尾：23 个页面 + 30 个组件 + 9 个弹窗全部换台阶；`AppRoot` 加兜底作用域（`scaleTypography = false`）；`ScrimDialog` 内重建 scope；`HMPTextField` 高度改 `em(BAR)`。直接引用 364 → 11（只剩壳层 / 独立窗口 / 背景特化） |
| 2026-11-15（铺开第四批） | `TabScreen` 接入与 `SubScreen` 同构的两级作用域（标题栏 `w(0.04)` + `em(COZY)` 间距），3 个 Tab 页内容区一次获得准确基准 |
| 2026-11-30（统一间距 API） | 用户指认底部间距四套算法并存（`pBar` / `pRow` / `em(1.5)` / `heightDp×fraction`）、顶部三套（`h(0.03)` / `em(BASE)` / `em(COZY)+em(BLOCK)`），要求统一间距 API 并按场景提供。扩展 `LocalShellInsets` 为唯一契约：新增 `topInset`（状态栏）、`bottomInset`（含导航栏、已按场景算好的 Dp），保留 `bottomFraction` 供 weight；删除 `LocalTopInset` 及全部消费点。`SubScreen` 基类统一提供底部让位（横向仍留系统栏），删掉 7 个子页手写的 `MiniPlayerSafeSpacer`；`PlayerHeader` 的状态栏让位改读契约。标题栏 inset 属平台壳装饰，仍走 `LocalTitleBarInset` 由 AppRoot 根层消费，避免桌面重复让位。一般组件间距仍走 `scope.em`，与本契约正交 |
| 2026-11-30（让位落到列表层） | 底部让位原先由 `SubScreen` 外层 Box 的 `padding(bottom=bottomInset)` 提供，会压缩整个滚动视口、让底栏区域永远露不出内容。改为让位只进滚动列表的 `contentPadding.bottom`：新增 `LocalSubScreenBottomInset`（默认 0.dp）由 SubScreen 在内部 provide，`ScrollableSubScreen` / `MusicList` / `PlaylistManageScreen` / `AuditLogScreen` 的主列表与顶栏镜像各读同一份填进 bottom；Tab 主页不在 SubScreen 内读到 0.dp，与自身 weight 让位不重复。`SubScreenHeaderBlur.padding` 改为 composable lambda 以便在宿主作用域读契约。UserScreen 的让位本就在列表 item 底部，保持不变 |
| 2026-11-30（设置子页底部口径） | 主题/音效/AI 服务页在 ScrollableSubScreen 的 `contentPadding.bottom` 之外又手写 `Spacer(pRow)`，双重叠加 ≈160dp 偏大——删掉三处 spacer 及只服务它的 `pRow`。其余设置子页底部只读固定 `bottomInset`≈80dp，而 Gallery 的 `bottomSpacerHeight = em(ROW)` 随窗口档缩放（Expanded≈97dp），大屏下显得偏小——`ScrollableSubScreen` 改为优先取 `em(ROW)` 与之一致，比例作用域为空时回退壳层契约。Gallery/Playlist 详情页的基准值不变 |
| 2026-12-01（User 页底部口径） | UserScreen 是唯一不走 SubScreen 的 Tab 主页，底部仍按 `bottomInset + em(1.5)` 算，横屏无底栏时 `bottomInset` 只占 2% 视口高而偏小——改用 `em(ROW)` 与 Gallery/List/ScrollableSubScreen 同口径，作用域为空时回退壳层契约 |
| 2026-12-01（标题栏并入 topInset） | 用户指认 Desktop 标题栏区无离焦效果：根层 `padding(top = LocalTitleBarInset)` 把整页内容推到标题栏之下，顶栏离焦镜像覆盖不到该区。删除 `LocalTitleBarInset`，改为桌面壳把标题栏高度写进 `ShellInsets.topInset`，AppRoot 叠加系统状态栏后下发；根层不再统一 padding。所有页面（含 IntroScreen / 库版本过高页 / 推荐沉浸页返回键）统一读契约让位，内容得以画进顶栏区，离焦生效。一般组件间距仍走 `scope.em` |
