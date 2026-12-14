package com.os4.musiccover

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ComposeShader
import android.graphics.PorterDuff
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.PathInterpolator
import java.lang.ref.WeakReference

/** Time-limited highlights drawn on top of the glass and below the media controls. */
internal class IslandMediaLight(private val corner: Float, private val density: Float) : Drawable() {
    private val clip = Path()
    private val shape = RectF()
    private val matrix = Matrix()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.DITHER_FLAG)
    private var rimRadius = 0f
    private var rimDepth = 0f
    private var bottom: Shader? = null
    private var leftCurve: Shader? = null
    private var rightCurve: Shader? = null
    private var leftTail: Shader? = null
    private var rightTail: Shader? = null
    private var rimReach = 0f
    private val curve = PathInterpolator(.22f, .64f, .32f, 1f)
    private var color = Color.WHITE
    private var shader = gradient(color)
    private var burstX = 0f
    private var burstY = 0f
    private var pulse = 1f
    private var burstAnimation: ValueAnimator? = null
    private var touchX = 0f
    private var touchY = 0f
    private var touchAlpha = 0f
    private var touchAnimation: ValueAnimator? = null
    private var touchActive = false

    private fun gradient(tint: Int) = RadialGradient(0f, 0f, 1f,
        intArrayOf(0xfff6f9ff.toInt(), Color.rgb(
            (Color.red(tint) * .65f + 89).toInt(), (Color.green(tint) * .65f + 89).toInt(),
            (Color.blue(tint) * .65f + 89).toInt()), tint and 0x00ffffff),
        floatArrayOf(0f, .28f, 1f), Shader.TileMode.CLAMP)

    fun tint(value: Int) {
        if (value == color) return
        color = value
        shader = gradient(value)
        tintRim()
        invalidateSelf()
    }
    fun burst(x: Float, y: Float) {
        burstX = x; burstY = y
        burstAnimation?.cancel()
        burstAnimation = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1240L
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener { pulse = it.animatedValue as Float; invalidateSelf() }
            start()
        }
    }
    fun follow(x: Float, y: Float) {
        touchX = x; touchY = y
        if (!touchActive) {
            touchActive = true
            touchAnimation?.cancel()
            touchAlpha = maxOf(touchAlpha, .45f)
            touchAnimation = ValueAnimator.ofFloat(touchAlpha, 1f).apply {
                duration = 130L
                interpolator = curve
                addUpdateListener { touchAlpha = it.animatedValue as Float; invalidateSelf() }
                start()
            }
        }
        invalidateSelf()
    }
    fun releaseTouch() {
        if (!touchActive) return
        touchActive = false
        touchAnimation?.cancel()
        touchAnimation = ValueAnimator.ofFloat(touchAlpha, 0f).apply {
            duration = 720L
            interpolator = curve
            addUpdateListener { touchAlpha = it.animatedValue as Float; invalidateSelf() }
            start()
        }
    }
    fun dispose() {
        burstAnimation?.cancel(); burstAnimation = null; pulse = 1f
        touchAnimation?.cancel(); touchAnimation = null; touchAlpha = 0f; touchActive = false
    }
    override fun onBoundsChange(bounds: Rect) {
        shape.set(bounds)
        clip.rewind()
        clip.addRoundRect(shape,corner,corner,Path.Direction.CW)
        rimRadius = minOf(corner, shape.width() * .5f, shape.height() * .5f)
        rimDepth = minOf(15f * density, rimRadius * .8f, shape.height() * .12f)
        tintRim()
    }
    private fun tintRim() {
        if (rimDepth <= 0f) return
        // Same inward falloff along the straight base and both corner arcs.
        // Peak inside the card, leaving the original glass lip visible.
        val rgb = color and 0x00ffffff
        // Sample one continuous profile only on resize/tint. Zero slope at
        // the crest and both ends avoids a bright line on the glass lip.
        fun smooth(x: Float) = x * x * (3f - 2f * x)
        val stops = FloatArray(65) { it / 64f }
        val colors = IntArray(stops.size) { i ->
            val t = stops[i]
            val opacity = if (t <= .875f) {
                val u = t / .875f
                124f * smooth(u * u * u)
            } else 124f - 96f * smooth((t - .875f) * 8f)
            rgb or ((opacity + .5f).toInt() shl 24)
        }
        val y = shape.bottom
        val r = rimRadius
        val clamp = Shader.TileMode.CLAMP
        // Fade by height, carrying the same profile through the arc and a
        // short way up the side. Both joins share the same mask and tangent.
        rimReach = minOf(1.5f * r, shape.height() * .5f)
        val fade = LinearGradient(0f, y - rimReach, 0f, y,
            IntArray(stops.size) { i ->
                val a = smooth(stops[i]) * (.5f + .5f * stops[i])
                ((255f * a + .5f).toInt() shl 24) or 0xffffff
            }, stops, clamp)
        bottom = ComposeShader(LinearGradient(0f, y - rimDepth, 0f, y, colors, stops, clamp),
            fade, PorterDuff.Mode.DST_IN)
        val arcStops = FloatArray(stops.size) { 1f - (1f - stops[it]) * rimDepth / r }
        fun cornerLight(x: Float) = ComposeShader(
            RadialGradient(x, y - r, r, colors, arcStops, clamp), fade, PorterDuff.Mode.DST_IN)
        leftCurve = cornerLight(shape.left + r)
        rightCurve = cornerLight(shape.right - r)
        fun tail(inner: Float, edge: Float) = ComposeShader(
            LinearGradient(inner, 0f, edge, 0f, colors, stops, clamp), fade, PorterDuff.Mode.DST_IN)
        leftTail = tail(shape.left + rimDepth, shape.left)
        rightTail = tail(shape.right - rimDepth, shape.right)
    }
    private fun drawRim(canvas: Canvas) {
        val y = shape.bottom
        val r = rimRadius
        rimPaint.shader = bottom
        canvas.drawRect(shape.left + r, y - rimDepth, shape.right - r, y, rimPaint)
        rimPaint.shader = leftCurve
        canvas.drawRect(shape.left, y - r, shape.left + r, y, rimPaint)
        rimPaint.shader = rightCurve
        canvas.drawRect(shape.right - r, y - r, shape.right, y, rimPaint)
        if (rimReach > r) {
            rimPaint.shader = leftTail
            canvas.drawRect(shape.left, y - rimReach, shape.left + rimDepth, y - r, rimPaint)
            rimPaint.shader = rightTail
            canvas.drawRect(shape.right - rimDepth, y - rimReach, shape.right, y - r, rimPaint)
        }
    }
    override fun draw(canvas: Canvas) {
        if (shape.isEmpty) return
        val save = canvas.save()
        canvas.clipPath(clip)
        if (rimDepth > 0f) drawRim(canvas)
        if (pulse < 1f) {
            val spread = shape.height() * (.22f + pulse * 1.12f)
            val opacity = minOf(pulse / .22f, (1f - pulse) / .78f)
            val sweep = pulse * pulse
            glow(canvas, burstX + shape.width() * .42f * sweep,
                burstY + shape.height() * .26f * sweep, spread * 1.75f, spread, .61f * opacity)
        }
        if (touchAlpha > 0f) {
            val spread = shape.height() * .51f
            glow(canvas, touchX, touchY, spread * 1.3f, spread, .62f * touchAlpha)
        }
        canvas.restoreToCount(save)
    }
    private fun glow(canvas: Canvas, x: Float, y: Float, width: Float, height: Float, opacity: Float) {
        matrix.setScale(width, height)
        matrix.postTranslate(x, y)
        shader.setLocalMatrix(matrix)
        paint.shader = shader
        paint.alpha = (255f*opacity).toInt()
        canvas.drawRect(shape, paint)
    }
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Android")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

internal class IslandMediaLightTouch {
    enum class Route { PASS, CANCEL_NATIVE, HANDLED }
    private data class Card(val view: WeakReference<View>, val decor: WeakReference<ColorOsMediaCard.Decor>,
                            val seek: WeakReference<View>)
    private val cards = mutableListOf<Card>()
    private val position = IntArray(2)
    private val swipe = IslandHorizontalSwipe()
    private var active: Card? = null
    private var lastDown = -1L
    private var originX = 0f
    private var originY = 0f
    private var claimed = false
    private var nativeCancelled = false

    fun track(view: View, decor: ColorOsMediaCard.Decor, seek: View?) {
        if (cards.any { it.view.get() === view && it.decor.get() === decor && it.seek.get() === seek }) return
        cancel(view)
        cards.removeAll { it.view.get() == null || it.view.get() === view || it.decor.get() == null }
        cards.add(Card(WeakReference(view), WeakReference(decor), WeakReference(seek)))
    }
    fun observe(event: MotionEvent): Route {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (event.downTime == lastDown) return if (claimed) Route.HANDLED else Route.PASS
                reset()
                lastDown = event.downTime
                originX = event.rawX
                originY = event.rawY
                claimed = false
                nativeCancelled = false
                active = cards.firstOrNull { hit(it.view.get(), event.rawX, event.rawY) }
                active?.view?.get()?.let { view ->
                    val seek = active?.seek?.get()
                    // The real seek view is transparent under its renderer but still owns scrubbing.
                    if (seek != null && seek.isShown && contains(seek, originX, originY)) {
                        active = null
                    } else {
                        swipe.start(originX, originY, ViewConfiguration.get(view.context).scaledTouchSlop)
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.downTime != lastDown) return Route.PASS
                val card = active
                if (card != null) {
                    if (!visible(card.view.get()) || event.pointerCount != 1) reset()
                    else if (swipe.move(event.rawX, event.rawY) &&
                        card.decor.get()?.touchLight(event.rawX, event.rawY) == true) {
                        claimed = true
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN ->
                if (event.downTime == lastDown) reset()
        }
        if (!claimed || event.downTime != lastDown) return Route.PASS
        if (nativeCancelled) return Route.HANDLED
        nativeCancelled = true
        return Route.CANCEL_NATIVE
    }
    fun nativeCancel(event: MotionEvent): MotionEvent = MotionEvent.obtain(event).apply {
        // Xiaomi shares its UP and CANCEL handling. Zero the terminal displacement
        // so CANCEL can clear native swipe state without committing a dismissal.
        offsetLocation(originX - event.rawX, originY - event.rawY)
        action = MotionEvent.ACTION_CANCEL
    }

    private fun hit(view: View?, x: Float, y: Float): Boolean {
        if (view == null || !visible(view)) return false
        return contains(view, x, y)
    }
    private fun contains(view: View, x: Float, y: Float): Boolean {
        view.getLocationOnScreen(position)
        return x >= position[0] && x < position[0] + view.width && y >= position[1] && y < position[1] + view.height
    }
    private fun visible(view: View?): Boolean {
        if (view == null || !view.isAttachedToWindow || !view.isShown) return false
        var current: View? = view
        while (current != null) {
            if (current.alpha <= .01f || current.transitionAlpha <= .01f) return false
            current = current.parent as? View
        }
        return true
    }
    fun cancel(view: View) { if (active?.view?.get() === view) reset() }
    fun reset() {
        active?.decor?.get()?.releaseTouchLight()
        active = null
        swipe.reset()
    }
}

/** Recognize horizontal motion on the first move past the spatial threshold. */
internal class IslandHorizontalSwipe {
    private var downX = 0f
    private var downY = 0f
    private var slopSquared = 0f
    private var pending = false
    private var lighting = false

    fun start(x: Float, y: Float, slop: Int) {
        downX = x
        downY = y
        slopSquared = slop.toFloat() * slop
        pending = true
        lighting = false
    }

    fun move(x: Float, y: Float): Boolean {
        if (lighting) return true
        if (!pending) return false
        val dx = x - downX
        val dy = y - downY
        if (dx * dx + dy * dy <= slopSquared * .36f) return false
        pending = false
        if (kotlin.math.abs(dx) <= kotlin.math.abs(dy) * 1.2f) return false
        lighting = true
        return true
    }

    fun reset() {
        pending = false
        lighting = false
    }
}
