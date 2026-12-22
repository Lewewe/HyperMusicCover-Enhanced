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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.os4.musiccover.ui.util.AppBackground
import com.os4.musiccover.ui.util.appBackground
import com.os4.musiccover.ui.util.pinnedPicture
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * The app's plain card, in the style picked under Settings: miuix's card as it is, soft glass
 * (HyperOS 4's, with a lit rim) or frosted glass. [glow] is the colour of an extension in the list,
 * from where its icon sits.
 */
@Composable
fun GlassPanel(modifier: Modifier = Modifier, glow: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    val inside: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().then(if (glow == null) Modifier else Modifier.drawBehind {
            drawRect(Brush.radialGradient(listOf(glow.copy(alpha = .28f), Color.Transparent),
                center = Offset(42.dp.toPx(), 42.dp.toPx()), radius = 180.dp.toPx()))
        }), content = content)
    }
    appBackground() // loads the saved style along with the picture
    if (AppBackground.cards == AppBackground.CARDS_SOFT) {
        GlassCard(modifier.cardGlass(), insideMargin = PaddingValues(0.dp), content = inside)
    } else {
        Card(modifier.cardGlass(), colors = cardColors(), insideMargin = PaddingValues(0.dp), content = inside)
    }
}

/** What the picked card style puts on a card, after its outer padding. */
@Composable
fun Modifier.cardGlass(): Modifier {
    appBackground()
    val shape = RoundedCornerShape(CardDefaults.CornerRadius)
    return when (AppBackground.cards) {
        AppBackground.CARDS_SOFT -> {
            // Of the text's colour, so the rim is light on dark and dark on light.
            val lit = MiuixTheme.colorScheme.onSurface
            border(1.dp, Brush.linearGradient(listOf(lit.copy(alpha = .18f), lit.copy(alpha = .03f), lit.copy(alpha = .10f))), shape)
        }
        // The blurred background picture behind the card. With no picture there is nothing to blur.
        AppBackground.CARDS_FROSTED -> AppBackground.frosted?.let { clip(shape).pinnedPicture(it) } ?: this
        else -> this
    }
}

/** [color] as the picked card style fills a card with it. */
@Composable
fun cardColors(color: Color = MiuixTheme.colorScheme.surfaceContainer) = CardDefaults.defaultColors(
    color = when {
        AppBackground.cards == AppBackground.CARDS_NORMAL -> color
        // On the bare light page a see-through white all but disappears into it.
        AppBackground.frosted == null && MiuixTheme.colorScheme.surface.luminance() > .5f -> color
        else -> color.copy(alpha = color.alpha * .6f)
    },
)
