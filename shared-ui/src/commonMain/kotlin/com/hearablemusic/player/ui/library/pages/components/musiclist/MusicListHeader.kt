package com.hearablemusic.player.ui.library.pages.components.musiclist

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.hearablemusic.player.ui.common.design.animation.HmpMotion
import com.hearablemusic.player.ui.common.design.metrics.HMPMetricTokens
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.design.typography.medium
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.util.rememberPlatformHaptics
import com.hearablemusic.player.ui.generated.resources.*
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.platform.HapticEffect
import com.hmp.domain.music.MusicSortKey
import com.hmp.domain.music.SortDirection
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** 头部/编辑栏统一高度与 padding，保证切换时无高度变化 */
private val HeaderRowPadding = HMPMetricTokens.Compact.base
private val HeaderRowVerticalPadding = HMPMetricTokens.Compact.base
private val HeaderRowBottomPadding = HMPMetricTokens.Compact.micro

/** 头部行内容高度（与 IconButton 一致），总高度 = VerticalPadding + ContentHeight + BottomPadding */
private val HeaderRowContentHeight = HMPMetricTokens.Compact.block
internal val HeaderBarTotalHeight = HeaderRowVerticalPadding + HeaderRowContentHeight + HeaderRowBottomPadding

/** 数字 label 固定宽度，避免数量变化时布局偏移 */
private val CountLabelWidth = HMPMetricTokens.Compact.block

/**
 * 根据 [HeaderConfig] 渲染头部：None / Simple（顺序+随机）/ Full（排序筛选+播放）/ Custom。
 * 当 [showEditButton] 为 true 时显示编辑按钮；[listCount] 非 null 时显示列表数量（仅数字）。元素等间距分布。
 */
@Composable
internal fun MusicListHeader(
    config: HeaderConfig,
    modifier: Modifier = Modifier,
    showEditButton: Boolean = false,
    onEditClick: () -> Unit = {},
    listCount: Int? = null,
) {
    when (config) {
        is HeaderConfig.None -> { }

        is HeaderConfig.Simple -> SimpleHeader(
            onOrderPlay = config.onOrderPlay,
            onShufflePlay = config.onShufflePlay,
            showEditButton = showEditButton,
            onEditClick = onEditClick,
            listCount = listCount,
            trailing = config.trailing,
            modifier = modifier,
        )

        is HeaderConfig.Full -> FullHeader(
            selectedGenre = config.selectedGenre,
            selectedOrder = config.selectedOrder,
            onFilterGenreChange = config.onFilterGenreChange,
            onFilterOrderChange = config.onFilterOrderChange,
            onOrderPlay = config.onOrderPlay,
            onShufflePlay = config.onShufflePlay,
            showEditButton = showEditButton,
            onEditClick = onEditClick,
            listCount = listCount,
            modifier = modifier,
            singleRowFilter = config.singleRowFilter,
        )

        is HeaderConfig.Custom -> config.content()
    }
}

@Composable
private fun SimpleHeader(
    onOrderPlay: () -> Unit,
    onShufflePlay: () -> Unit,
    showEditButton: Boolean,
    onEditClick: () -> Unit,
    listCount: Int?,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    val haptic = rememberPlatformHaptics()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(HeaderBarTotalHeight)
            .padding(horizontal = HeaderRowPadding)
            .padding(top = HeaderRowVerticalPadding, bottom = HeaderRowBottomPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        if (listCount != null) {
            Text(
                text = "$listCount",
                style = typo.subtitle,
                color = MaterialTheme.colorScheme.onBackground,
                // 单行硬约束：数字位数多/字号大时不换行，宽度按内容自然增长（保底 CountLabelWidth 对齐）。
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.widthIn(min = CountLabelWidth),
            )
        }
        if (trailing != null) trailing()
        IconButton(
            onClick = {
                haptic.perform(HapticEffect.VIRTUAL_KEY)
                onOrderPlay()
            },
            modifier = Modifier.size(pBlock),
        ) {
            Icon(
                painter = painterResource(Res.drawable.order_play),
                contentDescription = stringResource(Res.string.order_play_desc),
                modifier = Modifier.size(pSection),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        IconButton(
            onClick = {
                haptic.perform(HapticEffect.CONFIRM)
                onShufflePlay()
            },
            modifier = Modifier.size(pBlock),
        ) {
            Icon(
                painter = painterResource(Res.drawable.shuffle),
                contentDescription = stringResource(Res.string.shuffle_desc),
                modifier = Modifier.size(pSection),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (showEditButton) {
            IconButton(
                onClick = {
                    haptic.perform(HapticEffect.VIRTUAL_KEY)
                    onEditClick()
                },
                modifier = Modifier.size(pBlock),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.rectangle_on_rectangle),
                    contentDescription = stringResource(Res.string.edit_desc),
                    modifier = Modifier.size(pSection),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun FullHeader(
    selectedGenre: MusicSortKey,
    selectedOrder: SortDirection,
    onFilterGenreChange: (MusicSortKey) -> Unit,
    onFilterOrderChange: (SortDirection) -> Unit,
    onOrderPlay: () -> Unit,
    onShufflePlay: () -> Unit,
    showEditButton: Boolean,
    onEditClick: () -> Unit,
    listCount: Int?,
    modifier: Modifier = Modifier,
    singleRowFilter: Boolean = false,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    var expanded by remember { mutableStateOf(false) }
    val haptic = rememberPlatformHaptics()
    val transparent = Color.Transparent

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HeaderBarTotalHeight)
                .padding(horizontal = HeaderRowPadding)
                .padding(top = HeaderRowVerticalPadding, bottom = HeaderRowBottomPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            if (listCount != null) {
                Text(
                    text = "$listCount",
                    style = typo.subtitle,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.widthIn(min = CountLabelWidth),
                )
            }
            IconButton(
                onClick = {
                    haptic.perform(HapticEffect.VIRTUAL_KEY)
                    expanded = !expanded
                },
                modifier = Modifier.size(pBlock),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.slider_vertical_3),
                    contentDescription = stringResource(Res.string.expand_sort_desc),
                    modifier = Modifier.size(pSection),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(
                onClick = {
                    haptic.perform(HapticEffect.VIRTUAL_KEY)
                    onOrderPlay()
                },
                modifier = Modifier.size(pBlock),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.order_play),
                    contentDescription = stringResource(Res.string.order_play_desc),
                    modifier = Modifier.size(pSection),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(
                onClick = {
                    haptic.perform(HapticEffect.CONFIRM)
                    onShufflePlay()
                },
                modifier = Modifier.size(pBlock),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.shuffle),
                    contentDescription = stringResource(Res.string.shuffle_desc),
                    modifier = Modifier.size(pSection),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (showEditButton) {
                IconButton(
                    onClick = {
                        haptic.perform(HapticEffect.VIRTUAL_KEY)
                        onEditClick()
                    },
                    modifier = Modifier.size(pBlock),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.rectangle_on_rectangle),
                        contentDescription = stringResource(Res.string.edit_desc),
                        modifier = Modifier.size(pSection),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = HmpMotion.enter()) +
                fadeIn(animationSpec = HmpMotion.enter()),
            exit = shrinkVertically(animationSpec = HmpMotion.exit()) +
                fadeOut(animationSpec = HmpMotion.exit()),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = pBase),
                color = transparent,
            ) {
                val genres = listOf(
                    // 键是枚举（D2-08）：这里从前写 "fileSize" / "date"，
                    // 而三端仓库的 when 不认这两个串 —— 点"按文件大小排序"实际按 id 排。
                    stringResource(Res.string.sort_title) to MusicSortKey.TITLE,
                    stringResource(Res.string.sort_artist) to MusicSortKey.ARTIST,
                    stringResource(Res.string.sort_duration) to MusicSortKey.DURATION,
                    stringResource(Res.string.sort_size) to MusicSortKey.FILE_SIZE,
                    stringResource(Res.string.sort_play_count) to MusicSortKey.PLAY_COUNT,
                    stringResource(Res.string.sort_add_time) to MusicSortKey.DATE,
                )
                val orders = listOf(
                    stringResource(Res.string.order_asc) to SortDirection.ASC,
                    stringResource(Res.string.order_desc) to SortDirection.DESC,
                )
                Column(
                    modifier = Modifier.padding(pCompact),
                    verticalArrangement = Arrangement.spacedBy(pBase),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(pCompact),
                    ) {
                        Text(
                            text = stringResource(Res.string.sort),
                            style = typo.subtitle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(end = pCompact),
                        )
                        FlowRow(
                            maxItemsInEachRow = 3,
                            verticalArrangement = Arrangement.spacedBy(pMicro),
                            horizontalArrangement = Arrangement.spacedBy(pMicro),
                        ) {
                            genres.forEach { (label, value) ->
                                FilterChip(
                                    selected = selectedGenre == value,
                                    onClick = {
                                        haptic.perform(HapticEffect.TICK)
                                        onFilterGenreChange(value)
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            style = typo.body.medium(),
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(pCompact),
                    ) {
                        Text(
                            text = stringResource(Res.string.order),
                            style = typo.subtitle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(end = pCompact),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(pMicro)) {
                            orders.forEach { (label, value) ->
                                FilterChip(
                                    selected = selectedOrder == value,
                                    onClick = {
                                        haptic.perform(HapticEffect.TICK)
                                        onFilterOrderChange(value)
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            style = typo.body.medium(),
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
