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
    /** A newcomer is still coming out from behind the pill's place: this one is in it, whole. */
    private val covering: () -> Boolean,
    /** How far up a newcomer short of room below pushes this one. */
    private val lift: () -> Float,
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
    private var corner = 0f
    private val coverBox = RectF()
    private val here = IntArray(2)
    /** How far tucked it is drawn, 0 in the pill's place to 1 peeking; it eases to where it belongs. */
    private var sunk = 0f
    private var drawnAt = 0L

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
    var hidden: MiniPlayerView? = null
        private set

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
        // Rising back into the place, it stands in for the pill until it has arrived.
        // Over a list it stays in the place the whole time: handing to the pill and back
        // blinked at both ends.
        val standing = same && (coming != null ||
            visibility == VISIBLE && (spreading() || leaving() != null && sunk > 0.02f))
        // Or something is flying home to the pill, which may already be bound to it: it stays out
        // of sight until the flight has handed over (faded out, on landing).
        // From the list the pill is bound to what is flying home before the flight is drawn.
        val early = v != null && coming != null && coming !== p && (spreading() || coming.alpha > 0.01f)
        hide(p.takeIf { standing || early })
        // Away while the pill itself goes off to its card or list.
        val away = v == null || rest == null || parent !is ViewGroup || v.width <= 0 ||
            // One island is drawn once: the pill's own, unless this one is standing in for it.
            coming == null && same && !standing ||
            inc == null && (spreading() && !standing || p!!.morphing || p.visibility != VISIBLE)
        if (away) {
            visibility = INVISIBLE
            drawnAt = 0L
            return
        }
        // Coming into sight it starts where the eye has it: tucked under one going up, else in
        // the pill's place.
        if (visibility != VISIBLE) sunk = if (inc != null && coming == null) 1f else 0f
        visibility = VISIBLE
        alpha = if (inc != null || standing) 1f else p!!.alpha
        // Where it is laid out, without the shortcuts' follow matrix it shares with the pill.
        (parent as ViewGroup).getLocationOnScreen(here)
        here[0] += left
        here[1] += top
        // Cut to the front one as it is drawn this frame, nudged or growing into its card.
        val top = inc ?: p!!
        coverBox.set(0f, 0f, top.width.toFloat(), top.height.toFloat())
        top.matrix.mapRect(coverBox)
        coverBox.offset((top.left - left).toFloat(), (top.top - this.top).toFloat())
        corner = top.corner
        // Tucked by how near the foot of what comes down, or goes up, is to the place's: the
        // last two capsule heights, so a light pull leaves it peeking.
        val target = when {
            inc != null -> (1f - (rest!!.y - here[1] + rest.h - coverBox.bottom) / (2f * rest.h))
                .coerceIn(0f, 1f)
            // The list is out: it rises the rest of the way and the pill takes over.
            standing -> 0f
            else -> 1f
        }
        val now = android.os.SystemClock.uptimeMillis()
        val dt = if (drawnAt == 0L) 0L else now - drawnAt
        drawnAt = now
        if (covering()) sunk = 0f else sunk += (target - sunk) * (1f - kotlin.math.exp(-dt / 90f))
        if (kotlin.math.abs(target - sunk) < 0.005f) sunk = target else postInvalidateOnAnimation()
        val tuck = sunk * sunk * (3f - 2f * sunk)
        val scale = (rest!!.w - 18f * density * tuck) / rest.w
        v!!.pivotX = v.width / 2f
        v.pivotY = v.height.toFloat()
        v.scaleX = scale
        v.scaleY = scale
        v.translationX = rest.x - here[0] + (rest.w - v.width) / 2f - v.left
        v.translationY = rest.y - here[1] + rest.h - v.height - v.top + 5f * density * tuck - lift()
        // On top while the newcomer comes out; under it again, only what peeks is drawn,
        // or two layers of glass would stack into a milkier one.
        // Alone in the place, standing for a pill already put out of sight: nothing covers it.
        if (covering() || standing && inc == null) box.setEmpty() else box.set(coverBox)
        invalidate()
    }

    /** Only what shows past the front one: its glass is see-through. */
    override fun dispatchDraw(canvas: Canvas) {
        cover.rewind()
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
