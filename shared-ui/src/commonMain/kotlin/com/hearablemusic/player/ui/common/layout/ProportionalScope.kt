package com.hearablemusic.player.ui.common.layout

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hearablemusic.player.ui.common.design.typography.HmpTypo
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo

/**
 * 7.7 比例布局基础设施（首页样板）。
 *
 * 规则：**容器边界测量一次，尺寸自上而下按比例传递**。子组件不查询"自己的宽高"
 * （那是自引用循环：`onSizeChanged` 拿到的是布局后的尺寸，有一帧延迟），而是读父容器
 * provide 的 [ProportionalScope]，用 `w()` / `h()` / `em()` 把比例换算成布局需要的 Dp。
 *
 * 与「全局 Density 等比缩放」的区别：这里每个容器都可以重新 provide 一层 scope，
 * 于是比例链逐层收敛到组件所在容器，而不是所有间距都乘同一个视口系数。
 *
 * 链顶边界：整条链唯一允许出现的绝对量是 [REFERENCE_SHORT_SIDE] 与 [MIN_TEXT_SCALE] /
 * [MAX_TEXT_SCALE]，用于防止超宽屏文字无限放大、超窄窗缩到不可读。除此之外业务侧
 * 不写绝对 Dp —— 区块划分用 `weight`（原生比例），间距用 `scope.w/h/em`。
 *
 * 渐进迁移：[LocalProportionalScope] 默认为 `null`，未接入的子树保持旧 token 行为。
 */
private const val REFERENCE_SHORT_SIDE = 720f
private const val MIN_TEXT_SCALE = 0.80f
private const val MAX_TEXT_SCALE = 1.25f

/**
 * 全局壳层与页面之间的**统一间距契约**。
 *
 * 状态栏让位与底部融合栏让位都属于「场景间距」：由壳层按当前场景（平台、有无底栏、
 * 横竖屏）算好，页面只读结果，不再各自拼凑 `LocalTopInset` + em 呼吸区 / `pBar` /
 * `pRow` 等多套算法。一般组件间距仍走 [ProportionalScope] 的 em/w/h，与本契约正交。
 *
 * 底栏由 `AppRoot` 在页面之上装配，页面不持有它；因此"底部留空"不能是页面自己的
 * padding，必须是壳层声明的，四个 Tab 统一读取，避免切 Tab 时高度不一致。
 */
@Immutable
data class ShellInsets(
    /** 系统状态栏让位（Dp）。页面自绘顶栏时读它把内容压到状态栏下方。 */
    val topInset: Dp = 0.dp,
    /**
     * 底部让位（Dp）：融合底栏（含系统导航栏）的实际高度，已按场景算好。
     * 页面滚动到底时用它让位，不再自己乘 `bottomFraction` 或叠加呼吸区。
     */
    val bottomInset: Dp = 0.dp,
    /** 底部让位占视口高度的比例（0–1），供按 weight 分配区块的场景使用（如首页）。 */
    val bottomFraction: Float = 0f,
)

val LocalShellInsets = staticCompositionLocalOf { ShellInsets() }

/**
 * 当前容器可用尺寸的比例作用域。
 *
 * @param width 父约束给出的最大宽度（已确定，非实测尺寸）
 * @param height 父约束给出的最大高度；滚动容器下退化为 [width]，避免 Infinity 参与运算
 * @param baseFont 基准字号的 Dp 值（**已剔除 fontScale**，只随窗口档变），`em()` 的锚点
 * @param textScale 字号相对设计基准的缩放系数，链顶 clamp 过
 */
@Immutable
data class ProportionalScope(
    val width: Dp,
    val height: Dp,
    val baseFont: Dp,
    val textScale: Float,
) {
    /** 相对当前容器宽 */
    fun w(fraction: Float): Dp = width * fraction

    /** 相对当前容器高 */
    fun h(fraction: Float): Dp = height * fraction

    /** 相对基准字号（叶子组件内边距、图标、触控目标下限用） */
    fun em(fraction: Float): Dp = baseFont * fraction
}

/** `null` = 尚未接入比例布局，调用方回退到旧 token，便于逐屏迁移。 */
val LocalProportionalScope = staticCompositionLocalOf<ProportionalScope?> { null }

/**
 * 组件内部节奏值的标准台阶（相对基准字号）。
 *
 * 取值 = 旧 12 档的 Compact 值 / 14dp（`baseFont` 在 Compact 档的实际值），是「旧档位 → 比例」的桥：
 * 迁移时把 `metrics.cozy` 换成 `scope.em(COZY)`：Compact 档精确复刻旧值（14×1.12≈15.7、
 * 14×3.44≈48），Medium / Expanded 则比旧档位小约 15–20%（因为旧档位在宽窗下是超线性的）。
 *
 * 新增组件时**只允许取这些台阶**，不要手写任意系数 —— 否则组件之间的节奏会重新散开。
 */
object ProportionalSteps {
    const val HAIR = 0.16f
    const val MICRO = 0.32f
    const val COMPACT = 0.56f
    const val BASE = 0.88f
    const val COZY = 1.12f
    const val SECTION = 1.68f
    const val BLOCK = 2.32f
    const val BAR = 3.44f
    const val ROW = 5.68f
    const val PANEL = 8.56f
    const val CARD = 14.32f
    const val HERO = 22.88f
}

/**
 * 建立一个比例作用域。
 *
 * 根节点包一次即可覆盖整屏；需要"组件相对自己所在区块"时，在区块内再包一层，
 * 并把 [scaleTypography] 设为 `false`（字阶已由上层缩放过，不重复乘）。
 *
 * @param scaleTypography 是否把 [LocalHmpTypo] 的 9 角色按 [ProportionalScope.textScale]
 *   等比缩放后 provide 给子树。**默认 `false`**：字号继续走 9 角色 × 3 窗口档，
 *   不叠第二层缩放 —— 否则 `textScale` 在手机竖屏 clamp 到 0.8，全应用字号会整体
 *   缩 20%，属回归。该开关保留给「逐屏验证过的页面」显式启用。
 */
@Composable
fun ProportionalBox(
    modifier: Modifier = Modifier,
    scaleTypography: Boolean = false,
    content: @Composable (ProportionalScope) -> Unit,
) {
    val typo = LocalHmpTypo.current
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier) {
        val shortSide = minOf(maxWidth.value, maxHeight.value)
        val boundedHeight = if (maxHeight.value.isInfinite()) maxWidth else maxHeight
        val scope = ProportionalScope(
            width = maxWidth,
            height = boundedHeight,
            // 布局基准**剔除无障碍字体缩放**：间距 / 图标 / 内边距属于布局节奏，不该随
            // fontScale 膨胀 —— 否则最大字体下内容放大 30%、而区块高度由 weight 分配不变，
            // 必然把文字挤出去（实测）。字号本身仍完整跟 fontScale（LocalHmpTypo 不动）。
            baseFont = with(density) { typo.body.fontSize.toDp() } / density.fontScale,
            textScale = (shortSide / REFERENCE_SHORT_SIDE).coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE),
        )
        CompositionLocalProvider(
            LocalProportionalScope provides scope,
            LocalHmpTypo provides if (scaleTypography) typo.scaled(scope.textScale) else typo,
        ) {
            content(scope)
        }
    }
}

private fun HmpTypo.scaled(factor: Float): HmpTypo = copy(
    micro = micro.scaled(factor),
    caption = caption.scaled(factor),
    footnote = footnote.scaled(factor),
    body = body.scaled(factor),
    subtitle = subtitle.scaled(factor),
    headline = headline.scaled(factor),
    title = title.scaled(factor),
    display = display.scaled(factor),
    displayL = displayL.scaled(factor),
)

private fun TextStyle.scaled(factor: Float): TextStyle = copy(
    fontSize = (fontSize.value * factor).sp,
    lineHeight = if (lineHeight.value.isNaN()) lineHeight else (lineHeight.value * factor).sp,
)
