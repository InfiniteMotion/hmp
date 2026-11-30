package com.hmp.domain.lyrics

/**
 * 「静谧辉光」旗舰默认歌词呈现的视觉参数（纯常量与纯函数，可单测）。
 *
 * 渲染层（Android/Desktop）按此组参数实现；所有逐帧变化均在绘制阶段完成，
 * 参数本身不涉及任何平台 API。
 */
object LyricsPresentationParams {

    // ==================== 排版与层次 ====================

    /** 行切换动画时长（毫秒） */
    const val LINE_TRANSITION_MS = 250

    /** 聚焦窗口外（distance >= 2）文字模糊半径（dp）；以 [BASE_FONT_SIZE_SP] 为基准 */
    const val FAR_BLUR_RADIUS_DP = 2.5f

    /** 模糊半径的字号缩放基准（sp）：14sp 时取 [FAR_BLUR_RADIUS_DP] 原值 */
    const val BASE_FONT_SIZE_SP = 14f

    /** 字号缩放系数的下限/上限：字号 10~28sp 时避免糊成一团或看不出层次 */
    const val BLUR_SCALE_MIN = 0.7f
    const val BLUR_SCALE_MAX = 2.2f

    /** 滚动停止后恢复模糊的延迟（毫秒）：防抖，避免行间隔短时「糊—清—糊」闪烁 */
    const val BLUR_RESUME_DELAY_MS = 200L

    /**
     * 上下边缘渐隐占容器高度的比例（每侧）。
     *
     * 取消逐行距离模糊后，"远处淡化"全部由这里承担，所以范围比早期版本（0.15）大一倍：
     * 中间 40% 保持清晰，上下各 30% 逐步淡出。
     */
    const val EDGE_FADE_RATIO = 0.30f

    /** 当前行透明度 */
    const val CURRENT_ALPHA = 1f

    /** 距离衰减起始透明度（distance = 1 时） */
    const val DISTANCE_ALPHA_START = 0.7f

    /** 距离衰减透明度下限 */
    const val DISTANCE_ALPHA_MIN = 0.35f

    /** 距离衰减跨度：从 0.7 线性衰减到 0.35 所需行距 */
    const val DISTANCE_ALPHA_FADE_SPAN = 3

    // ==================== 当前行文字效果 ====================

    /** 光晕呼吸 alpha 下限/上限 */
    const val GLOW_ALPHA_MIN = 0.18f
    const val GLOW_ALPHA_MAX = 0.38f

    /** 光晕呼吸周期（毫秒） */
    const val GLOW_PERIOD_MS = 2600f

    /** 光晕模糊半径（dp） */
    const val GLOW_BLUR_RADIUS_DP = 12f

    // ==================== 当前行动效 ====================

    /**
     * 当前行整行放大的最大倍数（逐字只涂色、不放大，放大切换到行级）。
     * 实际倍率由字号配置（当前行字号 / 普通字号）反推，钳制在此上限内，避免设置差异过大。
     */
    const val CURRENT_LINE_SCALE_MAX = 1.5f

    /** 当前行放大进入/缩小的过渡时长（毫秒） */
    const val LINE_SCALE_TRANSITION_MS = 200

    // ==================== 纯函数 ====================

    /**
     * 距离透明度曲线：当前行 1f；distance=1 起 0.7 线性衰减至下限 0.35，
     * distance >= 1 + [DISTANCE_ALPHA_FADE_SPAN] 时钳制在下限。
     */
    fun distanceAlpha(distance: Int): Float {
        if (distance <= 0) return CURRENT_ALPHA
        val t = (distance - 1).toFloat() / DISTANCE_ALPHA_FADE_SPAN
        return (DISTANCE_ALPHA_START - (DISTANCE_ALPHA_START - DISTANCE_ALPHA_MIN) * t)
            .coerceIn(DISTANCE_ALPHA_MIN, DISTANCE_ALPHA_START)
    }

    /**
     * 距离模糊半径（dp）：当前行与上下行（distance 0/1）保持清晰，
     * 聚焦窗口外（distance >= 2）施加模糊。
     *
     * 半径按字号线性缩放：固定 dp 在 28sp 下几乎不可辨识，在 10sp 下又会糊成一团。
     * 以 [BASE_FONT_SIZE_SP] 为基准，系数钳制在 [BLUR_SCALE_MIN]~[BLUR_SCALE_MAX]。
     */
    fun blurRadiusDp(distance: Int, fontSizeSp: Float = BASE_FONT_SIZE_SP): Float {
        if (distance < 2) return 0f
        val scale = (fontSizeSp / BASE_FONT_SIZE_SP).coerceIn(BLUR_SCALE_MIN, BLUR_SCALE_MAX)
        return FAR_BLUR_RADIUS_DP * scale
    }

    /** 光晕呼吸 alpha：phase01 取 0..1（正弦相位归一化） */
    fun glowAlpha(phase01: Float): Float {
        val p = phase01.coerceIn(0f, 1f)
        return GLOW_ALPHA_MIN + (GLOW_ALPHA_MAX - GLOW_ALPHA_MIN) * p
    }
}
