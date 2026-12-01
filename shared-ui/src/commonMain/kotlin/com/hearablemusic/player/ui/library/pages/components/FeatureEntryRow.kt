package com.hearablemusic.player.ui.library.pages.components
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.hearablemusic.player.ui.common.components.base.HMPCard
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.design.typography.medium
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.util.HapticFeedbackHelper
import com.hearablemusic.player.ui.common.util.rememberHapticFeedback
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.feature_agent_config
import com.hearablemusic.player.ui.generated.resources.feature_agent_monitor
import com.hearablemusic.player.ui.generated.resources.feature_chat
import com.hearablemusic.player.ui.generated.resources.gearshape
import com.hearablemusic.player.ui.generated.resources.list_bullet_circle
import com.hearablemusic.player.ui.generated.resources.person_filled_viewfinder
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import com.hearablemusic.player.ui.common.navigation.Routes as NavRoutes

/**
 * 区域③：功能入口区 —— 横排等宽三卡（只保留图标 + 标题；标题 titleSmall）。
 *
 * | 聊聊  | 配置  | 看板  |
 *  Companion  AI.AI    Settings
 *  .Chat      .AI      .AgentMonitor
 */
@Composable
fun FeatureEntryRow(
    navController: NavBackStack<NavKey>,
    modifier: Modifier = Modifier,
    /** 7.7 比例布局：为 `true` 时每张入口卡填满分到的区块高度，不再由 `aspectRatio` 反推。 */
    fillContainerHeight: Boolean = false,
    /** 卡间距；调用方传值以保证与同屏其它卡间距相等，`null` 时取 1em。 */
    cardGap: Dp? = null,
    /** 毛玻璃采样源；传 `LocalAppHazeState.current` 开启，默认 null 保持原样。 */
    hazeState: HazeState? = null,
    haptic: HapticFeedbackHelper = rememberHapticFeedback(),
) {
    val metrics = LocalHmpMetrics.current
    val proportional = LocalProportionalScope.current
    // 默认按字号走：按容器宽算在窄右栏下只有 4dp，三张卡几乎贴在一起。
    val resolvedGap = cardGap ?: proportional?.em(1.0f) ?: metrics.cozy
    Row(
        modifier = modifier
            .fillMaxWidth(),
        // 同级卡间距：比例作用域内相对容器宽，否则沿用旧 token。
        horizontalArrangement = Arrangement.spacedBy(resolvedGap),
    ) {
        FeatureEntryCard(
            modifier = Modifier.weight(1f),
            fillContainerHeight = fillContainerHeight,
            hazeState = hazeState,
            iconResource = Res.drawable.person_filled_viewfinder,
            title = stringResource(Res.string.feature_chat),
            onClick = {
                haptic.performClick()
                navController.add(NavRoutes.Companion.Chat)
            },
        )
        FeatureEntryCard(
            modifier = Modifier.weight(1f),
            fillContainerHeight = fillContainerHeight,
            hazeState = hazeState,
            iconResource = Res.drawable.gearshape,
            title = stringResource(Res.string.feature_agent_config),
            onClick = {
                haptic.performClick()
                navController.add(NavRoutes.AI.AI)
            },
        )
        FeatureEntryCard(
            modifier = Modifier.weight(1f),
            fillContainerHeight = fillContainerHeight,
            hazeState = hazeState,
            iconResource = Res.drawable.list_bullet_circle,
            title = stringResource(Res.string.feature_agent_monitor),
            onClick = {
                haptic.performClick()
                navController.add(NavRoutes.Settings.AgentMonitor)
            },
        )
    }
}

/** 单张功能入口卡（只保留图标 + 标题） */
@Composable
private fun FeatureEntryCard(
    modifier: Modifier = Modifier,
    fillContainerHeight: Boolean = false,
    hazeState: HazeState? = null,
    iconResource: org.jetbrains.compose.resources.DrawableResource,
    title: String,
    onClick: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    val typo = LocalHmpTypo.current
    val proportional = LocalProportionalScope.current
    val innerGap = proportional?.em(0.5f) ?: metrics.compact
    val iconModifier = proportional?.let { Modifier.size(it.em(1.8f)) } ?: Modifier
    val cardPadding = proportional?.let {
        Modifier.padding(vertical = it.em(0.5f), horizontal = it.em(0.8f))
    } ?: Modifier.padding(vertical = metrics.cozy, horizontal = metrics.base)
    HMPCard(
        modifier = modifier
            .then(
                if (fillContainerHeight) {
                    Modifier.fillMaxHeight()
                } else {
                    Modifier.aspectRatio(1.2f)
                },
            )
            .clickable(onClick = onClick),
        contentPadding = cardPadding,
        hazeState = hazeState,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(iconResource),
                contentDescription = null,
                modifier = iconModifier,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(innerGap))
            Text(
                text = title,
                style = typo.footnote.medium(),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}
