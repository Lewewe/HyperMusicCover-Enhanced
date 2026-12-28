package com.os4.musiccover;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MediaBarRewindTest {
    @Test
    public void onlyAVisibleJumpToTheStartSlides() {
        assertTrue(HyperTweaks.rewinds(120_000, 200_000, 0, 180_000));
        assertTrue(HyperTweaks.rewinds(120_000, 200_000, 800, 200_000));
        assertFalse(HyperTweaks.rewinds(120_000, 200_000, 60_000, 200_000));
        assertFalse(HyperTweaks.rewinds(1_000, 200_000, 0, 200_000));
        assertFalse(HyperTweaks.rewinds(120_000, 0, 0, 200_000));
    }
}