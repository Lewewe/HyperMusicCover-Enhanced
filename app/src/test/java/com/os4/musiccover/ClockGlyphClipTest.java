// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover;

import org.junit.Test;
import static org.junit.Assert.*;

public class ClockGlyphClipTest {
    @Test public void leavingGlassRestoresFullClipWithoutOverridingNativeGlass() {
        ClockGlyphClip.State state = new ClockGlyphClip.State();
        assertTrue(state.needsReset(false, 1220, 1998));
        state.applied(1220, 1998);
        assertFalse(state.needsReset(false, 1220, 1998));
        assertFalse(state.needsReset(true, 1220, 1998));
        assertFalse(state.needsReset(true, 1220, 1998));
        assertTrue(state.needsReset(false, 1220, 1998));
        state.applied(1220, 1998);
        assertFalse(state.needsReset(false, 1220, 1998));
    }

    @Test public void resizingOrDeferredResetIsNotLost() {
        ClockGlyphClip.State state = new ClockGlyphClip.State();
        assertFalse(state.needsReset(false, 0, 0));
        assertTrue(state.needsReset(false, 1220, 1998));
        assertTrue(state.needsReset(false, 1220, 1998));
        state.applied(1220, 1998);
        assertTrue(state.needsReset(false, 610, 999));
        state.applied(610, 999);
        assertFalse(state.needsReset(false, 610, 999));
        assertTrue(new ClockGlyphClip.State().needsReset(false, 610, 999));
    }
}
