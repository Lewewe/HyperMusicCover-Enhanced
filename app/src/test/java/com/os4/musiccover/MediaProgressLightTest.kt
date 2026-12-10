// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover

import org.junit.Assert.*
import org.junit.Test

class MediaProgressLightTest {
    @Test fun lightGrowsThenHoldsWithoutAStartJump() {
        assertEquals(0f, MediaProgressLight.growth(0f), 0f)
        assertEquals(0.5f, MediaProgressLight.growth(0.105f), 0.0001f)
        assertEquals(1f, MediaProgressLight.growth(0.21f), 0.0001f)
        assertEquals(1f, MediaProgressLight.growth(0.9f), 0f)
        assertEquals(0f, MediaProgressLight.growth(Float.NaN), 0f)
    }

    @Test fun glowStaysBehindTheHeadAndBothEndsFadeToTransparent() {
        for (behind in listOf(-20f, -1f, 0f)) for (across in -40..40) {
            assertEquals(0f, MediaProgressLight.alpha(behind, across.toFloat()), 0f)
        }
        assertTrue(MediaProgressLight.alpha(0.001f, 0f) < 0.00001f)
        assertTrue(MediaProgressLight.alpha(0.5f, 0f) < MediaProgressLight.alpha(1f, 0f))
        assertEquals(0f, MediaProgressLight.alpha(MediaProgressLight.LENGTH_DP, 0f), 0f)
        assertTrue(MediaProgressLight.alpha(MediaProgressLight.LENGTH_DP - 0.1f, 0f) < 0.001f)
    }

    @Test fun coneWidensBehindTheHeadAndFallsOffSmoothlyAcrossIt() {
        val nearRatio = MediaProgressLight.alpha(8f, 8f) / MediaProgressLight.alpha(8f, 0f)
        val backRatio = MediaProgressLight.alpha(40f, 8f) / MediaProgressLight.alpha(40f, 0f)
        assertTrue(backRatio > nearRatio * 3f)
        assertTrue(MediaProgressLight.alpha(20f, 0f) > MediaProgressLight.alpha(20f, 5f))
        assertTrue(MediaProgressLight.alpha(20f, 5f) > MediaProgressLight.alpha(20f, 10f))
        assertEquals(MediaProgressLight.alpha(20f, 5f), MediaProgressLight.alpha(20f, -5f), 0f)
    }

    @Test fun visibleLightBeginsNearItsInsetInsteadOfAfterAnotherLongRamp() {
        // Sample just outside the 4dp solid fill, where a long ramp creates a visible dark gap.
        assertTrue(MediaProgressLight.alpha(1f, 2.5f) > 0.02f)
        assertTrue(MediaProgressLight.alpha(2f, 2.5f) > 0.07f)
    }

    @Test fun visibleLightMatchesTheMeasuredColorOsPeakAndHalfMaximumWidth() {
        // Native 1216px reference, density 560: sample outside the solid 4dp track.
        fun check(offset: Float, peakRange: ClosedFloatingPointRange<Float>,
                  nearRange: ClosedFloatingPointRange<Float>, farRange: ClosedFloatingPointRange<Float>) {
            val distances = (1..439).map { it / 4f }
            val peak = distances.maxBy { MediaProgressLight.alpha(it, offset) }
            val half = MediaProgressLight.alpha(peak, offset) / 2f
            val bright = distances.filter { MediaProgressLight.alpha(it, offset) >= half }
            assertTrue("Light peak at $offset dp: $peak", peak in peakRange)
            assertTrue(bright.first() in nearRange)
            assertTrue(bright.last() in farRange)
        }
        check(4f, 20f..25f, 8f..12f, 47f..52f)
        check(8f, 35f..42f, 20f..24f, 60f..66f)
    }

    @Test fun textureStaysFiniteAndItsOuterBorderIsTransparent() {
        val edge = MediaProgressLight.HALF_HEIGHT_DP.toInt()
        for (x in -10..110) for (y in -edge..edge) {
            val alpha = MediaProgressLight.alpha(x.toFloat(), y.toFloat())
            assertTrue(alpha.isFinite() && alpha in 0f..1f)
            if (y == -edge || y == edge) assertTrue(alpha < 0.5f / 255f)
        }
        assertEquals(0f, MediaProgressLight.alpha(Float.NaN, 0f), 0f)
        assertEquals(0f, MediaProgressLight.alpha(1f, Float.POSITIVE_INFINITY), 0f)
    }

    @Test fun headAndConeCannotFormASecondBrightStripeOutsideTheFill() {
        for (across in listOf(2f, 2.5f, 3f, 6f, 10f, 20f)) {
            val samples = (-40..440).map { MediaProgressLight.alpha(it / 4f, across) }
            val peak = samples.indices.maxBy { samples[it] }
            for (i in 1..peak) assertTrue("Light dips before peak at $across dp", samples[i] + 0.000001f >= samples[i - 1])
            for (i in peak + 1 until samples.size) assertTrue("Second light peak at $across dp", samples[i] <= samples[i - 1] + 0.000001f)
        }
    }
}
