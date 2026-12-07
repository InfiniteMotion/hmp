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

/** P5 修复：拾取设置页「添加音乐文件」请求，返回 token（空串=无请求）。 */
export const hmpTakePickMusicRequest: () => string;

/** P5 修复：回填导入结果。paths 为换行分隔的沙箱路径。 */
export const hmpPickMusicFilesResult: (token: string, paths: string) => string;