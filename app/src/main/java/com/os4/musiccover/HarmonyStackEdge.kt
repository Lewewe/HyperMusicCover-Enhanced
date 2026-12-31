// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
// Behaviour modelled on HarmonyOS; no HarmonyOS code or assets are included.
package com.os4.musiccover

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.view.ViewTreeObserver

/** The rim of the capsule waiting under the pill, peeking out at its foot. */
internal class HarmonyStackEdge(
    context: Context,
    private val pill: () -> MiniPlayerView?,
    private val stacked: () -> Boolean,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x52202020 }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = 0x40FFFFFF
    }
    private val box = RectF()
    private val front = Path()
    private var shown = 0f
    private val drawn = RectF()
    private var drawnAlpha = 0f
    private val follow = ViewTreeObserver.OnPreDrawListener {
        val p = pill()
        shown = if (p != null && p.visibility == VISIBLE && p.width > 0 && !p.morphing && stacked())
            p.alpha * p.transitionAlpha else 0f
        if (p != null) {
            box.set(0f, 0f, p.width.toFloat(), p.height.toFloat())
            p.matrix.mapRect(box)
            box.offset((p.left - left).toFloat(), (p.top - top).toFloat())
        }
        if (shown != drawnAlpha || box != drawn) invalidate()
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

    override fun onDraw(canvas: Canvas) {
        drawnAlpha = shown
        drawn.set(box)
        if (shown <= 0f) return
        val radius = box.height() / 2f
        front.rewind()
        front.addRoundRect(box, radius, radius, Path.Direction.CW)
        val save = canvas.save()
        // Only what shows past the pill: its glass is see-through, and a plate behind it dims it.
        canvas.clipOutPath(front)
        val inset = 9f * density
        val peek = 4f * density
        fill.alpha = (0x52 * shown).toInt()
        rim.alpha = (0x40 * shown).toInt()
        val l = box.left + inset
        val r = box.right - inset
        canvas.drawRoundRect(l, box.top + peek, r, box.bottom + peek, radius, radius, fill)
        canvas.drawRoundRect(l, box.top + peek, r, box.bottom + peek, radius, radius, rim)
        canvas.restoreToCount(save)
    }
}
