package com.hmp.domain.agent.runtime

import com.hmp.domain.agent.port.LlmMessage
import com.hmp.domain.agent.port.LlmToolSpec

/**
 * 发送前的 prompt token 估算 + 窗口裁剪（2026-11-14，第三轮审查 P1-2）。
 *
 * 背景：`AgentContextBudget` 的守卫只服务 Enrich / Radio / Hello；Master 主对话走
 * [ReActLoop]，既没有步数上限也没有窗口守卫，工具轮次会把 prompt 一路推高。
 *
 * 本对象只做两件事：
 * 1. **估算**（与 `AgentContextBudget` 共用同一套公式，避免两处口径漂移）；
 * 2. **按完整「工具轮次」裁剪** —— assistant `tool_calls` 与其全部 `tool` 回应必须成对删除，
 *    否则端点会把孤立的 `role=tool` 判成 400。
 *
 * 裁剪对象是**本次请求的 messages 副本**，不改 Agent 的历史。
 */
internal object PromptWindowGuard {

    /** 每条消息的固定结构开销（role + 分隔符）。 */
    private const val MESSAGE_OVERHEAD_TOKENS = 4

    /**
     * 估算一次请求的 prompt 占用。
     *
     * 口径：字符数 × 0.7（中文约 1.5 字符/token；英文会高估，守卫方向安全），
     * 工具 schema 按同系数计入。**不要再对总量乘安全系数** —— 那会把正文也打折。
     */
    fun estimate(messages: List<LlmMessage>, tools: List<LlmToolSpec>?): Int {
        var total = 0.0
        messages.forEach { msg ->
            total += MESSAGE_OVERHEAD_TOKENS
            total += (msg.content?.length ?: 0) * 0.7
            msg.toolCalls?.forEach { tc -> total += tc.argumentsJson.length * 0.7 }
            if (msg.toolCallId != null) total += MESSAGE_OVERHEAD_TOKENS
        }
        tools?.forEach { spec ->
            total += spec.name.length * 0.7
            total += (spec.description?.length ?: 0) * 0.7
            total += (spec.parameters?.toString()?.length ?: 0) * 0.7
        }
        return total.toInt()
    }

    /**
     * 从最旧的完整轮次开始裁剪，直到估算落入 [budgetTokens] 或只剩「system + 最后一轮」。
     *
     * @return 实际删除的消息条数（0 表示未裁剪）
     */
    fun trimToBudget(
        messages: MutableList<LlmMessage>,
        tools: List<LlmToolSpec>?,
        budgetTokens: Int,
    ): Int {
        if (messages.size <= 2 || estimate(messages, tools) <= budgetTokens) return 0
        var removed = 0
        while (messages.size > 2 && estimate(messages, tools) > budgetTokens) {
            // 永远保留最近一条 user（当前问题）及其之后的工具轮次：
            // 只裁它之前的历史，避免模型在工具循环中「忘了用户在问什么」。
            val lastUserIndex = messages.indexOfLast { it.role == "user" }
            if (lastUserIndex <= 1) break
            val unit = prefixUnitLength(messages)
            if (1 + unit > lastUserIndex) break
            repeat(unit) { messages.removeAt(1) }
            removed += unit
        }
        return removed
    }

    /**
     * 从下标 1 开始可整体删除的最短单位长度。
     *
     * - `assistant(tool_calls)`：连同紧随其后、id 命中的 `tool` 回应一起删；
     * - 孤立 `tool`（历史异常）：连续删到下一个非 tool；
     * - 其余消息：单条即单位。
     */
    private fun prefixUnitLength(messages: List<LlmMessage>): Int {
        val first = messages[1]
        if (first.role == "tool") {
            var n = 1
            while (1 + n < messages.size && messages[1 + n].role == "tool") n++
            return n
        }
        val toolCalls = first.toolCalls
        if (first.role == "assistant" && !toolCalls.isNullOrEmpty()) {
            val ids = toolCalls.map { it.id }.toSet()
            var n = 1
            while (1 + n < messages.size) {
                val next = messages[1 + n]
                if (next.role == "tool" && next.toolCallId in ids) n++ else break
            }
            return n
        }
        return 1
    }
}
