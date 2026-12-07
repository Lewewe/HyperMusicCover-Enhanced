// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover;

import org.junit.Test;
import static org.junit.Assert.*;

public class FlipArtworkPolicyTest {
    @Test public void automaticLyricsOnlyBelongToTheLitFoldedCover() {
        assertTrue(FlipArtworkPolicy.showLyrics(true, true, true, true, false));
        assertFalse(FlipArtworkPolicy.showLyrics(false, true, true, true, false));
        assertFalse(FlipArtworkPolicy.showLyrics(true, false, true, true, false));
        assertFalse(FlipArtworkPolicy.showLyrics(true, true, false, true, false));
        assertFalse(FlipArtworkPolicy.showLyrics(true, true, true, false, false));
        assertFalse(FlipArtworkPolicy.showLyrics(true, true, true, true, true));
    }

    @Test public void lyricBandCannotStartAboveTheCreaseOrTheClock() {
        assertEquals(1456f, FlipArtworkPolicy.lyricsTop(324f, 1456f), 0f);
        assertEquals(1500f, FlipArtworkPolicy.lyricsTop(1500f, 1456f), 0f);
        assertEquals(1456f, FlipArtworkPolicy.lyricsTop(Float.NaN, 1456f), 0f);
        float[] band = new float[2];
        assertTrue(LyricStyle.DEFAULT.writeBand(1456f, 1980f, 3.25f, 78f, band));
        assertTrue(band[0] >= 1456f);
        assertTrue(band[1] <= 1980f);
        assertFalse(LyricStyle.DEFAULT.writeBand(1456f, 1500f, 3.25f, 78f, band));
    }

    @Test public void halfFoldHasHysteresisAndRejectsInvalidReadings() {
        assertFalse(FlipArtworkPolicy.halfOpen(0f, false));
        assertFalse(FlipArtworkPolicy.halfOpen(180f, true));
        assertTrue(FlipArtworkPolicy.halfOpen(90f, false));
        assertFalse(FlipArtworkPolicy.halfOpen(40f, false));
        assertTrue(FlipArtworkPolicy.halfOpen(40f, true));
        assertTrue(FlipArtworkPolicy.halfOpen(140f, true));
        assertFalse(FlipArtworkPolicy.halfOpen(150f, true));
        assertTrue(FlipArtworkPolicy.halfOpen(Float.NaN, true));
        assertFalse(FlipArtworkPolicy.halfOpen(-1f, false));
    }

    @Test public void offPreservesTheOriginalPoseExactly() {
        CoverCardStyle.Rect original = new CoverCardStyle.Rect(20f, 300f, 600f);
        assertSame(original, FlipArtworkPolicy.fit(original, 100f, 500f, 16f, 1f, 0f));
    }

    @Test public void portraitSquareAndWideArtStayBetweenClockAndCrease() {
        for (float aspect : new float[]{0.5f, 1f, 2f}) {
            CoverCardStyle.Rect original = new CoverCardStyle.Rect(20f, 300f, 600f);
            CoverCardStyle.Rect fit = FlipArtworkPolicy.fit(original, 100f, 500f, 16f, aspect, 1f);
            CoverMorphMotion.Box art = CoverMorphMotion.cardBox(fit.x, fit.y, fit.side, 1f, aspect);
            assertTrue(art.y >= 116f - 0.01f);
            assertTrue(art.y + art.h <= 484f + 0.01f);
            assertEquals(original.x + original.side / 2f, fit.x + fit.side / 2f, 0.01f);
            assertTrue(fit.side <= original.side);
        }
    }

    @Test public void artworkThatAlreadyFitsDoesNotMoveOrGrow() {
        CoverCardStyle.Rect original = new CoverCardStyle.Rect(40f, 150f, 200f);
        CoverCardStyle.Rect fit = FlipArtworkPolicy.fit(original, 100f, 500f, 16f, 1f, 1f);
        assertEquals(original.x, fit.x, 0f);
        assertEquals(original.y, fit.y, 0f);
        assertEquals(original.side, fit.side, 0f);
    }

    @Test public void transitionInterpolatesAndClampsSpringOvershoot() {
        CoverCardStyle.Rect original = new CoverCardStyle.Rect(20f, 300f, 600f);
        CoverCardStyle.Rect fit = FlipArtworkPolicy.fit(original, 100f, 500f, 16f, 1f, 1f);
        CoverCardStyle.Rect mid = FlipArtworkPolicy.fit(original, 100f, 500f, 16f, 1f, 0.5f);
        assertEquals((original.y + fit.y) / 2f, mid.y, 0.01f);
        assertEquals((original.side + fit.side) / 2f, mid.side, 0.01f);
        CoverCardStyle.Rect over = FlipArtworkPolicy.fit(original, 100f, 500f, 16f, 1f, 1.2f);
        assertEquals(fit.y, over.y, 0f);
        assertEquals(fit.side, over.side, 0f);
    }

    @Test public void noRoomCannotProduceANegativeSizeOrCoverTheClock() {
        CoverCardStyle.Rect original = new CoverCardStyle.Rect(20f, 300f, 600f);
        CoverCardStyle.Rect fit = FlipArtworkPolicy.fit(original, 500f, 500f, 16f, 1f, 1f);
        assertEquals(0f, fit.side, 0f);
        assertTrue(Float.isFinite(fit.y));
        assertNull(FlipArtworkPolicy.fit(null, 100f, 500f, 16f, 1f, 1f));
    }
}
