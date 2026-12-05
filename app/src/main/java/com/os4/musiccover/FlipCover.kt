package com.os4.musiccover

import android.animation.ValueAnimator
import android.graphics.Outline
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.PathInterpolator
import android.widget.ImageView

/**
 * A tap on the MIX Flip outer card's artwork opens it big, as the inner lock screen's does: the
 * artwork rises out of the card into a square above it, as wide as the card's content; the card
 * itself stays as it is, and the title and artist slide over to where the thumbnail was. Another
 * tap closes it. It stays in the card's column, so the strip by the lenses stays clear.
 *
 * The artwork is drawn past the card's top, so the card stops clipping to its outline while it
 * is open. A touch up there never reaches the card, so a see-through view over the big artwork,
 * in the list's full-screen parent, takes the tap that closes it.
 */
internal class FlipCover(
    private val item: ViewGroup,
    private val art: View,
    private val image: ImageView,
    private val badge: View?,
    private val texts: List<View>,
    private val bg: View,
) : View.OnClickListener {
    private var p = 0f
    private var open = false
    private var anim: ValueAnimator? = null
    private var big = 0f
    private var scale = 1f
    private val catcher = View(item.context).apply { setOnClickListener(this@FlipCover) }
    private val dens = item.resources.displayMetrics.density

    init {
        art.setOnClickListener(this)
        // The card gone (music off): closed, and the catcher must not be left eating touches.
        item.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                anim?.cancel(); open = false
                (catcher.parent as? ViewGroup)?.removeView(catcher)
                set(0f)
            }
        })
    }

    override fun onClick(v: View) {
        // Opened only while the card is the list's one row (music on): with notifications it stays.
        if (!open && (item.parent as? ViewGroup)?.childCount != 1) return
        open = !open
        if (!open) (catcher.parent as? ViewGroup)?.removeView(catcher)
        anim?.cancel()
        anim = ValueAnimator.ofFloat(p, if (open) 1f else 0f).apply {
            duration = 420
            interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
            addUpdateListener { set(it.animatedValue as Float) }
            doOnEnd { if (open) catch() }
            start()
        }
    }

    private fun ValueAnimator.doOnEnd(block: () -> Unit) = addListener(object : android.animation.AnimatorListenerAdapter() {
        var cancelled = false
        override fun onAnimationCancel(a: android.animation.Animator) { cancelled = true }
        override fun onAnimationEnd(a: android.animation.Animator) { if (!cancelled) block() }
    })

    private fun set(v: Float) {
        p = v
        val top0 = art.top.toFloat()
        val w0 = art.width.toFloat().coerceAtLeast(1f)
        val wide = bg.width.toFloat()
        // As wide as the card, never past the screen's top: the same gap above as at the side.
        val at = IntArray(2).also { bg.getLocationInWindow(it) }
        val room = at[1] - at[0].coerceAtLeast(0) - top0
        big = minOf(wide, room).coerceAtLeast(w0)

        item.clipChildren = p <= 0f
        item.clipToPadding = p <= 0f
        item.clipToOutline = p <= 0f
        rounded(p > 0f)
        flat(p > 0f)
        // Scaled about its centre: the OEM's song-change flip leaves it turned about that centre
        // (rotationY), and any other pivot would mirror it off to one side.
        art.pivotX = w0 / 2f
        art.pivotY = art.height / 2f
        scale = 1f + (big / w0 - 1f) * p
        art.scaleX = scale
        art.scaleY = scale
        val grow = w0 / 2f * (scale - 1f)
        // Above the card, as far from its top as the thumbnail sat inside it.
        art.translationY = -(big + 2f * top0) * p + grow
        art.translationX = (bg.left - art.left + (wide - big) / 2f) * p + grow
        art.invalidateOutline()
        badge?.alpha = 1f - p
        // The thumbnail's rim, scaled up, would ring the big artwork.
        image.foreground?.alpha = (255 * (1f - p)).toInt()
        val shift = (art.left - (texts.firstOrNull()?.left ?: art.left)) * p
        texts.forEach { it.translationX = shift }
    }

    /**
     * The artwork's rounding scaled with it would round the big square like an app icon: its
     * corners go from the thumbnail's to [BIG_RADIUS_DP] on screen instead.
     */
    private var native: ViewOutlineProvider? = null
    private val corners = object : ViewOutlineProvider() {
        private val o = Outline()
        override fun getOutline(view: View, outline: Outline) {
            native?.getOutline(view, o)
            val r0 = if (o.canClip()) o.radius else 0f
            val r = r0 + (BIG_RADIUS_DP * dens / scale - r0) * p
            outline.setRoundRect(0, 0, view.width, view.height, r)
        }
    }

    private fun rounded(on: Boolean) {
        if (on && art.outlineProvider !== corners) { native = art.outlineProvider; art.outlineProvider = corners }
        else if (!on && art.outlineProvider === corners) art.outlineProvider = native
    }

    /**
     * A layer on the artwork is drawn at the thumbnail's size and then scaled up, pixelated:
     * while big it is drawn straight, its layers back when it closes.
     */
    private var layers: IntArray? = null
    private fun flat(on: Boolean) {
        val views = arrayOf(art, image)
        if (on && layers == null) {
            layers = IntArray(2) { views[it].layerType }
            views.forEach { it.setLayerType(View.LAYER_TYPE_NONE, null) }
        } else if (!on) layers?.let { l -> views.forEachIndexed { i, v -> v.setLayerType(l[i], null) }; layers = null }
    }

    /** The see-through view over the open artwork, in the list's parent, which spans the screen. */
    private fun catch() {
        val host = item.parent?.parent as? ViewGroup ?: return
        if (catcher.parent == null) host.addView(catcher, ViewGroup.LayoutParams(big.toInt(), big.toInt()))
        // From the card, not the artwork: the OEM's flip leaves it turned (rotationY), and its
        // window position would be its mirrored edge.
        val b = IntArray(2).also { bg.getLocationInWindow(it) }
        val h = IntArray(2).also { host.getLocationInWindow(it) }
        catcher.translationX = b[0] + (bg.width - big) / 2f - h[0] - catcher.left
        catcher.translationY = b[1] - bg.top - big - art.top - h[1] - catcher.top
    }

    private companion object {
        const val BIG_RADIUS_DP = 20f
    }
}
