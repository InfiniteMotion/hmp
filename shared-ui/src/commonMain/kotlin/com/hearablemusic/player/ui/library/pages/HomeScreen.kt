package com.hearablemusic.player.ui.library.pages
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.hearablemusic.player.ui.agent.cards.CardStackTuning
import com.hearablemusic.player.ui.agent.cards.HelloCardCoverflow
import com.hearablemusic.player.ui.agent.cards.HelloSlideCardStack
import com.hearablemusic.player.ui.common.components.base.HMPCard
import com.hearablemusic.player.ui.common.components.base.HMPTextField
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.dialogs.viewmodel.DialogManagerViewModel
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.LocalShellInsets
import com.hearablemusic.player.ui.common.layout.LocalTopInset
import com.hearablemusic.player.ui.common.layout.LocalWindowSizeInfo
import com.hearablemusic.player.ui.common.layout.ProportionalBox
import com.hearablemusic.player.ui.common.layout.ProportionalScope
import com.hearablemusic.player.ui.common.util.LocalAppHazeState
import com.hearablemusic.player.ui.common.util.activityViewModel
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.ai_quota_exhausted_hint
import com.hearablemusic.player.ui.generated.resources.home_explore
import com.hearablemusic.player.ui.generated.resources.home_private_reco
import com.hearablemusic.player.ui.generated.resources.home_reco_unavailable
import com.hearablemusic.player.ui.generated.resources.home_recommended
import com.hearablemusic.player.ui.generated.resources.home_today_reco
import com.hearablemusic.player.ui.generated.resources.magnifyingglass
import com.hearablemusic.player.ui.generated.resources.play_all
import com.hearablemusic.player.ui.generated.resources.play_fill
import com.hearablemusic.player.ui.generated.resources.search_placeholder
import com.hearablemusic.player.ui.library.pages.components.FeatureEntryRow
import com.hearablemusic.player.ui.library.pages.components.RadioCard
import com.hearablemusic.player.ui.library.viewmodel.HomeEffect
import com.hearablemusic.player.ui.library.viewmodel.HomeViewModel
import com.hmp.domain.agent.card.AnchorContent
import com.hmp.domain.agent.card.AnniversaryContent
import com.hmp.domain.agent.card.DiscoverContent
import com.hmp.domain.agent.card.ForgottenContent
import com.hmp.domain.agent.card.RadioStatusContent
import com.hmp.domain.agent.card.RecommendContent
import com.hmp.domain.agent.card.RecommendListPayload
import com.hmp.domain.agent.card.RecommendSource
import com.hmp.domain.agent.card.SlideCard
import com.hmp.domain.agent.runtime.sub.radio.RadioCardState
import com.hmp.domain.agent.runtime.sub.radio.RadioState
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import com.hearablemusic.player.ui.common.navigation.Routes as NavRoutes

/**
 * 首页 —— 7.7 比例布局样板屏。
 *
 * **只用一页，不滚动**：视口尺寸确定，比例基准自上而下全部可用。以前是「内容撑出
 * 高度、装不下就滚」并靠 `when(widthDp)` 分档 + 安全余量防溢出；现在反过来，
 * 由视口按比例把高度分配给各区块，内容在分到的区块内缩放 / 裁切。
 *
 * 三套场景决定**拓扑**（组件共享、位置与显隐不同）：
 * - 紧凑竖屏：单列 4 区块；
 * - 紧凑横屏（手机横屏）：两栏，高度不足故省略「探索」区（特殊实现）；
 * - 非紧凑横屏：两栏完整版。
 *
 * 所有区块用 `weight` 分配（框架原生比例，不产生档位跳变）；页面 padding 用
 * `scope.w/h`；组件内部间距用 `scope.em`。底部留空是**独立区块**，读
 * [LocalShellInsets] 契约而非自写 padding —— 它在两栏之外，保证左右栏共享底部
 * 对齐，播放条不会压到 Hello 卡上，且播放开始 / 结束时整页不重排。
 */
@Composable
fun HomeScreen(
    navController: NavBackStack<NavKey>,
    viewModel: HomeViewModel = koinViewModel(),
) {
    // 两个推荐入口数据 + hello 桶额度 + 按 id 查曲目，全部经 HomeViewModel（7.5 P1 收尾）
    val homeState by viewModel.uiState.collectAsState()

    // 7.5 P1：查询、入队、定位、导航与额度拦截都收进 HomeViewModel，UI 只上送动作、收效果
    val dialogManager = activityViewModel<DialogManagerViewModel>().dialogManager
    val quotaExhaustedText = stringResource(Res.string.ai_quota_exhausted_hint)
    LaunchedEffect(quotaExhaustedText) {
        viewModel.effect.collect { effect ->
            when (effect) {
                HomeEffect.NavigateToPlayer -> navController.add(NavRoutes.Player.Player)

                HomeEffect.RadioQuotaExhausted -> dialogManager.showMessage(quotaExhaustedText)

                // 2026-11-14 决策 B：失败原因由 VM 在启动失败时带出，UI 只负责显示。
                is HomeEffect.RadioUnavailable -> dialogManager.showMessage(effect.reason)
            }
        }
    }

    val onSlideCardClick: (SlideCard) -> Unit = { card ->
        // 卡片点播只"追加进队列"、不替换：VM 内尾部追加（整队列去重）+ playAt 定位。
        // 不可用 addAllToPlaylistInOrder —— 它实际是整条替换并从首曲播起。
        when (val content = card.content) {
            is RecommendContent -> viewModel.onPlayCardTracks(listOf(content.trackId))

            is ForgottenContent -> viewModel.onPlayCardTracks(listOf(content.trackId))

            // 纪念日：PLAYLIST_CREATE 无单曲（trackId=0），其余直接播
            is AnniversaryContent ->
                if (content.trackId > 0L) viewModel.onPlayCardTracks(listOf(content.trackId))

            // 探索卡：整组入队，从第一首播起
            is DiscoverContent -> viewModel.onPlayCardTracks(content.trackIds)

            // 正在听卡 / 电台卡：进播放页
            is AnchorContent ->
                navController.add(NavRoutes.Player.Player)

            is RadioStatusContent ->
                navController.add(NavRoutes.Player.Player)

            // GREETING / ENRICH_TRACKING / NARRATIVE：暂不响应
            else -> Unit
        }
    }

    val content = HomeContent(
        navController = navController,
        dailyPayload = homeState.dailyPayload,
        privatePayload = homeState.privatePayload,
        radioState = homeState.radioState,
        radioCard = homeState.radioCard,
        helloQuotaBlocked = homeState.helloQuotaBlocked,
        onToggleRadio = viewModel::onToggleRadio,
        onOpenDaily = { navController.add(NavRoutes.Recommend.Daily) },
        onOpenPrivate = { navController.add(NavRoutes.Recommend.Private) },
        onPlayDaily = { viewModel.onPlayRecommend(RecommendSource.DAILY) },
        onPlayPrivate = { viewModel.onPlayRecommend(RecommendSource.PRIVATE) },
        onSearchClick = { navController.add(NavRoutes.Library.Search) },
        onSlideCardClick = onSlideCardClick,
    )

    val shell = LocalShellInsets.current
    ProportionalBox(modifier = Modifier.fillMaxSize()) { scope ->
        val windowSize = LocalWindowSizeInfo.current
        // 有融合侧栏时左侧已由侧栏分隔，只留小呼吸区；其余场景左右对称 5%。
        val startPadding = if (windowSize.useFusionSidebar) {
            scope.w(HomeLayout.FUSION_SIDEBAR_START_PADDING)
        } else {
            scope.w(HomeLayout.HORIZONTAL_PADDING)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = startPadding,
                    end = scope.w(HomeLayout.HORIZONTAL_PADDING),
                    // 7.7：AppRoot 全局下放状态栏让位，本页自己的顶栏要补回（Gallery 自定制栏同）。
                    top = LocalTopInset.current + scope.h(HomeLayout.TOP_PADDING),
                    bottom = scope.em(HomeLayout.BOTTOM_PADDING_EM),
                ),
        ) {
            // 内容区：剩下的高度全部交给场景布局，内部再按 weight 细分。
            Box(
                modifier = Modifier
                    .weight(1f - shell.bottomFraction)
                    .fillMaxWidth(),
            ) {
                when {
                    windowSize.isPhoneLandscape -> CompactLandscapeHome(content, scope)
                    windowSize.isLandscape -> WideLandscapeHome(content, scope)
                    else -> PortraitHome(content, scope)
                }
            }
            // 壳层让位：独立区块、跨两栏共享。始终保留，避免播放条显隐触发整页重排；
            // 它上方另有根容器统一提供的 em 呼吸区（BOTTOM_PADDING_EM）。
            Spacer(
                modifier = Modifier
                    .weight(shell.bottomFraction.coerceAtLeast(HomeLayout.MIN_WEIGHT))
                    .fillMaxWidth(),
            )
        }
    }
}

// ── 比例常量：全部是「占父容器 / 视口的比例」，没有绝对 Dp ──────────────────

private object HomeLayout {
    const val HORIZONTAL_PADDING = 0.05f

    /**
     * 融合侧栏场景（手机横屏）的左侧 padding：侧栏本身已经提供了视觉分隔，
     * 再按 5% 会叠成双份留白，卡片区域左侧看着空。
     */
    const val FUSION_SIDEBAR_START_PADDING = 0.02f
    const val TOP_PADDING = 0.03f

    /**
     * 内容与底部壳层之间的呼吸区（相对基准字号，横竖屏一致）。
     * 必须加在**根容器的统一 padding** 上：若放进某一栏内部，两栏底部就不齐了。
     */
    const val BOTTOM_PADDING_EM = 1.5f
    const val COLUMN_GAP = 0.03f

    /**
     * 全页统一卡间距（相对基准字号）。推荐区横向、推荐卡纵向、探索区横向 ——
     * **三处必须是同一个值**，否则同一屏里会出现三种间隙。
     */
    const val CARD_GAP_EM = 1.0f

    /**
     * 区块标题与下方内容的间距（相对基准字号）。**推荐区与探索区必须同值** ——
     * 不能写成 `weight`：两区块高度差很大，同样的比例会算出完全不同的绝对像素。
     */
    const val TITLE_CONTENT_GAP_EM = 1.0f

    const val MIN_WEIGHT = 0.001f
}

/**
 * 紧凑竖屏：单列 4 区块。weight 是相对占比，**最后一个区块直接到栏底**（不再留 TAIL）：
 * 底部留白只由 `LocalShellInsets` 承担，页面再叠一层会让内容够不到底。
 */
private object Portrait {
    const val SEARCH = 0.065f
    const val GAP = 0.025f
    const val HELLO = 0.425f
    const val RECOMMEND = 0.26f
    const val EXPLORE = 0.15f
}

/** 非紧凑横屏：左栏 Hello + 右栏 3 区块；两栏 weight 合计 0.97，余 0.03 为栏间距，右栏末尾到底 */
private object Wide {
    const val HELLO_WIDTH = 0.50f
    const val RIGHT_WIDTH = 0.47f
    const val SEARCH = 0.10f
    const val GAP = 0.04f
    const val RECOMMEND = 0.44f
    const val EXPLORE = 0.28f
}

/** 紧凑横屏：左栏用非 3D pager 且占更宽；右栏 3 区块，末尾到底 */
private object Compact {
    const val HELLO_WIDTH = 0.50f
    const val RIGHT_WIDTH = 0.47f
    const val SEARCH = 0.12f
    const val GAP = 0.04f
    const val RECOMMEND = 0.52f
    const val EXPLORE = 0.24f
}

/** 首页三套布局共享的内容与动作，避免三份页面代码。 */
private data class HomeContent(
    val navController: NavBackStack<NavKey>,
    val dailyPayload: RecommendListPayload?,
    val privatePayload: RecommendListPayload?,
    val radioState: RadioState?,
    val radioCard: RadioCardState,
    val helloQuotaBlocked: Boolean,
    val onToggleRadio: (Boolean) -> Unit,
    val onOpenDaily: () -> Unit,
    val onOpenPrivate: () -> Unit,
    val onPlayDaily: () -> Unit,
    val onPlayPrivate: () -> Unit,
    val onSearchClick: () -> Unit,
    val onSlideCardClick: (SlideCard) -> Unit,
)

// ── 三套场景拓扑：只决定「组件放在哪、占多少、显不显示」 ────────────────────

@Composable
private fun PortraitHome(content: HomeContent, scope: ProportionalScope) {
    Column(modifier = Modifier.fillMaxSize()) {
        SearchSection(content, Modifier.weight(Portrait.SEARCH).fillMaxWidth())
        Spacer(Modifier.weight(Portrait.GAP).fillMaxWidth())
        // Hello 卡与同屏其它组件**一致填满横向空间**（2026-11-15 核准）。
        // 平板竖屏屏幕接近方形、区块高只占 42.5%，满宽即必然宽扁 —— 这是几何约束，
        // 不再用 aspectRatio 限宽（限宽会造成左右留白、与搜索框/推荐卡不齐）。
        HelloSection(content, flatPager = true, modifier = Modifier.weight(Portrait.HELLO).fillMaxWidth())
        Spacer(Modifier.weight(Portrait.GAP).fillMaxWidth())
        RecommendSection(content, scope, Modifier.weight(Portrait.RECOMMEND).fillMaxWidth())
        Spacer(Modifier.weight(Portrait.GAP).fillMaxWidth())
        ExploreSection(content, scope, Modifier.weight(Portrait.EXPLORE).fillMaxWidth())
    }
}

@Composable
private fun WideLandscapeHome(content: HomeContent, scope: ProportionalScope) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(scope.w(HomeLayout.COLUMN_GAP)),
    ) {
        HelloSection(
            content,
            flatPager = false,
            modifier = Modifier.weight(Wide.HELLO_WIDTH).fillMaxHeight(),
        )
        Column(modifier = Modifier.weight(Wide.RIGHT_WIDTH).fillMaxHeight()) {
            SearchSection(content, Modifier.weight(Wide.SEARCH).fillMaxWidth())
            Spacer(Modifier.weight(Wide.GAP).fillMaxWidth())
            RecommendSection(content, scope, Modifier.weight(Wide.RECOMMEND).fillMaxWidth())
            Spacer(Modifier.weight(Wide.GAP).fillMaxWidth())
            ExploreSection(content, scope, Modifier.weight(Wide.EXPLORE).fillMaxWidth())
        }
    }
}

@Composable
private fun CompactLandscapeHome(content: HomeContent, scope: ProportionalScope) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(scope.w(HomeLayout.COLUMN_GAP)),
    ) {
        HelloSection(
            content,
            // 手机横屏改用竖屏那套非 3D pager；左栏加宽后卡片接近方形。
            flatPager = true,
            modifier = Modifier.weight(Compact.HELLO_WIDTH).fillMaxHeight(),
        )
        Column(modifier = Modifier.weight(Compact.RIGHT_WIDTH).fillMaxHeight()) {
            SearchSection(content, Modifier.weight(Compact.SEARCH).fillMaxWidth())
            Spacer(Modifier.weight(Compact.GAP).fillMaxWidth())
            RecommendSection(
                content,
                scope,
                Modifier.weight(Compact.RECOMMEND).fillMaxWidth(),
                // 手机横屏高度不足：省掉「为你推荐」标题，高度让给卡片
                showTitle = false,
            )
            Spacer(Modifier.weight(Compact.GAP).fillMaxWidth())
            // 2026-11-15 Android 实机修正：融合侧栏只有 4 个 Tab，不含探索三入口；全仓除
            // FeatureEntryRow 外仅 SearchScreen 有 Companion.Chat 入口。省略探索区会让
            // 「聊聊 / Agent 配置 / Agent 看板」在手机横屏完全不可达，故按更小比例保留。
            ExploreSection(
                content,
                scope,
                Modifier.weight(Compact.EXPLORE).fillMaxWidth(),
                // 同上：省掉「探索」标题，入口卡本身必须保留
                showTitle = false,
            )
        }
    }
}

// ── 区块组件：三套布局共享，尺寸全部由父容器的 weight 或 scope 比例决定 ───────

@Composable
private fun SearchSection(content: HomeContent, modifier: Modifier) {
    HomeSearchBar(
        onClick = content.onSearchClick,
        modifier = modifier,
        fillContainerHeight = true,
        hazeState = LocalAppHazeState.current,
    )
}

@Composable
private fun HelloSection(content: HomeContent, flatPager: Boolean, modifier: Modifier) {
    if (flatPager) {
        // 非 3D pager（Portrait 调参）：一次一张、邻卡整体越出视口；卡填满分到的
        // 区块，卡形由区块决定。竖屏与手机横屏共用（2026-11-15 Android 实机反馈）。
        HelloSlideCardStack(
            modifier = modifier,
            onCardClick = content.onSlideCardClick,
        )
    } else {
        // 3D 斜倚 coverflow（Landscape 调参）：仅非紧凑横屏使用。
        HelloCardCoverflow(
            modifier = modifier,
            tuning = CardStackTuning.Landscape,
            onCardClick = content.onSlideCardClick,
        )
    }
}

@Composable
private fun RecommendSection(
    content: HomeContent,
    scope: ProportionalScope,
    modifier: Modifier,
    /** 紧凑横屏高度不足时关闭：标题属装饰，卡片入口必须保留（R12）。 */
    showTitle: Boolean = true,
) {
    val typo = LocalHmpTypo.current
    Column(modifier = modifier) {
        if (showTitle) {
            Text(
                text = stringResource(Res.string.home_recommended),
                style = typo.headline,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
            )
            // 标题与内容用固定 em 间距（非 weight）：两区块高度不同，weight 会让绝对像素不一致
            Spacer(Modifier.height(scope.em(HomeLayout.TITLE_CONTENT_GAP_EM)))
        }
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(scope.em(HomeLayout.CARD_GAP_EM)),
        ) {
            // 电台卡保持正方形：不给 weight，宽度由行高经 aspectRatio(1f) 反推，
            // 剩余宽度全部给推荐卡列。三处卡间距统一取 CARD_GAP_EM。
            RadioCard(
                radioState = content.radioState,
                radioCard = content.radioCard,
                onToggleRadio = content.onToggleRadio,
                modifier = Modifier.fillMaxHeight(),
                fillContainerHeight = false,
                hazeState = LocalAppHazeState.current,
            )
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(scope.em(HomeLayout.CARD_GAP_EM)),
            ) {
                RecommendEntryCard(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    hazeState = LocalAppHazeState.current,
                    source = RecommendSource.DAILY,
                    payload = content.dailyPayload,
                    enabled = !content.helloQuotaBlocked,
                    onOpen = content.onOpenDaily,
                    onPlay = content.onPlayDaily,
                )
                RecommendEntryCard(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    hazeState = LocalAppHazeState.current,
                    source = RecommendSource.PRIVATE,
                    payload = content.privatePayload,
                    enabled = !content.helloQuotaBlocked,
                    onOpen = content.onOpenPrivate,
                    onPlay = content.onPlayPrivate,
                )
            }
        }
    }
}

@Composable
private fun ExploreSection(
    content: HomeContent,
    scope: ProportionalScope,
    modifier: Modifier,
    /** 紧凑横屏高度不足时关闭：标题属装饰，入口卡必须保留（R12）。 */
    showTitle: Boolean = true,
) {
    val typo = LocalHmpTypo.current
    Column(modifier = modifier) {
        if (showTitle) {
            Text(
                text = stringResource(Res.string.home_explore),
                style = typo.headline,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
            )
            // 与推荐区标题下间距同值（TITLE_CONTENT_GAP_EM）
            Spacer(Modifier.height(scope.em(HomeLayout.TITLE_CONTENT_GAP_EM)))
        }
        FeatureEntryRow(
            navController = content.navController,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            fillContainerHeight = true,
            // 与推荐区横向 / 纵向卡间距取同一个值（CARD_GAP_EM）
            cardGap = scope.em(HomeLayout.CARD_GAP_EM),
            hazeState = LocalAppHazeState.current,
        )
    }
}

/**
 * 首页搜索框：surfaceVariant 圆角容器 + 🔍 图标 + placeholder 文字，点击跳转 SearchScreen。
 * 高度由父容器的 weight 决定（`fillContainerHeight`），不再自己钉死档位高度。
 */
@Composable
private fun HomeSearchBar(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillContainerHeight: Boolean = false,
    hazeState: dev.chrisbanes.haze.HazeState? = null,
) {
    val metrics = LocalHmpMetrics.current
    val proportional = LocalProportionalScope.current
    val iconSize = proportional?.em(1.5f) ?: metrics.cozy
    val iconGap = proportional?.em(0.7f) ?: metrics.compact
    HMPTextField(
        onClick = onClick,
        placeholder = stringResource(Res.string.search_placeholder),
        modifier = modifier,
        fillContainerHeight = fillContainerHeight,
        hazeState = hazeState,
        leadingContent = {
            Icon(
                painter = painterResource(Res.drawable.magnifyingglass),
                contentDescription = null,
                modifier = Modifier.padding(end = iconGap).size(iconSize),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}

/**
 * G6：区域②右侧推荐入口卡（每日 / 私人）。
 *
 * 容器对齐 TitleWidget / User·Setting 页卡片：透明底 + `outlineVariant` 50% 描边 + `cozy` 档圆角。
 * 内容 = 标题 + 尾部播放按钮（无前置图标、无副文案、无指示箭头 —— 整卡可点，箭头冗余）。
 *
 * 三态：payload==null → 生成中（标题与播放按钮置灰，不可点）；已生成但空 → 不显示；否则正常。
 * 语义：点卡片 = 进二级页；播放按钮 = 直接播放整组。
 */
@Composable
private fun RecommendEntryCard(
    modifier: Modifier,
    hazeState: dev.chrisbanes.haze.HazeState? = null,
    source: RecommendSource,
    payload: RecommendListPayload?,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    enabled: Boolean = true,
) {
    val metrics = LocalHmpMetrics.current
    val proportional = LocalProportionalScope.current
    // 无数据（已生成但为空）→ 入口不显示
    if (payload != null && payload.items.isEmpty()) return

    val typo = LocalHmpTypo.current
    val ready = payload != null && payload.items.isNotEmpty()
    val actionable = ready && enabled
    val title = when (source) {
        RecommendSource.DAILY -> stringResource(Res.string.home_today_reco)
        RecommendSource.PRIVATE -> stringResource(Res.string.home_private_reco)
    }
    val cardPadding = proportional?.let {
        Modifier.padding(horizontal = it.em(0.9f), vertical = it.em(0.7f))
    } ?: Modifier.padding(horizontal = metrics.base, vertical = metrics.base)
    val textGap = proportional?.em(0.6f) ?: metrics.compact

    HMPCard(
        modifier = modifier
            .clickable(enabled = actionable) { onOpen() },
        contentPadding = cardPadding,
        hazeState = hazeState,
    ) {
        // 撑满卡片可用区并垂直居中：卡高由父容器 weight 决定，内容只有一行标题 + 圆形按钮。
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = typo.subtitle,
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    ready -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(textGap))
            if (enabled) {
                FilledIconButton(
                    onClick = { if (actionable) onPlay() },
                    enabled = actionable,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.play_fill),
                        contentDescription = stringResource(Res.string.play_all),
                    )
                }
            } else {
                Text(
                    text = stringResource(Res.string.home_reco_unavailable),
                    style = typo.caption,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
