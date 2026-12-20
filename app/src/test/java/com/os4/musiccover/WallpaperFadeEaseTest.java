// SPDX-License-Identifier: AGPL-3.0-only
package com.os4.musiccover;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class WallpaperFadeEaseTest {
    @Test public void bothCurvesStartAndLandExactly() {
        for (boolean smooth : new boolean[]{true, false}) {
            assertEquals(0f, WallpaperGlow.ease(0f, smooth), 0f);
            assertEquals(1f, WallpaperGlow.ease(1f, smooth), 0f);
        }
    }

    @Test public void aTrackChangeEasesInAsWellAsOut() {
        assertEquals(0.5f, WallpaperGlow.ease(0.5f, true), 1e-6f);
        assertTrue(WallpaperGlow.ease(0.1f, true) < 0.05f);
        assertTrue(WallpaperGlow.ease(0.1f, false) > 0.25f);
    }
}