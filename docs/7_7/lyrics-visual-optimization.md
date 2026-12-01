# 歌词视觉层优化（已实施）

> 范围：`AdvancedLyrics` / `AdvancedLyricItem` / `KaraokeLyricText` / `LyricsPresentationParams`
> 状态：已实施并编译通过；待实机验收
> 前置：7.7 顶栏离焦的经验（组件自处 vs 遮罩、滚动态处理、DstIn 裁剪）

## 1. 最终效果

歌词区**不再按「距当前行几行」分层**。所有行同一清晰度，只靠上下边缘渐隐收边。

当前行与非当前行的差异只剩两处：

- 逐字点亮 + 焦点字符放大（`KaraokeLyricText`）
- 字号加粗（`FontWeight.Bold`）与主题色（`sung` vs `unsung`）

## 2. 决策记录

### 2.1 否掉：整层镜像 + 遮罩模糊

`HeaderBlurWindow` 那套（清晰层 + 模糊镜像 + 裁剪）在这里不划算。

歌词是重内容：`KaraokeLyricText` 每行 20~40 字符 × 2 层（已唱 / 未唱）≈ 40~80 节点。整层渲染两次等于 80~160 节点/行 × 可见 6 行，其中一半永远被遮罩挡住。

### 2.2 否掉：逐行距离模糊

曾经的方案：`distance >= 2` 施加 2.5dp 模糊，`distanceAlpha` 从 0.7 衰减到 0.35。

问题：

- 行切换时模糊断崖（alpha 有动画，blur 没有）
- 半径写死，字号可调到 28sp 时看不出层次
- 需要「滚动中取消 / 自动跟随保留」的分流逻辑，状态复杂

最终判断：**距离分层带来的景深感不值得这些复杂度**，改用边缘渐隐已足够。

### 2.3 采用：`DstIn` 边缘渐隐

```kotlin
Modifier
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0f),
                EDGE_FADE_RATIO to Color.White,
                (1f - EDGE_FADE_RATIO) to Color.White,
                1f to Color.White.copy(alpha = 0f),
            ),
            blendMode = BlendMode.DstIn,
        )
    }
```

要点：

- `DstIn` 只看源的 alpha，颜色被忽略；用 `White` + 显式 alpha 避免「黑色遮罩」误读
- **`CompositingStrategy.Offscreen` 必需**：无独立图层时 `DstIn` 会擦到父级像素，出现黑边或挖空
- 上下各 30%，`EDGE_FADE_RATIO = 0.30f`；中间 40% 保持完全清晰
- 曲线三段渐进（前段快出、后段渐入）：
  `0 → 0.35 @ 9%`、`0.35 → 0.78 @ 18.6%`、`0.78 → 1 @ 30%`（另一侧对称）
- 成本：整块歌词区一个离屏层

## 3. 实施内容

### 3.1 `AdvancedLyrics`

- 删除 `isProgrammaticScroll` / `blurEnabled` / `userScrolling` 及防抖 `LaunchedEffect`
- 自动滚动恢复为直接 `animateScrollToItem`
- 根 `Box` 加 `Offscreen` + `DstIn` 边缘渐隐
- `itemsIndexed` 不再传 `distance` / `blurEnabled`

### 3.2 `AdvancedLyricItem`

- 删除 `distance` / `blurEnabled` 参数
- 删除 `targetAlpha` / `animatedAlpha` / `targetBlur` / `animatedBlur`
- 删除 `Modifier.blur` 与 `graphicsLayer { alpha }`

### 3.3 光晕移除

当前行的光晕有两处，全部删除：

| 位置 | 原实现 |
|---|---|
| `KaraokeLyricText`（逐字模式）| 整行模糊副本 + `glowPhase` 呼吸动画 |
| `AdvancedLyrics.LyricText`（非逐字模式）| 静态模糊副本，alpha 固定 |

连带删除：`glowColor` / `glowEnabled` 参数、`glowPhase` 状态、逐帧相位 `LaunchedEffect`（`withFrameNanos` 循环）。

**副作用**：`LyricPalette.glow` 字段、`LyricsPresentationParams.GLOW_*` 常量、`glowAlpha()` 函数变为死代码，暂保留。

### 3.4 `LyricsPresentationParams`

新增常量保留但**当前 UI 未使用**：

| 常量 / 函数 | 状态 |
|---|---|
| `FAR_BLUR_RADIUS_DP` | 未使用（保留） |
| `BASE_FONT_SIZE_SP` / `BLUR_SCALE_MIN` / `BLUR_SCALE_MAX` | 未使用（保留） |
| `BLUR_RESUME_DELAY_MS` | 未使用（保留） |
| `EDGE_FADE_RATIO` | **使用中** |
| `distanceAlpha` / `blurRadiusDp` | 未使用（保留，测试仍覆盖） |

## 4. 遗留

### 4.1 死代码

`distanceAlpha` / `blurRadiusDp` 及 `LyricsPresentationParamsTest` 里 4 个模糊相关用例仍在，但生产代码不调用。

两种处理：

- **保留**：未来恢复距离分层时可直接复用；测试继续覆盖纯函数
- **删除**：连同测试一起清掉，避免误读

当前选择保留，下次改动时确认。

### 4.2 竖屏容器过矮

歌词在竖屏只是 `DotPager` 的一页（约屏幕 40% 高）。30% 在矮容器里等于两侧各约 1 行，中间仅剩 1~2 行完全清晰——如果实机显得过窄，需要按容器高度收窄（如上限 80dp）。

## 5. 验收

| 项 | 方式 | 状态 |
|---|---|---|
| 编译 | `:shared-ui:compileKotlinDesktop` | 通过 |
| 静态闸门 | `ktlint` / `checkDesignTokens` | 0 / 0 |
| 纯函数单测 | `LyricsPresentationParamsTest` | 9 个通过 |
| 实机：边缘渐隐 | Android + Desktop | 待验 |
| 实机：滚动无黑洞 | 拖动 / 惯性 / 自动跟随 | 待验 |
| 实机：当前行辨识度 | 去掉距离分层后是否仍能一眼找到当前行 | 待验 |

## 6. 风险

| 风险 | 说明 | 对策 |
|---|---|---|
| `DstIn` 在 Skiko 上仍异常 | 边缘发黑或挖空 | 退回「逐行算边缘 alpha」（成本高，但不依赖混合模式） |
| 当前行不够突出 | 去掉 alpha 衰减后，非当前行仍以 `unsung`（alpha 0.45）显示 | 加大当前行字号差，或恢复「仅 ±1 行 alpha 提升」的轻量版本 |
| 矮容器渐隐过多 | 15% × 2 = 30% 高度被淡化 | 按容器高度设上限（如最多 40dp） |
