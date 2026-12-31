// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
// Behaviour modelled on HarmonyOS; no HarmonyOS code or assets are included.
package com.os4.musiccover

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Picture
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.view.ViewTreeObserver

/**
 * The capsule waiting under the pill: at rest its rim peeks out at the foot. While a card comes
 * down into the row it stays in the row, its old face on it, and shrinks in under the arrival.
 */
internal class HarmonyStackEdge(
    context: Context,
    private val pill: () -> MiniPlayerView?,
    private val stacked: () -> Boolean,
    private val arriving: () -> MiniPlayerView?,
    private val spreading: () -> Boolean,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x52202020 }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = 0x40FFFFFF
    }
    /** The row's face as it last rested, and where. */
    private var shot: Picture? = null
    private var shotFace = ""
    private var shotWidth = 0
    private val rest = RectF()
    private val front = RectF()
    private val frontPath = Path()
    /** 0 the whole capsule in its place, 1 tucked under with only the rim showing. */
    private var tuck = 1f
    private var shown = 0f
    private var drawn = ""

    private fun boxOf(v: MiniPlayerView, into: RectF) {
        into.set(0f, 0f, v.width.toFloat(), v.height.toFloat())
        v.matrix.mapRect(into)
        into.offset((v.left - left).toFloat(), (v.top - top).toFloat())
    }

    private val follow = ViewTreeObserver.OnPreDrawListener {
        val p = pill()
        val inc = arriving()
        shown = 0f
        if (inc != null) {
            boxOf(inc, front)
            if (stacked() && shot != null && inc.face != shotFace && !rest.isEmpty) {
                // Tucking in over the last two capsule heights of the arrival.
                val t = ((3f * rest.height() - front.height()) / (2f * rest.height())).coerceIn(0f, 1f)
                tuck = t * t * (3f - 2f * t)
                shown = 1f
            }
        } else if (p != null && !spreading() && p.visibility == VISIBLE && p.width > 0 && !p.morphing) {
            boxOf(p, front)
            val alpha = p.alpha * p.transitionAlpha
            if (alpha > 0.99f) {
                rest.set(front)
                if (p.face != shotFace || shot == null) {
                    shot = p.recordContent()
                    shotFace = p.face
                    shotWidth = p.width
                }
            }
            if (stacked()) {
                tuck = 1f
                shown = alpha
            }
        }
        val now = "$shown|$tuck|$front|$rest"
        if (now != drawn) {
            drawn = now
            invalidate()
        }
        true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(follow)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(follow)
        super.onDetachedFromWindow()
    }

    private val box = RectF()

    override fun onDraw(canvas: Canvas) {
        if (shown <= 0f) return
        // At rest the rim hangs off the pill as it stands; arriving, off the row's place.
        box.set(if (arriving() != null) rest else front)
        box.inset(9f * density * tuck, 0f)
        box.offset(0f, 4f * density * tuck)
        val radius = box.height() / 2f
        val save = canvas.save()
        // Only what shows past the front one: its glass is see-through, and a plate behind dims it.
        frontPath.rewind()
        val corner = minOf(front.height() / 2f, rest.height().takeIf { it > 0f }?.div(2f) ?: front.height())
        frontPath.addRoundRect(front, corner, corner, Path.Direction.CW)
        canvas.clipOutPath(frontPath)
        fill.alpha = (0x52 * shown).toInt()
        rim.alpha = (0x40 * shown).toInt()
        canvas.drawRoundRect(box, radius, radius, fill)
        canvas.drawRoundRect(box, radius, radius, rim)
        val face = shot
        if (face != null && tuck < 1f && shotWidth > 0) {
            val layer = canvas.saveLayerAlpha(box, (255 * (1f - 0.65f * tuck) * shown).toInt())
            val scale = box.width() / shotWidth
            canvas.translate(box.left, box.top)
            canvas.scale(scale, scale)
            canvas.drawPicture(face)
            canvas.restoreToCount(layer)
        }
        canvas.restoreToCount(save)
    }
}
