package com.hearablemusic.player.ui.library.pages
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import coil3.compose.AsyncImage
import com.hearablemusic.player.ui.common.components.base.BackButton
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.design.typography.medium
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.LocalShellInsets
import com.hearablemusic.player.ui.common.layout.LocalWindowSizeInfo
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.layout.WindowWidthSizeClass
import com.hearablemusic.player.ui.common.util.activityViewModel
import com.hearablemusic.player.ui.common.viewmodel.PaletteColors
import com.hearablemusic.player.ui.common.viewmodel.ThemeViewModel
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.music_note_list
import com.hearablemusic.player.ui.generated.resources.play_all
import com.hearablemusic.player.ui.generated.resources.reco_empty_daily
import com.hearablemusic.player.ui.generated.resources.reco_empty_private
import com.hearablemusic.player.ui.generated.resources.reco_hero_private
import com.hearablemusic.player.ui.generated.resources.reco_label_daily
import com.hearablemusic.player.ui.generated.resources.reco_label_private
import com.hearablemusic.player.ui.generated.resources.reco_phase_evening_commute
import com.hearablemusic.player.ui.generated.resources.reco_phase_evening_leisure
import com.hearablemusic.player.ui.generated.resources.reco_phase_lunch
import com.hearablemusic.player.ui.generated.resources.reco_phase_morning_commute
import com.hearablemusic.player.ui.generated.resources.reco_phase_night
import com.hearablemusic.player.ui.generated.resources.reco_phase_today
import com.hearablemusic.player.ui.generated.resources.reco_phase_work
import com.hearablemusic.player.ui.library.viewmodel.RecommendListEffect
import com.hearablemusic.player.ui.library.viewmodel.RecommendListViewModel
import com.hearablemusic.player.ui.platform.rememberStatusBarsController
import com.hmp.domain.agent.card.RecommendItem
import com.hmp.domain.agent.card.RecommendSource
import com.hmp.domain.agent.card.TimePhase
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import com.hearablemusic.player.ui.common.navigation.Routes as NavRoutes

/**
 * G6 推荐列表二级页（每日推荐 / 私人推荐，同构）。
 *
 * 沉浸式版：进入即隐藏状态栏，种子曲封面全出血英雄区（时段大标题 + AI 总述 + 播放全部）
 * → **整页深色**（跟随封面基调，避免英雄区深、列表白的割裂）→ 无卡片底色的歌曲列表。
 *
 * 数据源 = MasterAgent 的固定转发流 `dailyRecommendList` / `privateRecommendList`（内部镜像 Hello 子代理）。
 * 三态：payload==null → 生成中；items 空 → 无数据；否则列表。
 */
@Composable
fun RecommendListScreen(
    source: RecommendSource,
    navController: NavBackStack<NavKey>,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pRow = proportional?.em(ProportionalSteps.ROW) ?: metrics.row
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    // 应用级实例：与 AppRoot 共用，避免 entry 级 VM 重复订阅播放流
    val themeViewModel: ThemeViewModel = activityViewModel()
    val viewModel: RecommendListViewModel = koinViewModel()

    // 入队/定位已在 VM；这里只消费导航效果
    LaunchedEffect(Unit) {
        viewModel.effect.collect { effect ->
            when (effect) {
                RecommendListEffect.NavigateToPlayer -> navController.add(NavRoutes.Player.Player)
            }
        }
    }

    // 沉浸式：进入本页隐藏状态栏（AppRoot 的 statusBarsPadding 随之归零，英雄区顶到屏幕最上沿）；
    // 退出恢复。Desktop 无系统状态栏 → 控制器为 null，自动跳过。
    val statusBars = rememberStatusBarsController()
    DisposableEffect(Unit) {
        statusBars?.hide()
        onDispose { statusBars?.show() }
    }

    // 唯一状态出口：payload 与按 trackId 展开后的渲染条目由 VM 提供，UI 不再直连仓库
    val uiState by viewModel.uiState.collectAsState()
    // VM 常驻订阅两个 app 级推荐流；本屏按导航参数选一份渲染。
    val data = if (source == RecommendSource.DAILY) uiState.daily else uiState.private
    val payload = data.payload
    val items = data.items

    // 种子曲封面取色 → 整页深色基调
    val seedUri = items.firstOrNull()?.musicInfo?.music?.albumArtUri?.takeIf { it.isNotBlank() }
    val palette by produceState(initialValue = PaletteColors(), seedUri) {
        value = runCatching { themeViewModel.paletteFor(seedUri) }.getOrDefault(PaletteColors())
    }

    // 整页底色：封面主色压暗（跟随封面基调，且保证是深色）
    val pageBg = lerp(palette.background, Color.Black, 0.5f)
    val ink = Color.White
    val inkSecondary = Color.White.copy(alpha = 0.72f)
    val inkTertiary = Color.White.copy(alpha = 0.52f)
    val dividerColor = Color.White.copy(alpha = 0.12f)
    val thumbBg = Color.White.copy(alpha = 0.08f)

    val label = if (source == RecommendSource.DAILY) {
        stringResource(Res.string.reco_label_daily, items.size)
    } else {
        stringResource(Res.string.reco_label_private, items.size)
    }
    val heroTitle = if (source == RecommendSource.DAILY) {
        phaseTitle(payload?.phase)
    } else {
        stringResource(Res.string.reco_hero_private)
    }

    Box(Modifier.fillMaxSize().background(pageBg)) {
        when {
            payload == null -> LoadingState(ink)

            items.isEmpty() -> EmptyState(source, inkSecondary, inkTertiary)

            else -> {
                // F14-T1 自适应：竖屏保持「全出血封面英雄区 + 下方列表」纵向堆叠；
                // 横屏改「左栏封面英雄区（通高）+ 右栏曲目列表」—— 封面在竖版堆叠下横屏要滚出
                // 一整屏才见列表，左右式让两者同屏各得其所。
                val isLandscape = LocalWindowSizeInfo.current.isLandscape
                if (isLandscape) {
                    Row(Modifier.fillMaxSize()) {
                        RecommendHero(
                            modifier = Modifier.weight(0.42f).fillMaxHeight(),
                            coverUri = seedUri,
                            label = label,
                            title = heroTitle,
                            overview = payload.overview,
                            scrim = pageBg,
                            ink = ink,
                            onBack = { navController.removeLastOrNull() },
                            onPlayAll = { viewModel.onPlayFrom(source, 0) },
                        )
                        LazyColumn(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                            itemsIndexed(items) { index, item ->
                                RecommendRow(
                                    item = item,
                                    titleColor = ink,
                                    secondaryColor = inkSecondary,
                                    tertiaryColor = inkTertiary,
                                    thumbBg = thumbBg,
                                    onClick = { viewModel.onPlayFrom(source, index) },
                                )
                                if (index != items.lastIndex) {
                                    Box(
                                        Modifier
                                            .padding(start = pRow, end = pCozy)
                                            .fillMaxWidth()
                                            .height(metrics.stroke.hairline)
                                            .background(dividerColor),
                                    )
                                }
                            }
                            item { Spacer(Modifier.height(pSection)) }
                        }
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item {
                            RecommendHero(
                                modifier = Modifier.fillParentMaxHeight(0.58f),
                                coverUri = seedUri,
                                label = label,
                                title = heroTitle,
                                overview = payload.overview,
                                scrim = pageBg,
                                ink = ink,
                                onBack = { navController.removeLastOrNull() },
                                onPlayAll = { viewModel.onPlayFrom(source, 0) },
                            )
                        }
                        itemsIndexed(items) { index, item ->
                            RecommendRow(
                                item = item,
                                titleColor = ink,
                                secondaryColor = inkSecondary,
                                tertiaryColor = inkTertiary,
                                thumbBg = thumbBg,
                                onClick = { viewModel.onPlayFrom(source, index) },
                            )
                            if (index != items.lastIndex) {
                                Box(
                                    Modifier
                                        .padding(start = pRow, end = pCozy)
                                        .fillMaxWidth()
                                        .height(metrics.stroke.hairline)
                                        .background(dividerColor),
                                )
                            }
                        }
                        item { Spacer(Modifier.height(pSection)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendHero(
    modifier: Modifier,
    coverUri: String?,
    label: String,
    title: String,
    overview: String,
    scrim: Color,
    ink: Color,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val typo = LocalHmpTypo.current
    // 与 SubScreen 头部一致：Compact 16 / Medium 32 / Expanded 48
    val horizontalPadding = when (LocalWindowSizeInfo.current.widthSizeClass) {
        WindowWidthSizeClass.Expanded -> pBar
        WindowWidthSizeClass.Medium -> pBlock
        WindowWidthSizeClass.Compact -> pCozy
    }

    Box(modifier.fillMaxWidth()) {
        // ① 封面全出血
        if (coverUri != null) {
            AsyncImage(
                model = coverUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(Modifier.fillMaxSize().background(scrim))
        }

        // ② 同色系压暗渐变：顶部透出封面，底部实底（= 页面底色）保证文字可读且与列表无缝衔接
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.42f to scrim.copy(alpha = 0.45f),
                        0.72f to scrim.copy(alpha = 0.85f),
                        1f to scrim,
                    ),
                ),
        )

        // ③ 返回按钮：与其它二级页（SubScreen 头部）同款 —— BackButton + 相同内边距
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = horizontalPadding, top = LocalShellInsets.current.topInset + pCozy),
        ) {
            BackButton(onClick = onBack)
        }

        // ④ 文案 + 播放全部
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = pCozy, end = pCozy, bottom = pCozy),
        ) {
            Text(
                text = label,
                style = typo.footnote.medium(),
                color = ink.copy(alpha = 0.7f),
            )
            Spacer(Modifier.height(pMicro))
            Text(
                text = title,
                style = typo.headline,
                fontWeight = FontWeight.Bold,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (overview.isNotBlank()) {
                Spacer(Modifier.height(pCompact))
                Text(
                    text = overview,
                    style = typo.body,
                    color = ink.copy(alpha = 0.82f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(pCozy))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(ink)
                    .clickable(onClick = onPlayAll)
                    .padding(horizontal = pSection, vertical = pCompact),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.play_all),
                    style = typo.body.medium(),
                    color = scrim,
                )
            }
        }
    }
}

@Composable
private fun LoadingState(ink: Color) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = ink)
    }
}

@Composable
private fun EmptyState(source: RecommendSource, textColor: Color, iconColor: Color) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val typo = LocalHmpTypo.current
    Box(Modifier.fillMaxSize().padding(pBlock), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painter = painterResource(Res.drawable.music_note_list),
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(pBar),
            )
            Spacer(Modifier.height(pBase))
            Text(
                text = if (source == RecommendSource.DAILY) {
                    stringResource(Res.string.reco_empty_daily)
                } else {
                    stringResource(Res.string.reco_empty_private)
                },
                style = typo.body,
                color = textColor,
            )
        }
    }
}

@Composable
private fun RecommendRow(
    item: RecommendItem,
    titleColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    thumbBg: Color,
    onClick: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val typo = LocalHmpTypo.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = pCozy, vertical = pBase),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(pBar)
                .clip(RoundedCornerShape(pCompact))
                .background(thumbBg),
        ) {
            if (item.musicInfo.music.albumArtUri.isNotBlank()) {
                AsyncImage(
                    model = item.musicInfo.music.albumArtUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(pBase))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.musicInfo.music.title,
                style = typo.subtitle,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(pHair))
            Text(
                text = item.musicInfo.music.artist,
                style = typo.footnote,
                color = secondaryColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.reason.isNotBlank()) {
                Spacer(Modifier.height(pMicro))
                Text(
                    text = item.reason,
                    style = typo.footnote,
                    color = tertiaryColor,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 时段 → 英雄区大标题（表现层映射，放在 shared-ui，避免改动 shared 触发大模块重编译） */
@Composable
private fun phaseTitle(phase: TimePhase?): String = when (phase) {
    TimePhase.NIGHT -> stringResource(Res.string.reco_phase_night)
    TimePhase.MORNING_COMMUTE -> stringResource(Res.string.reco_phase_morning_commute)
    TimePhase.WORK -> stringResource(Res.string.reco_phase_work)
    TimePhase.LUNCH -> stringResource(Res.string.reco_phase_lunch)
    TimePhase.EVENING_COMMUTE -> stringResource(Res.string.reco_phase_evening_commute)
    TimePhase.EVENING_LEISURE -> stringResource(Res.string.reco_phase_evening_leisure)
    TimePhase.UNKNOWN, null -> stringResource(Res.string.reco_phase_today)
}
