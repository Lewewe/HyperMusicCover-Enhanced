// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;

/**
 * The Xiaomi HDR highlight's own view, above the glass LyricView in the HDR window.
 *
 * The glass material is drawn through MIUI's background blend, which clamps the extended-range
 * colour the HDR highlight asks for. This view has none of those properties and draws only the
 * glowing syllables, so their colours above white reach the HDR surface intact.
 */
final class LyricHdrOverlay extends View {
    private final LyricView source;

    LyricHdrOverlay(Context context, LyricView source) {
        super(context);
        this.source = source;
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setWillNotDraw(false);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        source.drawHdrOverlay(canvas);
    }
}
