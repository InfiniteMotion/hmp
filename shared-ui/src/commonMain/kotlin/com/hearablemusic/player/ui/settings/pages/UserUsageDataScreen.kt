package com.hearablemusic.player.ui.settings.pages
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.hearablemusic.player.ui.common.components.SectionHeader
import com.hearablemusic.player.ui.common.components.SegmentedControl
import com.hearablemusic.player.ui.common.components.SegmentedOption
import com.hearablemusic.player.ui.common.components.base.HMPCard
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.design.typography.medium
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.navigation.Routes
import com.hearablemusic.player.ui.common.pages.base.SubScreen
import com.hearablemusic.player.ui.common.text.asString
import com.hearablemusic.player.ui.common.util.HapticFeedbackHelper
import com.hearablemusic.player.ui.common.util.activityViewModel
import com.hearablemusic.player.ui.common.util.commonFormat
import com.hearablemusic.player.ui.common.util.formatEpochMillis
import com.hearablemusic.player.ui.common.util.rememberHapticFeedback
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.completed
import com.hearablemusic.player.ui.generated.resources.completion_rate
import com.hearablemusic.player.ui.generated.resources.incomplete
import com.hearablemusic.player.ui.generated.resources.loading
import com.hearablemusic.player.ui.generated.resources.skip_rate
import com.hearablemusic.player.ui.generated.resources.title_user_usage_data
import com.hearablemusic.player.ui.generated.resources.usage_agent_awareness
import com.hearablemusic.player.ui.generated.resources.usage_agent_awareness_empty
import com.hearablemusic.player.ui.generated.resources.usage_data_empty
import com.hearablemusic.player.ui.generated.resources.usage_data_load_failed
import com.hearablemusic.player.ui.generated.resources.usage_genre
import com.hearablemusic.player.ui.generated.resources.usage_listened_min
import com.hearablemusic.player.ui.generated.resources.usage_mood
import com.hearablemusic.player.ui.generated.resources.usage_peak_night
import com.hearablemusic.player.ui.generated.resources.usage_peak_normal
import com.hearablemusic.player.ui.generated.resources.usage_period
import com.hearablemusic.player.ui.generated.resources.usage_play_skip
import com.hearablemusic.player.ui.generated.resources.usage_rank
import com.hearablemusic.player.ui.generated.resources.usage_recent
import com.hearablemusic.player.ui.generated.resources.usage_scenario
import com.hearablemusic.player.ui.generated.resources.usage_taste
import com.hearablemusic.player.ui.generated.resources.usage_when
import com.hearablemusic.player.ui.player.components.MiniPlayerSafeSpacer
import com.hearablemusic.player.ui.settings.viewmodel.Dimension
import com.hearablemusic.player.ui.settings.viewmodel.PersonalityBundle
import com.hearablemusic.player.ui.settings.viewmodel.UserUsageDataViewModel
import com.hearablemusic.player.ui.settings.viewmodel.WindowedBundle
import com.hmp.domain.agent.card.NarrativeTimeRange
import com.hmp.domain.agent.card.zhName
import com.hmp.domain.music.HourlyDistributionRow
import com.hmp.domain.setting.model.LabelCountEntry
import com.hmp.domain.setting.model.RecentPlaybackEntry
import com.hmp.domain.setting.model.TopPlayedEntry
import org.jetbrains.compose.resources.stringResource

@Composable
fun UserUsageDataScreen(
    navController: NavBackStack<NavKey>,
    viewModel: UserUsageDataViewModel = activityViewModel(),
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    // 唯一状态出口：累计画像、筛选两轴与窗口数据都在这里
    val uiState by viewModel.uiState.collectAsState()
    // 画像/叙事只在真正进入本页时加载（UserScreen 共享本实例但不触发）
    LaunchedEffect(Unit) { viewModel.onScreenEnter() }
    val personality = uiState.personality
    val dimension = uiState.dimension
    val timeRange = uiState.timeRange
    val windowed = uiState.windowed

    val scrollState = rememberScrollState()
    val haptic = rememberHapticFeedback()

    SubScreen(
        onBackClick = { navController.removeLastOrNull() },
        title = stringResource(Res.string.title_user_usage_data),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(scrollState)
                .fillMaxWidth()
                .padding(pSection),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // ═══════════ 固定置顶：累计画像（永不随筛选变）═══════════
            personality?.let { bundle ->
                PersonalitySection(bundle = bundle)
                Spacer(modifier = Modifier.height(pSection))
            }
            // ═══════════ 筛选轴 ═══════════
            DimensionSelector(
                selected = dimension,
                onSelect = { viewModel.onDimensionSelected(it) },
            )
            Spacer(modifier = Modifier.height(pCompact))
            TimeRangeSwitcher(
                selected = timeRange,
                onSelect = { viewModel.onTimeRangeSelected(it) },
            )
            Spacer(modifier = Modifier.height(pSection))

            // ═══════════ 内容区（WindowedBundle 按维度分发）═══════════
            // 首帧与切维度/切时段时旧数据为空 —— 此前直接落到「暂无数据」再跳变（D5-14 补记的加载态）
            if (windowed.isLoading && windowed.analytics == null && windowed.hourlyDistribution.isEmpty() &&
                windowed.topSongs.isEmpty() && windowed.recentPlayback.isEmpty() &&
                windowed.topGenres.isEmpty() && windowed.topMoods.isEmpty() && windowed.topScenarios.isEmpty()
            ) {
                UsageDataLoading()
            } else {
                when (dimension) {
                    Dimension.OVERVIEW -> OverviewWindowContent(
                        windowed = windowed,
                        rangeLabel = timeRange.zhName(),
                    )

                    Dimension.TASTE -> TasteWindowContent(
                        windowed = windowed,
                        rangeLabel = timeRange.zhName(),
                    )

                    Dimension.HOUR -> {
                        if (windowed.hourlyDistribution.isNotEmpty()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SectionHeader(title = "时段分布（${timeRange.zhName()}）")
                                Spacer(modifier = Modifier.height(pCompact))
                                HourlyChart(rows = windowed.hourlyDistribution)
                            }
                        }
                    }

                    Dimension.RANK -> RankingWindowContent(
                        windowed = windowed,
                        items = windowed.topSongs,
                        rangeLabel = timeRange.zhName(),
                        navController = navController,
                        haptic = haptic,
                    )

                    Dimension.RECENT -> RecentWindowContent(
                        windowed = windowed,
                        items = windowed.recentPlayback,
                        rangeLabel = timeRange.zhName(),
                        navController = navController,
                        haptic = haptic,
                    )
                }
            }
            MiniPlayerSafeSpacer()
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════
// 新增组件：DimensionSelector / OverviewWindowContent / TasteWindowContent
//          / RankingWindowContent / RecentWindowContent / TopSongRow / EmptyHint
// ═════════════════════════════════════════════════════════════════════════

/** 维度 Tab 切换器（SegmentedControl 风格，5 档：概览/口味/时段/排行/最近）。 */
@Composable
private fun DimensionSelector(
    selected: Dimension,
    onSelect: (Dimension) -> Unit,
) {
    val haptic = rememberHapticFeedback()
    val options = Dimension.entries.map { dim ->
        SegmentedOption(dim.name, dim.label.asString())
    }
    SegmentedControl(
        modifier = Modifier.fillMaxWidth(),
        options = options,
        selectedOption = selected.name,
        onOptionSelected = { raw ->
            val dim = Dimension.entries.firstOrNull { it.name == raw }
            if (dim != null) {
                onSelect(dim)
                haptic.performClick()
            }
        },
    )
}

/** 概览窗口：大数字 + 完播/跳过率进度条 + 播放来源饼图（全真窗口数据）。 */
@Composable
private fun OverviewWindowContent(
    windowed: WindowedBundle,
    rangeLabel: String,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(pCozy),
    ) {
        // 统计大数字 + 完播/跳过率
        windowed.analytics?.let { a ->
            HMPCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(pCozy),
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                contentPadding = Modifier.padding(pSection),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(pCompact),
                ) {
                    Text(
                        text = stringResource(Res.string.usage_period),
                        style = typo.subtitle,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (rangeLabel.isNotBlank()) {
                        Text(
                            text = rangeLabel,
                            style = typo.caption,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(pBase))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                                .padding(horizontal = pCompact, vertical = pHair),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(pCompact))
                Text(
                    text = stringResource(Res.string.usage_listened_min, a.totalListeningMinutes),
                    style = typo.headline,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(pMicro))
                Text(
                    text = stringResource(Res.string.usage_play_skip, a.totalPlayCount, a.totalSkipCount),
                    style = typo.footnote,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(pCozy))
                Column(verticalArrangement = Arrangement.spacedBy(pCompact)) {
                    RateProgressRow(
                        label = stringResource(Res.string.completion_rate),
                        rate = a.completionRate,
                        valueLabel = commonFormat("%.0f%%", a.completionRate * 100),
                        isPositive = true,
                    )
                    RateProgressRow(
                        label = stringResource(Res.string.skip_rate),
                        rate = a.skipRate,
                        valueLabel = commonFormat("%.0f%%", a.skipRate * 100),
                        isPositive = false,
                    )
                }
                // 播放来源饼图
                if (windowed.sourceBreakdown.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(pBase))
                    HorizontalDivider(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    )
                    Spacer(modifier = Modifier.height(pBase))
                    PlaySourcePieChart(entries = windowed.sourceBreakdown.entries.toList())
                }
            }
        }

        // analytics 为 null —— 空态或失败态
        if (windowed.analytics == null) {
            WindowedEmptyHint(windowed, Dimension.OVERVIEW)
        }
    }
}

/** 口味窗口：三段 LabelStackedBarWithLegend（流派 / 情绪 / 场景）。 */
@Composable
private fun TasteWindowContent(
    windowed: WindowedBundle,
    rangeLabel: String,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    val hasAny = windowed.topGenres.isNotEmpty() ||
        windowed.topMoods.isNotEmpty() ||
        windowed.topScenarios.isNotEmpty()
    if (!hasAny) {
        WindowedEmptyHint(windowed, Dimension.TASTE)
        return
    }
    HMPCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(pCozy),
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
        contentPadding = Modifier.padding(pSection),
    ) {
        Text(
            text = stringResource(Res.string.usage_taste),
            style = typo.subtitle,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = rangeLabel,
            style = typo.caption,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(RoundedCornerShape(pBase))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                .padding(horizontal = pCompact, vertical = pHair),
        )
        Spacer(modifier = Modifier.height(pCompact))

        if (windowed.topGenres.isNotEmpty()) {
            Text(
                text = stringResource(Res.string.usage_genre),
                style = typo.footnote.medium(),
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(pMicro))
            LabelStackedBarWithLegend(entries = windowed.topGenres)
            Spacer(modifier = Modifier.height(pBase))
        }
        if (windowed.topMoods.isNotEmpty()) {
            Text(
                text = stringResource(Res.string.usage_mood),
                style = typo.footnote.medium(),
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(pMicro))
            LabelStackedBarWithLegend(entries = windowed.topMoods)
            Spacer(modifier = Modifier.height(pBase))
        }
        if (windowed.topScenarios.isNotEmpty()) {
            Text(
                text = stringResource(Res.string.usage_scenario),
                style = typo.footnote.medium(),
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(pMicro))
            LabelStackedBarWithLegend(entries = windowed.topScenarios)
        }
    }
}

/** 排行窗口：Top 歌曲列表 + 空态提示。 */
@Composable
private fun RankingWindowContent(
    windowed: WindowedBundle,
    items: List<TopPlayedEntry>,
    rangeLabel: String,
    navController: NavBackStack<NavKey>,
    haptic: HapticFeedbackHelper,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    SectionHeader(title = stringResource(Res.string.usage_rank, rangeLabel))
    Spacer(modifier = Modifier.height(pCompact))
    if (items.isEmpty()) {
        WindowedEmptyHint(windowed, Dimension.RANK)
    } else {
        HMPCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(pCozy),
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
            borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
            contentPadding = Modifier.padding(pSection),
        ) {
            items.forEachIndexed { index, entry ->
                TopSongRow(
                    rank = index + 1,
                    title = entry.title,
                    artist = entry.artist,
                    playCount = entry.playCount,
                    onClick = {
                        haptic.performClick()
                        navController.add(Routes.Library.SongDetail(entry.musicId))
                    },
                )
            }
        }
    }
}

/** 最近播放窗口：RecentPlaybackItem 列表 + 空态提示。 */
@Composable
private fun RecentWindowContent(
    windowed: WindowedBundle,
    items: List<RecentPlaybackEntry>,
    rangeLabel: String,
    navController: NavBackStack<NavKey>,
    haptic: HapticFeedbackHelper,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    SectionHeader(title = stringResource(Res.string.usage_recent, rangeLabel))
    Spacer(modifier = Modifier.height(pCompact))
    if (items.isEmpty()) {
        WindowedEmptyHint(windowed, Dimension.RECENT)
    } else {
        items.forEach { entry ->
            RecentPlaybackItem(
                title = entry.title,
                artist = entry.artist,
                playedAt = entry.playedAt,
                playDuration = entry.playDuration,
                isCompleted = entry.isCompleted,
                onClick = {
                    haptic.performClick()
                    navController.add(Routes.Library.SongDetail(entry.musicId))
                },
            )
        }
    }
}

/** Top 歌曲排行行（序号 + 歌名 + 歌手 + 播放次数）。 */
@Composable
private fun TopSongRow(
    rank: Int,
    title: String,
    artist: String,
    playCount: Int,
    onClick: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    HMPCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(pBase),
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
            alpha = if (rank in 1..3) 0.35f else 0.25f,
        ),
        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
        contentPadding = Modifier.padding(pBase),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(pCozy),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(pSection)
                    .clip(CircleShape)
                    .background(
                        if (rank <= 3) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$rank",
                    style = typo.body.medium(),
                    fontWeight = FontWeight.Bold,
                    color = if (rank <= 3) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = typo.body,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = artist,
                    style = typo.footnote,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "$playCount",
                style = typo.body.medium(),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
    Spacer(modifier = Modifier.height(pMicro))
}

/**
 * 空态 vs 失败态（D5-14）。两者此前同形：DAO 异常、迁移后缺列、Koin 解析失败
 * 都显示成「暂无使用数据」，用户与开发者都拿不到线索。
 */
@Composable
private fun WindowedEmptyHint(windowed: WindowedBundle, dimension: Dimension) {
    val text = if (windowed.failedDimension == dimension) {
        stringResource(Res.string.usage_data_load_failed)
    } else {
        stringResource(Res.string.usage_data_empty)
    }
    EmptyHint(text = text)
}

/** 空态提示（统一样式）。 */
@Composable
private fun EmptyHint(text: String) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val typo = LocalHmpTypo.current
    HMPCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(pCozy),
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
        contentPadding = Modifier.padding(vertical = pBlock),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = typo.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RateProgressRow(
    label: String,
    rate: Float,
    valueLabel: String,
    isPositive: Boolean,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val typo = LocalHmpTypo.current
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = typo.footnote,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = valueLabel,
                style = typo.body.medium(),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.height(pMicro))
        LinearProgressIndicator(
            progress = { rate.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(pMicro)
                .clip(RoundedCornerShape(pHair)),
            color = if (isPositive) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline
            },
            trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        )
    }
}

/** 播放来源：饼状图 + 图例 */
@Composable
private fun PlaySourcePieChart(entries: List<Map.Entry<String, Int>>) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCard = proportional?.em(ProportionalSteps.CARD) ?: metrics.card
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val typo = LocalHmpTypo.current
    val total = entries.sumOf { it.value }.coerceAtLeast(1)
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.secondaryContainer,
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            modifier = Modifier
                .size(pCard)
                .padding(pCompact),
        ) {
            val side = size.minDimension
            val left = (size.width - side) / 2
            val top = (size.height - side) / 2
            var startAngle = -90f // 从 12 点方向开始，顺时针
            entries.forEachIndexed { index, (_, count) ->
                val sweepAngle = (count.toFloat() / total * 360f).coerceIn(0f, 360f)
                if (sweepAngle > 0f) {
                    drawArc(
                        color = colors[index % colors.size],
                        startAngle = startAngle,
                        sweepAngle = sweepAngle,
                        useCenter = true,
                        topLeft = Offset(left, top),
                        size = Size(side, side),
                    )
                    startAngle += sweepAngle
                }
            }
        }
        Spacer(modifier = Modifier.height(pCompact))
        Column(verticalArrangement = Arrangement.spacedBy(pMicro)) {
            entries.forEachIndexed { index, (source, count) ->
                val pct = count.toFloat() / total
                val color = colors[index % colors.size]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(pCompact),
                ) {
                    Box(
                        modifier = Modifier
                            .size(pBase)
                            .clip(RoundedCornerShape(pMicro))
                            .background(color),
                    )
                    Text(
                        text = source.ifEmpty { "—" },
                        style = typo.footnote.medium(),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${(pct * 100).toInt()}%",
                        style = typo.footnote.medium(),
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** 听歌口味每组：横向堆积条 + 纵向图例（与 OverviewCard 下半区原样式一致） */
@Composable
private fun LabelStackedBarWithLegend(
    entries: List<LabelCountEntry>,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    val total = entries.sumOf { it.count }.coerceAtLeast(1)
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.secondaryContainer,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(pSection)
            .clip(RoundedCornerShape(pBase))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    ) {
        if (total > 0) {
            entries.forEachIndexed { index, entry ->
                val pct = entry.count.toFloat() / total
                val color = colors[index % colors.size]
                Box(
                    modifier = Modifier
                        .weight(pct.coerceIn(0.001f, 1f))
                        .fillMaxHeight()
                        .background(color),
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(pCompact))
    Column(verticalArrangement = Arrangement.spacedBy(pMicro)) {
        entries.forEachIndexed { index, entry ->
            val pct = entry.count.toFloat() / total
            val color = colors[index % colors.size]
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(pCompact),
            ) {
                Box(
                    modifier = Modifier
                        .size(pBase)
                        .clip(RoundedCornerShape(pMicro))
                        .background(color),
                )
                Text(
                    text = entry.labelDisplayName,
                    style = typo.footnote.medium(),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${(pct * 100).toInt()}%",
                    style = typo.footnote.medium(),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return commonFormat("%02d:%02d", minutes, seconds)
}

private fun formatTimestamp(timestamp: Long): String = formatEpochMillis(timestamp, "yyyy-MM-dd HH:mm")

@Composable
private fun RecentPlaybackItem(
    title: String,
    artist: String,
    playedAt: Long,
    playDuration: Long,
    isCompleted: Boolean,
    onClick: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val typo = LocalHmpTypo.current
    HMPCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(pBase),
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
        contentPadding = Modifier.padding(pBase),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(pCozy),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(pMicro)
                    .height(pBlock)
                    .clip(RoundedCornerShape(pHair))
                    .background(
                        if (isCompleted) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
                        },
                    ),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = typo.body,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = artist,
                    style = typo.footnote,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(pMicro))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(pCozy),
                ) {
                    Text(
                        text = formatDuration(playDuration),
                        style = typo.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatTimestamp(playedAt),
                        style = typo.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(pBase))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .padding(horizontal = pCompact, vertical = pMicro),
            ) {
                Text(
                    text = stringResource(if (isCompleted) Res.string.completed else Res.string.incomplete),
                    style = typo.caption,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(pMicro))
}

@Composable
private fun UsageDataLoading() {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCard = proportional?.em(ProportionalSteps.CARD) ?: metrics.card
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    HMPCard(
        modifier = Modifier.fillMaxWidth().height(pCard),
        shape = RoundedCornerShape(pSection),
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
        contentPadding = Modifier.padding(pSection),
    ) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(pMicro)
                    .clip(RoundedCornerShape(pHair)),
            )
            Spacer(modifier = Modifier.height(pCozy))
            Text(
                text = stringResource(Res.string.loading),
                style = typo.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
// ═════════════════════════════════════════════════════════════════════════
// F9-T1 新增组件：人格区 / 时间切换器 / 报告叙事段 / 时段柱图
// ═════════════════════════════════════════════════════════════════════════

/**
 * 顶部累计画像区 — Agent 对用户的真实认知摘要。
 * 风格：无 Card 容器，直接渐变背景 + 大留白，让它从下方筛选器中跳出来。
 */
@Composable
private fun PersonalitySection(bundle: PersonalityBundle) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    val card = bundle.card
    val narrativeState = bundle.narrative
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surfaceContainerHighest

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(pSection))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.18f),
                        surface.copy(alpha = 0.35f),
                    ),
                ),
            )
            .padding(
                horizontal = pBlock,
                vertical = pSection,
            ),
    ) {
        Column {
            // 左上角小圆点装饰 + 标题
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(pCompact),
            ) {
                Box(
                    modifier = Modifier
                        .size(pCompact)
                        .clip(CircleShape)
                        .background(primary),
                )
                Text(
                    text = stringResource(Res.string.usage_agent_awareness),
                    style = typo.footnote.medium(),
                    color = primary,
                )
            }

            Spacer(modifier = Modifier.height(pCozy))

            // 叙事正文：LLM 生成的 narrativeState 优先，没有就展示 observation 小条目
            val hasLlmNarrative = !narrativeState?.text.isNullOrBlank()
            if (hasLlmNarrative) {
                Text(
                    text = narrativeState.text,
                    style = typo.body,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = typo.body.fontSize * 1.6,
                )
            } else {
                // 无 LLM：用 sentences 模板句做 observation 列表展示
                val observations = card?.sentences?.take(3) ?: emptyList()
                if (observations.isNotEmpty()) {
                    observations.forEach { sentence ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = "·",
                                style = typo.body,
                                color = primary.copy(alpha = 0.6f),
                            )
                            Spacer(modifier = Modifier.width(pCompact))
                            Text(
                                text = sentence,
                                style = typo.body,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                lineHeight = typo.body.fontSize * 1.5,
                            )
                        }
                        Spacer(modifier = Modifier.height(pCompact))
                    }
                } else {
                    Text(
                        text = stringResource(Res.string.usage_agent_awareness_empty),
                        style = typo.body,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }
}

/** 时间维度切换器（SegmentedControl 风格，5 档）。 */
@Composable
private fun TimeRangeSwitcher(
    selected: NarrativeTimeRange,
    onSelect: (NarrativeTimeRange) -> Unit,
) {
    val haptic = rememberHapticFeedback()
    val options = listOf(
        SegmentedOption(NarrativeTimeRange.DAY.name, NarrativeTimeRange.DAY.zhName()),
        SegmentedOption(NarrativeTimeRange.WEEK.name, NarrativeTimeRange.WEEK.zhName()),
        SegmentedOption(NarrativeTimeRange.MONTH.name, NarrativeTimeRange.MONTH.zhName()),
        SegmentedOption(NarrativeTimeRange.YEAR.name, NarrativeTimeRange.YEAR.zhName()),
        SegmentedOption(NarrativeTimeRange.ALL.name, NarrativeTimeRange.ALL.zhName()),
    )
    SegmentedControl(
        modifier = Modifier.fillMaxWidth(),
        options = options,
        selectedOption = selected.name,
        onOptionSelected = { raw ->
            val range = NarrativeTimeRange.entries.firstOrNull { it.name == raw }
            if (range != null) {
                onSelect(range)
                haptic.performClick()
            }
        },
    )
}

/** 时段分布柱图——24 小时 × 播放次数 + 伙伴解读。 */
@Composable
private fun HourlyChart(rows: List<HourlyDistributionRow>) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pRow = proportional?.em(ProportionalSteps.ROW) ?: metrics.row
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    val maxCount = rows.maxOfOrNull { it.playCount }?.takeIf { it > 0 } ?: 1
    val byHour = rows.associate { it.hour to it.playCount }

    // 伙伴解读：找峰值时段
    val peakHour = rows.maxByOrNull { it.playCount }?.hour
    val isNightPeak = peakHour != null && (peakHour in 22..23 || peakHour in 0..5)
    val desc = when {
        peakHour == null -> null
        isNightPeak -> stringResource(Res.string.usage_peak_night, formatHourRange(peakHour))
        else -> stringResource(Res.string.usage_peak_normal, formatHourRange(peakHour))
    }

    HMPCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(pCozy),
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
        contentPadding = Modifier.padding(pSection),
    ) {
        Text(
            text = stringResource(Res.string.usage_when),
            style = typo.subtitle,
            color = MaterialTheme.colorScheme.onSurface,
        )
        desc?.let {
            Spacer(modifier = Modifier.height(pMicro))
            Text(
                text = it,
                style = typo.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(pCozy))
        Row(
            modifier = Modifier.fillMaxWidth().height(pRow),
            horizontalArrangement = Arrangement.spacedBy(pHair),
            verticalAlignment = Alignment.Bottom,
        ) {
            (0..23).forEach { hour ->
                val count = byHour[hour] ?: 0
                val heightRatio = count.toFloat() / maxCount
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(pHair))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (count > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(heightRatio.coerceIn(0.05f, 1f))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)),
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(pMicro))
        // 时间标签（只标 0 / 6 / 12 / 18）
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf(0, 6, 12, 18, 23).forEach { hour ->
                Text(
                    text = "$hour",
                    style = typo.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * 把小时转成显示用的时段范围描述：22→「22-23」 / 0→「0-1」 / 23→「23-0」。
 *
 * 旧函数体只有 `if (next == 0) "-24" else "-"` —— 从没把 `hour` 拼进去，
 * 于是峰值解读恒显示成「深夜 - 是你最常听的时段」这种缺主语句（D5-10）。
 * `internal` 是为判据留的测试缝（同文件测不到 private，跨文件测就得公开 —— 取中间）。
 */
internal fun formatHourRange(hour: Int): String {
    require(hour in 0..23) { "hour 必须来自小时桶，实际 $hour" }
    return "$hour-${(hour + 1) % 24}"
}
