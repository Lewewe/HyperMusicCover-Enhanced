// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.glass.GlassCardDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * The app's plain card: frosted: miuix's card let through, no outline, and, for an extension in the
 * list, the glow of its colour from where its icon sits.
 */
@Composable
fun GlassPanel(modifier: Modifier = Modifier, glow: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    // No blur: behind a card there is only the plain page.
    // On the light page a see-through white all but disappears into it, so there it is solid.
    val light = MiuixTheme.colorScheme.surface.luminance() > .5f
    val fill = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = if (light) 1f else .58f)
    Card(modifier, cornerRadius = GlassCardDefaults.CornerRadius, insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(color = fill)) {
        Column(Modifier.fillMaxWidth().then(if (glow == null) Modifier else Modifier.drawBehind {
            drawRect(Brush.radialGradient(listOf(glow.copy(alpha = .28f), Color.Transparent),
                center = Offset(42.dp.toPx(), 42.dp.toPx()), radius = 180.dp.toPx()))
        }), content = content)
    }
}
