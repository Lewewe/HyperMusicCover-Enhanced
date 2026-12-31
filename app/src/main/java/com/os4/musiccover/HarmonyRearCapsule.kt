// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
// Behaviour modelled on HarmonyOS; no HarmonyOS code or assets are included.
package com.os4.musiccover

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout

/**
 * The capsule waiting under the pill: a real one, glass and content, bound to the island that was
 * there before. As something comes down into the row it shrinks and sinks from the pill's place to
 * where only its foot peeks out, and stays.
 */
internal class HarmonyRearCapsule(
    context: Context,
    private val pill: () -> MiniPlayerView?,
    private val arriving: () -> MiniPlayerView?,
    private val leaving: () -> MiniPlayerView?,
    /** The island the pill holds, or is receiving; and the row's islands. */
    private val front: () -> String?,
    private val row: () -> List<String>,
    private val spreading: () -> Boolean,
    private val make: (String) -> MiniPlayerView?,
) : FrameLayout(context) {
    private val density = resources.displayMetrics.density
    private var view: MiniPlayerView? = null
    private var viewKey: String? = null
    private var viewGeneration = -1
    private var frontKey: String? = null
    private var rearKey: String? = null
    private val box = RectF()
    private val cover = Path()
    private val coverBox = RectF()
    private val here = IntArray(2)

    private fun choose() {
        val keys = row()
        val now = front() ?: keys.firstOrNull()
        if (now != frontKey) {
            rearKey = frontKey
            frontKey = now
        }
        if (rearKey == now || rearKey !in keys) rearKey = keys.firstOrNull { it != now }
        if (keys.size < 2) rearKey = null
        val key = rearKey
        if (key == viewKey && viewGeneration == MiniPlayerRuntime.materialGeneration) return
        view?.let(::removeView)
        view = key?.let(make)?.also {
            (it.parent as? ViewGroup)?.removeView(it)
            addView(it, LayoutParams(it.width, it.height))
            it.yieldTouches = true
        }
        viewKey = key.takeIf { view != null }
        viewGeneration = MiniPlayerRuntime.materialGeneration
    }

    private val follow = ViewTreeObserver.OnPreDrawListener {
        // Held as it is while the front one goes up: it rises into the place being left.
        if (leaving() == null) choose()
        place()
        true
    }

    /** The pill, put out of sight while this one stands in for it. */
    private var hidden: MiniPlayerView? = null

    private fun hide(p: MiniPlayerView?) {
        if (hidden !== p) hidden?.transitionAlpha = 1f
        p?.transitionAlpha = 0f
        hidden = p
    }

    private fun place() {
        val p = pill()
        val v = view
        val coming = arriving()
        val inc = coming ?: leaving()
        val rest = p?.restBoxOnScreen()
        // The pill showing what waits here: two of one island would be on screen.
        val same = v != null && p != null && p.visibility == VISIBLE && p.face == v.face
        hide(p.takeIf { same && coming != null })
        // Away while the pill itself goes off to its card or list.
        val away = v == null || rest == null || parent !is ViewGroup || v.width <= 0 ||
            coming == null && same && p!!.alpha >= 0.99f ||
            inc == null && (spreading() || p!!.morphing || p.visibility != VISIBLE)
        visibility = if (away) INVISIBLE else VISIBLE
        if (away) return
        alpha = if (inc != null) 1f else p!!.alpha
        getLocationOnScreen(here)
        if (inc != null) {
            coverBox.set(0f, 0f, inc.width.toFloat(), inc.height.toFloat())
            inc.matrix.mapRect(coverBox)
            coverBox.offset((inc.left - left).toFloat(), (inc.top - top).toFloat())
        } else {
            // The pill's resting place, not where a finger has nudged it: only the foot shows.
            coverBox.set(rest!!.x - here[0], rest.y - here[1],
                rest.x - here[0] + rest.w, rest.y - here[1] + rest.h)
        }
        // In its place while the front one is tall above; tucked over its last two capsule heights.
        val t = when {
            inc != null -> ((3f * rest!!.h - coverBox.height()) / (2f * rest.h)).coerceIn(0f, 1f)
            same -> 0f
            else -> 1f
        }
        val tuck = t * t * (3f - 2f * t)
        val scale = (rest!!.w - 18f * density * tuck) / rest.w
        v!!.pivotX = v.width / 2f
        v.pivotY = v.height.toFloat()
        v.scaleX = scale
        v.scaleY = scale
        v.translationX = rest.x - here[0] + (rest.w - v.width) / 2f - v.left
        v.translationY = rest.y - here[1] + rest.h - v.height - v.top + 5f * density * tuck
        if (inc == null && same) coverBox.setEmpty()
        box.set(coverBox)
        invalidate()
    }

    /** Only what shows past the front one: its glass is see-through. */
    override fun dispatchDraw(canvas: Canvas) {
        cover.rewind()
        val corner = box.height().coerceAtMost(view?.height?.toFloat() ?: box.height()) / 2f
        cover.addRoundRect(box, corner, corner, Path.Direction.CW)
        val save = canvas.save()
        canvas.clipOutPath(cover)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(save)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(follow)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(follow)
        hide(null)
        super.onDetachedFromWindow()
    }
}
