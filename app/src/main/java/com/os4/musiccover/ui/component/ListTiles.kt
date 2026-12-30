// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.os4.musiccover.ui.component

import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateBounds
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

private val move = BoundsTransform { _, _ ->
    spring(dampingRatio = 0.86f, stiffness = 320f, visibilityThreshold = Rect.VisibilityThreshold)
}

/** A child that takes a row of its own among the tiles: a heading. */
internal fun Modifier.wholeRow(): Modifier = layoutId(WHOLE_ROW)

private const val WHOLE_ROW = "whole row"

/**
 * Cards as a list, or as tiles in two columns, each as tall as what it holds and put in whichever
 * column is shorter. They are the same cards either way, and whatever carries [travels] goes from its
 * place in one to its place in the other.
 */
@Composable
internal fun ListTiles(grid: Boolean, modifier: Modifier = Modifier, content: @Composable LookaheadScope.() -> Unit) {
    // Chosen for the heights the cards are heading for, not for those they pass through.
    val columns = remember { mutableMapOf<Int, Int>() }
    // The box is what the cards' places are measured from; without it that is the whole list.
    Box(modifier) {
        LookaheadScope {
            Layout(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                content = { content() },
            ) { measurables, constraints ->
                val gap = 12.dp.roundToPx()
                val width = constraints.maxWidth
                val cell = (width - gap) / 2
                val ahead = isLookingAhead
                val heights = IntArray(2)
                val placed = measurables.mapIndexed { i, measurable ->
                    val wide = !grid || measurable.layoutId == WHOLE_ROW
                    val card = measurable.measure(Constraints.fixedWidth(if (wide) width else cell))
                    val column = when {
                        wide -> 0
                        ahead -> (if (heights[1] < heights[0]) 1 else 0).also { columns[i] = it }
                        else -> columns[i] ?: 0
                    }
                    val y = if (wide) maxOf(heights[0], heights[1]) else heights[column]
                    val below = y + card.height + gap
                    if (wide) heights.fill(below) else heights[column] = below
                    Triple(card, column * (cell + gap), y)
                }
                layout(width, (maxOf(heights[0], heights[1]) - gap).coerceAtLeast(0)) {
                    placed.forEach { (card, x, y) -> card.placeRelative(x, y) }
                }
            }
        }
    }
}

/** Glides to wherever the layout now puts it, growing or shrinking on the way. */
internal fun Modifier.travels(scope: LookaheadScope): Modifier = animateBounds(scope, boundsTransform = move)

/**
 * One face of a card, list row or tile. After a switch the new one fades in ([content]'s alpha is for
 * the words; what [travels] stays solid) and is laid out at the size the card is heading for, the
 * card uncovering it: measured at every size on the way, a line that only just fits wraps and unwraps.
 */
@Composable
internal fun CardFace(grid: Boolean, switched: Boolean, content: @Composable (alpha: Float) -> Unit) {
    key(grid) {
        // Starts shown: only a switch fades the new words in.
        var shown by remember { mutableStateOf(!switched) }
        LaunchedEffect(Unit) { shown = true }
        val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(220))
        val target = remember { arrayOfNulls<Constraints>(1) }
        Box(Modifier.layout { measurable, constraints ->
            if (isLookingAhead) {
                val placed = measurable.measure(constraints)
                target[0] = Constraints.fixed(placed.width, placed.height)
                layout(placed.width, placed.height) { placed.place(0, 0) }
            } else {
                // With no height set there is nothing to uncover yet.
                val final = target[0]?.takeIf { constraints.hasBoundedHeight }
                val placed = measurable.measure(final ?: constraints)
                val width = if (final == null) placed.width else constraints.maxWidth
                val height = if (final == null) placed.height else constraints.maxHeight
                // The top left stays put, and the card uncovers the rest.
                layout(width, height) { placed.place(0, 0) }
            }
        }) { content(alpha) }
    }
}
