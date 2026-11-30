package com.hearablemusic.player.ui.library.pages.components.musiclist

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.hearablemusic.player.ui.common.design.metrics.HMPMetricTokens
import com.hearablemusic.player.ui.common.design.metrics.LayoutConstraints
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.LocalWindowSizeInfo
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.util.rememberPlatformHaptics
import com.hearablemusic.player.ui.generated.resources.*
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.library.pages.components.AlbumCover
import com.hearablemusic.player.ui.platform.HapticEffect
import com.hmp.domain.music.MusicInfo
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val DefaultFullHeight = HMPMetricTokens.Compact.row
private val DefaultCompactHeight = HMPMetricTokens.Compact.row
private val DefaultGalleryHeight = HMPMetricTokens.Compact.row

/** 圆环形自定义复选框尺寸 */
private val RingCheckboxSize = HMPMetricTokens.Compact.base

/** 序号/复选框位固定宽度，保证三位数完整显示；序号与复选框共用此宽度避免切换时错位 */
private val IndexSlotWidth = HMPMetricTokens.Compact.section

/** 有序号或复选框时的左侧 padding（进一步缩小） */
private val RowStartPaddingWithSlot = HMPMetricTokens.Compact.micro

/** 无序号且无复选框时的左侧 padding */
private val RowStartPaddingDefault = HMPMetricTokens.Compact.compact

/** 更多按钮缩小左右占位（固定宽度，小于默认 48.dp） */
private val MoreButtonWidth = HMPMetricTokens.Compact.block
private val RingCheckboxStrokeWidth = LayoutConstraints.RingCheckboxStroke

/**
 * 圆环形复选框：未选为空心圆环，选中为圆环+实心圆心。
 */
@Composable
private fun RingCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = RingCheckboxSize,
    enabled: Boolean = true,
) {
    val density = LocalDensity.current
    val sizePx = with(density) { size.toPx() }
    val strokeWidthPx = with(density) { RingCheckboxStrokeWidth.toPx() }
    val center = Offset(sizePx / 2f, sizePx / 2f)
    val radius = (sizePx - strokeWidthPx) / 2f
    val ringColor = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(enabled = enabled) {
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = ringColor,
                radius = radius,
                center = center,
                style = Stroke(width = strokeWidthPx),
            )
            if (checked) {
                drawCircle(
                    color = ringColor,
                    radius = radius * 0.4f,
                    center = center,
                )
            }
        }
    }
}

/**
 * 单行音乐项：可选序号、可选选择框、按 [ItemConfig.variant] 渲染 Full/Compact/Gallery/Custom 内容。
 */
@Composable
internal fun MusicListItem(
    musicInfo: MusicInfo,
    index: Int,
    itemConfig: ItemConfig,
    isCurrentPlaying: Boolean,
    selected: Boolean,
    onSelectedChange: (Boolean) -> Unit,
    callbacks: MusicListCallbacks,
    enableLongPressToEnterEdit: Boolean,
    editEnabled: Boolean,
    isEditMode: Boolean,
    /** 长按进入编辑模式的状态切换：由持有 MusicListState 的一方提供（本组件只负责触发）。 */
    onLongPressToEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    val haptic = rememberPlatformHaptics()
    // 7.7 歌词式离焦：顶栏提供的 TopBlurConfig 存在时，本项顶部越过顶栏底边即整项模糊
    // （Modifier.blur 以组件为单位，类似歌词非聚焦行；背景不被模糊，保留清晰）。
    val topBlur = LocalTopBlur.current
    var itemTopY by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    // 钻入顶栏下方 = 离焦：整项模糊，且不再响应点击（那里已被顶栏覆盖/视觉上不可交互）。
    val isBlurred = topBlur?.let { itemTopY < it.barBottomY - it.triggerOffsetPx } ?: false
    val blurModifier = topBlur
        ?.takeIf { isBlurred }
        ?.let { Modifier.blur(it.blurRadius.dp) }
        ?: Modifier
    val height = itemConfig.itemHeight ?: when (itemConfig.variant) {
        ItemVariant.Full -> DefaultFullHeight
        ItemVariant.Compact -> DefaultCompactHeight
        ItemVariant.Gallery -> DefaultGalleryHeight
        ItemVariant.Custom -> DefaultFullHeight
    }

    val onItemClick = {
        haptic.perform(HapticEffect.VIRTUAL_KEY)
        callbacks.onItemClick(musicInfo, index)
    }
    val onLongClick = if (!isBlurred && enableLongPressToEnterEdit && editEnabled) {
        {
            haptic.perform(HapticEffect.VIRTUAL_KEY)
            onLongPressToEdit()
        }
    } else {
        null
    }

    // 编辑模式下点击整行切换选中状态，否则播放
    val onRowClick: () -> Unit = if (isEditMode && itemConfig.showCheckbox) {
        {
            haptic.perform(HapticEffect.VIRTUAL_KEY)
            onSelectedChange(!selected)
        }
    } else {
        onItemClick
    }

    // 离焦项：完全不挂 clickable —— 既无按压 ripple，也不消费点击（点击透传到下方）。
    val rowClickModifier = when {
        isBlurred -> Modifier

        onLongClick != null -> Modifier.combinedClickable(
            onClick = onRowClick,
            onLongClick = onLongClick,
        )

        else -> Modifier.clickable(onClick = onRowClick)
    }
    // 注意：垂直 padding 刻意不放在这里 —— 它必须落在 blur 图层「内部」（见下方 Row 链）。
    // Modifier.blur 的图形层只覆盖它右侧（内层）的绘制内容：若 padding 在 blur 外侧，
    // blur 图层只包住内容区，item 之间的空白带不参与模糊，就会出现「糊—清晰—糊」的断续。
    // 模糊态用直角，避免圆角在 item 交界处裁出透明缺口；普通态保留原圆角。
    val rowVisualModifier = Modifier
        .fillMaxWidth()
        .height(height)
        .clip(RoundedCornerShape(if (isBlurred) 0.dp else pBase))
    val rowModifier = rowVisualModifier.then(rowClickModifier)

    // 编辑模式且启用复选框时，复选框取代序号位；否则有序号则显示序号
    val showIndexSlot = itemConfig.showIndex || (itemConfig.showCheckbox && isEditMode)
    val showIndexAsCheckbox = itemConfig.showCheckbox && isEditMode

    Row(
        modifier = modifier
            .then(rowModifier)
            .onGloballyPositioned { itemTopY = it.positionInWindow().y }
            // blur 在前、padding 在后：模糊图层覆盖整行（含内容区 + 上下留白），
            // 内容颜色会向空白带扩散，相邻 item 糊块自然接续。
            .then(blurModifier)
            .padding(vertical = pMicro)
            .padding(
                start = if (showIndexSlot) RowStartPaddingWithSlot else RowStartPaddingDefault,
                end = pMicro,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(pCompact),
    ) {
        if (showIndexSlot) {
            Box(
                modifier = Modifier.size(width = IndexSlotWidth, height = pSection),
                contentAlignment = Alignment.Center,
            ) {
                if (showIndexAsCheckbox) {
                    RingCheckbox(
                        checked = selected,
                        onCheckedChange = { onSelectedChange(it) },
                        enabled = !isBlurred,
                    )
                } else {
                    Text(
                        text = itemConfig.indexFormat(index),
                        style = typo.caption,
                        color = if (isCurrentPlaying) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        },
                    )
                }
            }
        }
        when (itemConfig.variant) {
            ItemVariant.Full -> FullRow(
                musicInfo = musicInfo,
                index = index,
                options = itemConfig.fullOptions,
                isCurrentPlaying = isCurrentPlaying,
                callbacks = callbacks,
                interactionEnabled = !isBlurred,
                modifier = Modifier.weight(1f),
            )

            ItemVariant.Compact -> CompactRow(
                musicInfo = musicInfo,
                options = itemConfig.compactOptions,
                isCurrentPlaying = isCurrentPlaying,
                callbacks = callbacks,
                interactionEnabled = !isBlurred,
                modifier = Modifier.weight(1f),
            )

            ItemVariant.Gallery -> GalleryRow(
                musicInfo = musicInfo,
                options = itemConfig.galleryOptions,
                isCurrentPlaying = isCurrentPlaying,
                callbacks = callbacks,
                interactionEnabled = !isBlurred,
                modifier = Modifier.weight(1f),
            )

            ItemVariant.Custom -> Box(modifier = Modifier.weight(1f)) {
                itemConfig.customContent?.invoke(musicInfo, index, selected)
            }
        }
    }
}

@Composable
private fun FullRow(
    musicInfo: MusicInfo,
    index: Int,
    options: FullItemOptions?,
    isCurrentPlaying: Boolean,
    callbacks: MusicListCallbacks,
    /** 离焦项禁用内部按钮（无点击、无按压反馈）。 */
    interactionEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val typo = LocalHmpTypo.current
    val opts = options ?: FullItemOptions()
    var menuExpanded by remember { mutableStateOf(false) }
    val haptic = rememberPlatformHaptics()
    // 与 Gallery 单项同口径：横屏宽窗字阶放大，三行文字按系数同比缩字号/行高，
    // 压进固定行高，避免末行被裁；竖屏为 1f。
    val isLandscape = LocalWindowSizeInfo.current.isLandscape
    val itemTextScale = if (isLandscape) 0.85f else 1f
    val actionTint = if (isCurrentPlaying) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = pCompact),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(pCozy),
    ) {
        AlbumCover(
            uri = musicInfo.music.albumArtUri,
            size = pBar,
            corner = pCompact,
            shadow = pHair,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = musicInfo.music.title,
                // 与 Gallery 单项同档：Expanded 下 subtitle 偏大，三行挤在固定行高里会被裁切。
                style = typo.body.tightened(itemTextScale),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = musicInfo.music.artist,
                style = typo.caption.tightened(itemTextScale),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = musicInfo.music.album,
                style = typo.caption.tightened(itemTextScale),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
            if (opts.showPinButton) {
                IconButton(
                    enabled = interactionEnabled,
                    onClick = {
                        haptic.perform(HapticEffect.CONFIRM)
                        callbacks.onPinToTop(musicInfo)
                    },
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.chevron_up_circle),
                        contentDescription = stringResource(Res.string.pin_to_top),
                        tint = actionTint,
                    )
                }
            }
            if (opts.showRemoveButton) {
                IconButton(
                    enabled = interactionEnabled,
                    onClick = {
                        haptic.perform(HapticEffect.TICK)
                        callbacks.onRemove(musicInfo)
                    },
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.trash),
                        contentDescription = stringResource(Res.string.remove),
                        tint = actionTint,
                    )
                }
            }
            if (opts.showMenuButton) {
                if (opts.extraMenuItems.isEmpty() && !opts.showAddToPlaylistInMenu) {
                    IconButton(
                        enabled = interactionEnabled,
                        onClick = {
                            haptic.perform(HapticEffect.TICK)
                            callbacks.onMenuClick(musicInfo)
                        },
                        modifier = Modifier.size(width = MoreButtonWidth, height = pBar),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.dot_grid_1x2),
                            contentDescription = stringResource(Res.string.more),
                            tint = actionTint,
                        )
                    }
                } else {
                    Box {
                        IconButton(
                            enabled = interactionEnabled,
                            onClick = {
                                haptic.perform(HapticEffect.TICK)
                                menuExpanded = true
                            },
                            modifier = Modifier.size(width = MoreButtonWidth, height = pBar),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.dot_grid_1x2),
                                contentDescription = stringResource(Res.string.more),
                                tint = actionTint,
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.title_song_detail)) },
                                onClick = {
                                    menuExpanded = false
                                    callbacks.onMenuClick(musicInfo)
                                },
                            )
                            if (opts.showAddToPlaylistInMenu) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.add_to_playlist)) },
                                    onClick = {
                                        menuExpanded = false
                                        callbacks.onAddToPlaylist(musicInfo)
                                    },
                                )
                            }
                            opts.extraMenuItems.forEach { (label, onClick) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        menuExpanded = false
                                        onClick()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactRow(
    musicInfo: MusicInfo,
    options: CompactItemOptions?,
    isCurrentPlaying: Boolean,
    callbacks: MusicListCallbacks,
    /** 离焦项禁用内部按钮（无点击、无按压反馈）。 */
    interactionEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val typo = LocalHmpTypo.current
    val opts = options ?: CompactItemOptions()
    val haptic = rememberPlatformHaptics()
    val actionTint = if (isCurrentPlaying) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = pCompact, horizontal = pCompact),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(pBase),
    ) {
        AsyncImage(
            model = musicInfo.music.albumArtUri,
            contentDescription = stringResource(Res.string.album_art),
            modifier = Modifier
                .size(pBar)
                .clip(RoundedCornerShape(pCompact)),
            contentScale = ContentScale.Crop,
            placeholder = painterResource(Res.drawable.none),
            error = painterResource(Res.drawable.none),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = musicInfo.music.title,
                style = typo.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = musicInfo.music.artist,
                style = typo.footnote,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
        Row {
            if (opts.showPinButton) {
                IconButton(
                    enabled = interactionEnabled,
                    onClick = {
                        haptic.perform(HapticEffect.CONFIRM)
                        callbacks.onPinToTop(musicInfo)
                    },
                    modifier = Modifier.size(pBlock),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.chevron_up_circle),
                        contentDescription = stringResource(Res.string.pin_to_top),
                        modifier = Modifier.size(pCozy),
                        tint = actionTint,
                    )
                }
            }
            if (opts.showRemoveButton) {
                IconButton(
                    enabled = interactionEnabled,
                    onClick = {
                        haptic.perform(HapticEffect.TICK)
                        callbacks.onRemove(musicInfo)
                    },
                    modifier = Modifier.size(pBlock),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.trash),
                        contentDescription = stringResource(Res.string.remove),
                        modifier = Modifier.size(pCozy),
                        tint = actionTint,
                    )
                }
            }
            if (opts.showMenuButton) {
                if (opts.extraMenuItems.isEmpty() && !opts.showAddToPlaylistInMenu) {
                    IconButton(
                        enabled = interactionEnabled,
                        onClick = {
                            haptic.perform(HapticEffect.TICK)
                            callbacks.onMenuClick(musicInfo)
                        },
                        modifier = Modifier.size(width = MoreButtonWidth, height = pBlock),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.dot_grid_1x2),
                            contentDescription = stringResource(Res.string.more),
                            modifier = Modifier.size(pCozy),
                            tint = actionTint,
                        )
                    }
                } else {
                    var menuExpanded by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            enabled = interactionEnabled,
                            onClick = {
                                haptic.perform(HapticEffect.TICK)
                                menuExpanded = true
                            },
                            modifier = Modifier.size(width = MoreButtonWidth, height = pBlock),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.dot_grid_1x2),
                                contentDescription = stringResource(Res.string.more),
                                modifier = Modifier.size(pCozy),
                                tint = actionTint,
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.title_song_detail)) },
                                onClick = {
                                    menuExpanded = false
                                    callbacks.onMenuClick(musicInfo)
                                },
                            )
                            if (opts.showAddToPlaylistInMenu) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.add_to_playlist)) },
                                    onClick = {
                                        menuExpanded = false
                                        callbacks.onAddToPlaylist(musicInfo)
                                    },
                                )
                            }
                            opts.extraMenuItems.forEach { (label, onClick) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        menuExpanded = false
                                        onClick()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryRow(
    musicInfo: MusicInfo,
    options: GalleryItemOptions?,
    isCurrentPlaying: Boolean,
    callbacks: MusicListCallbacks,
    /** 离焦项禁用内部按钮（无点击、无按压反馈）。 */
    interactionEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    val opts = options ?: GalleryItemOptions()
    val haptic = rememberPlatformHaptics()
    // 横屏宽窗：字阶更大，垂直 padding 收紧以把三行文字压进固定 80dp 行高。
    val isLandscape = LocalWindowSizeInfo.current.isLandscape
    // 横屏字号收紧系数：字阶随档位放大后，三行（subtitle + caption ×2）会超出固定 80dp 行高，
    // 末行底部被裁。按系数同比缩字号/行高即可，不降字阶、不动布局。竖屏为 1f。
    val itemTextScale = if (isLandscape) 0.85f else 1f
    val actionTint = if (isCurrentPlaying) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = pCompact),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(pCozy),
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(pCozy),
        ) {
            AlbumCover(
                uri = musicInfo.music.albumArtUri,
                size = pBar,
                corner = pCompact,
                shadow = pHair,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = musicInfo.music.title,
                    // 横屏宽窗：字阶随档位放大，固定 80dp 行高塞不下三行 → 整体按系数收紧
                    // （字号与行高同比缩，字阶层级不变），竖屏不缩。
                    style = typo.subtitle.tightened(itemTextScale),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = musicInfo.music.artist,
                    style = typo.caption.tightened(itemTextScale),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = musicInfo.music.album,
                    style = typo.caption.tightened(itemTextScale),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
        Row(modifier = Modifier.zIndex(1f)) {
            if (opts.showPinButton) {
                IconButton(
                    enabled = interactionEnabled,
                    onClick = {
                        haptic.perform(HapticEffect.CONFIRM)
                        callbacks.onPinToTop(musicInfo)
                    },
                    modifier = Modifier.size(pBlock),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.chevron_up_circle),
                        contentDescription = stringResource(Res.string.pin_to_top),
                        modifier = Modifier.size(pCozy),
                        tint = actionTint,
                    )
                }
            }
            if (opts.showRemoveButton) {
                IconButton(
                    enabled = interactionEnabled,
                    onClick = {
                        haptic.perform(HapticEffect.TICK)
                        callbacks.onRemove(musicInfo)
                    },
                    modifier = Modifier.size(pBlock),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.trash),
                        contentDescription = stringResource(Res.string.remove),
                        modifier = Modifier.size(pCozy),
                        tint = actionTint,
                    )
                }
            }
            if (opts.showMenuButton) {
                if (opts.extraMenuItems.isEmpty() && !opts.showAddToPlaylistInMenu) {
                    IconButton(
                        enabled = interactionEnabled,
                        onClick = {
                            haptic.perform(HapticEffect.TICK)
                            callbacks.onMenuClick(musicInfo)
                        },
                        modifier = Modifier.size(width = MoreButtonWidth, height = pBar),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.dot_grid_1x2),
                            contentDescription = stringResource(Res.string.more),
                            modifier = Modifier.size(pSection),
                            tint = actionTint,
                        )
                    }
                } else {
                    var menuExpanded by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            enabled = interactionEnabled,
                            onClick = {
                                haptic.perform(HapticEffect.TICK)
                                menuExpanded = true
                            },
                            modifier = Modifier.size(width = MoreButtonWidth, height = pBar),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.dot_grid_1x2),
                                contentDescription = stringResource(Res.string.more),
                                modifier = Modifier.size(pSection),
                                tint = actionTint,
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.title_song_detail)) },
                                onClick = {
                                    menuExpanded = false
                                    callbacks.onMenuClick(musicInfo)
                                },
                            )
                            if (opts.showAddToPlaylistInMenu) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.add_to_playlist)) },
                                    onClick = {
                                        menuExpanded = false
                                        callbacks.onAddToPlaylist(musicInfo)
                                    },
                                )
                            }
                            opts.extraMenuItems.forEach { (label, onClick) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        menuExpanded = false
                                        onClick()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 字号/行高同比收紧（字阶层级不变）。用于横屏宽窗下把多行文字压进固定行高，
 * 避免改字阶导致层级丢失、或改布局导致行高跳动。factor=1f 时原样返回。
 */
private fun TextStyle.tightened(factor: Float): TextStyle = if (factor == 1f) {
    this
} else {
    copy(fontSize = fontSize * factor, lineHeight = lineHeight * factor)
}
