// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.ui.screen.extensions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import android.os.Bundle
import com.os4.musiccover.MaskExtension
import com.os4.musiccover.ModuleBridge
import com.os4.musiccover.R
import com.os4.musiccover.ui.util.PageScaffold
import com.os4.musiccover.uninstallExtension
import com.os4.musiccover.updater.HyperMaskRelease

internal val HyperMaskInfo = ExtensionInfo("HyperMask", "Alpha", HyperMaskRelease,
    R.drawable.ic_extension_hypermask, R.string.hypercanvas_fetching)

/** HyperMask's page, drawn from what it declares; HMC-E keeps the values. */
@Composable
internal fun HyperMaskPage(release: ReleaseState, module: ModuleBridge.State, setMask: (Boolean) -> Unit,
    setStyle: (Int) -> Unit, setValue: (String, Any) -> Unit,
    isBlurEnabled: Boolean, extraBottomPadding: Dp, onBack: () -> Unit) {
    val context = LocalContext.current
    val deck = stringResource(R.string.hypermask_style_deck)
    // HyperMask declares its own settings, so a new one needs no new HMC-E.
    val schema = remember(release.installedVersion, context.resources.configuration) {
        val theirs = runCatching {
            context.createPackageContext(HyperMaskRelease.PACKAGE, 0)
                .createConfigurationContext(context.resources.configuration)
        }.getOrNull()
        runCatching { MaskExtension.load(context)?.schema(theirs!!) }.getOrNull()
            ?: LegacySchemas.hyperMask(context, runCatching {
                theirs!!.resources.getStringArray(theirs.resources.getIdentifier("mask_styles", "array",
                    HyperMaskRelease.PACKAGE)).toList()
            }.getOrNull()?.takeIf { it.isNotEmpty() } ?: listOf("ColorOS", deck))
    }
    val state = Bundle().apply {
        schema.getBundle("defaults")?.let { putAll(it) }
        putAll(MaskExtension.values(module.maskCfg))
        putBoolean("on", module.maskSwap)
        putInt("style", module.maskStyle)
    }
    LaunchedEffect(release.installedVersion) { if (release.installedVersion == null) onBack() }
    PageScaffold(title = HyperMaskInfo.name, isBlurEnabled = isBlurEnabled,
        extraBottomPadding = extraBottomPadding, onBack = onBack,
        topGlow = rememberExtensionGlow(HyperMaskInfo, release.installedVersion)) {
        item {
            ExtensionHeader(HyperMaskInfo, release.installedVersion,
                if (module.maskSwap) ExtensionStatus.RUNNING else ExtensionStatus.OFF)
        }
        extensionSchemaItems(schema, state, available = module.alive) { key, value, _ ->
            when (key) {
                "on" -> setMask(value as Boolean)
                "style" -> setStyle(value as Int)
                else -> setValue(key, value)
            }
        }
        item {
            ExtensionManageGroup(HyperMaskInfo, release, R.string.hypermask_uninstall_summary,
                R.string.hypermask_removed, R.string.hypermask_removed, R.string.hypermask_remove_failed,
                uninstall = { c -> uninstallExtension(c, HyperMaskRelease.PACKAGE) { true } }, onRemoved = onBack)
        }
    }
}