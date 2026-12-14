# 逐字歌词时间戳优化（Karaoke Timing）技术调研报告

> 状态：**调研报告，未立项**。2026-12-14 首版。
> 定位：回答「能否用开源对齐模型，把现有逐字高亮的时间戳从估算升级为真实对齐」。
> **前提**：本项目**不商用**（个人项目，MIT），许可证判断据此放宽，但逐条标注边界。
> 与同目录 [research.md](research.md)（音频理解总调研）、[audio-reactive-visuals.md](audio-reactive-visuals.md)（氛围渲染）配套。
> 文档与代码冲突时**以代码为准**；行号是书写当天坐标，动手前按符号名 grep。

---

## 0. 结论先行

**关键认知：项目的逐字歌词「渲染」已经完成，缺的是「真实时间戳」。**

- 现状：`KaraokeLyricText.kt` 已实现逐字符 `clipRect` 涂色高亮；但时间来自 `LyricsTimingGenerator.generateUniform()` 的**行尾等分估算**——不是从音频里对齐出来的。 consequence：唱腔、拖音、间奏处高亮与实际演唱明显脱节。
- 所以本方向**不是从零做逐字**，而是**换掉时间戳来源**：离线跑一次强制对齐模型 → 产出真实字级时间戳 → 喂给已有的 `charTimings` 数据结构。渲染层几乎不用改。
- 模型：**MFA 3.x + Mandarin 模型**（精度天花板、许可干净）或**歌声专用 HubertFA**（体积小、为唱歌设计）；WhisperX / stable-ts 作为备选。全部**离线预处理一次**，播放时只读时间戳，不碰实时路径。
- **不商用让许可证基本全绿**：MFA（MIT + CC BY 4.0）、HubertFA（Apache-2.0）、WhisperX（BSD-2 + Apache 权重）都可用；需注意个别歌声权重是 CC-BY-NC（非商用下也可用，但若改商用需换）。
- 两个必须重视的坑：**① 对齐模型在「唱歌」上会退化**（训练数据是朗读语音），必须先 Demucs 分离人声再做；**② 歌词错一个字，从错处往后全错**，且产物看不出异常，必须有覆盖率/CER 门禁。

---

## 1. 现状基线（代码事实）

### 1.1 数据结构已经支持字级时间

`shared/.../domain/lyrics/LrcParser.kt:5-13`：

```kotlin
data class LyricLineData(
    val timestamp: Long,                    // 行级起始
    val originalText: String,
    val translatedText: String? = null,
    val charTimings: List<CharTiming> = emptyList(),           // 原文逐字时间
    val translatedCharTimings: List<CharTiming> = emptyList(), // 译文逐字时间
)
```

`CharTiming(text, startMs, endMs)` 定义在 `domain/lyrics/KaraokeTiming.kt:10-14`。**逐字容器现成，缺口只是里面的值从哪来。**

### 1.2 逐字高亮已经渲染

`shared-ui/.../ui/player/pages/KaraokeLyricText.kt:96-125`：每字符两个 `Text` 节点（底层未唱色 + 上层已唱色），上层用 `Modifier.drawWithContent` + `clipRect(right = size.width * t)` 按该字符时间从左到右裁剪涂色；配合 `KaraokePositionInterpolator`（`KaraokeTiming.kt:246-271`）逐帧外推播放位置。

**重要口径（以代码为准）**：`KaraokeLyricText.kt:31-34` 注释明确「逐字效果**只涂色、不放大**；当前行整行放大由调用方统一处理」。文档 `docs/7_7/lyrics-visual-optimization.md:13,85` 仍写「焦点字符放大 / 光晕呼吸」，与代码冲突——按项目规则以代码为准。`domain` 里的 `CharFocus` / `findKaraokeCharFocus`（`KaraokeTiming.kt:20-23,180-206`）**只在测试中引用，生产未接线**，是死代码。

### 1.3 时间戳现在怎么来的（真正的缺口）

`domain/lyrics/KaraokeTiming.kt` 的 `LyricsTimingGenerator.resolve()`（L56-74）分两路：

| 输入 | 路径 | 时间真实性 |
|---|---|---|
| 增强 LRC（内联 `<mm:ss.xx>` 标记） | `normalize()` L111-127 | **真实**（但前提是歌词文件本身带字级标记） |
| 普通 LRC / 内嵌 ID3 | `generateUniform()` L80-105 | **估算**：按行尾等分，非空白字符一字一片段 |

而歌词的主要来源是**内嵌 ID3 标签**（`USLT` / `UNSYNCEDLYRICS`，见 `MusicTagParser.{android,desktop}.kt`、`ios/.../MusicMetadataParserBridge.swift`），通常是行级或纯文本 → **绝大多数曲目走估算路径**。这就是脱节的根源。

补充事实：
- `LrcParser` 已能解析多种字级导出格式（网易云/QQ 的 `<...>`、双 `[...]`、结尾时间戳），见 `parseTimedContent()` L120-167 / `tokenize()` L176-228。**格式解析不是障碍，内容是。**
- **侧车 `.lrc` 文件查找未实现**（`TODO.md:71` I1）——这是另一条获取真实字级时间的来源，但需单独做。
- 云端富化的 `popLyric` 是「1-2 句知名歌词」事实字段（`EnrichModels.kt:26,30-33`），与 `lyrics` 列分离，不是逐字来源。

### 1.4 数据流水线位置

`shared-ui/.../viewmodel/PlayerScreenViewModel.kt:120-145` 的 `lyricsPart`：
```text
currentMusicLyrics → LrcParser::parse → LyricsTimingGenerator.resolve
                   → 与 currentPosition combine → LyricsPresentation(currentIndex)
```
在 `Dispatchers.Default` 上跑（L144）。**这是接入真实时间戳的天然位置**——把 `resolve()` 换成读对齐结果即可。

---

## 2. 关键认知：三个「逐字」层次，别混淆

| 层次 | 时间来源 | 精度 | 本项目状态 |
|---|---|---|---|
| 行级 LRC | `[mm:ss.xx]` | 行 | ✅ 已有 |
| 增强 LRC 字级 | 歌词文件内联 `<...>` | 字（取决于文件） | ✅ 解析已支持，❌ 内容基本没有 |
| **音频对齐字级** | **模型对音频强制对齐** | **字/音素，10–20 ms** | ❌ **本报告要做的事** |

目标就是把第三层的结果写进第一层的数据结构（`charTimings`），让 `KaraokeLyricText` 直接用。**渲染层零改动。**

---

## 3. 候选对齐模型评估

### 3.1 汇总表

| 维度 | **MFA 3.x + Mandarin** | **HubertFA**（歌声专用） | WhisperX | stable-ts | wav2vec2 CTC 自建 |
|---|---|---|---|---|---|
| 中文逐字 | ✅ 汉字→拼音→声韵调音素，每字有边界 | ✅ 音素级，歌声专用 | ✅ 字级（CTC） | ✅ 字级（CTC 位置） | ✅ 字符级（CTC） |
| 需中文 G2P 词典 | **需要**（官方有 `mandarin_china_mfa`，75,580 词，CC BY 4.0） | 需拼音词典（`.lab` 用拼音） | 不需要 | 不需要 | 不需要 |
| 许可证 | 代码 MIT + 模型/词典 CC BY 4.0 ✅ | **Apache-2.0** ✅（部分歌声权重 CC-BY-NC-SA，逐个核） | 代码 BSD-2 + xlsr-53 权重 Apache-2.0 ✅；MMS_FA 兜底 CC-BY-NC | MIT ✅ | xlsr-53 Apache-2.0 ✅；MMS_FA CC-BY-NC ⚠️ |
| 纯 CPU 离线 | ✅（Kaldi/GMM-HMM） | ✅（ONNX 推荐） | ✅ 但慢（纯 CPU 约 2× 慢于实时） | ✅ | ✅（ONNX/GGUF） |
| 时间戳粒度 | **10 ms 帧网格** | 10 ms 帧 | 20 ms 帧 | 20 ms 帧 | 20 ms 帧 |
| 体积 | 完整栈 zip 812 MB / 解压 2.8 GB（含 Kaldi），建议留 5 GB | **默认参数模型 ~13 MB**，mel-ONNX 约 50 MB 级；hubert 编码器 360 MB | 对齐模型 377 MB 起、中文约 1.2 GB 级 | Whisper 档位决定（base 140 MB / large 1.5 GB） | GGUF Q4_K ~225 MB / Q8 ~370 MB |
| 歌声适配 | ⚠️ 训练于朗读语音，唱歌退化 | ✅ **专为歌声设计** | ⚠️ 唱腔/拖音退化 | ⚠️ 同左 | ⚠️ 同左 |
| 端侧可跑 | Desktop 可行，移动端不现实 | Desktop 可行，ONNX 小 | Desktop | Desktop | 唯一可上移动端（量化 GGUF） |

### 3.2 首选：MFA 3.x + Mandarin（精度 + 许可）

- 中文最优质量：`mfa model download acoustic mandarin_mfa` + `mfa model download dictionary mandarin_china_mfa`，然后 `mfa align`。MFA 3.4+ 有 `mfa align_hf` 一个包搞定。
- 10 ms 帧网格，比 CTC 的 20 ms 更细 → 逐字扫光更顺滑。
- TextGrid 输出 words + phones 两层；把每个汉字对应的音素区间**合并**即字级起止。
- **代价**：Kaldi 全家桶重（数 GB），且**训练于朗读语音**——对唱歌是分布外数据，必须先分人声、调大 beam（100+），否则会静默跳过对不齐的句子。

### 3.3 首选（歌声路线）：HubertFA

- 专为歌声设计（基于 SOFA），`--language zh/ja/en/yue`，`.lab` 用拼音（如 `gan shou ting`）。
- **模型极小**：默认参数 13 MB，推荐 mel 编码 ONNX 版（约 50 MB 级），是体积最小的中文逐字候选。
- **Apache-2.0**，许可干净（但部分歌声权重生态如 GTSinger 系是 CC-BY-NC-SA，逐个核实）。
- 自承「预发布、效果不稳定」，必须实测。

### 3.4 直接可参考的开源流水线：karakara

`NingmengLemon/karakara`：**输入「音频 + 行级 LRC」→ 输出「词级逐字 LRC」**，流程正是：
```text
Demucs 人声分离 → 预处理 → 逐行切段 → 强制对齐（默认 HubertFA，10 ms 帧）→ 词级 LRC
```
带 `--offset` 手动全局偏移和 GUI。**与本项目需求几乎完全一致，可直接借用设计甚至代码。**

其文档明确列出必须面对的坑：
1. 歌词错一个字 → 从错处往后全错，且产物上看不出异常；
2. LRC 与音频版本不匹配 → 无法处理，需人工发现；
3. 自动全局偏移容易误判，建议手动估算一次。

### 3.5 备选：WhisperX / stable-ts

- WhisperX：`word_timestamps` 走 wav2vec2 强制对齐；纯 CPU 实测 17.66 s 中文音频约 35 s（2× 慢于实时），离线可接受。中文要处理「字间插空格」后处理。
- stable-ts：有 `align(audio, reference_text, language='zh')`，可以「已知歌词 + 音频」直接对齐，不必先转写成功——这点比 WhisperX 贴合。注意 large-v3-turbo 有时对齐反而不如 base。
- 二者都不为歌声设计，唱腔重时退化；中文「字级」是 CTC 字符位置的间接推断。

---

## 4. 与 HMP 的集成方案

### 4.1 流水线定位：离线预处理，不动播放热路径

```text
【离线，扫描/富化阶段一次性】
音频 →（可选 Demucs 分离人声）→ 对齐模型（MFA / HubertFA）
     → 字级时间戳 → 写回 LyricLineData.charTimings（或独立列/文件）

【在线，播放时】
PlayerScreenViewModel.lyricsPart → LrcParser.parse → 读现成 charTimings
     → KaraokeLyricText 逐字 clipRect 涂色（渲染层零改动）
```

**这是本方向最大的架构优势**：实时路径只剩「读时间戳 + 比较」，与用哪个对齐器完全解耦。

### 4.2 存储与数据模型

- 现有 `musicExtra.lyrics` 存歌词文本。对齐后的字级时间有几种落地方式：
  1. **增强 LRC 内联**：写回 `[mm:ss.xx]字<mm:ss.xx>字<...>`，复用 `LrcParser.parseTimedContent()`（L120-167）——改动最小，但方言不统一；
  2. **独立 JSON**（推荐）：`[{ch, start_ms, end_ms}]`，按 musicId 存独立文件或新列——格式自控、更稳；
  3. 扩 `MusicExtra` 加列 → 需 Room 迁移（按 `AGENTS.md §七`：补迁移 + 重导 schema json + 同步测试版本常量，三端 `ALL_MIGRATIONS` 统一）。
- 倾向 1 或 2，**不动 Room schema**，降低改动面。

### 4.3 可直接复用的现有代码

| 资产 | 位置 | 用途 |
|---|---|---|
| `charTimings` 数据结构 | `LrcParser.kt:5-13` | 直接承接对齐结果 |
| 增强 LRC 解析 | `LrcParser.kt:120-228` | 若选内联格式，解析现成 |
| `KaraokePositionInterpolator` | `KaraokeTiming.kt:246-271` | 逐帧位置外推，已用 |
| `KaraokeLyricText` | `.../pages/KaraokeLyricText.kt:96-125` | 逐字渲染，零改动 |
| `lyricsPart` 流水线 | `PlayerScreenViewModel.kt:120-145` | 接入点：把 `resolve()` 换数据源 |
| `CharFocus` / `findKaraokeCharFocus` | `KaraokeTiming.kt:20-23,180-206` | **死代码**，若要做「焦点字放大」可直接启用（但文档与代码冲突，需先定口径） |

### 4.4 现状冲突需先裁决

`docs/7_7/lyrics-visual-optimization.md` 描述的「焦点字符放大 / 光晕呼吸」与 `KaraokeLyricText.kt:31-34` 的「只涂色不放大」冲突。若本立项要顺带做「焦点字效果」，须先明确以哪份为准（按项目规则应以代码为准，改文档而非改代码去迁就旧文档）。

---

## 5. 风险与未决

| 项 | 说明 | 处置 |
|---|---|---|
| **唱歌退化（最大风险）** | MFA/WhisperX/stable-ts 训练于朗读语音，拖腔/颤音/混响/伴奏下对齐失准 | 先 Demucs 分离人声；优先评估歌声专用 HubertFA；用小批量实测再定 |
| **歌词错字连锁** | 错一个字 → 从错处往后全错，产物无明显异常 | 对齐后做行级 CER + 覆盖率门禁；低于阈值拒绝写入并保留估算兜底 |
| **版本不匹配** | LRC 与音频不是同一版本 → 无法对齐 | 检测 + 提示，不静默覆盖 |
| **全局偏移** | 自动估算偏移易误判 | 提供手动 `--offset` 校正入口（karakara 做法） |
| **歌词版权** | 逐字时间戳是歌词的衍生数据 | 不商用自用场景风险低；若未来分发需留意 |
| **侧车 LRC 缺失** | 真实字级时间也可来自同名 `.lrc` 文件，但项目未实现（I1） | 可作为并行的低成本来源，与对齐方案互补 |
| **许可证边界** | 个别歌声权重 CC-BY-NC-SA | 不商用可用；若改商用需换 Apache/MIT 权重 |
| **死代码口径** | 焦点字效果文档与代码冲突 | 立项时先裁决，避免按过期文档施工 |

---

## 6. 建议的下一步（非排期）

1. **素材准备**：抽 10–20 首真实曲库（含拖腔、叠词、中英夹杂、纯音乐），准备行级歌词。
2. **小规模对照**：同一批歌分别跑 MFA + Mandarin 与 HubertFA，手工比对 3–5 行的时间误差，记录跳过率与 CER。
3. **人声分离验证**：确认 Demucs 分离后对齐质量提升是否值得其离线成本（M4 CPU 约 22 s/3min 歌）。
4. **格式打通**：把对齐结果写成增强 LRC 或 JSON，喂进 `LrcParser` → `KaraokeLyricText`，确认渲染层零改动。
5. 上述通过后评估立项：定主用对齐器、设计预处理 Worker、定门禁阈值。

若两条线在真实曲库上精度都不可用，则本方向需重评（备选：只做侧车 LRC 查找 I1 + 优化估算算法，不引入模型）。

---

## 7. 参考来源（调研时点 2026-12-14）

- MFA：GitHub `MontrealCorpusTools/Montreal-Forced-Aligner`（代码 MIT）；Mandarin 声学模型与词典 CC BY 4.0（`mfa-models.readthedocs.io`）；完整组件 zip 812,556,132 B / 解压 2,805,971,894 B
- HubertFA：`wolfgitpr/HubertFA`（Apache-2.0，歌声专用，默认模型 13 MB，mel-ONNX 推荐）；SingAlign `pymaster/SingAlign`（hfa-mandarin-fullweak-v1.ckpt 54.2 MB）
- WhisperX：BSD-2，中文对齐权重 `jonatasgrosman/wav2vec2-large-xlsr-53-chinese-zh-cn`（Apache-2.0）；MMS_FA 兜底 CC-BY-NC 4.0
- stable-ts：MIT，`align()` 支持已知歌词对齐；faster-whisper `word_timestamps` 20 ms 网格、长音频累积漂移可超 ±50 ms
- wav2vec2 中文 GGUF：`cstr/wav2vec2-large-xlsr-53-chinese-zh-cn-GGUF`（Apache-2.0，Q4_K ~225 MB / Q8 ~370 MB）
- **karakara**：`NingmengLemon/karakara`（行级 LRC → 词级 LRC 的完整流水线，Demucs + HubertFA，含 offset 与 GUI）——最贴近本需求的参考实现
- 本地代码：`domain/lyrics/LrcParser.kt`、`domain/lyrics/KaraokeTiming.kt`、`ui/player/pages/KaraokeLyricText.kt`、`viewmodel/PlayerScreenViewModel.kt`、`docs/7_7/lyrics-visual-optimization.md`
