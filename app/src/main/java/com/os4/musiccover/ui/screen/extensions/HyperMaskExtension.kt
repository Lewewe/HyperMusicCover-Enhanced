// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.ui.screen.extensions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.os4.musiccover.ModuleBridge
import com.os4.musiccover.R
import com.os4.musiccover.ui.util.LocalPopupBackdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import com.os4.musiccover.ui.util.PageScaffold
import com.os4.musiccover.uninstallExtension
import com.os4.musiccover.updater.HyperMaskRelease
import top.yukonga.miuix.kmp.preference.SwitchPreference

internal val HyperMaskInfo = ExtensionInfo("HyperMask", "Alpha", HyperMaskRelease,
    R.drawable.ic_extension_hypermask, R.string.hypercanvas_fetching)

/** HyperMask's page. Its one setting lives in the module; styles join it here. */
@Composable
internal fun HyperMaskPage(release: ReleaseState, module: ModuleBridge.State, setMask: (Boolean) -> Unit,
    setStyle: (Int) -> Unit,
    isBlurEnabled: Boolean, extraBottomPadding: Dp, onBack: () -> Unit) {
    val context = LocalContext.current
    val deck = stringResource(R.string.hypermask_style_deck)
    // HyperMask names its own styles, so a new one needs no new HMC-E. 0.1.0 named none.
    val styles = remember(release.installedVersion, context.resources.configuration) {
        runCatching {
            val theirs = context.createPackageContext(HyperMaskRelease.PACKAGE, 0)
                .createConfigurationContext(context.resources.configuration).resources
            theirs.getStringArray(theirs.getIdentifier("mask_styles", "array", HyperMaskRelease.PACKAGE)).toList()
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: listOf("ColorOS", deck)
    }
    LaunchedEffect(release.installedVersion) { if (release.installedVersion == null) onBack() }
    PageScaffold(title = HyperMaskInfo.name, isBlurEnabled = isBlurEnabled,
        extraBottomPadding = extraBottomPadding, onBack = onBack,
        topGlow = rememberExtensionGlow(HyperMaskInfo, release.installedVersion)) {
        item {
            ExtensionHeader(HyperMaskInfo, release.installedVersion,
                if (module.maskSwap) ExtensionStatus.RUNNING else ExtensionStatus.OFF)
        }
        item {
            ExtensionGroup(R.string.extension_group_effects) {
                SwitchPreference(
                    title = HyperMaskInfo.name,
                    summary = stringResource(R.string.hypermask_list_summary),
                    checked = module.maskSwap,
                    enabled = module.alive,
                    onCheckedChange = setMask,
                )
                GlassDropdownPreference(backdrop = LocalPopupBackdrop.current,
                    title = stringResource(R.string.hypermask_style_title),
                    items = styles,
                    selectedIndex = module.maskStyle.coerceIn(0, styles.lastIndex),
                    enabled = module.alive && module.maskSwap,
                    onSelectedIndexChange = setStyle)
            }
        }
        item {
            ExtensionManageGroup(HyperMaskInfo, release, R.string.hypermask_uninstall_summary,
                R.string.hypermask_removed, R.string.hypermask_removed, R.string.hypermask_remove_failed,
                uninstall = { c -> uninstallExtension(c, HyperMaskRelease.PACKAGE) { true } }, onRemoved = onBack)
        }
    }
}