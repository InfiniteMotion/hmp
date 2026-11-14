package com.hmp.domain.agent.tool

import com.hmp.domain.agent.port.PlaybackCommand
import com.hmp.domain.agent.port.ToolPermissionLevel
import com.hmp.domain.agent.tool.spec.AgentTool
import com.hmp.domain.agent.tool.spec.LongParam
import com.hmp.domain.agent.tool.spec.ToolArgs
import com.hmp.domain.agent.tool.spec.ToolNames
import com.hmp.domain.agent.tool.spec.ToolParam
import com.hmp.domain.agent.tool.spec.ToolResult

// ---------------- playback_enqueue (write/confirm) ----------------
// 追加曲目到当前播放队列尾部（不切换当前播放对象，区别于 playback_play_at）。

class PlaybackEnqueueTool(
    deps: ToolDependencies,
) : AgentTool {
    private val port = deps.playbackCommandPort

    override val name = ToolNames.PLAYBACK_ENQUEUE
    override val description = "追加曲目到当前播放队列尾部（不切换当前播放对象）\n写操作，修改播放队列\n与 playback_play_at 区别：play_at 替换当前播放指针，本工具只追加"
    override val permissionLevel = ToolPermissionLevel.CONFIRM
    override val params = listOf(
        LongParam(name = "music_id", description = "要追加到队列尾部的歌曲ID", min = 1),
    )

    override suspend fun run(args: ToolArgs): ToolResult {
        val musicId = args.requireLong("music_id")
        val (ok, text) = port.execute(PlaybackCommand.ADD_TO_QUEUE(musicId))
        return if (ok) {
            ToolResult.success("已把曲目 $musicId 追加到播放队列尾部")
        } else {
            ToolResult.failure("追加入队失败：$text")
        }
    }
}

// ---------------- agent_budget (read/silent) ----------------
// 返回当前云端配额快照（模式 / 总用量 / 四桶用量与上限）。

class AgentBudgetTool(
    deps: ToolDependencies,
) : AgentTool {
    private val quotaSnapshot = deps.quotaSnapshotProvider

    override val name = ToolNames.AGENT_BUDGET
    override val description = "返回当前 Agent 配额快照（模式 / 总用量 / 四桶用量与上限）\n只读，极低成本\n用户询问剩余额度或为何不能继续时使用"
    override val permissionLevel = ToolPermissionLevel.SILENT
    override val params = emptyList<ToolParam>()

    override suspend fun run(args: ToolArgs): ToolResult {
        val snap = quotaSnapshot() ?: return ToolResult.failure("配额快照未接线，无法回答额度问题")
        fun line(label: String, used: Long, cap: Long): String {
            val capText = if (cap <= 0L) "不限" else cap.toString()
            val leftText = if (cap <= 0L) "" else "，剩余 ${(cap - used).coerceAtLeast(0L)}"
            return "  $label：已用 $used / 上限 $capText$leftText"
        }
        val buckets = snap.buckets().joinToString("\n") { bucket ->
            line(
                label = bucket.bucketId,
                used = snap.bucketUsed[bucket] ?: 0L,
                cap = snap.bucketCaps[bucket] ?: 0L,
            )
        }
        val body = buildString {
            append("Agent 配额（${snap.mode.name}）：\n")
            append(line("总用量", snap.totalUsed, snap.totalCap))
            if (buckets.isNotBlank()) append("\n").append("分桶：\n").append(buckets)
            if (snap.mode == com.hmp.domain.setting.model.AiAccessMode.CUSTOM) {
                append("\n说明：自定义模式下上限仅在你启用每日限额时生效。")
            }
        }
        return ToolResult.success(body)
    }

    private fun com.hmp.domain.agent.quota.QuotaSnapshot.buckets() = com.hmp.domain.agent.quota.QuotaBucket.entries.filter { it in bucketCaps || it in bucketUsed }
}
