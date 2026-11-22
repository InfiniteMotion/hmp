package com.hearablemusic.player.ui.library.pages.components.musiclist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hmp.domain.music.MusicInfo

/**
 * 列表主体：空占位 / LazyColumn（itemsIndexed + 底部 Spacer）。可选滚动条与索引条在 [MusicList] 中叠加。
 * 当 config.list.columns > 1 时，按行 chunked 排列，每行 Row 内 weight(1f) 分列。
 */
@Composable
internal fun MusicListContent(
    musicInfoList: List<MusicInfo>,
    config: MusicListConfig,
    listState: LazyListState,
    state: MusicListState,
    isCurrentPlaying: (Int) -> Boolean,
    modifier: Modifier = Modifier,
    /** > 0 时该高度内不绘制清晰内容（顶栏区域由模糊镜像替代）。 */
    clipTop: Dp = 0.dp,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    if (musicInfoList.isEmpty() && config.emptyContent != null) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(config.contentPadding),
        ) {
            config.emptyContent()
        }
        return
    }

    val density = LocalDensity.current
    val clipTopPx = with(density) { clipTop.toPx() }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .then(
                if (clipTop > 0.dp) {
                    Modifier.drawWithContent {
                        clipRect(top = clipTopPx) { this@drawWithContent.drawContent() }
                    }
                } else {
                    Modifier
                },
            ),
        contentPadding = config.contentPadding,
    ) {
        musicListItems(
            musicInfoList = musicInfoList,
            config = config,
            state = state,
            isCurrentPlaying = isCurrentPlaying,
            columnSpacing = pCompact,
        )
    }
}

/**
 * 列表项定义：主列表与顶栏模糊镜像共用同一份，保证行高与间距逐像素一致。
 */
internal fun LazyListScope.musicListItems(
    musicInfoList: List<MusicInfo>,
    config: MusicListConfig,
    state: MusicListState,
    isCurrentPlaying: (Int) -> Boolean,
    columnSpacing: Dp,
) {
    val columns = config.list.columns
    if (columns > 1) {
        val rows = musicInfoList.chunked(columns)
        itemsIndexed(
            items = rows,
            key = { rowIndex, row ->
                row.firstOrNull()?.let { config.list.key(rowIndex * columns, it) } ?: rowIndex
            },
        ) { rowIndex, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(columnSpacing),
            ) {
                row.forEachIndexed { colIndex, musicInfo ->
                    val flatIndex = rowIndex * columns + colIndex
                    Box(modifier = Modifier.weight(1f)) {
                        MusicListItem(
                            musicInfo = musicInfo,
                            index = flatIndex,
                            itemConfig = config.item,
                            isCurrentPlaying = isCurrentPlaying(flatIndex),
                            selected = state.selectedIds.contains(musicInfo.music.id),
                            onSelectedChange = { checked ->
                                state.setSelected(musicInfo.music.id, checked)
                                config.callbacks.onSelectionChange(state.selectedIds)
                            },
                            callbacks = config.callbacks,
                            enableLongPressToEnterEdit = config.list.enableLongPressToEnterEdit,
                            editEnabled = config.edit.enabled,
                            isEditMode = state.isEditMode,
                            onLongPressToEdit = {
                                state.enterEditMode()
                                config.callbacks.onEnterEditMode()
                            },
                        )
                    }
                }
                if (row.size < columns) {
                    repeat(columns - row.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    } else {
        itemsIndexed(
            items = musicInfoList,
            key = { index, item -> config.list.key(index, item) },
        ) { index, musicInfo ->
            MusicListItem(
                musicInfo = musicInfo,
                index = index,
                itemConfig = config.item,
                isCurrentPlaying = isCurrentPlaying(index),
                selected = state.selectedIds.contains(musicInfo.music.id),
                onSelectedChange = { checked ->
                    state.setSelected(musicInfo.music.id, checked)
                    config.callbacks.onSelectionChange(state.selectedIds)
                },
                callbacks = config.callbacks,
                enableLongPressToEnterEdit = config.list.enableLongPressToEnterEdit,
                editEnabled = config.edit.enabled,
                isEditMode = state.isEditMode,
                onLongPressToEdit = {
                    state.enterEditMode()
                    config.callbacks.onEnterEditMode()
                },
            )
        }
    }
    item {
        Spacer(modifier = Modifier.height(config.list.bottomSpacerHeight))
    }
}

/**
 * 非懒加载列表主体：空占位 / Column（逐项 compose + 底部 Spacer）。
 * 用于 [FixedMusicList]，适用于嵌入已有滚动容器的场景，不依赖 [LazyListState]，不支持滚动条与索引条。
 */
@Composable
internal fun FixedMusicListContent(
    musicInfoList: List<MusicInfo>,
    config: MusicListConfig,
    state: MusicListState,
    isCurrentPlaying: (Int) -> Boolean,
    modifier: Modifier = Modifier,
) {
    if (musicInfoList.isEmpty() && config.emptyContent != null) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(config.contentPadding),
        ) {
            config.emptyContent()
        }
        return
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(config.contentPadding),
    ) {
        musicInfoList.forEachIndexed { index, musicInfo ->
            MusicListItem(
                musicInfo = musicInfo,
                index = index,
                itemConfig = config.item,
                isCurrentPlaying = isCurrentPlaying(index),
                selected = state.selectedIds.contains(musicInfo.music.id),
                onSelectedChange = { checked ->
                    state.setSelected(musicInfo.music.id, checked)
                    config.callbacks.onSelectionChange(state.selectedIds)
                },
                callbacks = config.callbacks,
                enableLongPressToEnterEdit = config.list.enableLongPressToEnterEdit,
                editEnabled = config.edit.enabled,
                isEditMode = state.isEditMode,
                onLongPressToEdit = {
                    state.enterEditMode()
                    config.callbacks.onEnterEditMode()
                },
            )
        }
        Spacer(modifier = Modifier.height(config.list.bottomSpacerHeight))
    }
}
