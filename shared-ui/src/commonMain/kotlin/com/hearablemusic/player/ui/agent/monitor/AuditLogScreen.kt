package com.hearablemusic.player.ui.agent.monitor
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.hearablemusic.player.ui.common.components.base.DefaultEmpty
import com.hearablemusic.player.ui.common.design.metrics.LayoutConstraints
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.design.typography.medium
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.LocalWindowSizeInfo
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.pages.base.SubScreen
import com.hearablemusic.player.ui.common.text.UiText
import com.hearablemusic.player.ui.common.text.asString
import com.hearablemusic.player.ui.common.text.asUiText
import com.hearablemusic.player.ui.common.util.formatEpochMillis
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.agent_audit_args_hash
import com.hearablemusic.player.ui.generated.resources.agent_audit_empty
import com.hearablemusic.player.ui.generated.resources.agent_audit_empty_detail
import com.hearablemusic.player.ui.generated.resources.agent_audit_filter_all
import com.hearablemusic.player.ui.generated.resources.agent_audit_filter_radio
import com.hearablemusic.player.ui.generated.resources.agent_audit_filter_reorder
import com.hearablemusic.player.ui.generated.resources.agent_audit_no_detail
import com.hearablemusic.player.ui.generated.resources.agent_audit_record_id
import com.hearablemusic.player.ui.generated.resources.agent_audit_task_id
import com.hearablemusic.player.ui.generated.resources.agent_audit_title
import com.hmp.data.database.AgentAuditLog
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * M6-T4：Agent 操作审计日志页面。
 * 每行一条审计记录（时间戳 + tool + outcome + reason）。
 * 支持筛选：全部 / 工具调用 / 电台操作 / 跳过重排 / LLM 生成。
 * 点击行展开详情。
 */
@Composable
fun AuditLogScreen(
    navController: NavBackStack<NavKey>,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val viewModel: AuditLogViewModel = koinViewModel()

    val uiState by viewModel.uiState.collectAsState()
    val logs = uiState.logs
    val currentFilter = uiState.filter

    SubScreen(
        onBackClick = { navController.removeLastOrNull() },
        title = stringResource(Res.string.agent_audit_title),
    ) {
        // F14-T1 自适应：竖屏/窄窗下列表限宽居中（~640dp），避免审计条目（时间/哈希/ID）行长过长；
        // 横屏改「筛选栏 + 列表」两栏 —— 筛选竖排到左rail，列表吃满剩余宽度（行内有哈希/ID，宽一点更易读）。
        // Compact maxWidth = Dp.Unspecified → 单栏不加约束，与改造前逐像素一致。
        val window = LocalWindowSizeInfo.current
        val isWide = window.isExpanded || window.isMedium
        val isLandscape = window.isLandscape
        val listMaxWidth = if (isWide) LayoutConstraints.ContentMaxWidthMedium else Dp.Unspecified
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (isLandscape) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = pBlock, vertical = pCozy),
                    horizontalArrangement = Arrangement.spacedBy(pSection),
                ) {
                    // 左：筛选 rail（竖排）
                    FilterRail(
                        currentFilter = currentFilter,
                        onFilterSelected = { viewModel.onFilterSelected(it) },
                        modifier = Modifier.width(LayoutConstraints.CoverHeightSmall).fillMaxHeight(),
                    )
                    // 右：列表吃满剩余宽度
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        if (logs.isEmpty()) {
                            DefaultEmpty(
                                message = stringResource(Res.string.agent_audit_empty),
                                detail = stringResource(Res.string.agent_audit_empty_detail),
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(pCompact)) {
                                items(logs, key = { it.id }) { log -> AuditLogRow(log) }
                                item { Spacer(Modifier.height(pBlock)) }
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .widthIn(max = listMaxWidth)
                        .fillMaxWidth()
                        .fillMaxSize()
                        .padding(horizontal = pSection, vertical = pCompact),
                ) {
                    // 筛选 Tab
                    FilterRow(
                        currentFilter = currentFilter,
                        onFilterSelected = { viewModel.onFilterSelected(it) },
                    )

                    Spacer(Modifier.height(pCompact))

                    if (logs.isEmpty()) {
                        DefaultEmpty(
                            message = stringResource(Res.string.agent_audit_empty),
                            detail = stringResource(Res.string.agent_audit_empty_detail),
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(pCompact),
                        ) {
                            items(logs, key = { it.id }) { log ->
                                AuditLogRow(log)
                            }
                            item { Spacer(Modifier.height(pBlock)) }
                        }
                    }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// 筛选 Tab
// ═══════════════════════════════════════════════════════════════

private data class FilterTab(val label: UiText, val tool: String? = null)

private val filterTabs = listOf(
    FilterTab(Res.string.agent_audit_filter_all.asUiText()),
    FilterTab(Res.string.agent_audit_filter_radio.asUiText(), "radio.start"),
    FilterTab(Res.string.agent_audit_filter_reorder.asUiText(), "radio.reorder"),
)

/** 筛选 chip 的唯一定义：选中判据与点击映射只写一份，横排 / 竖排只换容器。 */
@Composable
private fun AuditFilterChip(
    tab: FilterTab,
    currentFilter: AuditLogFilter,
    onFilterSelected: (AuditLogFilter) -> Unit,
) {
    val selected = when (currentFilter) {
        is AuditLogFilter.All -> tab.tool == null
        is AuditLogFilter.ByTool -> tab.tool == currentFilter.tool
    }
    FilterChip(
        selected = selected,
        onClick = {
            if (tab.tool == null) {
                onFilterSelected(AuditLogFilter.All)
            } else {
                onFilterSelected(AuditLogFilter.ByTool(tab.tool))
            }
        },
        label = { Text(tab.label.asString()) },
    )
}

@Composable
private fun FilterRow(
    currentFilter: AuditLogFilter,
    onFilterSelected: (AuditLogFilter) -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val scroll = rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(pCompact),
    ) {
        filterTabs.forEach { tab ->
            AuditFilterChip(tab, currentFilter, onFilterSelected)
        }
    }
}

/**
 * 横屏左侧筛选 rail：与 [FilterRow] 同一组筛选、同一选中判据，仅改为竖排。
 *
 * 内容量小（3 个筛选项），竖排到窄栏后右侧列表可吃满剩余宽度，
 * 避免审计条目在中心限宽下两侧留大片空白。
 */
@Composable
private fun FilterRail(
    currentFilter: AuditLogFilter,
    onFilterSelected: (AuditLogFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(pCompact),
    ) {
        filterTabs.forEach { tab ->
            AuditFilterChip(tab, currentFilter, onFilterSelected)
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// 空态
// ═══════════════════════════════════════════════════════════════

// ═══════════════════════════════════════════════════════════════
// 单条记录行
// ═══════════════════════════════════════════════════════════════

@Composable
private fun AuditLogRow(log: AgentAuditLog) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val typo = LocalHmpTypo.current
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(pBase))
            .clickable { expanded = !expanded },
        shape = RoundedCornerShape(pBase),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(pBase),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = log.tool,
                            style = typo.body.medium(),
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.width(pCompact))
                        OutcomeBadge(outcome = log.outcome)
                    }
                    Spacer(Modifier.height(pMicro))
                    Text(
                        text = formatTimestamp(log.createdAt),
                        style = typo.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = if (expanded) "▲" else "▼",
                    style = typo.footnote,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (expanded) {
                Spacer(Modifier.height(pCompact))
                Text(
                    text = log.reason ?: stringResource(Res.string.agent_audit_no_detail),
                    style = typo.footnote,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                log.argsHash?.let { argsHash ->
                    Spacer(Modifier.height(pMicro))
                    Text(
                        text = stringResource(Res.string.agent_audit_args_hash, argsHash),
                        style = typo.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                log.taskId?.let { taskId ->
                    Text(
                        text = stringResource(Res.string.agent_audit_task_id, taskId),
                        style = typo.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(Res.string.agent_audit_record_id, log.id),
                    style = typo.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun OutcomeBadge(outcome: String) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val typo = LocalHmpTypo.current
    val (bg, fg) = when (outcome) {
        "success", "allowed_silent", "allowed_notify" ->
            MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) to MaterialTheme.colorScheme.primary

        "failed" ->
            MaterialTheme.colorScheme.error.copy(alpha = 0.15f) to MaterialTheme.colorScheme.error

        "denied", "refused", "rejected" ->
            MaterialTheme.colorScheme.error.copy(alpha = 0.15f) to MaterialTheme.colorScheme.error

        "pending_confirm" ->
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f) to MaterialTheme.colorScheme.tertiary

        else ->
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f) to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(pMicro))
            .background(bg)
            .padding(horizontal = pMicro, vertical = pHair),
    ) {
        Text(
            text = outcome,
            style = typo.caption,
            color = fg,
        )
    }
}

private fun formatTimestamp(ts: Long): String = runCatching { formatEpochMillis(ts, "yyyy-MM-dd HH:mm:ss") }.getOrDefault("timestamp=$ts")
