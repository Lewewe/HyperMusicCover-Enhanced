// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.ui.screen.extensions

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.os4.musiccover.ModuleBridge
import com.os4.musiccover.R
import com.os4.musiccover.ui.component.GlassPanel
import top.yukonga.miuix.kmp.preference.SwitchPreference

internal const val HYPERMASK_PACKAGE = "com.yzc26623.HyperMask"

/** HyperMask has no page of its own: one switch, on its card. */
@Composable
internal fun HyperMaskCard() {
    val context = LocalContext.current
    var module by remember { mutableStateOf(ModuleBridge.State()) }
    LaunchedEffect(Unit) { module = ModuleBridge.queryAlive(context) }
    GlassPanel(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
        SwitchPreference(
            title = "HyperMask",
            startAction = {
                Image(painterResource(R.drawable.ic_extension_hypermask), null, Modifier.padding(end = 8.dp).size(40.dp))
            },
            summary = stringResource(R.string.hypermask_list_summary),
            checked = module.maskSwap,
            enabled = module.alive,
            onCheckedChange = {
                module = module.copy(maskSwap = it)
                ModuleBridge.setMaskSwap(context, it)
            },
        )
    }
}