package com.hearablemusic.player.ui.agent.shell

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.text.UiText
import com.hearablemusic.player.ui.common.text.asString
import com.hearablemusic.player.ui.common.text.asUiText
import com.hearablemusic.player.ui.common.util.rememberHapticFeedback
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.house
import com.hearablemusic.player.ui.generated.resources.house_fill
import com.hearablemusic.player.ui.generated.resources.list_bullet
import com.hearablemusic.player.ui.generated.resources.person
import com.hearablemusic.player.ui.generated.resources.person_filled_viewfinder
import com.hearablemusic.player.ui.generated.resources.square_fill_grid_2x2
import com.hearablemusic.player.ui.generated.resources.square_grid_2x2
import com.hearablemusic.player.ui.generated.resources.tab_gallery
import com.hearablemusic.player.ui.generated.resources.tab_home
import com.hearablemusic.player.ui.generated.resources.tab_list
import com.hearablemusic.player.ui.generated.resources.tab_user
import com.hmp.domain.music.MusicInfo
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

private data class SidebarTabItem(
    val label: UiText,
    val selectedIcon: DrawableResource,
    val unselectedIcon: DrawableResource,
)

private val sidebarTabs = listOf(
    SidebarTabItem(Res.string.tab_home.asUiText(), Res.drawable.house_fill, Res.drawable.house),
    SidebarTabItem(Res.string.tab_gallery.asUiText(), Res.drawable.square_fill_grid_2x2, Res.drawable.square_grid_2x2),
    SidebarTabItem(Res.string.tab_list.asUiText(), Res.drawable.list_bullet, Res.drawable.list_bullet),
    SidebarTabItem(Res.string.tab_user.asUiText(), Res.drawable.person_filled_viewfinder, Res.drawable.person),
)

/**
 * 融合侧边栏：NavigationRail + 迷你播放控制
 * 仅在 Medium (600–840dp) 手机横屏模式下使用，替代 BottomFusionBar，
 * 将所有操作集中到左侧，最大化内容区域的垂直空间。
 */
@Composable
fun FusionSidebar(
    selectedTabIndex: Int,
    currentMusic: MusicInfo?,
    isPlaying: Boolean,
    onTabSelected: (Int) -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pBlock = proportional?.em(ProportionalSteps.BLOCK) ?: metrics.block
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pRow = proportional?.em(ProportionalSteps.ROW) ?: metrics.row
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val haptic = rememberHapticFeedback()

    Column(
        modifier = modifier
            .width(pRow)
            .fillMaxHeight()
            .padding(vertical = pCozy),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        // 导航 Tab 区域
        sidebarTabs.forEachIndexed { index, tab ->
            val isSelected = index == selectedTabIndex
            val iconTint = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }

            Box(
                modifier = Modifier
                    .size(pBar)
                    .clip(RoundedCornerShape(pBase))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        haptic.performClick()
                        onTabSelected(index)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(
                        if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                    ),
                    contentDescription = tab.label.asString(),
                    tint = iconTint,
                    modifier = Modifier.size(pSection),
                )
            }
        }

        // 迷你播放封面（无播放时隐藏）
        if (currentMusic != null) {
            val coverRotation = remember { Animatable(0f) }
            LaunchedEffect(isPlaying) {
                if (!isPlaying) return@LaunchedEffect
                while (true) {
                    val current = coverRotation.value % 360f
                    val remaining = 360f - current
                    val durationMillis = ((remaining / 360f) * 8000f).toInt().coerceAtLeast(1)
                    coverRotation.animateTo(
                        targetValue = 360f,
                        animationSpec = tween(durationMillis = durationMillis, easing = LinearEasing),
                    )
                    coverRotation.snapTo(0f)
                }
            }

            Box(
                modifier = Modifier
                    .size(pBlock)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onOpenPlayer() },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = currentMusic.music.albumArtUri,
                    contentDescription = currentMusic.music.title,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                        .graphicsLayer { rotationZ = coverRotation.value },
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
}
