// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.ui.component

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassCardDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * The app's plain card: miuix's HyperOS 4 glass card with a lit rim, and, for an extension in the
 * list, the glow of its colour from where its icon sits.
 */
@Composable
fun GlassPanel(modifier: Modifier = Modifier, glow: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    // Of the text's colour, so the rim is light on dark and dark on light.
    val lit = MiuixTheme.colorScheme.onSurface
    val rim = Brush.linearGradient(listOf(lit.copy(alpha = .18f), lit.copy(alpha = .03f), lit.copy(alpha = .10f)))
    GlassCard(modifier.border(1.dp, rim, RoundedCornerShape(GlassCardDefaults.CornerRadius)),
        insideMargin = PaddingValues(0.dp)) {
        Column(Modifier.fillMaxWidth().then(if (glow == null) Modifier else Modifier.drawBehind {
            drawRect(Brush.radialGradient(listOf(glow.copy(alpha = .28f), Color.Transparent),
                center = Offset(42.dp.toPx(), 42.dp.toPx()), radius = 180.dp.toPx()))
        }), content = content)
    }
}
