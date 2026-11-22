package com.hearablemusic.player.ui.settings.pages
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.hearablemusic.player.ui.common.components.Avatar
import com.hearablemusic.player.ui.common.components.HeaderBlurWindow
import com.hearablemusic.player.ui.common.components.base.HMPCard
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.design.typography.medium
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.LocalTopInset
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
import com.hearablemusic.player.ui.generated.resources.externaldrive
import com.hearablemusic.player.ui.generated.resources.icloud
import com.hearablemusic.player.ui.generated.resources.identify_song
import com.hearablemusic.player.ui.generated.resources.library_settings
import com.hearablemusic.player.ui.generated.resources.list_bullet
import com.hearablemusic.player.ui.generated.resources.listening_insights
import com.hearablemusic.player.ui.generated.resources.lyrics_settings
import com.hearablemusic.player.ui.generated.resources.music
import com.hearablemusic.player.ui.generated.resources.music_note_list
import com.hearablemusic.player.ui.generated.resources.skipped_count
import com.hearablemusic.player.ui.generated.resources.slider_vertical_3
import com.hearablemusic.player.ui.generated.resources.sort_play_count
import com.hearablemusic.player.ui.generated.resources.square_fill_grid_2x2
import com.hearablemusic.player.ui.generated.resources.theme_customization
import com.hearablemusic.player.ui.generated.resources.title_user_usage_data
import com.hearablemusic.player.ui.generated.resources.total_listening_minutes
import com.hearablemusic.player.ui.platform.PlaybackController
import com.hearablemusic.player.ui.player.components.MiniPlayerSafeSpacer
import com.hearablemusic.player.ui.settings.components.ListeningChart
import com.hearablemusic.player.ui.settings.components.buildListeningHeatmapFromDurations
import com.hearablemusic.player.ui.settings.viewmodel.RecommendationViewModel
import com.hearablemusic.player.ui.settings.viewmodel.SettingsViewModel
import com.hearablemusic.player.ui.settings.viewmodel.UserUsageDataViewModel
import com.hmp.domain.agent.card.zhName
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

internal data class SettingsEntry(
    val title: UiText,
    val icon: DrawableResource,
    val route: NavKey,
)

internal val settingsItems = listOf(
    SettingsEntry(Res.string.theme_customization.asUiText(), Res.drawable.slider_vertical_3, Routes.Custom.Custom),
    SettingsEntry(Res.string.audio_effects.asUiText(), Res.drawable.identify_song, Routes.Player.AudioEffects),
    SettingsEntry(Res.string.ai_services.asUiText(), Res.drawable.icloud, Routes.AI.AI),
    SettingsEntry(Res.string.lyrics_settings.asUiText(), Res.drawable.music_note_list, Routes.Settings.LyricsSettings),
    SettingsEntry(Res.string.backup_settings.asUiText(), Res.drawable.externaldrive, Routes.Settings.BackupSettings),
    SettingsEntry(Res.string.library_settings.asUiText(), Res.drawable.music, Routes.Settings.LibrarySettings),
    // M6-T4：AI 伙伴操作审计日志入口
    SettingsEntry(Res.string.agent_ai_memory_log_title.asUiText(), Res.drawable.list_bullet, Routes.Settings.AuditLog),
)

/**
 * 设置页可见项。
 *
 * Desktop/iOS 的音效是空桩（`PlaybackController.audioEffectsSupported=false`），
 * 按 §九 决策 5 从 UI 撤下入口，避免误导。
 */
internal fun visibleSettingsEntries(audioEffectsSupported: Boolean): List<SettingsEntry> = settingsItems.filter { it.route != Routes.Player.AudioEffects || audioEffectsSupported }

@Composable
private fun SettingsListCard(
    navController: NavBackStack<NavKey>,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val haptic = rememberHapticFeedback()
    val typo = LocalHmpTypo.current
    val playbackController: PlaybackController = koinInject()
    val entries = visibleSettingsEntries(playbackController.audioEffectsSupported)
    HMPCard(
        modifier = modifier,
        contentPadding = Modifier.padding(vertical = pCompact),
    ) {
        entries.forEachIndexed { index, (title, icon, route) ->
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

@Composable
fun UserScreen(
    settingsViewModel: SettingsViewModel = activityViewModel(),
    recommendationViewModel: RecommendationViewModel = activityViewModel(),
    navController: NavBackStack<NavKey>,
    // 7.5 P1：activity 作用域共享实例 —— 与使用数据页共用一份，且不触发其画像加载（见 onScreenEnter）
    usageDataViewModel: UserUsageDataViewModel = activityViewModel(),
) {
    val userName by settingsViewModel.userName.collectAsState("")
    val avatarUri by settingsViewModel.avatarUri.collectAsState()
    val listeningData by recommendationViewModel.recentListeningDurations.collectAsState()
    // 7.5 P1：UserUsageDataViewModel 收成单一 uiState，这里同步改订阅（跨屏数据投影）
    val usageUiState by usageDataViewModel.uiState.collectAsState()
    val windowed = usageUiState.windowed

    /**
     * 这三个统计数字所属的时间窗口（D5-09）。
     *
     * 数据来自 `UserUsageDataViewModel`，其时间轴初值是 `MONTH` —— 于是卡片把最近 30 天的量
     * 标成「总听歌时长」，语义相反。现在范围跟着一起显示，读者知道这是窗口值。
     */
    val rangeLabel = usageUiState.timeRange.zhName()

    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pPanel = proportional?.em(ProportionalSteps.PANEL) ?: metrics.panel
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    // 抛弃 TabScreen：内容铺满整屏，顶部让出状态栏；滚进状态栏区的部分由镜像做失焦。
    val topInset = LocalTopInset.current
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

        val profileCard: @Composable () -> Unit = {
            HMPCard(
                modifier = Modifier
                    .clickable {
                        haptic.performClick()
                        navController.add(Routes.Settings.ProfileSettings)
                    },
                contentPadding = Modifier.padding(pCozy),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(aSize = pPanel.value.toInt(), imageUri = avatarUri)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        userName?.let {
                            Text(
                                text = it,
                                style = typo.displayL,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }
            }
        }

        if (isLandscape) {
            Column(
                modifier = Modifier.fillMaxSize().padding(top = pSection),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = pBlock)
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(pSection),
                ) {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(pSection)) {
                            profileCard()
                            SettingsListCard(navController = navController)
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    ) {
                        HMPCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight()
                                .clickable {
                                    haptic.performClick()
                                    navController.add(Routes.UserData.UserUsageData)
                                },
                            contentPadding = Modifier.padding(pSection),
                        ) {
                            Column(
                                verticalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(Res.string.listening_insights),
                                        style = typo.subtitle,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    // D5-09：这三个数字是窗口值，标签必须说清是哪个窗口
                                    Text(
                                        text = rangeLabel,
                                        style = typo.caption,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }

                                windowed.analytics?.let { a ->
                                    Column(verticalArrangement = Arrangement.spacedBy(pCompact)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.Bottom,
                                        ) {
                                            Column(horizontalAlignment = Alignment.Start) {
                                                Text(
                                                    text = stringResource(Res.string.total_listening_minutes),
                                                    style = typo.caption,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = "${a.totalListeningMinutes}",
                                                    style = typo.displayL,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(pCompact),
                                        ) {
                                            InsightPill(Modifier.weight(1f), stringResource(Res.string.sort_play_count), "${a.totalPlayCount}")
                                            InsightPill(Modifier.weight(1f), stringResource(Res.string.skipped_count), "${a.totalSkipCount}")
                                        }
                                    }
                                }

                                ListeningChart(grid = heatmapGrid)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(pBar))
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
                    profileCard()

                    HMPCard(
                        modifier = Modifier.fillMaxWidth()
                            .clickable {
                                haptic.performClick()
                                navController.add(Routes.UserData.UserUsageData)
                            },
                        contentPadding = Modifier.padding(vertical = pCozy),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = pCozy),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(Res.string.title_user_usage_data),
                                style = typo.subtitle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Icon(
                                painter = painterResource(Res.drawable.square_fill_grid_2x2),
                                contentDescription = null,
                                modifier = Modifier.size(pCozy),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.height(pCompact))
                        ListeningChart(grid = heatmapGrid)
                    }

                    SettingsListCard(navController = navController)
                }
                // 给全局悬浮音乐胶囊预留底部空间
                MiniPlayerSafeSpacer(height = pBar)
            }
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = userListState,
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    clipRect(top = with(userDensity) { topInset.toPx() }) {
                        this@drawWithContent.drawContent()
                    }
                },
            contentPadding = PaddingValues(top = topInset),
        ) {
            item(key = "user-content") { userContent() }
        }
        HeaderBlurWindow(
            mainState = userListState,
            height = topInset,
            contentPadding = PaddingValues(top = topInset),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            item(key = "user-content") { userContent() }
        }
    }
}

@Composable
private fun InsightPill(modifier: Modifier, label: String, value: String) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val typo = LocalHmpTypo.current
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(pBase),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
        ),
        border = BorderStroke(metrics.stroke.thin, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = pCozy, vertical = pCompact),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = typo.footnote.medium(),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = label,
                style = typo.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
