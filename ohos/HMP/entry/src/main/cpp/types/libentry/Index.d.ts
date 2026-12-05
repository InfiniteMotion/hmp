export const hello: () => string;

/**
 * Phase 2 数据层自测 —— 在 ohos 上端到端跑 Room 的关键语义：
 * 建库（18 表）/ autoGenerate 主键回填 / 类型映射 / trigger-based Flow invalidation。
 *
 * @param dir 应用沙箱内可写目录（传 `context.filesDir`）
 * @returns 过程日志；成功以 `ALL-OK` 结尾，失败以 `FAIL[...]` 结尾
 */
export const dbSelfTest: (dir: string) => string;
