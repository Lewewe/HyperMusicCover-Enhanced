// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover;

import org.junit.Test;
import static org.junit.Assert.*;

public class IslandGesturePolicyTest {
    @Test public void holdGrowsToItsLimitAndStays() {
        assertEquals(1f, IslandGesturePolicy.holdScale(0L, 400L), 0.001f);
        assertEquals(1.075f, IslandGesturePolicy.holdScale(200L, 400L), 0.001f);
        assertEquals(1.15f, IslandGesturePolicy.holdScale(400L, 400L), 0.001f);
        assertEquals(1.15f, IslandGesturePolicy.holdScale(5000L, 400L), 0.001f);
    }
    @Test public void cameraSwellsShrinksToIslandHeightThenShootsSideways() {
        long end = IslandGesturePolicy.LAND_END_MS;
        assertEquals(0.2f, IslandGesturePolicy.landWidth(210L, 0.2f, 0.3f), 0.001f);
        assertEquals(0.7f, IslandGesturePolicy.landHeight(210L, 0.7f), 0.001f);
        assertEquals(0.48f, IslandGesturePolicy.landWidth(400L, 0.2f, 0.3f), 0.001f);
        assertEquals(1.28f, IslandGesturePolicy.landHeight(400L, 0.7f), 0.001f);
        assertTrue(IslandGesturePolicy.landWidth(510L, 0.2f, 0.3f) < 0.4f);
        assertTrue(IslandGesturePolicy.landWidth(790L, 0.2f, 0.3f) > 1.01f);
        assertEquals(1f, IslandGesturePolicy.landHeight(560L, 0.7f), 0.001f);
        assertEquals(1f, IslandGesturePolicy.landWidth(end, 0.2f, 0.3f), 0.002f);
        assertEquals(0f, IslandGesturePolicy.landContent(560L), 0.001f);
        assertEquals(1f, IslandGesturePolicy.landContent(end), 0.001f);
    }
    @Test public void cardClosesAsMeasuredOnIphone() {
        // Width left to go, out of the whole, at 100, 167, 233 and 300 ms.
        assertEquals(0.608f, IslandGesturePolicy.closeLeft(100L), 0.03f);
        assertEquals(0.307f, IslandGesturePolicy.closeLeft(167L), 0.03f);
        assertEquals(0.131f, IslandGesturePolicy.closeLeft(233L), 0.03f);
        assertEquals(0.023f, IslandGesturePolicy.closeLeft(300L), 0.03f);
        long end = IslandGesturePolicy.CLOSE_END_MS;
        assertEquals(0f, IslandGesturePolicy.closeLeft(end), 0.002f);
        assertEquals(1f, IslandGesturePolicy.reopen(end), 0.01f);
        assertEquals(0f, IslandGesturePolicy.pillIn(300L, true), 0f);
        assertEquals(1f, IslandGesturePolicy.pillIn(end, true), 0f);
        assertEquals(0f, IslandGesturePolicy.apart(end), 0.002f);
        assertEquals(1f, IslandGesturePolicy.burst(IslandGesturePolicy.OPEN_END_MS), 0.01f);
    }
    @Test public void thrownWindowLeansIntoTheCamera() {
        assertEquals(0f, IslandGesturePolicy.flightDegrees(140f, 1200), 0.001f);
        assertEquals(-26f, IslandGesturePolicy.flightDegrees(300f, 1200), 0.001f);
        assertEquals(30f, IslandGesturePolicy.flightDegrees(-1200f, 1200), 0.001f);
        assertEquals(0f, IslandGesturePolicy.flightTilt(0L), 0.001f);
        assertEquals(1f, IslandGesturePolicy.flightTilt(80L), 0.001f);
        assertEquals(1f, IslandGesturePolicy.flightTilt(300L), 0.001f);
        assertEquals(0, IslandGesturePolicy.flightBlur(0L, 1));
        assertTrue(IslandGesturePolicy.flightBlur(400L, 1) <= 400);
        assertTrue(IslandGesturePolicy.flightBlur(300L, 1) > IslandGesturePolicy.flightBlur(100L, 1));
        assertEquals(1f, IslandGesturePolicy.flightProgress(IslandGesturePolicy.FLIGHT_MS), 0.001f);
    }    @Test public void toggleOffPreservesEveryNativeState() {
        for (String state : new String[] {"BigIsland", "SmallIsland", "ShowOnceBigIsland", "Expanded", null})
            assertFalse(IslandGesturePolicy.remap(false, state));
    }
    @Test public void remapsOnlyCompactInteractiveIslands() {
        for (String state : new String[] {"BigIsland", "SmallIsland", "ShowOnceBigIsland"})
            assertTrue(IslandGesturePolicy.remap(true, state));
        for (String state : new String[] {"Expanded", "Hidden", "TempHidden", "Immersive", "", null})
            assertFalse(IslandGesturePolicy.remap(true, state));
    }

    @Test public void radiusIsClampedToSliderRange() {
        assertEquals(IslandGesturePolicy.MIN_RADIUS_DP, IslandGesturePolicy.radius(0));
        assertEquals(IslandGesturePolicy.MAX_RADIUS_DP, IslandGesturePolicy.radius(500));
        assertEquals(IslandGesturePolicy.DEFAULT_RADIUS_DP,
                IslandGesturePolicy.radius(IslandGesturePolicy.DEFAULT_RADIUS_DP));
    }
    @Test public void cornerReachIsZeroPastTheCurve() {
        assertEquals(0f, IslandGesturePolicy.cornerReach(146f, 146f), 0f);
        assertEquals(0f, IslandGesturePolicy.cornerReach(146f, 400f), 0f);
        assertEquals(146f, IslandGesturePolicy.cornerReach(146f, 0f), 0.001f);
    }
    @Test public void bottomTextLiftsOnlyWhenCornerCutsIt() {
        // Time label 86 px in and 28 px above the bottom: clear at 146 px, cut at 208 px.
        assertEquals(0f, IslandGesturePolicy.bottomCornerLift(146f, 1131f, 522f, 86f, 180f, 494f), 0f);
        float lift = IslandGesturePolicy.bottomCornerLift(208f, 1131f, 522f, 86f, 180f, 494f);
        assertTrue(lift > 0f);
        float reach = IslandGesturePolicy.cornerReach(208f, 86f);
        assertEquals(522f - reach, 494f - lift, 0.001f);
        // The right-hand label is measured from the right edge.
        assertEquals(lift, IslandGesturePolicy.bottomCornerLift(208f, 1131f, 522f, 951f, 1045f, 494f), 0.001f);
    }
    @Test public void extraSmallWidthStaysInRange() {
        assertEquals(0, IslandGesturePolicy.extraSmallWidth(-5));
        assertEquals(30, IslandGesturePolicy.extraSmallWidth(500));
    }

    @Test public void extraLengthStaysInRange() {
        assertEquals(0, IslandGesturePolicy.extraLength(-20));
        assertEquals(40, IslandGesturePolicy.extraLength(40));
        assertEquals(100, IslandGesturePolicy.extraLength(500));
    }
    @Test public void updatesDoNotGrowTheCardAgain() {
        assertEquals(201, IslandGesturePolicy.nativeHeight(201, null));
        java.util.Map<Integer, Integer> given = java.util.Map.of(304, 201, 281, 201);
        assertEquals(201, IslandGesturePolicy.nativeHeight(304, given));
        assertEquals(201, IslandGesturePolicy.nativeHeight(281, given));
        assertEquals(350, IslandGesturePolicy.nativeHeight(350, given));
    }
    @Test public void cameraPaddingClearsLens() {
        assertEquals(30f, IslandGesturePolicy.cameraPadding(119f, 95f, 6f), 0.001f);
        assertEquals(0f, IslandGesturePolicy.cameraPadding(80f, 120f, 6f), 0f);
    }
    @Test public void clipRadiusKeepsPillEndsAndReachesSetting() {
        // Compact pill stays fully round whatever the setting.
        assertEquals(53f, IslandGesturePolicy.clipRadius(106f, 106f, 600f, 40f), 0.001f);
        assertEquals(53f, IslandGesturePolicy.clipRadius(106f, 106f, 600f, 150f), 0.001f);
        // Expanded card uses the chosen radius.
        assertEquals(40f, IslandGesturePolicy.clipRadius(600f, 106f, 600f, 40f), 0.001f);
        assertEquals(150f, IslandGesturePolicy.clipRadius(600f, 106f, 600f, 150f), 0.001f);
        // Half-way through the morph a small radius is half-way from the pill.
        assertEquals(46.5f, IslandGesturePolicy.clipRadius(353f, 106f, 600f, 40f), 0.001f);
    }

    @Test
    public void artworkMovesAsMeasuredOnIphone() {
        assertEquals(0f, IslandGesturePolicy.artPause(0), 0f);
        assertEquals(0.76f, IslandGesturePolicy.artPause(122), 0.03f);
        assertEquals(1.06f, IslandGesturePolicy.artPause(255), 0.01f);
        assertEquals(1f, IslandGesturePolicy.artPause(IslandGesturePolicy.ART_PAUSE_MS), 0.01f);
        assertEquals(0f, IslandGesturePolicy.flipTurn(0), 0f);
        assertEquals(90f, IslandGesturePolicy.flipTurn(167), 0.5f);
        assertEquals(180f, IslandGesturePolicy.flipTurn(IslandGesturePolicy.FLIP_MS), 0f);
        for (long ms = 1; ms <= IslandGesturePolicy.FLIP_MS; ms++)
            assertTrue(IslandGesturePolicy.flipTurn(ms) >= IslandGesturePolicy.flipTurn(ms - 1));
        assertEquals(0f, IslandGesturePolicy.flipBlur(IslandGesturePolicy.FLIP_MS, true), 0f);
        assertEquals(0f, IslandGesturePolicy.flipLift(IslandGesturePolicy.FLIP_MS), 0f);
    }

    @Test
    public void landBounceComesBack() {
        assertEquals(0f, IslandGesturePolicy.landBounce(200), 0f);
        assertEquals(1f, IslandGesturePolicy.landBounce(340), 0.02f);
        assertTrue(Math.abs(IslandGesturePolicy.landBounce(700)) < 0.05f);
    }

    @Test
    public void musicStaysMain() {
        assertEquals(Boolean.FALSE, IslandGesturePolicy.musicRanks(true, false, 1, 1));
        assertEquals(Boolean.TRUE, IslandGesturePolicy.musicRanks(false, true, 1, 1));
        assertNull(IslandGesturePolicy.musicRanks(true, false, 1, 2));
        assertNull(IslandGesturePolicy.musicRanks(false, false, 1, 1));
    }

    @Test
    public void absorbedDropSwellsThenEndsAtTheCamera() {
        float[] mid = IslandGesturePolicy.absorbSize(400, 80f, 100f);
        assertTrue(mid[0] > 150f && mid[1] > 120f);
        float[] end = IslandGesturePolicy.absorbSize(IslandGesturePolicy.ABSORB_END_MS, 80f, 100f);
        assertEquals(80f, end[0], 0.5f);
        assertEquals(80f, end[1], 0.5f);
    }
}
