# 音频实时驱动的氛围渲染技术调研报告

> 状态：**调研报告，未立项**。2026-12-14 首版。
> 定位：回答「能否根据歌曲实时节奏与能量做氛围渲染，以及用什么模型/库」。
> **前提**：本项目**不商用**（个人项目，MIT），许可证判断据此放宽，但逐条标注边界。
> 与同目录 [research.md](research.md)（音频理解总调研）、[lyrics-timing.md](lyrics-timing.md)（逐字歌词）配套。
> 文档与代码冲突时**以代码为准**；行号是书写当天坐标，动手前按符号名 grep。

---

## 0. 结论先行

**核心判断：模型不进播放热路径。实时氛围 = 轻量 DSP 提特征 + 着色器渲染；模型只做离线/后台时间轴。**

- **实时帧路径（每帧 16.7 ms）**：自己算 RMS + FFT 频段能量 + kick/onset 包络（<1 ms/帧），平滑后写入无锁特征快照；Compose 每帧读快照当 uniform 传给 shader。零重库、零模型、跨平台好写。
- **模型放对地方**：BeatNet（1.6 MB ONNX）跑**后台线程**，产出 BPM / beat 相位 / 小节线，驱动周期性脉冲与场景切换；Demucs（166–316 MB）**离线**分离鼓轨，让 kick 检测更干净——两者都不在渲染帧循环里。
- **现状缺口**：项目动态背景目前是**墙钟动画 + 封面取色**，全仓**没有任何 shader / SkSL**，`PlaybackController` 冻结接口里**没有频谱/振幅流**。这条管线要从零搭——但封面取色 → 背景光斑的通路（现成）可作为接入参照。
- **不商用让许可证基本全绿**：aubio（GPL-3）、Essentia（AGPL-3）、madmom 模型（CC BY-NC-SA）在非商用下可用；BeatNet 权重 CC BY 4.0、Demucs ONNX MIT、oximedia-mir Apache-2.0、KissFFT BSD-3 则任何场景都干净。

---

## 1. 现状基线（代码事实）

### 1.1 动态背景：墙钟动画 + 封面取色，与音频无关

`shared-ui/.../ui/common/pages/base/DynamicBackground.kt`：
- `BackgroundStyle` L49-53：`FLUID` / `SPOTS` / `BLUR` 三档；
- `FluidBackground()` L141-302：两层封面 `Image` + `rememberInfiniteTransition` 驱动位移/旋转/呼吸，`ColorMatrix` 提饱和，`.blur()`；
- `SpotsBackground()` L310-487：`Canvas` + `drawCircle(radialGradient)`，光斑数量/权重由封面色板 `paletteColors.peaks` 决定（L321-348）；
- `BlurBackground()` L493-529：单封面 scale + blur。

**技术定性**：全部由**墙钟动画**（`rememberInfiniteTransition`）+ 封面取色驱动；与播放的耦合仅为 `isPlaying` 开关和换歌封面/色板。**不接受播放位置以外的任何连续音频特征，更没有节奏/能量输入。**

挂载点：`AppRoot.kt:367-384`，仅 `isPlaying && currentMusic != null` 时 `AnimatedVisibility` 叠加。

### 1.2 haze 毛玻璃：参数已统一，但与音频无关

`shared-ui/.../ui/common/util/HazeIntensity.kt` 是统一参数与 `CompositionLocal` 真源（`LocalAppHazeState` L46、`hazeStyleForIntensity()` L103-132）；`AppRoot.kt:202` `rememberHazeState()`，L358 根 Box `.hazeSource`，各卡片/弹窗经 `LocalAppHazeState.current` 取 state 调 `hazeEffect`。haze 版本 1.7.2（`gradle/libs.versions.toml:31,127-128`）。**目前 haze 强度是静态配置，不随音频变化。**

> 勘误：前期调研提到的 `expect val hazeBlurSupported`（鸿蒙 false）在当前代码库**不存在**，全仓无 ohos 源集/target。该说法作废，不要引用。

### 1.3 没有任何 shader / 音频可视化基建

- 全仓搜 `RuntimeShader` / `ShaderBrush` / `SkSL` / `ShaderBrushBuilder`：**零命中**（唯一相近是 `DynamicBackground.kt:251` 的 `ColorFilter.colorMatrix`）。
- `PlaybackController.kt`（冻结接口，L26-75）状态流有 `isPlaying` / `currentPosition` / `duration` / EQ 设定等，**没有任何频谱 / 振幅 / FFT / PCM / visualizer 流**。`currentEqualizerBandLevels` 是用户设定的 EQ 参数，不是测得的频谱。
- 全仓搜 `fft|spectrum|visualiz|waveform` 在 Kotlin 源里零命中。
- TODO.md 的 C1–C9 / I1 里**没有「音频可视化 / 氛围渲染」条目**。

### 1.4 可复用的现有资产

| 资产 | 位置 | 复用价值 |
|---|---|---|
| 封面取色 → 背景光斑权重 | `DynamicBackground.kt:321-348` + `PaletteColors.kt:11-13` | 现成的「数据 → 背景参数」通路，音频特征可照此接入 |
| 帧级位置外推 | `KaraokeTiming.kt:246-271`（`KaraokePositionInterpolator`） | 逐帧驱动的现成模式 |
| 逐帧绘制技巧 | `KaraokeLyricText.kt:114-124`（`drawWithContent` + `clipRect`） | Compose 自定义绘制先例 |
| 边缘渐隐 | `AdvancedLyrics.kt:174-191`（`CompositingStrategy.Offscreen` + `BlendMode.DstIn`） | 绘制阶段技巧 |
| 封面取像素 | `AlbumArtPixelsLoader.kt` + 三端 actual | 基于图像，非音频，但三端平台层封装模式可参照 |

---

## 2. 关键认知：两种时间尺度，分两条路

| 尺度 | 频率 | 特征 | 用什么 | 延迟要求 |
|---|---|---|---|---|
| **帧级包络** | 25–40 Hz 更新，60/120 fps 渲染插值 | RMS 能量、频段能量、kick/onset 包络 | **轻量 DSP**（自写 / KissFFT） | 极低（<1 ms/帧） |
| **拍级网格** | 每 200–500 ms 一次 | BPM、beat 相位、小节线、drop | **BeatNet（后台线程）** | 中等（几十~上百 ms） |
| **离线增强** | 首次播放某曲时一次 | 鼓轨、精确 BPM、段落结构 | **Demucs / TempoCNN（离线）** | 无实时要求 |

**把它们分层是本方案的核心**：热路径只保证「视觉跟手」，拍级网格提供「律动骨架」，离线结果提供「精准增强」。混在一起做必然卡顿。

---

## 3. 实时轻量 DSP（热路径）

### 3.1 库选型

| 库 | 语言/形态 | 许可证 | 流式能力 | KMP 可行性 | 建议 |
|---|---|---|---|---|---|
| **自写 FFT + 特征** | Kotlin + KissFFT/PFFFT(C) | KissFFT **BSD-3** ✅ | ✅ | NDK static + cinterop / JNI | **首选**：无许可负担、可控、够快 |
| **aubio** | C 静态库 | **GPL-3**（作者明确非 MIT/BSD；不商用可用） | ✅ 原生因果流式，延迟 10–20 ms；onset/beat/MFCC 齐全 | C 库打包三端 | 想省事可用；非商用无碍 |
| **oximedia-mir** | Rust | **Apache-2.0** ✅ | ✅ `StreamingAnalyzer` 按块喂、环形缓冲、增量特征 | UniFFI/CXX bridge，很新（0.2.x） | 许可最友好，但需自测稳定性 |
| Essentia | C++ | AGPL-3（不商用可用） | ✅ Streaming 模式 | 官方支持三端 | 功能全但重，非商用可选 |
| librosa | Python | ISC ✅ | ❌ 离线批处理 | 仅开发期 | 原型/离线工具，不进端 |

### 3.2 成本预算（关键：FFT 不是瓶颈）

- 1024 点 FFT：pffft 约 1680 CPU cycles，KissFFT 约 12000；Ne10 在 Cortex-A53 1.25 GHz 上约 **27–37 µs**。
- 结论：**一次 1024 点 FFT 在手机上就是几十微秒量级**，每帧算 1–2 次远低于 16.7 ms 预算。真正该担心的是内存分配、GC、线程锁——不是算术。

### 3.3 具体特征怎么算

| 特征 | 算法 | 成本 | 用途 |
|---|---|---|---|
| RMS 能量 | 1024 样本平方和开方 + dB 映射 + 快攻慢放 | 几十 µs | 总响度呼吸 |
| 频段能量 | FFT 后按倍频程合并 8–16 带 + dB 压缩 | 一次 FFT | 万能 uniform |
| Spectral centroid | Σ(f·|X|)/Σ|X| | 可忽略 | 色相冷暖偏移 |
| Kick/onset | 低频段（30–120 Hz）能量的 `log` 与历史窗口 `mean + k·σ` 比较 | O(带数) | 脉冲/闪烁事件 |
| Beat 精度 | **不要信 DSP beat tracker**（见下） | — | 交给 BeatNet |

**一个反直觉的实测结论**（27 首歌基准，±70 ms）：传统 DSP beat tracker 精度并不高——Essentia RhythmExtractor2013 74%、librosa beat_track 74%、librosa PLP 仅 4%（Beat This transformer 89%）。所以热路径只做「瞬时 kick 事件 + 能量包络」保证跟手，**BPM/beat 相位交给后台神经网络**（§4）。

### 3.4 热路径工程注意

- **不要读 `Visualizer`**：Android `android.media.audiofx.Visualizer` 有兼容性问题（部分机型让系统音效失效），且幅度与音量强相关（音量为 0 输出为 0）。更稳的是从解码后 PCM 复制一份到分析线程（Android `AudioTrack`/`AAudio` 输出前缓冲、iOS `AVAudioEngine` tap）。
- **实时线程零分配**：预分配缓冲区、复用 window 数组、环形缓冲；否则 GC 抖动直接表现为背景卡顿。
- **无锁快照**：音频线程写 8–16 个 `Float` 到双缓冲/原子结构，渲染线程每帧读一次。
- **特征更新与渲染解耦**：约 25–40 Hz 更新特征、60/120 fps 渲染并插值，更顺滑且更省。
- **视觉延迟对齐音频输出延迟**：iOS `AVAudioEngine` 约 30–50 ms，若要跟手可用 `AudioUnit` RemoteIO（5–10 ms）。

---

## 4. 模型方案（离线 / 后台，不进帧循环）

### 4.1 BeatNet —— 最实用的拍级网格

- CRNN + 粒子滤波，输出 beat / downbeat / tempo / meter；三个预训练模型按曲风选（GTZAN 通用 / Ballroom / 其他）。
- **ONNX 约 1.6 MB**，权重 **CC BY 4.0（可商用，需署名——硬要求）**；有在线因果模式。
- 精度：GTZAN online F1 约 75–80%（±70 ms），离线 madmom DBN 约 88–90%；新版 BeatNet+ 针对低功耗设备优化。
- **用法**：独立后台协程（`Dispatchers.Default`），每 200–500 ms 喂一个特征窗，输出「当前 BPM + 下一拍时刻 + 是否小节首拍」→ 渲染层用 beat 相位驱动脉冲。

### 4.2 Demucs / HT-Demucs —— 纯离线音源分离

- **许可证 MIT**（含 ONNX 导出），最干净。
- 体积：`htdemucs` 单文件 fp16 ~166 MB / fp32 316 MB；`htdemucs_ft` 4 专家 bag ~660 MB；`htdemucs_6s` ~136 MB；单轨专家（drums/vocals）各 ~166 MB。
- 速度：M4 Pro CPU 上 7.8 s 片段约 1.6 s（RTF≈0.20），3 分钟歌 ~22 s；GPU ≥5× 快。
- **价值**：分离出 drums 轨再做 kick/onset，检测干净得多；`htdemucs_ft_drums` 可做鼓点转录。**属于「首次播放某曲后台预分析 + 缓存」**，绝不可能进热路径。

### 4.3 TempoCNN / 其他

- Essentia TempoCNN：输入 11025 Hz 单声道，支持 patch 流式；精度 ~84%，约 1.2 s/首；模型 CC BY-NC-SA（非商用可用）。
- DeepRhythm（AGPL-3）精度更高（ Beat This 类 transformer 89%），非商用可用。
- madmom：离线 beat tracker 最强（88–90%），但模型 CC BY-NC-SA + 已趋于停更，只作研究对照。

---

## 5. Compose Multiplatform 着色器落地

### 5.1 两套 API，不是一个

- **Android 13+（API 33）**：`android.graphics.RuntimeShader`，语言 **AGSL**。
- **iOS / Desktop / Wasm**：Skiko 的 `SkiaRuntimeShaderBuilder`，语言 **SkSL**。
- 两者都是 GLSL ES 3.0 后代，语法几乎相同（AGSL 类型更严，SkSL 内置函数略多）。
- 成熟封装：`ShaderX 0.2.0`（Maven Central，`Modifier.shaderEffect`，双后端）、`common:ui:ui-shader`（只提供机制不提供具体 shader）、Compose Shader Engine（三档降级）。
- **Android 13 以下必须降级**：OpenGL/GLSL、DrawScope 数学近似（mesh/ColorMatrix），或直接关律动只留静态背景。

### 5.2 数据契约（audio → uniform）

```text
uEnergy    0..1   RMS，快攻慢放
uBass      0..1   30–120 Hz 能量，驱动缩放/呼吸
uMid       0..1   120–2k
uTreble    0..1   2k–16k
uOnset     0..1   kick 事件包络，指数衰减（每帧 ×0.9 左右）
uBeatPhase 0..1   来自 BeatNet 的拍相位（0=拍点）
uBarPhase  0..1   小节相位，用于场景/色板切换
uTime      秒
```

着色器里典型用法：`vec2 p = uv + 0.02*uBass*dir; color *= 1.0 + 0.4*uOnset; hue += uTreble*0.15;`。**所有输入在 Kotlin 侧平滑归一化，shader 里不做强平滑**（会拖慢响应）。

### 5.3 与 HMP 的集成点

```text
【平台层 actual】从解码后 PCM 取样 → analyze(FloatArray)
        ↓
【commonMain】特征快照 data class + 平滑逻辑 + uniform 打包（KMP 共享）
        ↓
【后台】BeatNet 协程 → beat 网格，写入同一快照
        ↓
【UI 层】DynamicBackground 读快照 → 传给 shader uniform
        现有封面取色 → 光斑权重的通路作为参照/融合点
```

- **接口扩展**：`PlaybackController` 是冻结接口，不要往里加频谱流。应**新开一条独立的 `AudioFeaturesFlow`**（在 `ui/platform/` 下的平台接口，三端 actual），由播放器实现方写入。
- **动态背景改造**：`DynamicBackground` 现有三档（FLUID/SPOTS/BLUR）可保留为「静态墙钟」基线，新增「REACTIVE」档或在现有档上叠加音频 uniform——避免破坏 `docs/spec/hmp-design.md` 的设计 token 纪律（颜色/动效仍走 token，音频只驱动幅度）。
- **haze 联动**：可让 `hazeStyleForIntensity()` 的强度随 `uEnergy` 小幅浮动，但注意全屏 blur 之后再叠 shader 的 GPU 采样成本，需真机 profile。

---

## 6. 风险与未决

| 项 | 说明 | 处置 |
|---|---|---|
| **GPU 开销** | haze 全屏 blur + runtime shader 叠加，可能 GPU 瓶颈而非 CPU | 真机 profile；低端机降级路径 |
| **无 shader 基建** | 全仓零 shader 代码，需引入封装或自写双后端 | 先 Desktop/SkSL 验证，再接 Android AGSL + 降级 |
| **音频取样路径** | 三端播放引擎各异（Media3 / FFmpeg 子进程 / AVPlayer），拿 PCM 的方式不同 | Android AAudio/AudioTrack、Desktop FFmpeg 输出侧、iOS AudioUnit tap，各端 actual |
| **视觉抢拍** | 视觉延迟与音频输出延迟不一致 | 对齐输出延迟；iOS 优先 RemoteIO |
| **BeatNet 移动性能** | 单次推理耗时无权威数字（模型 1.6 MB、延迟「中等」） | 目标机型用 onnxruntime-android 实测 |
| **DC 精度** | DSP beat tracker 精度低（74%/4%） | 不用 DSP 做 beat 网格，只做瞬时事件 |
| **许可证** | aubio GPL-3、Essentia AGPL、madmom 权重非商用 | 不商用可用；若改商用换 KissFFT + BeatNet(署名) + Demucs(MIT) |
| **设计纪律** | 颜色/动效 token 强制（`checkDesignTokens` 门禁） | shader 参数不能绕过 token；裸值会被门禁拦 |

---

## 7. 建议的下一步（非排期）

1. **Desktop 原型**：用现有 FFmpeg 输出侧拿 PCM → 自写 RMS + 8 频带 + kick 包络 → 双缓冲快照；在 Compose Desktop 上用 SkSL 写第一个律动背景，验证「特征 → uniform → 视觉」闭环。
2. **BeatNet 后台验证**：onnxruntime 跑 BeatNet，确认 beat 相位驱动脉冲的观感与耗时。
3. **真机 profile**：确认 haze + shader 叠加的 GPU 开销，定降级策略。
4. **接口设计**：定义 `AudioFeaturesFlow`（`ui/platform/` 下 expect/actual），不动冻结的 `PlaybackController`。
5. 上述通过后评估立项：三端 PCM 取样 actual、REACTIVE 背景档、动效 token 合规。

---

## 8. 参考来源（调研时点 2026-12-14）

- **DSP/库**：aubio（GPL-3，原生流式，10–20 ms，aubio.org）；KissFFT（BSD-3，~12000 cycles/1024点）；pffft（BSD，~1680 cycles）；Ne10（Cortex-A53 1024 点复 FFT 27–37 µs）；oximedia-mir（Apache-2.0，`StreamingAnalyzer`）
- **FFT 基准**：pffft `bench_fft`（v1.3.1）；TI SPRAO9（Ne10 Cortex-A53）
- **Beat 精度基准**：genflick 2026-10 对 27 首歌实测（Beat This 89% / Essentia 74% / librosa 74% / PLP 4%，±70 ms）
- **模型**：BeatNet（CRNN+粒子滤波，ONNX 1.6 MB，权重 CC BY 4.0，需署名）；BeatNet+（ISMIR Transactions，低功耗优化）；HT-Demucs / demucs-onnx（MIT，htdemucs 166 MB fp16 / 316 MB fp32，M4 CPU RTF≈0.20）
- **着色器**：ShaderX 0.2.0（`Modifier.shaderEffect`，Android AGSL + Skia SkSL）；`common:ui:ui-shader`（双后端机制）；Android RuntimeShader AGSL（API 33+）/ Skiko SkSL
- **社区先例**：beatpulse ADR-0003（选 aubio 而非 madmom/BeatNet 做 onset 的取舍）；某 ADR 指出 BeatNet 权重 CC BY 4.0 不可被项目 Apache-2.0 替代署名义务
- **本地代码**：`ui/common/pages/base/DynamicBackground.kt`、`ui/common/util/HazeIntensity.kt`、`ui/platform/PlaybackController.kt`、`viewmodel/PlayerScreenViewModel.kt`、`KaraokeTiming.kt`
