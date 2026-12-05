package com.hmp.domain.agent.runtime.sub.enrich

/**
 * Enrich 提示词流程三态开关（用户可配，供调试 / 自主控制）。
 *
 * 历史行为：T5 按凭据模式隐式分流 —— FREE / PAID 走单首精简，CUSTOM 走 6 轮完整。
 * 本开关把「走哪条流程」从凭据模式里解耦出来，让用户可以强制指定，便于对比调试：
 * - [FOLLOW_ACCESS]：跟随凭据模式（默认，老行为不变）；
 * - [COMPACT]：强制单首精简（省 token）；
 * - [FULL]：强制 6 轮完整（质量优先）。
 *
 * 持久化在 enrich 的 `runtimeParams["promptMode"]`，缺失即回落 [FOLLOW_ACCESS] —— 老用户零迁移。
 * 在 runLoop 进入时读一次，运行中切换需下轮启动才生效。
 */
enum class EnrichPromptMode {
    FOLLOW_ACCESS,
    COMPACT,
    FULL,
    ;

    companion object {
        /** 与 runtimeParams 里的字符串互转；未知值回落默认，避免脏数据打到分流处。 */
        fun fromStored(value: String?): EnrichPromptMode = when (value) {
            "COMPACT" -> COMPACT
            "FULL" -> FULL
            else -> FOLLOW_ACCESS
        }
    }
}
