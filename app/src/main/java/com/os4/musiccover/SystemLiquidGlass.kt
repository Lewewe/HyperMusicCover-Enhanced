// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
// Developed with the assistance of Anthropic Claude.
package com.os4.musiccover

import android.content.Intent
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Point
import android.graphics.RectF
import android.view.View
import android.view.ViewTreeObserver
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * Liquid glass for SystemUI's lock screen parts. SystemUI's window does not hold the wallpaper's
 * pixels, so it draws nothing: it tells the wallpaper process where each part is, and
 * [WallpaperGlass] draws the glass there, under the part.
 *
 * shortcut: the glass follows a moving part a few frames late, and bends the wallpaper only.
 */
internal object SystemLiquidGlass {
    /** Per part: on, then the eight numbers in the app's order (see GlassDebug). */
    private val parts = ConcurrentHashMap<String, FloatArray>()

    private class Worn(val key: String, val radius: Float, val stop: () -> Unit)

    private val worn = WeakHashMap<View, Worn>()
    private var sent = FloatArray(0)
    private var latest: View? = null
    // A part moved after our pre-draw, or without a new frame, is caught once it has settled.
    private val settle = Runnable { latest?.let { publish(it) } }

    fun set(key: String, on: Boolean, values: FloatArray) {
        if (values.size == 8) parts[key] = floatArrayOf(if (on) 1f else 0f) + values
    }

    fun on(key: String) = parts[key]?.get(0) == 1f

    /** Lines for the hook's state file. */
    fun state(): String = parts.entries.joinToString("") { "\nglass_${it.key}=" + it.value.joinToString(",") }

    fun restore(key: String, value: String) {
        val all = value.split(',').mapNotNull { it.toFloatOrNull() }
        if (all.size == 9) parts[key] = all.toFloatArray()
    }

    /** Has [key]'s glass drawn under [view]. False when it is off. */
    fun wear(view: View, key: String, radius: Float = Float.MAX_VALUE): Boolean {
        unwear(view)
        if (!on(key)) return false
        val follow = object : ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
            override fun onPreDraw(): Boolean {
                publish(view)
                latest = view
                Main.main().removeCallbacks(settle)
                Main.main().postDelayed(settle, 120)
                return true
            }

            override fun onViewAttachedToWindow(v: View) = v.viewTreeObserver.addOnPreDrawListener(this)

            override fun onViewDetachedFromWindow(v: View) {
                v.viewTreeObserver.removeOnPreDrawListener(this)
                Main.main().post { publish(v) }
            }
        }
        view.addOnAttachStateChangeListener(follow)
        if (view.isAttachedToWindow) view.viewTreeObserver.addOnPreDrawListener(follow)
        worn[view] = Worn(key, radius) {
            view.removeOnAttachStateChangeListener(follow)
            view.viewTreeObserver.removeOnPreDrawListener(follow)
        }
        view.invalidate()
        return true
    }

    fun unwear(view: View) {
        val item = worn.remove(view) ?: return
        item.stop()
        publish(view)
    }

    /** The wallpaper process is new: it has been told nothing. */
    @JvmStatic fun resend() {
        sent = FloatArray(0)
        worn.keys.toList().forEach { publish(it) }
    }

    fun cornerOf(view: View, fallbackDp: Float): Float {
        val outline = Outline()
        view.outlineProvider?.getOutline(view, outline)
        return outline.radius.takeIf { it > 0f } ?: (fallbackDp * view.resources.displayMetrics.density)
    }

    private fun alphaOf(view: View): Float {
        var alpha = 1f
        var at: Any? = view
        while (at is View) {
            alpha *= at.alpha * at.transitionAlpha
            at = at.parent
        }
        return alpha
    }

    /** Tells the wallpaper process where the glass is now, if that changed. */
    private fun publish(any: View) {
        val context = any.context
        val size = Point()
        @Suppress("DEPRECATION")
        context.getSystemService(android.view.WindowManager::class.java).defaultDisplay.getRealSize(size)
        val d = context.resources.displayMetrics.density
        val values = ArrayList<Float>()
        values.add(size.x.toFloat())
        values.add(size.y.toFloat())
        val matrix = Matrix()
        val box = RectF()
        if (Main.keyguardLocked()) for ((view, item) in worn) {
            val part = parts[item.key] ?: continue
            if (!view.isAttachedToWindow || !view.isShown || view.width <= 0) continue
            val alpha = alphaOf(view)
            if (alpha <= 0.01f) continue
            // Through the matrix: the pill is scaled by its parents, not only moved.
            matrix.reset()
            view.transformMatrixToGlobal(matrix)
            box.set(0f, 0f, view.width.toFloat(), view.height.toFloat())
            matrix.mapRect(box)
            values.add(box.left)
            values.add(box.top)
            values.add(box.width())
            values.add(box.height())
            values.add(minOf(item.radius * box.width() / view.width, box.height() / 2f, box.width() / 2f))
            // bevel, refraction and blur are dp in the app.
            values.add(part[1] * d)
            values.add(part[2] * d)
            values.add(part[3] * d)
            for (i in 4..8) values.add(part[i])
            values.add(minOf(alpha, 1f))
        }
        val now = values.toFloatArray()
        if (now.contentEquals(sent)) return
        sent = now
        val out = Intent("com.os4.musiccover.WPROBE").setPackage("com.miui.miwallpaper")
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            .putExtra("op", "glass").putExtra("v", now)
        ProbeGuard.send(context, out)
    }
}
