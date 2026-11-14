package com.hmp.domain.agent.runtime

import com.hmp.domain.agent.port.LlmMessage
import com.hmp.domain.agent.port.LlmToolCall
import com.hmp.domain.agent.port.LlmToolSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * P1-2 判据：Master 主对话的窗口守卫必须从**完整工具轮次**开始裁剪，
 * 不能留下孤立的 `role=tool`（端点会 400），也不能裁掉 system 与最后一轮。
 */
class PromptWindowGuardTest {

    private fun system(text: String = "sys") = LlmMessage(role = "system", content = text)
    private fun user(text: String) = LlmMessage(role = "user", content = text)
    private fun assistantToolCall(id: String, payload: Int = 40) = LlmMessage(
        role = "assistant",
        content = null,
        toolCalls = listOf(LlmToolCall(id = id, name = "library_search", argumentsJson = "x".repeat(payload))),
    )
    private fun toolResult(id: String, payload: Int = 40) = LlmMessage(
        role = "tool",
        toolCallId = id,
        content = "y".repeat(payload),
    )

    private fun assertNoOrphanToolMessages(messages: List<LlmMessage>) {
        messages.forEachIndexed { index, msg ->
            if (msg.role == "tool") {
                val parent = messages[index - 1]
                assertTrue(
                    parent.role == "assistant" && parent.toolCalls?.any { it.id == msg.toolCallId } == true,
                    "第 $index 条是孤立 tool 消息，端点会拒绝",
                )
            }
        }
    }

    @Test
    fun `裁剪时成对删除 assistant tool_calls 与其全部 tool 回应`() {
        val messages = mutableListOf(
            system(),
            user("u1" + "a".repeat(200)),
            assistantToolCall("a"),
            toolResult("a"),
            assistantToolCall("b"),
            toolResult("b"),
            user("u2"),
        )
        val overBudget = PromptWindowGuard.estimate(messages, null) - 1

        val removed = PromptWindowGuard.trimToBudget(messages, null, overBudget)

        assertTrue(removed > 0, "超窗时应删除最旧的完整轮次")
        assertNoOrphanToolMessages(messages)
        assertEquals("system", messages.first().role, "system 不能被裁掉")
        assertEquals("u2", messages.last().content, "最后一轮必须保留")
    }

    @Test
    fun `只剩 system 与最后一轮时不再继续裁`() {
        val messages = mutableListOf(system(), user("only"), user("x".repeat(400)))
        val removed = PromptWindowGuard.trimToBudget(messages, null, 1)
        assertEquals(1, removed, "最多裁到最近一条 user 之前")
        assertEquals(2, messages.size)
        assertEquals("x".repeat(400), messages.last().content)
    }

    @Test
    fun `当前 user 及其后的工具轮次不能被裁掉`() {
        val messages = mutableListOf(
            system(),
            user("当前问题"),
            assistantToolCall("a", payload = 200),
            toolResult("a", payload = 400),
        )
        val removed = PromptWindowGuard.trimToBudget(messages, null, 1)

        assertEquals(0, removed, "只剩当前问题时宁可直接超窗拒绝，也不能删掉用户问题")
        assertEquals("当前问题", messages[1].content)
        assertNoOrphanToolMessages(messages)
    }

    @Test
    fun `未超窗时不动消息`() {
        val messages = mutableListOf(system(), user("hi"))
        val before = messages.toList()
        assertEquals(0, PromptWindowGuard.trimToBudget(messages, null, 10_000))
        assertEquals(before, messages)
    }

    @Test
    fun `工具 schema 计入估算且不再给正文二次打折`() {
        val messages = listOf(user("x".repeat(1_000)))
        val withoutTools = PromptWindowGuard.estimate(messages, null)
        val withTools = PromptWindowGuard.estimate(
            messages,
            listOf(LlmToolSpec(name = "tool", description = "d".repeat(100))),
        )
        assertTrue(withTools > withoutTools, "工具 schema 必须计入估算")
        // 1000 字符 ≈ 700 token；若仍对总量乘 0.7 会得到 ≈490
        assertTrue(withoutTools >= 700, "正文估算不应被二次打折，实际 $withoutTools")
    }
}
