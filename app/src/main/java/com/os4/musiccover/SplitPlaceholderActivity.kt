// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover

import android.app.Activity

/**
 * The empty right pane a sideways tablet keeps beside the main page (res/xml/tablet_split.xml).
 * With it the main page is already at its split width, so opening a sub-page only swaps this pane
 * instead of squeezing the whole window, which the system animated as a stretched snapshot.
 */
class SplitPlaceholderActivity : Activity()
