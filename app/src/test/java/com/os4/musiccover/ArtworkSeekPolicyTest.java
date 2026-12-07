// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover;

import org.junit.Test;
import static org.junit.Assert.*;

public class ArtworkSeekPolicyTest {
    @Test public void bufferingDuringSeekKeepsCoverSize() {
        assertTrue(ArtworkSeekPolicy.suppressTransient(true, 100, 4100, true));
    }
    @Test public void actualTrackChangeStillAnimates() {
        assertFalse(ArtworkSeekPolicy.suppressTransient(true, 100, 4100, false));
    }
    @Test public void pauseAndExpiredSeekAreNotSuppressed() {
        assertFalse(ArtworkSeekPolicy.suppressTransient(false, 100, 4100, true));
        assertFalse(ArtworkSeekPolicy.suppressTransient(true, 4100, 4100, true));
    }
}
