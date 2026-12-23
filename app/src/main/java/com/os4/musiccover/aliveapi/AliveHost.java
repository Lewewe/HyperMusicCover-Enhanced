// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.aliveapi;

/** Core host services an alive-lyrics extension needs. */
public interface AliveHost {
    boolean isPlaying();

    boolean hdrEnabled();

    String trackKey();

    int coverTint();

    int highlightColor();

    int highlightSecondary(int base);

    void log(String message);

    void warn(String message);
}
