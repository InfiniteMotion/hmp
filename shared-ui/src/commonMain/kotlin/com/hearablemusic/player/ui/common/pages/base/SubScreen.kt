package com.hearablemusic.player.ui.common.pages.base

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.hearablemusic.player.ui.common.components.base.BackButton
import com.hearablemusic.player.ui.common.design.animation.HmpMotion
import com.hearablemusic.player.ui.common.design.metrics.LayoutConstraints
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.layout.ProportionalBox
import com.hearablemusic.player.ui.common.layout.ProportionalSteps

@Composable
fun SubScreen(
    onBackClick: () -> Unit,
    title: String? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val typo = LocalHmpTypo.current
    var visible by rememberSaveable { mutableStateOf(false) }

    val currentContent by rememberUpdatedState(content)
    val currentTitle by rememberUpdatedState(title)

    // 启动动画
    LaunchedEffect(Unit) {
        visible = true
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(
            animationSpec = HmpMotion.enter(),
        ),
        exit = fadeOut(
            animationSpec = HmpMotion.exit(),
        ),
    ) {
        // 7.7 比例布局：两级作用域 —— pageScope 供标题栏，contentScope 供子页内容
        // （内容区已扣掉标题栏，基准更准）。内层必须 scaleTypography = false，否则字阶被缩两次。
        ProportionalBox(modifier = Modifier.fillMaxSize()) { pageScope ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(top = pageScope.em(ProportionalSteps.COZY)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = pageScope.w(SUBSCREEN_H_PADDING))
                        .fillMaxWidth(),
                ) {
                    // 返回按钮（与右侧按钮垂直居中对齐）
                    Box(modifier = Modifier.align(Alignment.CenterStart)) {
                        BackButton(onClick = onBackClick)
                    }

                    // 标题（如果提供）
                    currentTitle?.let {
                        Text(
                            text = it,
                            style = typo.headline,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.sizeIn(maxWidth = LayoutConstraints.PanelMaxWidth)
                                .align(Alignment.Center),
                        )
                    }
                    // 右侧与返回按钮对称的操作按钮（可选）
                    trailingContent?.let { content ->
                    }
                }

                // 主内容区域
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    ProportionalBox(
                        modifier = Modifier.fillMaxSize(),
                        scaleTypography = false,
                    ) { contentScope ->
                        Column(
                            verticalArrangement = Arrangement.Top,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            currentContent()
                        }
                    }
                }
            }
        }
    }
}

/**
 * 标题栏水平 padding（相对页面宽）。对应旧的 Expanded `bar` / Medium `block` / Compact `cozy`
 * 三档：1200dp×4%≈48 / 800dp×4%=32 / 360dp×4%≈14.4，与旧档位基本一致。
 */
private const val SUBSCREEN_H_PADDING = 0.04f
