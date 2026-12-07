// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.ui.screen.experiments

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.os4.musiccover.R
import com.os4.musiccover.ui.util.PageScaffold
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle

/**
 * The A/B tab is internal: hidden until the app icon on About is tapped [TAPS] times in a row.
 * Kept in the app's own settings, and published so the tab bar picks it up without a restart.
 */
object ExperimentsUnlock {
    const val TAPS = 7
    /** The countdown toast starts at this tap. */
    const val SHOW_FROM = 3
    /** Longest pause between two taps that still counts as the same run. */
    const val TAP_WINDOW_MS = 2000L
    private const val PREFS_NAME = "app_settings"
    private const val KEY = "ab_tab_unlocked"
    private val unlocked = kotlinx.coroutines.flow.MutableStateFlow<Boolean?>(null)

    fun state(context: android.content.Context): kotlinx.coroutines.flow.StateFlow<Boolean?> {
        if (unlocked.value == null) unlocked.value = context.getSharedPreferences(
            PREFS_NAME, android.content.Context.MODE_PRIVATE).getBoolean(KEY, false)
        return unlocked
    }

    fun unlock(context: android.content.Context) {
        context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            .edit().putBoolean(KEY, true).apply()
        unlocked.value = true
    }
}

/** What is being tried next. Its features graduate to their own pages once they settle. */
@Composable
internal fun ExperimentsPageView(isBlurEnabled: Boolean, isCurrent: Boolean,
    resumeKey: Int, extraBottomPadding: Dp) {
    PageScaffold(title = stringResource(R.string.tab_experiments),
        isBlurEnabled = isBlurEnabled, extraBottomPadding = extraBottomPadding) {
        item {
            SmallTitle(text = stringResource(R.string.experiments_upcoming))
            Card(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                BasicComponent(
                    title = stringResource(R.string.experiments_upcoming_none),
                    summary = stringResource(R.string.experiments_upcoming_summary),
                )
            }
        }
    }
}
