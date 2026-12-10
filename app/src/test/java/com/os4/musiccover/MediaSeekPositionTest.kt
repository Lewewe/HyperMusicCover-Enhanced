// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover

import org.junit.Assert.*
import org.junit.Test

class MediaSeekPositionTest {
    @Test fun absolutePositionIncludesPaddingAndBothEndpoints() {
        assertEquals(100, MediaSeekPosition.progress(-20f, 240, 10, 30, 100, 1100, false))
        assertEquals(600, MediaSeekPosition.progress(110f, 240, 10, 30, 100, 1100, false))
        assertEquals(1100, MediaSeekPosition.progress(250f, 240, 10, 30, 100, 1100, false))
    }

    @Test fun reverseDragsAndRtlDoNotDependOnThePreviousPosition() {
        assertEquals(900, MediaSeekPosition.progress(90f, 100, 0, 0, 0, 1000, false))
        assertEquals(200, MediaSeekPosition.progress(20f, 100, 0, 0, 0, 1000, false))
        assertEquals(800, MediaSeekPosition.progress(20f, 100, 0, 0, 0, 1000, true))
    }

    @Test fun invalidGeometryIsIgnoredAndLargeRangesDoNotOverflow() {
        assertNull(MediaSeekPosition.progress(Float.NaN, 100, 0, 0, 0, 10, false))
        assertNull(MediaSeekPosition.progress(10f, 20, 10, 10, 0, 10, false))
        assertNull(MediaSeekPosition.progress(10f, 100, 0, 0, 10, 0, false))
        assertEquals(Int.MAX_VALUE, MediaSeekPosition.progress(100f, 100, 0, 0, 0, Int.MAX_VALUE, false))
    }
}
