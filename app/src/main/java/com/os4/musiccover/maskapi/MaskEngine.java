// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.maskapi;

/** What the HyperMask extension implements: the motion of the big cover art on a track change. */
public interface MaskEngine {
    /**
     * Fills one frame, {@code seconds} into the change: scale, offset down in card sides, alpha and
     * blur in dp for the outgoing card, then the same four for the incoming one.
     *
     * @return false once both have settled
     */
    boolean frame(float seconds, boolean back, float[] out);
}