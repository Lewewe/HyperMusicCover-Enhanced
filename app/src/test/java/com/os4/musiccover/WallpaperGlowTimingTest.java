// SPDX-License-Identifier: AGPL-3.0-only
package com.os4.musiccover;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class WallpaperGlowTimingTest {
    @Test public void fadesFollowEveryRefreshEvenWithoutMusicBeats() {
        assertEquals(0L, WallpaperGlow.frameInterval(true, 0f));
        assertEquals(0L, WallpaperGlow.frameInterval(true, 0.01f));
        assertEquals(0L, WallpaperGlow.frameInterval(true, 0.5f));
    }

    @Test public void settledDriftRetainsItsDrawingBudget() {
        assertEquals(66_000_000L, WallpaperGlow.frameInterval(false, 0f));
        assertEquals(32_000_000L, WallpaperGlow.frameInterval(false, 0.5f));
    }
}
