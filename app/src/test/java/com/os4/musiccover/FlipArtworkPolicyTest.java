package com.os4.musiccover;

import org.junit.Test;
import static org.junit.Assert.*;

public class FlipArtworkPolicyTest {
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
