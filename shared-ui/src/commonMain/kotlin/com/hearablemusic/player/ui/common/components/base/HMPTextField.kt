package com.hearablemusic.player.ui.common.components.base

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.util.hazeStyleForIntensity
import com.hearablemusic.player.ui.common.util.hazeTintAlpha
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect

/**
 * HMP 基础搜索/输入框组件。
 *
 * 以 ChatScreen 对话输入框为 base，统一首页搜索条、搜索页输入框、对话页输入框的样式。
 * 三种使用模式：
 *   - 普通输入：传 [value] + [onValueChange]，可输入
 *   - 点击跳转：只传 [onClick]，渲染为静态搜索条（首页模式）
 *   - 带尾部：传 [trailingContent]（如发送按钮），外部自行 Row 组合
 *
 * 统一样式：
 *   - 背景 surfaceVariant 60% 半透明（不遮挡动态背景）
 *   - 边框 1dp outlineVariant
 *   - 圆角 corner.lg（响应式 token；比例作用域内改为相对容器高）
 *   - 高度：默认 `em(BAR)`（回退 `metrics.bar`）；`fillContainerHeight = true` 时由父容器比例分配
 */
@Composable
fun HMPTextField(
    value: String = "",
    onValueChange: (String) -> Unit = {},
    placeholder: String = "",
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    /**
     * 7.7 比例布局：为 `true` 时高度由父容器分配（`fillMaxHeight`），不再自己钉死一个
     * 档位高度；默认 `false` 保持旧行为，其它页面可逐屏迁移。
     */
    fillContainerHeight: Boolean = false,
    /**
     * 毛玻璃采样源。传 `LocalAppHazeState.current` 时输入框走毛玻璃（与底栏同一套），
     * 底色改用半透明 surface；默认 `null` 保持原有纯色底，其它页面零影响。
     */
    hazeState: HazeState? = null,
    onFocusChanged: (Boolean) -> Unit = {},
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    textStyle: TextStyle = LocalHmpTypo.current.body.copy(
        color = MaterialTheme.colorScheme.onSurface,
    ),
) {
    val metrics = LocalHmpMetrics.current
    val typo = LocalHmpTypo.current
    val proportional = LocalProportionalScope.current
    // 比例作用域内：圆角相对容器高、内边距相对容器宽；未接入的页面回退旧 token。
    // 圆角用「相对自身尺寸的百分比」，不写绝对 Dp：矮横窗下输入框可能只有 30dp 高，
    // 若用固定 18dp 会变成胶囊、与卡片圆角割裂；percentage 随框高一起收敛。
    val shape = proportional
        ?.let { RoundedCornerShape(percent = 36) }
        ?: RoundedCornerShape(metrics.cozy)
    val contentPadding = proportional?.w(0.014f) ?: metrics.base
    val bgColor = if (hazeState != null) {
        MaterialTheme.colorScheme.surface.copy(alpha = hazeTintAlpha())
    } else {
        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.15f)
    }
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val placeholderColor = MaterialTheme.colorScheme.onSurfaceVariant
    val placeholderStyle = typo.footnote

    val innerBox = Modifier
        // hazeEffect 绘制整个 node 的 bounds（不受 background(shape) 的圆角约束）：
        // 必须先把 node clip 到 shape，否则玻璃会在圆角外溢出直角。与底栏 .clip(capsuleShape) 同构。
        .clip(shape)
        .then(
            if (fillContainerHeight) {
                Modifier.fillMaxHeight()
            } else {
                Modifier.height(proportional?.em(ProportionalSteps.BAR) ?: metrics.bar)
            },
        )
        .then(
            if (hazeState != null) {
                Modifier.hazeEffect(
                    state = hazeState,
                    style = hazeStyleForIntensity(),
                )
            } else {
                Modifier
            },
        )
        .background(bgColor, shape)
        .border(metrics.stroke.thin, borderColor, shape)
        .padding(horizontal = contentPadding)

    Box(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .then(innerBox),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leadingContent?.invoke()
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        style = placeholderStyle,
                        color = placeholderColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (onClick == null) {
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        textStyle = textStyle,
                        singleLine = singleLine,
                        enabled = enabled,
                        keyboardOptions = keyboardOptions,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { onFocusChanged(it.isFocused) },
                    )
                }
            }
            trailingContent?.invoke()
        }
    }
}
