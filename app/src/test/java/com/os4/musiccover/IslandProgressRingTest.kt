package com.os4.musiccover

import org.junit.Assert.assertEquals
import org.junit.Test

class IslandProgressRingTest {
    @Test
    fun eachDirectionDrawsTheSameShare() {
        for (direction in IslandProgressRing.CLOCKWISE..IslandProgressRing.BOTH_FROM_BOTTOM) {
            val drawn = IslandProgressRing.segments(direction, 0.4f).sumOf { (it.second - it.first).toDouble() }
            assertEquals(0.4, drawn, 0.0001)
        }
    }

    @Test
    fun fractionStaysOnTheOutline() {
        assertEquals(0.25f, IslandProgressRing.fraction(50_000, 200_000), 0f)
        assertEquals(1f, IslandProgressRing.fraction(250_000, 200_000), 0f)
        assertEquals(0f, IslandProgressRing.fraction(-5, 200_000), 0f)
        assertEquals(0f, IslandProgressRing.fraction(5, 0), 0f)
    }
}