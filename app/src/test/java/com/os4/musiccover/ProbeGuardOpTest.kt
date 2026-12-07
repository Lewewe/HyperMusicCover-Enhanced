// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProbeGuardOpTest {
    @Test fun nameTrustedSendersGetOnlyTheirOwnOp() {
        for (sender in listOf(ExtensionSpectrum.PKG, ExtensionSpectrum.REAR_HOST)) {
            assertTrue(ProbeGuard.allowedOp(sender, "extspectrum"))
            assertFalse(ProbeGuard.allowedOp(sender, "minicfg"))
            assertFalse(ProbeGuard.allowedOp(sender, "hold"))
        }
        assertTrue(ProbeGuard.allowedOp(AmapNavScene.PKG, "immersive"))
        assertFalse(ProbeGuard.allowedOp(AmapNavScene.PKG, "extspectrum"))
        assertFalse(ProbeGuard.allowedOp(AmapNavScene.PKG, "minicfg"))
    }

    @Test fun otherSendersAreNotLimitedHere() {
        assertTrue(ProbeGuard.allowedOp("com.yzc26623.HyperMusicCoverEnhanced", "minicfg"))
        assertTrue(ProbeGuard.allowedOp(null, "info"))
    }
}
