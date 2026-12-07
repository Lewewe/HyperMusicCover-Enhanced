// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 zyl6932 (HyperMusicCover, https://github.com/zyl6932/HyperMusicCover)
// Modifications Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover;

import org.junit.Test;

import static org.junit.Assert.*;

public class CoverMorphMotionTest {
    @Test public void notificationThumbnailLandsWithin450msWithoutCuttingTheMainFlight() {
        for (int fps : new int[]{60, 120}) {
            CoverMorphMotion motion = new CoverMorphMotion();
            motion.value = 1f;
            motion.aim(false);
            for (int frame = 0; frame < fps * 45 / 100; frame++) {
                motion.step(1f / fps, CoverMorphMotion.responseFor(true, 0.60f));
                motion.settleNotificationThumbnail();
                if (frame < fps / 10) assertFalse(motion.atRest());
            }
            assertTrue(motion.atRest());
            assertEquals(0f, motion.value, 0f);
        }
    }

    @Test public void notificationTailShortcutDoesNotSnapCoverExpansion() {
        CoverMorphMotion motion = new CoverMorphMotion();
        motion.value = 0.995f;
        motion.velocity = 0.1f;
        motion.aim(true);
        motion.settleNotificationThumbnail();
        assertEquals(0.995f, motion.value, 0f);
        assertEquals(0.1f, motion.velocity, 0f);
    }

    @Test public void landedCompactArtworkReleasesWhileNotificationsKeepMoving() {
        for (int fps : new int[]{60, 120}) {
            CoverMorphMotion motion = new CoverMorphMotion();
            motion.value = 1f;
            motion.aim(false);
            boolean released = false;
            for (int frame = 0; frame < fps; frame++) {
                motion.step(1f / fps, CoverMorphMotion.responseFor(true, 0.60f));
                if (motion.canRelease(true, true, false, true, frame * 1000L / fps)) {
                    released = true;
                    break;
                }
            }
            assertTrue("Scrolling endpoints must not retain a landed thumbnail copy", released);
        }
    }

    @Test public void compactArtworkWaitsForLandingAndThumbnailFade() {
        CoverMorphMotion motion = new CoverMorphMotion();
        motion.value = 0.5f;
        motion.aim(false);
        assertFalse(motion.canRelease(true, true, false, false, 400L));
        motion.value = 0f;
        assertFalse(motion.canRelease(true, false, false, false, 600L));
        assertTrue(motion.canRelease(true, true, false, false, 720L));
    }

    @Test public void expansionAndWholeSceneStillWaitForTheirEndpoints() {
        CoverMorphMotion motion = new CoverMorphMotion();
        motion.value = 1f;
        motion.aim(true);
        assertFalse(motion.canRelease(true, true, false, false, 720L));
        motion.value = 0f;
        motion.aim(false);
        assertFalse(motion.canRelease(false, true, false, false, 720L));
        assertTrue(motion.canRelease(false, true, true, false, 720L));
    }

    @Test public void compactArtworkSettlesPromptlyEvenWithSlowSceneSettings() {
        for (int fps : new int[]{60, 120}) {
            CoverMorphMotion motion = new CoverMorphMotion();
            motion.value = 1f;
            motion.aim(false);
            for (int frame = 0; frame < fps * 3 / 4; frame++) {
                motion.step(1f / fps, CoverMorphMotion.responseFor(true, 0.60f));
            }
            assertTrue("Artwork should settle within three quarters of a second", motion.atRest());
            assertEquals(0f, motion.value, 0f);
        }
    }

    @Test public void compactArtworkStillTravelsAfterTheFirstTenthOfASecond() {
        for (boolean expanding : new boolean[]{false, true}) {
            CoverMorphMotion motion = new CoverMorphMotion();
            motion.value = expanding ? 0f : 1f;
            motion.aim(expanding);
            for (int frame = 0; frame < 12; frame++) {
                motion.step(1f / 120f, CoverMorphMotion.responseFor(true, 0.18f));
            }
            assertFalse(motion.atRest());
            assertTrue(Math.abs(motion.value - motion.target) > 0.25f);
        }
    }

    @Test public void wholeSceneMorphsKeepTheirConfiguredResponse() {
        assertEquals(0.60f, CoverMorphMotion.responseFor(false, 0.60f), 0f);
        assertEquals(0.38f, CoverMorphMotion.responseFor(true, 0.18f), 0f);
    }

    @Test public void curvedPathKeepsBothEndpointsAndReversesOnItself() {
        CoverMorphMotion.Box thumb = new CoverMorphMotion.Box(70f, 1460f, 158f, 158f);
        CoverMorphMotion.Box cover = new CoverMorphMotion.Box(58f, 485f, 826f, 826f);
        CoverMorphMotion.Box start = CoverMorphMotion.frame(thumb, cover, 0f, 3f);
        CoverMorphMotion.Box end = CoverMorphMotion.frame(thumb, cover, 1f, 3f);
        CoverMorphMotion.Box middle = CoverMorphMotion.frame(thumb, cover, 0.5f, 3f);
        assertEquals(thumb.x, start.x, 0.001f);
        assertEquals(thumb.y, start.y, 0.001f);
        assertEquals(cover.x, end.x, 0.001f);
        assertEquals(cover.y, end.y, 0.001f);
        assertTrue(middle.cx() > (thumb.cx() + cover.cx()) * 0.5f);
        assertEquals(middle.cx(), CoverMorphMotion.frame(thumb, cover, 0.5f, 3f).cx(), 0f);
    }

    @Test public void springCanReverseMidFlightAndLandAtThumbnail() {
        CoverMorphMotion motion = new CoverMorphMotion();
        motion.aim(true);
        for (int i = 0; i < 12; i++) motion.step(1f / 120f, 0.38f);
        assertTrue(motion.value > 0f && motion.value < 1f);
        float atReverse = motion.value;
        motion.aim(false);
        motion.step(1f / 120f, 0.38f);
        assertTrue(Math.abs(motion.value - atReverse) < 0.1f);
        for (int i = 0; i < 240; i++) motion.step(1f / 120f, 0.38f);
        assertTrue(motion.atRest());
        assertEquals(0f, motion.value, 0f);
    }

    @Test public void responseIsIndependentOfRefreshRate() {
        CoverMorphMotion sixty = new CoverMorphMotion(), oneTwenty = new CoverMorphMotion();
        sixty.aim(true);
        oneTwenty.aim(true);
        for (int i = 0; i < 24; i++) sixty.step(1f / 60f, 0.38f);
        for (int i = 0; i < 48; i++) oneTwenty.step(1f / 120f, 0.38f);
        assertEquals(sixty.value, oneTwenty.value, 0.0001f);
        assertEquals(sixty.velocity, oneTwenty.velocity, 0.0001f);
    }

    @Test public void pausedCardEndpointMatchesTheDrawnSquareInBothDirections() {
        CoverMorphMotion.Box thumb = new CoverMorphMotion.Box(70f, 1460f, 150f, 150f);
        CoverMorphMotion.Box paused = CoverMorphMotion.cardSquare(58f, 485f, 800f,
                CardSpring.PAUSED);
        assertEquals(98f, paused.x, 0.001f);
        assertEquals(525f, paused.y, 0.001f);
        assertEquals(720f, paused.w, 0.001f);
        assertEquals(paused.w, CoverMorphMotion.frame(thumb, paused, 1f, 3f).w, 0.001f);
        assertEquals(thumb.w, CoverMorphMotion.frame(thumb, paused, 0f, 3f).w, 0.001f);
        CoverMorphMotion.Box playing = CoverMorphMotion.cardSquare(58f, 485f, 800f,
                CardSpring.PLAYING);
        assertEquals(800f, playing.w, 0.001f);
        assertEquals(paused.cx(), playing.cx(), 0.001f);
        assertEquals(paused.cy(), playing.cy(), 0.001f);
    }

    @Test public void shadowAndOutlineReachFullStrengthWithTheArtwork() {
        assertEquals(0f, CoverMorphMotion.cardDecoration(0f), 0f);
        assertEquals(0.5f, CoverMorphMotion.cardDecoration(0.5f), 0.0001f);
        assertEquals(1f, CoverMorphMotion.cardDecoration(1f), 0f);
        assertTrue(CoverMorphMotion.cardDecoration(0.7f)
                > CoverMorphMotion.cardDecoration(0.3f));
        assertEquals(1f, CoverMorphMotion.cardDecoration(1.02f), 0f);
    }
    @Test public void circularArtworkLandsWithoutChangingShapeAtHandoff() {
        CoverMorphMotion.Box thumb = new CoverMorphMotion.Box(50f, 1500f, 160f, 160f);
        CoverMorphMotion.Box cover = new CoverMorphMotion.Box(60f, 700f, 900f, 500f);
        CoverMorphMotion.Box landed = CoverMorphMotion.frame(thumb, cover, 0f, 3f);
        assertEquals(landed.w * .5f, CoverMorphMotion.artworkRadius(80f, 24f,
                Math.min(landed.w, landed.h), 500f, 0f, true), .001f);
        CoverMorphMotion.Box expanded = CoverMorphMotion.frame(thumb, cover, 1f, 3f);
        assertEquals(24f, CoverMorphMotion.artworkRadius(80f, 24f,
                Math.min(expanded.w, expanded.h), 500f, 1f, true), .001f);
        float previousShare = .5f;
        for (int i = 1; i <= 20; i++) {
            float progress = i / 20f;
            CoverMorphMotion.Box frame = CoverMorphMotion.frame(thumb, cover, progress, 3f);
            float side = Math.min(frame.w, frame.h);
            float share = CoverMorphMotion.artworkRadius(80f, 24f, side, 500f, progress, true) / side;
            assertTrue("Curvature must change continuously toward the cover", share < previousShare);
            previousShare = share;
        }
    }

}
