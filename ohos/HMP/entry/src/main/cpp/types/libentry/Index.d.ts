export const hello: () => string;

/**
 * Phase 2 数据层自测 —— 在 ohos 上端到端跑 Room 的关键语义：
 * 建库（18 表）/ autoGenerate 主键回填 / 类型映射 / trigger-based Flow invalidation。
 *
 * @param dir 应用沙箱内可写目录（传 `context.filesDir`）
 * @returns 过程日志；成功以 `ALL-OK` 结尾，失败以 `FAIL[...]` 结尾
 */
export const dbSelfTest: (dir: string) => string;

/**
 * Phase 2 DI 入口 + Phase 3 平台上下文注入：记录沙箱目录 → 注入时区/语言
 * （`OhosPlatformContext`，含 `setenv("TZ")`）→ Koin 装配（幂等）→
 * DataStore 读写回环 → AppDatabase + 三仓库解析冒烟。
 *
 * @param filesDir 应用沙箱 files 目录（传 `context.filesDir`）
 * @param tzId IANA 时区 ID（传 `i18n.getTimeZone().getID()`，如 `Asia/Shanghai`）
 * @param lang 系统语言 tag（传 `i18n.getSystemLanguage()`，如 `zh-CN`）
 * @returns 成功返回 `DI OK: ...`，失败返回 `hmpStart failed: ...`
 */
export const hmpStart: (filesDir: string, tzId: string, lang: string) => string;

/**
 * Phase 2 DAO 业务级自测：18 个 DAO 覆盖（歌单/曲目/设置/审计等），
 * 独立 `dao_selftest.db`，不污染应用库。
 *
 * @param filesDir 应用沙箱 files 目录（传 `context.filesDir`）
 * @returns 过程日志；成功以 `ALL-OK` 结尾，失败以 `FAIL[...]` 结尾
 */
export const daoSelfTest: (filesDir: string) => string;

/**
 * Phase 3 P3-0 时区探针：app 进程视角验证 tzdata 候选路径可读性、musl
 * `localtime_r` 与 bundled SQLite `localtime` 的一致性（D5-01 HourBucketParity）。
 *
 * @returns 探针日志；成功以 `TZ-PROBE-OK` 结尾，失败以 `TZ-PROBE-FAIL` / `FAIL[...]` 结尾
 */
export const probeTimezone: () => string;

/**
 * Phase 3 P3-0 cinterop 尖刺 —— HUKS + hilog 探针：预编译平台 klib 直连
 * （UniversalKeystoreKit / PerformanceAnalysisKit.HiLog），覆盖 hilog 直打、
 * HUKS AES-256-GCM 生成/存在/加解密回环/删除全生命周期。
 *
 * @returns 探针日志；成功以 `HUKS-PROBE-OK` 结尾，失败以 `FAIL[...]` 结尾
 */
export const probeHuks: () => string;

/**
 * Phase 3 P3-2 平台层自测：DateFormats 十函数时区锚点（UTC+8 常规位 +
 * America/New_York DST 冬夏对；绝对期望值 + 与 SQL `strftime('localtime')`
 * 逐值比对，D5-01 HourBucketParity 判据）+ WallClock + detectSystemLang。
 * 依赖 hmpStart 已注入 tzId / lang。
 *
 * @returns 过程日志；成功以 `PLATFORM-SELFTEST-OK` 结尾，失败以
 * `PLATFORM-SELFTEST-FAIL: ...` / `FAIL[...]` 结尾
 */
export const platformSelfTest: () => string;

/**
 * Phase 3 P3-4 扫描自测：native 侧合成 8+2 个音频样本落盘 `p3-samples/`
 * （mp3/m4a/flac/ogg/opus/wav/aac/wma + 5 秒下限与白名单反例），
 * 走真实链路（POSIX 扫描 → tag-parser → 封面落盘 → Room 三表 upsert），
 * 再逐字段硬核对。依赖 hmpStart 已跑。
 *
 * @returns 过程日志；成功以 `SCAN-SELFTEST-OK` 结尾，失败以
 * `SCAN-SELFTEST-FAIL: ...` 结尾
 */
export const scanSelfTest: () => string;

/**
 * Phase 3 P3-5 曲库扫描入口：picker 拷进沙箱后调用，走与三端同源的
 * `MusicRepository.loadMusicFromDevice()`（扫描 → 标签解析 → 封面落盘 → 三表 upsert）。
 * 统计为扫描前后库内曲目数差值（新增数）；发现数由 ArkTS 侧 picker 选中数给出。
 * 依赖 hmpStart 已跑。
 *
 * @returns 成功以 `SCAN-OK` 开头（`library=N added=M (before=X)`），失败以 `SCAN-FAIL` 开头
 */
export const hmpScanLibrary: () => string;

/**
 * Phase 5 demo：创建 Compose 控制器（ArkUIViewController），交给
 * `@cpf-kmp-cmp/compose` 的 `Compose({ controller, libraryName: "entry" })` 挂载。
 * Skia 渲染由该 ohpm 包内的 libskikobridge.so 提供。
 */
export const hmpComposeDemo: () => Object;

/** P5-1：AVPlayer 最小自测。传入沙箱内的曲目路径，返回 PLAYBACK-SELFTEST-OK/FAIL。 */
export const hmpPlaybackSelfTest: (path: string) => string;

/** P5-2：PlaybackController 引擎自测，返回 CTRL-SELFTEST-OK/FAIL。 */
export const hmpPlaybackControllerSelfTest: () => string;

/**
 * P5 收口：AVSession 通知栏命令回调自测。
 * 直接触发注册给 C API 的 staticCFunction 指针（pause/play/seek/next/prev），
 * 返回 AVS-SELFTEST-OK/FAIL。⚠ 会真的开始播放，不在启动时自动跑。
 */
export const hmpAvSessionSelfTest: () => string;

/**
 * Phase 5 补齐验收：平台层接口是否真的连上。
 * 验 OhosPlaybackDeps 注入 + 请求桥协议闭环 + 收藏真落库 + 定时关闭。
 * 返回 BRIDGE-SELFTEST-OK/FAIL。⚠ 会改曲库收藏状态，不在启动时自动跑。
 */
export const hmpPlatformBridgeSelfTest: () => string;

/**
 * 通用请求桥：拾取一笔待处理的平台请求（分享 / 选图 / 备份文件 / 封面选图 / 导入音乐）。
 * 返回 `TYPE|TOKEN|field1<SOH>field2...`；无请求或上一笔未回填时返回空串。
 */
export const hmpTakeRequest: () => string;

/**
 * 通用请求桥：回填结果。token 必须匹配当前在途请求，否则丢弃。
 * payload 用 SOH（\u0001）分隔多值；取消 / 无结果传空串。
 */
export const hmpPostRequest: (token: string, payload: string) => string;

/**
 * 导入进度上报（不结束在途请求，可多次调用）：拷贝阶段就让 UI 看到「12/50」。
 */
export const hmpPostImportProgress: (token: string, done: number, total: number) => string;

/**
 * 导入终态回填（统计 + 已落盘路径 + 失败原因），并结束在途请求。
 * paths / errors 均用 SOH（\u0001）分隔；失败原因不能静默。
 */
export const hmpPostImportResult: (
  token: string,
  selected: number,
  copied: number,
  skipped: number,
  failed: number,
  paths: string,
  errors: string
) => string;