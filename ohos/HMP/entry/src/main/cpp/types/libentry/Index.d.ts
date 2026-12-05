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
 * Phase 2 DI 入口：记录沙箱目录 → Koin 装配（幂等）→ DataStore 读写回环 →
 * AppDatabase + 三仓库解析冒烟。
 *
 * @param filesDir 应用沙箱 files 目录（传 `context.filesDir`）
 * @returns 成功返回 `DI OK: ...`，失败返回 `hmpStart failed: ...`
 */
export const hmpStart: (filesDir: string) => string;

/**
 * Phase 2 DAO 业务级自测：18 个 DAO 覆盖（歌单/曲目/设置/审计等），
 * 独立 `dao_selftest.db`，不污染应用库。
 *
 * @param filesDir 应用沙箱 files 目录（传 `context.filesDir`）
 * @returns 过程日志；成功以 `ALL-OK` 结尾，失败以 `FAIL[...]` 结尾
 */
export const daoSelfTest: (filesDir: string) => string;
