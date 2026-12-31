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
        choose()
        place()
        true
    }

    private fun place() {
        val v = view ?: return
        val p = pill()
        val inc = arriving()
        val rest = p?.restBoxOnScreen()
        val host = parent as? ViewGroup
        // Away while the pill itself goes off to its card or list.
        val away = rest == null || host == null || v.width <= 0 ||
            inc == null && (spreading() || p.morphing || p.visibility != VISIBLE)
        visibility = if (away) INVISIBLE else VISIBLE
        if (away) return
        alpha = if (inc != null) 1f else p!!.alpha * p.transitionAlpha
        val top = inc ?: p!!
        coverBox.set(0f, 0f, top.width.toFloat(), top.height.toFloat())
        top.matrix.mapRect(coverBox)
        coverBox.offset((top.left - left).toFloat(), (top.top - this.top).toFloat())
        // In its place while the arrival is tall above; tucked over its last two capsule heights.
        val t = if (inc == null) 1f else ((3f * rest!!.h - coverBox.height()) / (2f * rest.h)).coerceIn(0f, 1f)
        val tuck = t * t * (3f - 2f * t)
        getLocationOnScreen(here)
        val scale = (rest!!.w - 18f * density * tuck) / rest.w
        v.pivotX = v.width / 2f
        v.pivotY = v.height.toFloat()
        v.scaleX = scale
        v.scaleY = scale
        v.translationX = rest.x - here[0] + (rest.w - v.width) / 2f - v.left
        v.translationY = rest.y - here[1] + rest.h - v.height - v.top + 5f * density * tuck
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
        super.onDetachedFromWindow()
    }
}
