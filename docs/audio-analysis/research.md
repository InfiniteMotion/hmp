# 端侧音频理解（Audio Analysis）技术调研报告

> 状态：**调研报告，未立项**。2026-12-14 首版；同日按「项目不商用」前提修订选型结论。
> 定位：回答「能否用开源模型在设备端直接分析音乐音频、完全离线地产出标签与特征」。
> **前提**：本项目**不商用**（个人项目，MIT），无商业发行、无托管服务。这直接改变许可证判断——见 §0 / §3.4。
> 本报告不是施工计划，不含排期与验收判据；立项后另开 `plan.md`。
> 文档与代码冲突时**以代码为准**；报告里的行号是书写当天坐标，动手前按符号名 grep。

---

## 0. 结论先行

**方向成立，且比「端侧跑文本大模型」更贴合本项目。**

- 任务归属：本需求是**音乐信息检索（MIR）/ 音频分类**，不是「音频大模型问答」。判断顺序是「许可证 → 端侧格式 → 精度」——但**项目不商用**这一前提把许可证这一关基本打开了，精度重新成为首要判据。
- 模型不必自训：现成开源权重够用。
- **不商用改变了首选**：Essentia 系（Discogs-EffNet / MAEST / mood）的 `CC BY-NC-SA 4.0` + 库 `AGPLv3` 只在**商业发行/托管服务**时才构成障碍；本项目个人自用、MIT、不分发商业产品，这些许可证**可用**。而 Essentia 恰是精度天花板与唯一「一站式」全覆盖（400 种 Discogs 风格 + 情绪 + 乐器 + BPM + 响度）方案 → **升为首选**。
- CLAP（Apache-2.0，≈120 MB，零样本）降为**备选/对照**：许可证最干净、标签体系完全自控，但精度不如专门在 Discogs 上训练的 Essentia；保留用于 A/B 对照与未来若改变商用意图时的退路。
- BPM / 能量 / 调性仍建议 **DSP 自己实现**：更省电、更准、无依赖——即便不再受 AGPL 约束，DSP 在这三项上依然优于模型。

**推荐组合（不商用 + 全离线）**：Essentia Discogs-EffNet 做风格/情绪/乐器标签与 embedding（精度优先），YAMNet（3.9 MB）兜底，DSP 做 BPM/能量/调性；**CLAP 作为对照基线**，两者用真实曲库 A/B 后再定主用谁。

---

## 1. 背景与动机

### 1.1 现状：标签靠云端 LLM 「猜」

项目现有富化链路 `EnrichSubAgent`（`shared/.../domain/agent/runtime/sub/enrich/EnrichSubAgent.kt`）把**歌曲元数据**（标题、艺术家等）交给云端 OpenAI 兼容 LLM，产出文案与标签。落地到数据模型 `MusicLabel(musicId, type: LabelCategory, label: LabelName)`（`domain/music/MusicModels.kt:84`）：

- `LabelCategory` 五类：`GENRE / MOOD / SCENARIO / LANGUAGE / ERA`（`domain/enum/LabelCategory.kt`）；
- `LabelName` 约 60 个枚举值，曲风 16 / 情绪 12 / 场景 12 / 语言若干（`domain/enum/LabelName.kt`）。

问题：**模型从没听过音频**。一首纯音乐被叫「Rock」可能只是因为标题里带 rock；曲风、情绪、BPM 的判断完全依赖元数据的质量，元数据缺失或错误时无从校正。

### 1.2 目标

在设备端直接读音频内容，产出：

1. **标签**（可映射到现有 `LabelCategory` / `LabelName`）：曲风、情绪、场景、乐器；
2. **数值特征**：BPM、能量/响度、调性（现有数据模型没有这些字段，需扩表）；
3. **embedding**：用于曲库相似度检索与推荐。

全部离线，无网络、无账号。

### 1.3 为什么不是端侧文本模型

此前调研过端侧文本推理（Qwen3 系列跑富化/问候）。对比：

| 维度 | 端侧文本模型 | 端侧音频模型（本报告） |
|---|---|---|
| 输入 | 元数据文本 | 音频波形/频谱 |
| 主力模型大小 | Qwen3-4B Q4 ≈ 2.5 GB | CLAP 音频编码器 ≈ 120 MB |
| 设备门槛 | 4B 要 6–8 GB 内存 | 手机 CPU 可跑 |
| 信息源 | 间接（猜） | 直接（听） |
| 与现有链路关系 | 替换云端 LLM 的传输层 | 新增一条并行的分析管线 |

音频方向**轻一个数量级**、信息更直接，且不需要替换 `LlmTransport` 那套 Agent 基础设施。

---

## 2. 关键认知：两类「能听音频」的模型，别选错

| 类别 | 代表 | 能做什么 | 对本需求 |
|---|---|---|---|
| **音频语言模型 / 语音模型** | Qwen2-Audio 7B、Whisper、SenseVoice、Icefall | 语音转写、音频问答、说话人识别 | ❌ 不适合音乐打标签 |
| **MIR / 音频分类模型** | CLAP、Essentia、PANNs、YAMNet、AST | 音频 → 固定标签 / embedding / 数值特征 | ✅ 主力 |

- **Qwen2-Audio 7B**：真·AudioLM，能分析 speech/sound/music，但 FP16 ≈ 16.8 GB、Q4 ≈ 4.2 GB，自回归生成一首歌要数十秒到数分钟。Apache-2.0 可商用，但**手机端不可行**；打 5–10 个固定标签属于杀鸡用牛刀。最多在桌面端做「一次性批量生成曲库描述再结构化抽取」，不进移动端。
- **Whisper（MIT）/ SenseVoice（Apache-2.0, ~68 MB）/ Icefall Zipformer（Apache-2.0）**：都是 **ASR**，只输出文字，不输出流派/情绪/BPM。**只有当曲库含播客/有声书时才需要**，与音乐打标签无关。SenseVoice 的「音频事件检测」也只是笑声/掌声/音乐这种粗粒度。

**结论：本项目排除第一类，专注第二类。**

---

## 3. 候选模型逐项评估

### 3.1 汇总表

量化大小以 Q4/int8 为主，实际因转换工具、imatrix、嵌入层处理有 5%–15% 差异；运行内存还要加 KV cache / runtime 开销。

| 模型 | 能力 | 大小 | 许可证 | 端侧格式 / 运行时 | 手机 CPU |
|---|---|---|---|---|---|
| **LAION CLAP `larger_clap_music`** | **零样本标签 + 音频 embedding** | 音频端 ONNX ≈ **116 MB**；GGUF q4_k_m **129 MB** / q8 208 MB | **Apache-2.0** ✅ | ONNX Runtime Mobile / clap.cpp | ✅✅ |
| **YAMNet** | AudioSet 521 类粗标签 | **3.9 MB** TFLite | Apache-2.0 ✅ | LiteRT / MediaPipe Tasks Audio | ✅✅ |
| **PANNs MobileNetV2** | AudioSet 527 类 | **20.7 MB** ONNX | 代码 MIT + 权重 CC BY 4.0 ✅ | ONNX Runtime | ✅✅ |
| PANNs CNN14 | 527 类 + embedding | 327 MB ONNX | 同上 | ONNX | ⚠️ 10 秒级 |
| AST | AudioSet 527 类，mAP 0.485 | 693 MB | BSD-3 ✅ | ONNX（无官方 TFLite） | ⚠️ 偏重 |
| **Essentia Discogs-EffNet**（首选） | **400 种 Discogs 风格** + 情绪/乐器 embedding | 18 MB ONNX | CC BY-NC-SA 4.0 + 库 AGPLv3（**不商用可用** ✅；商业发行需授权） | ONNX / C++ | ✅ |
| Essentia MAEST | 风格标签（30s 版最优） | 86M 参数 / ~688 MB | 同上（不商用可用 ✅） | ONNX | ⚠️ |
| openL3 | 仅 embedding | 512/6144 维 | MIT + CC BY 4.0 ✅ | TF → 需自转 ONNX | ⚠️ 生态旧 |
| MusicGen / AudioCraft | 音乐**生成** | 300M–3.3B | **CC-BY-NC 4.0** ❌ | 无移动端路径 | ❌ 且无关 |

### 3.2 首选：Essentia Discogs-EffNet（不商用前提）

**为什么升为首选**：

- **精度天花板 + 一站式**：在**专门的 Discogs 风格标注数据**上训练，400 种 Discogs styles，比零样本的 CLAP 对「Bossa Nova / City Pop / 具体子风格」这类细粒度判断准得多。同一套库还覆盖情绪（happy/sad/relaxed/aggressive/arousal-valence 回归）、乐器、BPM、响度——唯一一个库全覆盖。
- **模型小**：`discogs-effnet-bsdynamic-1.onnx` 约 18 MB，输出 1280 维 embedding（每 128 帧一个 patch），手机 CPU 可跑。
- **许可证障碍已解除**：库 AGPLv3 + 权重 CC BY-NC-SA 4.0，官方明确「AGPLv3 for non-commercial applications」，MTG 权重「available under proprietary license upon request」——即**非商用可直接使用**，只有商业发行才需谈授权。本项目个人自用、MIT、不分发商业产品、不提供托管服务 → 不触发授权需求。
- **embedding 同样两用**：风格分类 + 曲库相似度检索/推荐。

**落地形态（参考开源播放器 crate-digger 的成熟做法）**：

```text
权重不随包分发：用户在设置页自行下载 discogs-effnet-bsdynamic-1.onnx
下载后校验 SHA-256（a280825b334797cf677939db8cd5762c0392aedd0ca6415dbc1cd083f045e43c，18,027,718 B）
Worker 每次加载前再校验一次
运行期：音频 → 1280 维 embedding → Discogs 风格/情绪/乐器分类头 → MusicLabel
```

风格/情绪/乐器分类头需要配套的标签模型（Essentia 提供 `discogs-effnet-bsdynamic-1` + 各类 SVM/MLP 分类头，或自行用 embedding 做近邻）。标签文本用 Discogs 的 400 个 style 名称——**名称是元数据，不受权重许可约束**。

**注意**：AGPLv3 对「分发衍生作品」有开源义务。本项目本身 MIT 开源，个人自用不分发商业二进制；但若未来分发打包产物，需复核 AGPL 的传染性条款（这是「不商用」仍需留意的一点，见 §6）。

### 3.2b 备选/对照：LAION CLAP `larger_clap_music`

**保留理由**：

- **零样本分类**：给一组文本标签（"melancholic jazz" / "acoustic guitar"），算音频 embedding 与文本 embedding 余弦相似度，**无需训练**。把现有 `LabelName` 枚举映射成英文 prompt 即可对齐——标签体系完全自控。
- **许可证最干净**：Apache-2.0，即使未来改变商用意图也无需换模型。
- **体积小**：只打包音频编码器（ONNX ≈ 116 MB / GGUF q4 129 MB）；文本编码器仅在构建期预计算标签向量。
- **退路价值**：若 Essentia 的 AGPL 传染性在项目里造成麻烦，CLAP 是零授权摩擦的替代。

**部署要点**：

```text
构建期：LabelName 枚举 → 英文 prompt → CLAP 文本编码器 → 标签向量常量表（打进 App）
运行期：音频 → CLAP 音频编码器 → 音频向量 → 与常量表余弦相似度 → Top-K 标签
```

**选型前必须做的校验**：公开资料指出 `laion/larger_clap_music` 的权重与 LAION 原始 checkpoint 存在不一致（据称只有 20/555 张量吻合、投影头 bias 为 0），社区给出修正版 `openmirlab/larger_clap_music`。落地前必须与原始 checkpoint（`lukewys/laion_clap` 的 `music_audioset_epoch_15_esc_90.14.pt`）做一次 A/B 数值校验。**这也是把它放在对照位、而非首发位的理由之一——权重来源本身需要先厘清。**

### 3.3 补充：YAMNet（轻量兜底）

- 3.9 MB、毫秒级、Apache-2.0、MediaPipe AudioClassifier 官方支持 Android/iOS。
- 521 类 AudioSet，含乐器、人声、环境音。类别粗，**适合做「人声/器乐/原声/电子/现场」这类廉价补充信号**，或作为低置信度兜底。
- 不能识别「Bossa Nova / City Pop」这种细风格——那是 Essentia/CLAP 的活。

### 3.4 排除项与理由

- **AST**：许可证好（BSD-3）、精度高，但 693 MB + CPU 比 GPU 慢 5–10 倍，多标签大曲库场景性价比低于 Essentia/CLAP + YAMNet 组合。
- **MusicGen/AudioCraft**：生成模型，与打标签无关；权重 CC-BY-NC 4.0（不商用虽可用，但与需求无关，排除）。
- **openL3**：只有 embedding 无分类头，2026 年生态已落后。
- **音频语言模型全家**（Qwen2-Audio 等）：见 §2，模型重量级、自回归慢，打固定标签是杀鸡用牛刀。

**关于许可证前提的变化**：初版报告假设「需要可商用」，把 Essentia 系排除；按项目「不商用」前提修订后，Essentia 的 AGPLv3 + CC BY-NC-SA 4.0 **在非商用场景可用**，故升为首选。唯一残留风险是 AGPL 的分发传染性（§6），个人自用不触发，但未来若分发打包产物需复核。

---

## 4. BPM / 能量 / 调性：用 DSP，不用模型

这三项是**确定性信号处理**任务，深度学习既费电又未必更准：

| 特征 | 实现 | 说明 |
|---|---|---|
| BPM | autocorrelation 或 comb filter；可选 TempoCNN 小模型交叉校验（差异 >2% 取置信度高者） | 纯 DSP 无需模型 |
| 能量 / 响度 | 短时 RMS + **EBU R128 LUFS**（更贴近人耳）；频谱质心/rolloff 做「亮度」；低频 20–120 Hz 占比判断 drop/breakdown | 无许可证风险 |
| 调性 | chroma + Krumhansl-Schmuckler 算法 | 无许可证风险 |

参考实现可用 Rust 的 `oximedia-mir`（Apache-2.0，含 tempo/beat/key/chord/melody/structure）；或在 commonMain 用 Kotlin 自己实现（本项目已有大量 KMP 纯算法先例，如 `tag-parser`、拼音排序键下沉）。

即使 Essentia 已可用（不商用），**BPM/能量/调性仍推荐 DSP 自实现**：这三项用 Essentia 的模型（TempoCNN 等）会把它 AGPL 分发义务一起带进来，而 DSP 实现零依赖、更省电、精度相当。把 Essentia 的使用范围收窄到「风格/情绪/乐器分类」这一处，能把许可证面压到最小。

**数据模型缺口**：现有 `MusicExtra`（`domain/music/MusicModels.kt:29`）没有 BPM / 能量 / 调性字段。若落地需扩列 + Room 迁移（按 `AGENTS.md §七`：改 schema 必须同时补迁移 + 重导 schema json + 同步测试版本常量，三端 `ALL_MIGRATIONS` 统一）。

---

## 5. 与 HMP 现有架构的集成点

### 5.1 这是一条独立管线，不动 Agent / `LlmTransport`

音频分析**不经过** `LlmTransport`（`domain/agent/port/LlmTransport.kt:64`，`streamChat`），不需要替换 Agent 的 transport 实现。它是**扫描/富化阶段的新增步骤**：

```text
曲库扫描（已完成：DeviceMusicScanner → tag-parser → 封面落盘 → Room 三表 upsert）
        ↓ 新增
音频分析 Worker（后台、限并发）→ Essentia embedding（CLAP 对照）+ YAMNet 粗标签 + DSP 特征
        ↓
写入 MusicLabel（映射 LabelName）+ MusicExtra 数值列 + 本地向量索引
        ↓
推荐 / 电台 / 智能歌单 消费
```

### 5.2 解码层：基建已具备，但要注意

**没有任何音频模型自带 MP3/FLAC/AAC 解码器**，都由 App 先解码成 PCM。项目现状：

- Desktop：`FFmpegAudioEngine`（`desktop/core-player/.../FFmpegAudioEngine.kt`）已有 FFmpeg 子进程 + 按平台下载/校验/打包流水线（`desktop/app/build.gradle.kts:71–251`）；
- Android：Media3 / MediaCodec 解码可用；
- iOS：AVFoundation 解码可用。

端侧分析可复用这些解码能力，把 PCM 喂给推理引擎。注意采样率要求（YAMNet 要 16 kHz mono，CLAP 通常 48 kHz），需重采样层。

### 5.3 三端运行时选型

| 端 | 推荐运行时 | 说明 |
|---|---|---|
| Android | ONNX Runtime Mobile（Kotlin API）+ MediaPipe Tasks Audio（YAMNet） | 一份 ONNX 双端跑 |
| iOS | ONNX Runtime Mobile（ObjC/Swift）或 Core ML | Core ML 走 Neural Engine 需转换成本 |
| Desktop | ONNX Runtime JVM 或 clap.cpp（JNI，项目已有 JNA/C++ 先例） | 验证阶段先在 Desktop 跑通 |

统一用 **ONNX Runtime Mobile** 作为主力后端最省事：一份 ONNX 文件三端共用，KMP 侧用 `expect/actual` 封装「音频解码 + 重采样 + log-mel 特征提取」到平台层。

**注意**：2026 年 MediaPipe LLM Inference 已进入维护模式；音频分类（AudioClassifier）仍可用。

### 5.4 标签映射

CLAP 零样本输出的文本标签需映射到现有 `LabelName`（`domain/enum/LabelName.kt`）：

- 每个 `LabelName` 配一组英文 prompt（如 `ROCK → "rock music, electric guitar, driving beat"`），取最高相似度；
- 阈值以下不落标签，避免污染曲库；
- `LANGUAGE` 类 CLAP 判断不可靠，继续靠音频语音识别或保留元数据来源；
- `ERA` 类 CLAP 基本无能为力，保留元数据。

---

## 6. 风险与未决

| 项 | 说明 | 处置 |
|---|---|---|
| **AGPL 分发传染性** | Essentia 库 AGPLv3：个人自用不触发，但**若未来分发打包产物**（尤其静态链接衍生作品）有开源义务；项目本身 MIT | 不商用自用场景可用；分发前复核 AGPL 条款，或把 Essentia 使用收窄到独立进程/动态加载降低传染风险。这是「不商用」下唯一残留的许可证关注点 |
| **CLAP 权重一致性** | `laion/larger_clap_music` 与原始 checkpoint 据测不一致，社区有修正版 | 若采用 CLAP，选型前 A/B 数值校验；这也是它屈居对照位的理由 |
| **模型分发** | Essentia 18 MB / CLAP 120 MB 模型如何进 App？用户自带 / 内置 / 首启下载 | 倾向「设置页下载 + 校验 SHA-256」，不进包体（对齐 crate-digger 做法）；同时是 MIT 项目规避 AGPL 打包传染的稳妥方式 |
| **大曲库算力** | 万级曲库全量分析耗时与电量 | 后台 Worker、限并发、增量分析（只分析新导入曲目） |
| **数据模型扩列** | BPM/能量/调性需扩 `MusicExtra` + Room 迁移 | 立项时按 `AGENTS.md §七` 走完整迁移流程 |
| **精度验证** | Essentia 的 400 Discogs 风格是英文语境；华语/中文音乐的分类表现未知；CLAP 同理 | 抽真实曲库做人工对照评测，决定 Essentia vs CLAP 谁主用 |
| **平台差异** | 三端 ONNX Runtime 版本/算子支持可能不一致 | 先 Desktop 跑通，再逐端验证 |

---

## 7. 建议的下一步（非排期）

1. **Desktop PoC（两条线并行对照）**：
   - 主线：下载 `discogs-effnet-bsdynamic-1.onnx` + SHA-256 校验，跑通「一首歌 → 1280 维 embedding → Discogs 风格/情绪分类 → LabelName 映射」，测量耗时与内存；
   - 对照：CLAP 音频编码器（先厘清权重来源）跑同一批歌，输出 Top-K 标签。
2. **DSP 原型**：commonMain 实现 BPM / LUFS / chroma 调性，用样本音频对照已知 BPM 验证。
3. **精度评测**：抽 50–100 首真实曲库（含华语），人工标注对照 Essentia 与 CLAP 输出，**A/B 决定主用谁**、确定阈值与 prompt 模板。
4. 上述通过后再评估立项：扩数据模型、三端运行时接入、Worker 调度、模型分发与校验。

若两条线在真实曲库上精度都不可用，则本报告方向需重新评估（备选：自训分类头——但那触及「自己训练」边界，需重新决策）。

---

## 8. 参考来源（调研时点 2026-12-14）

- LAION CLAP：`laion/larger_clap_music`（Apache-2.0）；GGUF 转换 `gorse-io/larger_clap_music_and_speech-GGUF`（q4_k_m 128,926,784 B）；修正版 `openmirlab/larger_clap_music`
- Essentia 模型目录与许可：`essentia.upf.edu/models.html`、`essentia.upf.edu/licensing_information.html`（库 AGPLv3「for non-commercial applications」；MTG 权重 CC BY-NC-SA 4.0，可申请商业授权——**非商用可用**）
- 非商用端侧先例：crate-digger `docs/decisions/0001-analysis-model.md`（Discogs-EffNet 首选、权重不随包分发、设置页下载 + SHA-256 校验）——与本项目「不商用 + 端侧」前提一致，是落地形态的直接参考
- ONNX 导出对照：`minhducjp/webdonhac-models`（panns_mnv2 20,714,472 B；panns_cnn14 327 MB；mn10_as 24 MB）
- YAMNet：`litert-community/MediaPipe-AudioClassifier-YAMNet`（4.1 MB，521 类，16 kHz）
- Qwen2-Audio：`QwenLM/Qwen2-Audio`（Apache-2.0，7B）；`NexaAI/Qwen2-Audio-7B-GGUF`
- PANNs：Zenodo 3987831（代码 MIT / 权重 CC BY 4.0）
- AST：`MIT/ast-finetuned-audioset-10-10-0.4593`（BSD-3，87M）
- MusicGen/AudioCraft：权重 CC-BY-NC 4.0
- Smart playlist 端侧先例：LatentJam、crate-digger（`docs/decisions/0001-analysis-model.md`，Discogs-EffNet + 用户下载权重 + checksum 校验的产品形态）
