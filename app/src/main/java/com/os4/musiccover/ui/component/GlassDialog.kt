// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.ui.component

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.os4.musiccover.ui.component.liquid.iosIndicatorSpecular
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassDialogDefaults
import top.yukonga.miuix.kmp.material.edgeStroke
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yzc26623.hyperliquidglass.compose.GlassBackdropState
import top.yzc26623.hyperliquidglass.compose.liquidGlass
import top.yukonga.miuix.kmp.glass.GlassDialog as MiuixGlassDialog

/** The page's recording for liquid glass, while the liquid nav bar is on; null otherwise. */
val LocalLiquidPopup = staticCompositionLocalOf<GlassBackdropState?> { null }

/** miuix's dialog; under the liquid nav bar, the floating bar's own glass. */
@Composable
fun GlassDialog(
    backdrop: Backdrop?,
    show: Boolean,
    title: String? = null,
    summary: String? = null,
    onDismissRequest: () -> Unit = {},
    onDismissFinished: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val liquid = LocalLiquidPopup.current
    val corner = 32.dp
    val fill = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = .4f)
    if (liquid != null) GlassDebug.load(androidx.compose.ui.platform.LocalContext.current)
    MiuixGlassDialog(
        show = show,
        backdrop = if (liquid == null) backdrop else null,
        modifier = if (liquid == null) Modifier else Modifier.liquidGlass(liquid) {
            with(GlassDebug) { style(bar, corner.toPx(), fill) }
        }.edgeStroke(RoundedCornerShape(corner), iosIndicatorSpecular, alpha = 0.75f),
        cornerRadius = corner,
        containerColor = if (liquid == null) GlassDialogDefaults.containerColor() else Color.Transparent,
        title = title,
        summary = summary,
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
        content = content,
    )
}
