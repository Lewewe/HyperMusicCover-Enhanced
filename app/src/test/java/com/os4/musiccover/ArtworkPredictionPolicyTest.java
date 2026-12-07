// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
// Modifications Copyright (C) 2026 puhboo
package com.os4.musiccover;

import org.junit.Test;
import static org.junit.Assert.*;

public class ArtworkPredictionPolicyTest {
    @Test public void spotifyCanPredictAfterItsQueueCurrentItemIsVerified() {
        assertTrue(ArtworkPredictionPolicy.canSpeculate("com.spotify.music"));
        assertTrue(ArtworkPredictionPolicy.canSpeculate("com.apple.android.music"));
        assertTrue(ArtworkPredictionPolicy.canSpeculate("com.google.android.apps.youtube.music"));
    }

    @Test public void fastConfirmationKeepsAnInFlightPredictionGeneration() {
        assertTrue(ArtworkPredictionPolicy.canConfirm(4, 4, true, true));
        assertFalse(ArtworkPredictionPolicy.canConfirm(4, 5, true, true));
        assertFalse(ArtworkPredictionPolicy.canConfirm(4, 4, true, false));
        assertFalse(ArtworkPredictionPolicy.canConfirm(4, 4, false, true));
    }

    @Test public void predictionCanFinishBeforeAndAfterMatchingConfirmation() {
        assertTrue(ArtworkPredictionPolicy.canPublish(4, 4, false, true, true));
        assertTrue(ArtworkPredictionPolicy.canPublish(4, 4, true, false, false));
    }

    @Test public void unexpectedSongRejectsPredictionBeforeNextPushStarts() {
        assertFalse(ArtworkPredictionPolicy.canPublish(4, 4, false, true, false));
    }

    @Test public void rapidSkipRejectsOlderPredictionEvenIfTitlesMatch() {
        assertFalse(ArtworkPredictionPolicy.canPublish(4, 5, true, true, true));
    }

    @Test public void unrelatedArtworkCannotUseTheOutgoingSongAsPermission() {
        assertFalse(ArtworkPredictionPolicy.canPublish(4, 4, false, false, true));
    }
}
