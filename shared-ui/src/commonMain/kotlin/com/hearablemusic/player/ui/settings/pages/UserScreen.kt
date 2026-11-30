package com.hearablemusic.player.ui.settings.pages
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.hearablemusic.player.ui.common.components.HeaderBlurWindow
import com.hearablemusic.player.ui.common.components.base.HMPCard
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.LocalShellInsets
import com.hearablemusic.player.ui.common.layout.LocalWindowSizeInfo
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.layout.WindowWidthSizeClass
import com.hearablemusic.player.ui.common.navigation.Routes
import com.hearablemusic.player.ui.common.text.UiText
import com.hearablemusic.player.ui.common.text.asString
import com.hearablemusic.player.ui.common.text.asUiText
import com.hearablemusic.player.ui.common.util.activityViewModel
import com.hearablemusic.player.ui.common.util.rememberHapticFeedback
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.agent_ai_memory_log_title
import com.hearablemusic.player.ui.generated.resources.ai_services
import com.hearablemusic.player.ui.generated.resources.audio_effects
import com.hearablemusic.player.ui.generated.resources.backup_settings
import com.hearablemusic.player.ui.generated.resources.chevron_right
import com.hearablemusic.player.ui.generated.resources.enrich
import com.hearablemusic.player.ui.generated.resources.externaldrive
import com.hearablemusic.player.ui.generated.resources.feature_agent_monitor
import com.hearablemusic.player.ui.generated.resources.hello
import com.hearablemusic.player.ui.generated.resources.icloud
import com.hearablemusic.player.ui.generated.resources.identify_song
import com.hearablemusic.player.ui.generated.resources.library_settings
import com.hearablemusic.player.ui.generated.resources.list_bullet
import com.hearablemusic.player.ui.generated.resources.list_bullet_circle
import com.hearablemusic.player.ui.generated.resources.lyrics_settings
import com.hearablemusic.player.ui.generated.resources.master
import com.hearablemusic.player.ui.generated.resources.music
import com.hearablemusic.player.ui.generated.resources.music_note_list
import com.hearablemusic.player.ui.generated.resources.person
import com.hearablemusic.player.ui.generated.resources.profile_settings
import com.hearablemusic.player.ui.generated.resources.radiowaves
import com.hearablemusic.player.ui.generated.resources.settings_group_ai
import com.hearablemusic.player.ui.generated.resources.settings_group_appearance
import com.hearablemusic.player.ui.generated.resources.settings_group_data
import com.hearablemusic.player.ui.generated.resources.slider_vertical_3
import com.hearablemusic.player.ui.generated.resources.theme_customization
import com.hearablemusic.player.ui.generated.resources.title_user_usage_data
import com.hearablemusic.player.ui.platform.PlaybackController
import com.hearablemusic.player.ui.player.components.MiniPlayerSafeSpacer
import com.hearablemusic.player.ui.settings.components.ProfileUsageCard
import com.hearablemusic.player.ui.settings.components.buildListeningHeatmapFromDurations
import com.hearablemusic.player.ui.settings.viewmodel.SettingsViewModel
import com.hearablemusic.player.ui.settings.viewmodel.UserUsageDataViewModel
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject

internal data class SettingsEntry(
    val title: UiText,
    val icon: DrawableResource,
    val route: NavKey,
)

internal data class SettingsGroup(
    val title: UiText,
    val entries: List<SettingsEntry>,
)

/**
 * 设置项按领域分组，一组一张卡片（2026-11-30 用户决议）。
 *
 * 分组口径：数据 / 外观播放 / AI。Agent 专有名保持英文（与 AIScreen 的四宫格一致），
 * 不新增翻译键；音效条目由 [visibleSettingsGroups] 按平台过滤。
 */
internal val settingsGroups: List<SettingsGroup> = listOf(
    SettingsGroup(
        title = Res.string.settings_group_data.asUiText(),
        entries = listOf(
            SettingsEntry(Res.string.library_settings.asUiText(), Res.drawable.music, Routes.Settings.LibrarySettings),
            SettingsEntry(Res.string.profile_settings.asUiText(), Res.drawable.person, Routes.Settings.ProfileSettings),
            SettingsEntry(Res.string.title_user_usage_data.asUiText(), Res.drawable.list_bullet_circle, Routes.UserData.UserUsageData),
            SettingsEntry(Res.string.backup_settings.asUiText(), Res.drawable.externaldrive, Routes.Settings.BackupSettings),
        ),
    ),
    SettingsGroup(
        title = Res.string.settings_group_appearance.asUiText(),
        entries = listOf(
            SettingsEntry(Res.string.theme_customization.asUiText(), Res.drawable.slider_vertical_3, Routes.Custom.Custom),
            SettingsEntry(Res.string.audio_effects.asUiText(), Res.drawable.identify_song, Routes.Player.AudioEffects),
            SettingsEntry(Res.string.lyrics_settings.asUiText(), Res.drawable.music_note_list, Routes.Settings.LyricsSettings),
        ),
    ),
    SettingsGroup(
        title = Res.string.settings_group_ai.asUiText(),
        entries = listOf(
            SettingsEntry(Res.string.ai_services.asUiText(), Res.drawable.icloud, Routes.AI.AI),
            SettingsEntry(Res.string.feature_agent_monitor.asUiText(), Res.drawable.list_bullet_circle, Routes.Settings.AgentMonitor),
            SettingsEntry(UiText.Raw("Master"), Res.drawable.master, Routes.AI.AgentConfig("master")),
            SettingsEntry(UiText.Raw("Hello"), Res.drawable.hello, Routes.AI.AgentConfig("hello")),
            SettingsEntry(UiText.Raw("Enrich"), Res.drawable.enrich, Routes.AI.AgentConfig("enrich")),
            SettingsEntry(UiText.Raw("Radio"), Res.drawable.radiowaves, Routes.AI.AgentConfig("radio")),
            SettingsEntry(Res.string.agent_ai_memory_log_title.asUiText(), Res.drawable.list_bullet, Routes.Settings.AuditLog),
        ),
    ),
)

/**
 * 设置页可见项，按领域分组。
 *
 * Desktop/iOS 的音效是空桩（`PlaybackController.audioEffectsSupported=false`），
 * 按 §九 决策 5 从 UI 撤下入口，避免误导。
 */
internal fun visibleSettingsGroups(audioEffectsSupported: Boolean): List<SettingsGroup> = settingsGroups.map { group ->
    group.copy(
        entries = group.entries.filter { it.route != Routes.Player.AudioEffects || audioEffectsSupported },
    )
}.filter { it.entries.isNotEmpty() }

/** 扁平视图：供“所有入口”口径的检查（含音效平台过滤）使用。 */
internal fun visibleSettingsEntries(audioEffectsSupported: Boolean): List<SettingsEntry> =
    visibleSettingsGroups(audioEffectsSupported).flatMap { it.entries }

@Composable
private fun SettingsGroupCard(
    group: SettingsGroup,
    navController: NavBackStack<NavKey>,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val haptic = rememberHapticFeedback()
    val typo = LocalHmpTypo.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(pCozy)) {
        Text(
            text = group.title.asString(),
            style = typo.subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HMPCard(contentPadding = Modifier.padding(all = 0.dp)) {
            group.entries.forEachIndexed { index, (title, icon, route) ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            haptic.performClick()
                            navController.add(route)
                        }
                        .padding(horizontal = pSection, vertical = pSection),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        modifier = Modifier.size(pSection),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = title.asString(),
                        style = typo.body,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Icon(
                        painter = painterResource(Res.drawable.chevron_right),
                        contentDescription = null,
                        modifier = Modifier.size(pCozy),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsListCards(
    navController: NavBackStack<NavKey>,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    val proportional = LocalProportionalScope.current
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val playbackController: PlaybackController = koinInject()
    val groups = visibleSettingsGroups(playbackController.audioEffectsSupported)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(pSection)) {
        groups.forEach { group ->
            SettingsGroupCard(group = group, navController = navController)
        }
    }
}

@Composable
fun UserScreen(
    settingsViewModel: SettingsViewModel = activityViewModel(),
    navController: NavBackStack<NavKey>,
    // 7.5 P1：activity 作用域共享实例 —— 与使用数据页共用一份，且不触发其画像加载（见 onScreenEnter）
    usageDataViewModel: UserUsageDataViewModel = activityViewModel(),
) {
    val userName by settingsViewModel.userName.collectAsState("")
    val avatarUri by settingsViewModel.avatarUri.collectAsState()
    // 7.5 P1：UserUsageDataViewModel 收成单一 uiState，这里同步改订阅（跨屏数据投影）
    val usageUiState by usageDataViewModel.uiState.collectAsState()
    val windowed = usageUiState.windowed
    val listeningData = usageUiState.recentListeningDurations

    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    // 底部让位：以 em(ROW) 为基准再叠一个 COMPACT 步长，略大于 Gallery 的纯 em(ROW)，
    // 补偿本页最后一个卡片之后没有列表项间距累积的差额。随窗口档缩放，
    // 避免横屏无底栏场景下 bottomInset 只留 2% 视口高而显得偏小。
    // 本页自绘标题栏不走 SubScreen，比例作用域为空时回退到壳层契约加固定补偿。
    val bottomGap = proportional?.em(ProportionalSteps.ROW + ProportionalSteps.COMPACT)
        ?: (LocalShellInsets.current.bottomInset + metrics.compact)
    // 抛弃 TabScreen：内容铺满整屏，顶部让出状态栏；滚进状态栏区的部分由镜像做失焦。
    val topInset = LocalShellInsets.current.topInset
    // 标题栏专用（userContent 是 lambda，里面的局部变量作用域到不了这里）
    val typography = LocalHmpTypo.current
    val titleSizeClass = LocalWindowSizeInfo.current.widthSizeClass
    val horizontalPaddingForTitle = when (titleSizeClass) {
        WindowWidthSizeClass.Expanded -> pBar
        WindowWidthSizeClass.Medium -> pBlock
        WindowWidthSizeClass.Compact -> pCozy
    }
    val userListState = rememberLazyListState()
    val userDensity = LocalDensity.current
    val userContent: @Composable () -> Unit = {
        val sizeClass = LocalWindowSizeInfo.current.widthSizeClass
        val isLandscape = LocalWindowSizeInfo.current.isLandscape
        val typo = LocalHmpTypo.current
        val horizontalPadding = when (sizeClass) {
            WindowWidthSizeClass.Expanded -> pBar
            WindowWidthSizeClass.Medium -> pBlock
            WindowWidthSizeClass.Compact -> pCozy
        }
        // D5-08：窗口是连续日历日、缺听歌的日子补零、列按真实星期对齐 —— 全在纯函数里做；
        // 毫秒 → 分钟的换算也收在同一层，UI 不再写业务换算。
        val heatmapGrid = remember(listeningData) {
            buildListeningHeatmapFromDurations(listeningData)
        }
        val haptic = rememberHapticFeedback()

        // 合成卡的数据：窗口无 analytics 时用 0，行为对齐旧版（旧版该区块整个不渲染）。
        val analytics = windowed.analytics
        val totalMinutesText = "${analytics?.totalListeningMinutes ?: 0}"
        val playCountText = "${analytics?.totalPlayCount ?: 0}"
        val skipCountText = "${analytics?.totalSkipCount ?: 0}"

        if (isLandscape) {
            Column(
                modifier = Modifier.fillMaxSize().padding(top = pSection),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ProfileUsageCard(
                    avatarUri = avatarUri,
                    totalMinutes = totalMinutesText,
                    playCount = playCountText,
                    skipCount = skipCountText,
                    heatmapGrid = heatmapGrid,
                    onUsageClick = {
                        haptic.performClick()
                        navController.add(Routes.UserData.UserUsageData)
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = pBlock),
                )
                Spacer(modifier = Modifier.height(pSection))
                SettingsListCards(
                    navController = navController,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = pBlock),
                )
                // 给全局融合底栏预留空间（壳层契约，含系统导航栏）
                Spacer(modifier = Modifier.height(bottomGap))
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(pSection),
                ) {
                    ProfileUsageCard(
                        avatarUri = avatarUri,
                        totalMinutes = totalMinutesText,
                        playCount = playCountText,
                        skipCount = skipCountText,
                        heatmapGrid = heatmapGrid,
                        onUsageClick = {
                            haptic.performClick()
                            navController.add(Routes.UserData.UserUsageData)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    SettingsListCards(navController = navController)
                }
                // 给全局融合底栏预留空间（壳层契约，含系统导航栏）
                MiniPlayerSafeSpacer(height = bottomGap)
            }
        }
    }
    // 顶栏高度实测：display 字号行高 ≠ em(BAR)，写死会让本页 overlay 比 List/Gallery 高一截，
    // 离焦裁切线也随之错位。与 ListScreen 同构，高度由标题行的实际内容撑出。
    val headerGap = pCozy
    var headerPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(userDensity) { headerPx.toDp() }
    val headerHeightPx = headerPx.toFloat()
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = userListState,
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    clipRect(top = headerHeightPx) {
                        this@drawWithContent.drawContent()
                    }
                },
            contentPadding = PaddingValues(top = headerHeight),
        ) {
            item(key = "user-content") { userContent() }
        }
        HeaderBlurWindow(
            mainState = userListState,
            height = headerHeight,
            contentPadding = PaddingValues(top = headerHeight),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            item(key = "user-content") { userContent() }
        }
        // 顶栏 overlay：昵称（头像在下方的使用数据卡里，点击头像进编辑）。
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onSizeChanged { headerPx = it.height },
        ) {
            Spacer(Modifier.height(topInset))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPaddingForTitle, vertical = headerGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 标题栏只放昵称（头像在下方的收听数据卡里）。
                if (userName.isNotBlank()) {
                    Text(
                        text = userName,
                        style = typography.display,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
