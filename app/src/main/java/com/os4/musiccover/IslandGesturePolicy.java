// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover;

/** Expanded content and unknown OEM states keep their own controls. */
public final class IslandGesturePolicy {
    /**
     * Concentric with the Xiaomi 17 Pro's screen corners, as iPhone's expanded island is: a
     * 190 px display corner less the card's even 29 px margin, at 3.25 px per dp.
     */
    public static final int DEFAULT_RADIUS_DP = 50;
    public static final int MIN_RADIUS_DP = 12;
    public static final int MAX_RADIUS_DP = 64;
    /** A held island grows steadily until it expands; the reference clip starts too late to measure. */
    private static final float HOLD_GROW = 0.12f;

    private IslandGesturePolicy() {
    }

    static boolean remap(boolean enabled, String state) {
        return enabled && ("BigIsland".equals(state) || "SmallIsland".equals(state)
                || "ShowOnceBigIsland".equals(state));
    }

    public static int radius(int dp) {
        return Math.max(MIN_RADIUS_DP, Math.min(MAX_RADIUS_DP, dp));
    }

    /** How far in from the bottom edge a corner of [radius] reaches, [x] in from the side. */
    static float cornerReach(float radius, float x) {
        if (x >= radius) return 0f;
        float dx = radius - Math.max(0f, x);
        return radius - (float) Math.sqrt(radius * radius - dx * dx);
    }

    /**
     * Upward shift that keeps a box ending at [bottom] inside both bottom corners of a card
     * [width] by [height]; zero when the box already clears them.
     */
    static float bottomCornerLift(float radius, float width, float height, float left, float right,
                                  float bottom) {
        float reach = Math.max(cornerReach(radius, left), cornerReach(radius, width - right));
        return Math.max(0f, bottom - (height - reach));
    }

    /** How far a row starting at [contentTop] must move down to sit [gap] below the lens. */
    static float cameraPadding(float lensBottom, float contentTop, float gap) {
        return Math.max(0f, lensBottom + gap - contentTop);
    }

    /** How much a held island has grown, reaching its limit as it expands. */
    static float holdScale(long ms, long holdMs) {
        return 1f + HOLD_GROW * Math.max(0f, Math.min(1f, ms / (float) holdMs));
    }

    // An app thrown at the camera, after an iPhone measured frame by frame; ms from the start of
    // the close. The window leans, shrinks into the camera hole, and the island bulges out of it
    // and then opens sideways.
    static final long FLIGHT_MS = 330L;
    private static final long FLIGHT_TILT_MS = 120L;
    private static final long FLIGHT_SHRINK_MS = 100L;
    private static final float FLIGHT_MAX_DEGREES = 28f;
    static final long LAND_END_MS = 1030L;
    private static final long LAND_CONTENT_MS = 620L;
    private static final long[] LAND_AT = {300L, 490L, 640L, 860L, LAND_END_MS};
    private static final float[] LAND_WIDTH = {0.91f, 0.82f, 1.03f, 1f};
    private static final float[] LAND_HEIGHT = {1.22f, 1.07f, 1f, 1f};

    private static float ease(float p) {
        float c = Math.max(0f, Math.min(1f, p));
        return c * c * (3f - 2f * c);
    }

    private static float keyed(long ms, float from, float[] values) {
        float value = from;
        for (int i = 0; i < values.length; i++)
            value += (values[i] - value) * ease((ms - LAND_AT[i]) / (float) (LAND_AT[i + 1] - LAND_AT[i]));
        return value;
    }

    /** The island's width out of its own: a dot on the camera, a bulge, and then open. */
    static float landWidth(long ms, float hole) {
        return keyed(ms, hole, LAND_WIDTH);
    }

    static float landHeight(long ms, float hole) {
        return keyed(ms, hole, LAND_HEIGHT);
    }

    /** How much of the island's cover and waveform shows. */
    static float landContent(long ms) {
        return ease((ms - LAND_CONTENT_MS) / 180f);
    }

    /** The tilt of a window dragged this far sideways: its top leans towards the camera. */
    static float flightDegrees(float moved, int screenWidth) {
        if (screenWidth <= 0 || Math.abs(moved) < screenWidth * 0.03f) return 0f;
        return Math.max(-FLIGHT_MAX_DEGREES, Math.min(FLIGHT_MAX_DEGREES, -90f * moved / screenWidth));
    }

    /** Leans in, and straightens a little: the camera takes it while it is still leaning. */
    static float flightTilt(long ms) {
        return ms <= FLIGHT_TILT_MS ? ease(ms / (float) FLIGHT_TILT_MS)
            : 1f - 0.5f * ease((ms - FLIGHT_TILT_MS) / (float) (FLIGHT_MS - FLIGHT_TILT_MS));
    }

    static float flightProgress(long ms) {
        float left = 1f - Math.max(0f, Math.min(1f, ms / (float) FLIGHT_MS));
        return 1f - left * left;
    }

    /** On top of HyperOS's own shrinking, which stops at the island: the rest of the way to the hole. */
    static float flightScale(long ms, float hole) {
        return 1f - (1f - hole) * ease((ms - FLIGHT_SHRINK_MS) / (float) (FLIGHT_MS - FLIGHT_SHRINK_MS));
    }

    /**
     * Clip radius while the island morphs between pill and expanded card. A radius at least the
     * pill's half height simply caps the native min(height / 2, radius); a smaller one eases in
     * from the pill so the compact island never loses its round ends.
     */
    static float clipRadius(float height, float pillHeight, float expandedHeight, float radius) {
        float half = height / 2f;
        float pillHalf = pillHeight / 2f;
        if (radius >= pillHalf) return Math.min(half, radius);
        float span = expandedHeight - pillHeight;
        float p = span <= 0f ? 1f : Math.max(0f, Math.min(1f, (height - pillHeight) / span));
        return Math.min(half, pillHalf + (radius - pillHalf) * p);
    }
}
