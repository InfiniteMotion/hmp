package com.hearablemusic.player.ui.player.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Color.Companion.Transparent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import com.hearablemusic.player.ui.common.design.metrics.LayoutConstraints
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.viewmodel.PaletteColors
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.ic_gallery_search_things
import com.hearablemusic.player.ui.generated.resources.no_lyrics
import com.hearablemusic.player.ui.player.viewmodel.LyricsPresentation
import com.hmp.domain.config.DisplayMode
import com.hmp.domain.config.LyricsAlignment
import com.hmp.domain.lyrics.CharTiming
import com.hmp.domain.lyrics.LyricLineData
import com.hmp.domain.lyrics.LyricsPresentationParams
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * 高级歌词组件 - 「静谧辉光」旗舰默认呈现
 *
 * 在逐字卡拉 OK 基础上优化：
 * - 背景透明：组件不绘制任何背景层，只渲染歌词文字本身；
 * - 无距离分层：所有行同一清晰度，仅靠上下边缘渐隐收边；
 *   当前行与非当前行的差异来自「强调行字号」与逐字点亮，不做距离模糊/透明度衰减；
 * - 焦点字符放大（唱到即放大并保持，见 [KaraokeLyricText]）；
 * - 当前行光晕呼吸、当前字符放大/轻浮动（见 [KaraokeLyricText]）；
 * - 配色优先封面取色（[PaletteColors]），无封面时回退主题主色。
 */
@Composable
fun AdvancedLyrics(
    modifier: Modifier = Modifier,
    lyricsPresentation: LyricsPresentation?,
    currentPosition: Long,
    onSeek: (Long) -> Unit = {},
    originalTextSize: Int = 14,
    translatedTextSize: Int = 14,
    currentTimeTextSize: Int = 16,
    lineSpacing: Int = 6,
    karaokeEnabled: Boolean = true,
    isPlaying: Boolean = true,
    paletteColors: PaletteColors? = null,
    displayMode: DisplayMode = DisplayMode.DUAL,
    alignment: LyricsAlignment = LyricsAlignment.CENTER,
    /** 每行左右内边距；`null` 用默认 `pBlock`。窄容器（如卡片右栏）传小值避免文字被挤窄。 */
    lineHorizontalPadding: Dp? = null,
    /**
     * 全屏展开回调。传非空值时，歌词区显示两个常隐的对角 L 形角标：滚动/点击歌词时浮现、
     * 停手一段时间后淡出，点角标触发本回调。不传则不渲染（全屏歌词页自身、Hello 卡等场景）。
     */
    onExpand: (() -> Unit)? = null,
) {
    if (lyricsPresentation == null) {
        EmptyLyricsView(modifier)
        return
    }

    val timedLyrics = lyricsPresentation.lines
    val scrollState = rememberLazyListState()
    val hapticFeedback = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var containerHeightPx by remember { mutableIntStateOf(0) }

    // 对角 L 形入口的浮现状态：0=隐藏，1=显示。仅在 onExpand 非空时启用。
    val expandAlpha = remember { Animatable(0f) }
    var expandVisible by remember { mutableStateOf(false) }
    var revealTick by remember { mutableIntStateOf(0) }

    // 每次交互（滚动/点击）把 tick 加一，触发浮现并重置淡出计时。
    fun revealExpand() {
        revealTick++
    }

    LaunchedEffect(revealTick) {
        if (revealTick == 0 || onExpand == null) return@LaunchedEffect
        expandVisible = true
        expandAlpha.animateTo(1f, animationSpec = tween(durationMillis = 200))
        delay(EXPAND_REVEAL_HOLD_MS.toLong())
        expandAlpha.animateTo(0f, animationSpec = tween(durationMillis = 200))
        expandVisible = false
    }

    // 滚动歌词时触发浮现。自动跟随播放滚动也会触发，但那是持续的小幅动画，
    // 属于「歌词在动」的范畴，浮现反而打扰 —— 故用一个标志在自动跟随期间抑制。
    var isAutoScrolling by remember { mutableStateOf(false) }
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.firstVisibleItemIndex to scrollState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (_, _) ->
                if (!isAutoScrolling) revealExpand()
            }
    }

    val lazyColumnHorizontalAlignment = when (alignment) {
        LyricsAlignment.LEFT -> Alignment.Start
        LyricsAlignment.CENTER -> Alignment.CenterHorizontally
        LyricsAlignment.RIGHT -> Alignment.End
    }

    // 当前行由 VM 按播放位置算好（二分），渲染端不再调用 domain。
    val currentIndex = lyricsPresentation.currentIndex

    val lyricPalette = resolveLyricPalette(paletteColors)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerHeightPx = it.height }
            // 上下边缘渐隐：DstIn 按源的 alpha 决定保留多少目标像素，颜色通道被忽略，
            // 所以用 White + 显式 alpha（Black 容易被误读成"黑色遮罩"）。
            // Offscreen 必需：没有独立图层时，DstIn 会擦到父级已绘制的像素（页面背景被挖空）。
            // 曲线前段快出、后段渐入：边缘最外侧迅速淡到几乎不可见，越往中间越慢，
            // 视觉上形成"逐渐清晰"的过程（取消逐行模糊后，层次感主要由这里承担）。
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val fade = LyricsPresentationParams.EDGE_FADE_RATIO
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0f),
                        fade * 0.30f to Color.White.copy(alpha = 0.35f),
                        fade * 0.62f to Color.White.copy(alpha = 0.78f),
                        fade to Color.White,
                        (1f - fade) to Color.White,
                        (1f - fade * 0.62f) to Color.White.copy(alpha = 0.78f),
                        (1f - fade * 0.30f) to Color.White.copy(alpha = 0.35f),
                        1f to Color.White.copy(alpha = 0f),
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        // 自动滚动到当前行，居中显示（contentPadding 已提供上下对称空间）
        LaunchedEffect(currentIndex, containerHeightPx) {
            if (currentIndex >= 0 && currentIndex < timedLyrics.size && containerHeightPx > 0) {
                isAutoScrolling = true
                scrollState.animateScrollToItem(
                    index = currentIndex,
                    scrollOffset = 0,
                )
                isAutoScrolling = false
            }
        }

        LazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = lazyColumnHorizontalAlignment,
            contentPadding = PaddingValues(vertical = with(density) { (containerHeightPx / 2).let { if (it > 0) it.toDp() else LayoutConstraints.PanelHeight } }),
        ) {
            itemsIndexed(
                items = timedLyrics,
                key = { index, item -> "${item.timestamp}_$index" },
            ) { index, lyricLine ->
                val isCurrent = index == currentIndex && currentIndex >= 0
                val lineEndMs = lyricsPresentation.lineEnds.getOrElse(index) { lyricLine.timestamp }
                AdvancedLyricItem(
                    lyricLine = lyricLine,
                    isCurrent = isCurrent,
                    lyricPalette = lyricPalette,
                    karaokeEnabled = karaokeEnabled,
                    charTimings = lyricLine.charTimings,
                    translatedCharTimings = lyricLine.translatedCharTimings,
                    lineStartMs = lyricLine.timestamp,
                    lineEndMs = lineEndMs,
                    currentPosition = currentPosition,
                    isPlaying = isPlaying,
                    displayMode = displayMode,
                    originalTextSize = originalTextSize,
                    translatedTextSize = translatedTextSize,
                    currentTimeTextSize = currentTimeTextSize,
                    lineSpacing = lineSpacing,
                    alignment = alignment,
                    lineHorizontalPadding = lineHorizontalPadding,
                    onClick = {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSeek(lyricLine.timestamp)
                        revealExpand()
                    },
                )
            }
        }

        // 对角 L 形全屏入口：左下 └ + 右上 ┐，常隐，交互后浮现、停手淡出。
        // 两个角标各自可点（取景框语义：点任一角即展开），只在 onExpand 非空时渲染。
        if (onExpand != null) {
            ExpandCorners(
                alphaState = expandAlpha.asState(),
                clickable = expandVisible,
                onClick = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    onExpand()
                },
            )
        }
    }
}

/** 交互后角标保持可见的时长（ms）。 */
private const val EXPAND_REVEAL_HOLD_MS = 3_000

/**
 * 对角圆角 L 形展开入口：左下 └ 与右上 ┐ 两个取景框角标，各自可点。
 *
 * [alpha] 由调用方用 Animatable 驱动（浮现 200ms / 淡出 200ms），这里只负责绘制与命中。
 * 角标用 `drawWithContent` 自绘两段直线 + 二次贝塞尔圆角过渡，避免依赖额外图标资源；
 * 拐角走圆弧而非 Miter 尖角，取景框观感更柔和；颜色取主题 primary，与歌词当前行同色。
 */
@Composable
private fun ExpandCorners(
    alphaState: State<Float>,
    clickable: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    val proportional = LocalProportionalScope.current
    val arm = proportional?.em(1.6f) ?: (metrics.cozy + metrics.compact)
    val strokeWidth = proportional?.em(0.4f) ?: metrics.base
    val inset = proportional?.em(1.0f) ?: metrics.cozy
    val color = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alphaState.value },
    ) {
        // 左下角 └：两段直线 + 二次贝塞尔圆弧过渡，拐点半径取笔画宽度的倍数
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = inset, bottom = inset)
                .size(arm * 2)
                .clickable(enabled = clickable, onClick = onClick)
                .drawWithContent {
                    drawContent()
                    val w = strokeWidth.toPx()
                    val armPx = arm.toPx()
                    val r = w * 1.8f
                    val cornerX = w / 2
                    val cornerY = size.height - w / 2
                    drawPath(
                        path = Path().apply {
                            moveTo(cornerX, size.height - armPx)
                            lineTo(cornerX, cornerY - r)
                            quadraticBezierTo(cornerX, cornerY, cornerX + r, cornerY)
                            lineTo(armPx, cornerY)
                        },
                        color = color,
                        style = Stroke(width = w),
                    )
                },
        )
        // 右上角 ┐：同上，圆弧拐点
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = inset, top = inset)
                .size(arm * 2)
                .clickable(enabled = clickable, onClick = onClick)
                .drawWithContent {
                    drawContent()
                    val w = strokeWidth.toPx()
                    val armPx = arm.toPx()
                    val r = w * 1.8f
                    val cornerX = size.width - w / 2
                    val cornerY = w / 2
                    drawPath(
                        path = Path().apply {
                            moveTo(size.width - armPx, cornerY)
                            lineTo(cornerX - r, cornerY)
                            quadraticBezierTo(cornerX, cornerY, cornerX, cornerY + r)
                            lineTo(cornerX, armPx)
                        },
                        color = color,
                        style = Stroke(width = w),
                    )
                },
        )
    }
}

/** 当前行逐字配色（已唱/未唱/光晕） */
private data class LyricPalette(
    val sung: Color,
    val unsung: Color,
    val glow: Color,
)

/**
 * 解析「静谧辉光」配色：已唱高亮统一使用 [MaterialTheme.colorScheme.primary]
 * （与进度条同色，动态主题下已含封面取色）；光晕使用封面主色，无封面时回退主题主色。
 */
@Composable
private fun resolveLyricPalette(paletteColors: PaletteColors?): LyricPalette {
    val scheme = MaterialTheme.colorScheme
    val pal = paletteColors?.takeIf { it != PaletteColors() }
    return LyricPalette(
        sung = scheme.primary,
        unsung = scheme.onSurface.copy(alpha = 0.45f),
        glow = pal?.primary ?: scheme.primary,
    )
}

/**
 * 高级歌词项 - 「静谧辉光」层次渲染
 */
@Composable
private fun AdvancedLyricItem(
    lyricLine: LyricLineData,
    isCurrent: Boolean,
    lyricPalette: LyricPalette,
    karaokeEnabled: Boolean = true,
    charTimings: List<CharTiming> = emptyList(),
    translatedCharTimings: List<CharTiming> = emptyList(),
    lineStartMs: Long = 0L,
    lineEndMs: Long = 0L,
    currentPosition: Long = 0L,
    isPlaying: Boolean = true,
    displayMode: DisplayMode,
    originalTextSize: Int = 14,
    translatedTextSize: Int = 14,
    currentTimeTextSize: Int = 16,
    lineSpacing: Int = 6,
    alignment: LyricsAlignment = LyricsAlignment.CENTER,
    lineHorizontalPadding: Dp? = null,
    onClick: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro

    val translated = lyricLine.translatedText
    val lineSpacing = ((if (translated != null) 2 else 1) * lineSpacing).dp

    // 行级放大：由字号配置反推倍率（当前行字号 / 普通字号），钳制在上限内；
    // 切到当前行平滑放大、切走恢复。逐字只涂色，不再各自放大，避免叠加。
    val targetScale = if (isCurrent) {
        (currentTimeTextSize.toFloat() / originalTextSize.coerceAtLeast(1))
            .coerceIn(1f, LyricsPresentationParams.CURRENT_LINE_SCALE_MAX)
    } else {
        1f
    }
    val lineScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(
            durationMillis = LyricsPresentationParams.LINE_SCALE_TRANSITION_MS,
            easing = FastOutSlowInEasing,
        ),
        label = "CurrentLineScale",
    )

    val textAlign = when (alignment) {
        LyricsAlignment.LEFT -> TextAlign.Start
        LyricsAlignment.CENTER -> TextAlign.Center
        LyricsAlignment.RIGHT -> TextAlign.End
    }

    val horizontalAlignment = when (alignment) {
        LyricsAlignment.LEFT -> Alignment.Start
        LyricsAlignment.CENTER -> Alignment.CenterHorizontally
        LyricsAlignment.RIGHT -> Alignment.End
    }

    Surface(
        modifier = Modifier
            .padding(horizontal = lineHorizontalPadding ?: pBlock, vertical = lineSpacing)
            .graphicsLayer {
                scaleX = lineScale
                scaleY = lineScale
            }
            .clip(RoundedCornerShape(pCompact))
            .clickable { onClick() },
        color = Transparent,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = pCozy),
            horizontalAlignment = horizontalAlignment,
        ) {
            when (displayMode) {
                DisplayMode.LANG1 -> {
                    LyricText(
                        text = lyricLine.originalText,
                        isCurrent = isCurrent,
                        lyricPalette = lyricPalette,
                        karaokeEnabled = karaokeEnabled,
                        charTimings = charTimings,
                        lineStartMs = lineStartMs,
                        lineEndMs = lineEndMs,
                        currentPosition = currentPosition,
                        isPlaying = isPlaying,
                        textAlign = textAlign,
                        fontSize = originalTextSize.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    )
                }

                DisplayMode.LANG2 -> {
                    if (translated != null) {
                        LyricText(
                            text = translated,
                            isCurrent = isCurrent,
                            lyricPalette = lyricPalette,
                            karaokeEnabled = karaokeEnabled,
                            charTimings = translatedCharTimings,
                            lineStartMs = lineStartMs,
                            lineEndMs = lineEndMs,
                            currentPosition = currentPosition,
                            isPlaying = isPlaying,
                            textAlign = textAlign,
                            fontSize = translatedTextSize.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        )
                    } else {
                        LyricText(
                            text = lyricLine.originalText,
                            isCurrent = isCurrent,
                            lyricPalette = lyricPalette,
                            karaokeEnabled = karaokeEnabled,
                            charTimings = charTimings,
                            lineStartMs = lineStartMs,
                            lineEndMs = lineEndMs,
                            currentPosition = currentPosition,
                            isPlaying = isPlaying,
                            textAlign = textAlign,
                            fontSize = originalTextSize.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }

                DisplayMode.DUAL -> {
                    if (translated == null) {
                        LyricText(
                            text = lyricLine.originalText,
                            isCurrent = isCurrent,
                            lyricPalette = lyricPalette,
                            karaokeEnabled = karaokeEnabled,
                            charTimings = charTimings,
                            lineStartMs = lineStartMs,
                            lineEndMs = lineEndMs,
                            currentPosition = currentPosition,
                            isPlaying = isPlaying,
                            textAlign = textAlign,
                            fontSize = originalTextSize.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        )
                    } else {
                        LyricText(
                            text = lyricLine.originalText,
                            isCurrent = isCurrent,
                            lyricPalette = lyricPalette,
                            karaokeEnabled = karaokeEnabled,
                            charTimings = charTimings,
                            lineStartMs = lineStartMs,
                            lineEndMs = lineEndMs,
                            currentPosition = currentPosition,
                            isPlaying = isPlaying,
                            textAlign = textAlign,
                            fontSize = originalTextSize.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        )

                        Spacer(modifier = Modifier.height(pMicro))
                        LyricText(
                            text = translated,
                            isCurrent = isCurrent,
                            lyricPalette = lyricPalette,
                            karaokeEnabled = karaokeEnabled,
                            charTimings = translatedCharTimings,
                            lineStartMs = lineStartMs,
                            lineEndMs = lineEndMs,
                            currentPosition = currentPosition,
                            isPlaying = isPlaying,
                            textAlign = textAlign,
                            fontSize = translatedTextSize.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 歌词文本：当前行且开启逐字时使用卡拉 OK 渐变（含光晕/字符放大），
 * 否则保持整行样式；当前行始终带柔光晕。
 */
@Composable
private fun LyricText(
    text: String,
    isCurrent: Boolean,
    lyricPalette: LyricPalette,
    karaokeEnabled: Boolean,
    charTimings: List<CharTiming>,
    lineStartMs: Long,
    lineEndMs: Long,
    currentPosition: Long,
    isPlaying: Boolean,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    textAlign: TextAlign,
    modifier: Modifier = Modifier,
) {
    if (isCurrent && karaokeEnabled && text.isNotBlank()) {
        KaraokeLyricText(
            text = text,
            currentPosition = currentPosition,
            isPlaying = isPlaying,
            charTimings = charTimings,
            lineStartMs = lineStartMs,
            lineEndMs = lineEndMs,
            sungColor = lyricPalette.sung,
            unsungColor = lyricPalette.unsung,
            fontSize = fontSize,
            fontWeight = fontWeight,
            textAlign = textAlign,
            modifier = modifier,
        )
    } else {
        val baseColor = if (isCurrent) lyricPalette.sung else MaterialTheme.colorScheme.onSurface
        Box(modifier = modifier) {
            Text(
                text = text,
                color = baseColor,
                fontSize = fontSize,
                fontWeight = fontWeight,
                textAlign = textAlign,
            )
        }
    }
}

/**
 * 空歌词视图
 */
@Composable
private fun EmptyLyricsView(modifier: Modifier = Modifier) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(pSection),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_gallery_search_things),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.padding(bottom = pCozy),
        )

        Text(
            text = stringResource(Res.string.no_lyrics),
            style = typo.body,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        )
    }
}
