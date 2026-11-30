package com.hmp.domain.lyrics

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LyricsPresentationParamsTest {

    @Test
    fun distanceAlpha_currentLineIsOne() {
        assertEquals(1f, LyricsPresentationParams.distanceAlpha(0))
        assertEquals(1f, LyricsPresentationParams.distanceAlpha(-1))
    }

    @Test
    fun distanceAlpha_startsAtMaxAndFadesToMin() {
        assertEquals(LyricsPresentationParams.DISTANCE_ALPHA_START, LyricsPresentationParams.distanceAlpha(1))
        val mid = LyricsPresentationParams.distanceAlpha(2)
        assertTrue(mid < LyricsPresentationParams.DISTANCE_ALPHA_START)
        assertTrue(mid > LyricsPresentationParams.DISTANCE_ALPHA_MIN)
        assertEquals(LyricsPresentationParams.DISTANCE_ALPHA_MIN, LyricsPresentationParams.distanceAlpha(4))
        assertEquals(LyricsPresentationParams.DISTANCE_ALPHA_MIN, LyricsPresentationParams.distanceAlpha(10))
    }

    @Test
    fun distanceAlpha_isMonotonicallyDecreasing() {
        var previous = 1f
        for (d in 1..8) {
            val current = LyricsPresentationParams.distanceAlpha(d)
            assertTrue(current <= previous)
            previous = current
        }
    }

    @Test
    fun blurRadius_centerThreeRowsStaySharp() {
        assertEquals(0f, LyricsPresentationParams.blurRadiusDp(0))
        assertEquals(0f, LyricsPresentationParams.blurRadiusDp(1))
        assertEquals(LyricsPresentationParams.FAR_BLUR_RADIUS_DP, LyricsPresentationParams.blurRadiusDp(2))
        assertEquals(LyricsPresentationParams.FAR_BLUR_RADIUS_DP, LyricsPresentationParams.blurRadiusDp(5))
    }

    @Test
    fun blurRadius_scalesWithFontSize() {
        // 基准字号取原值
        assertEquals(
            LyricsPresentationParams.FAR_BLUR_RADIUS_DP,
            LyricsPresentationParams.blurRadiusDp(2, LyricsPresentationParams.BASE_FONT_SIZE_SP),
        )
        // 小字号：按比例缩小，不低于下限
        val small = LyricsPresentationParams.blurRadiusDp(2, 10f)
        assertTrue(small < LyricsPresentationParams.FAR_BLUR_RADIUS_DP)
        assertTrue(small >= LyricsPresentationParams.FAR_BLUR_RADIUS_DP * LyricsPresentationParams.BLUR_SCALE_MIN - 0.001f)
        // 大字号：按比例放大，不超过上限
        val large = LyricsPresentationParams.blurRadiusDp(2, 28f)
        assertTrue(large > LyricsPresentationParams.FAR_BLUR_RADIUS_DP)
        assertTrue(large <= LyricsPresentationParams.FAR_BLUR_RADIUS_DP * LyricsPresentationParams.BLUR_SCALE_MAX + 0.001f)
    }

    @Test
    fun blurRadius_sharpRowsStaySharpAtAnyFontSize() {
        for (size in listOf(10f, 14f, 20f, 28f)) {
            assertEquals(0f, LyricsPresentationParams.blurRadiusDp(0, size))
            assertEquals(0f, LyricsPresentationParams.blurRadiusDp(1, size))
        }
    }

    @Test
    fun blurRadius_isMonotonicallyNonDecreasingWithDistance() {
        var previous = 0f
        for (d in 0..8) {
            val current = LyricsPresentationParams.blurRadiusDp(d, 20f)
            assertTrue(current >= previous)
            previous = current
        }
    }

    @Test
    fun glowAlpha_lerpsBetweenMinAndMax() {
        assertEquals(LyricsPresentationParams.GLOW_ALPHA_MIN, LyricsPresentationParams.glowAlpha(0f))
        assertEquals(LyricsPresentationParams.GLOW_ALPHA_MAX, LyricsPresentationParams.glowAlpha(1f))
        val mid = LyricsPresentationParams.glowAlpha(0.5f)
        assertTrue(abs(mid - (LyricsPresentationParams.GLOW_ALPHA_MIN + LyricsPresentationParams.GLOW_ALPHA_MAX) / 2f) < 0.001f)
    }

    @Test
    fun currentLineScaleMax_isReasonable() {
        assertTrue(LyricsPresentationParams.CURRENT_LINE_SCALE_MAX > 1f)
        assertTrue(LyricsPresentationParams.CURRENT_LINE_SCALE_MAX < 2f)
    }
}
