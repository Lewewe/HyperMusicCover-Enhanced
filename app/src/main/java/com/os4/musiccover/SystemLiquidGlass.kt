// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
// Developed with the assistance of Anthropic Claude.
package com.os4.musiccover

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Point
import android.graphics.RectF
import android.view.View
import android.view.ViewTreeObserver
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.Deflater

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

    private class Worn(val key: String, val radius: Float, val stop: () -> Unit) {
        /** A glyph mask the wallpaper process holds, or 0 for a rounded rectangle. */
        var mask = 0
        var drawn = 0
    }

    private val clocks: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private var pending: Bitmap? = null
    private var masks = 0
    @Volatile private var dozing = false

    /** On the always-on display there is no glass: the clock draws itself again. */
    @JvmStatic fun aod(on: Boolean) {
        if (dozing == on) return
        dozing = on
        redrawClocks()
        Main.main().post { worn.keys.toList().forEach { publish(it) } }
    }

    fun isWorn(view: View) = view in worn

    private fun clockWanted(view: View) = on("clock") && view.width > 0 && view.height > 0 &&
        Main.keyguardLocked() && !dozing

    /**
     * For the clock's own onDraw: a canvas of ours to draw into, so the digits stay off the screen
     * and their shape goes to the wallpaper process. Null to draw as usual.
     */
    @JvmStatic fun clockCanvas(view: View): Canvas? {
        clocks.add(view)
        pending = null
        if (!clockWanted(view)) {
            unwear(view)
            return null
        }
        val bitmap = Bitmap.createBitmap(maxOf(view.width / 2, 1), maxOf(view.height / 2, 1), Bitmap.Config.ARGB_8888)
        pending = bitmap
        return Canvas(bitmap).apply { scale(.5f, .5f) }
    }

    /** After the clock drew into [clockCanvas]. */
    @JvmStatic fun clockDrawn(view: View) {
        val bitmap = pending ?: return
        pending = null
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        bitmap.recycle()
        var top = 0
        for (p in pixels) top = maxOf(top, p ushr 24)
        if (top == 0) return
        // The OEM's colour can be faint; the shape is what is wanted.
        val shape = IntArray(pixels.size) { minOf((pixels[it] ushr 24) * 255 / top, 255) }
        // Per pixel: how deep inside the digit it is (a smooth slope for the lens), then the shape.
        val bevel = (parts["clock"]?.get(1) ?: 16f) * view.resources.displayMetrics.density
        val radius = (bevel / 8).toInt().coerceIn(3, 10)
        val width = view.width / 2
        val depth = blur(blur(shape, width, radius), width, radius)
        val bytes = ByteArray(pixels.size * 2) { (if (it % 2 == 0) depth[it / 2] else shape[it / 2]).toByte() }
        if (!isWorn(view) && !wear(view, "clock")) return
        val item = worn[view] ?: return
        if (item.mask == 0) item.mask = ++masks
        Main.main().post { publish(view) }
        val print = bytes.contentHashCode()
        if (print == item.drawn) return
        // Packed: a raw mask is past what one broadcast carries, and Android kills the receiver.
        val packer = Deflater(Deflater.BEST_SPEED)
        packer.setInput(bytes)
        packer.finish()
        val packed = ByteArray(bytes.size + 64)
        val length = packer.deflate(packed)
        val whole = packer.finished()
        packer.end()
        if (!whole || length > 200_000) return
        item.drawn = print
        val out = Intent("com.os4.musiccover.WPROBE").setPackage("com.miui.miwallpaper")
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            .putExtra("op", "glassmask").putExtra("id", item.mask)
            .putExtra("w", width).putExtra("h", view.height / 2).putExtra("a", packed.copyOf(length))
        ProbeGuard.send(view.context, out)
    }

    /** A box blur, across then down. */
    private fun blur(from: IntArray, width: Int, radius: Int): IntArray {
        val height = from.size / width
        fun pass(source: IntArray, lines: Int, length: Int, step: Int, stride: Int): IntArray {
            val out = IntArray(source.size)
            val window = radius * 2 + 1
            for (line in 0 until lines) {
                val start = line * stride
                var sum = 0
                for (i in -radius..radius) if (i in 0 until length) sum += source[start + i * step]
                for (i in 0 until length) {
                    out[start + i * step] = sum / window
                    if (i + radius + 1 < length) sum += source[start + (i + radius + 1) * step]
                    if (i - radius >= 0) sum -= source[start + (i - radius) * step]
                }
            }
            return out
        }
        return pass(pass(from, height, width, 1, width), width, height, width, 1)
    }

    /** The clock redraws only when told to: after a switch, or for a new wallpaper process. */
    fun redrawClocks() = Main.main().post {
        clocks.toList().forEach {
            if (!on("clock") || dozing) unwear(it)
            it.invalidate()
        }
    }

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
        worn.values.forEach { it.drawn = 0 }
        worn.keys.toList().forEach { publish(it) }
        redrawClocks()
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

    private fun intOf(view: View, name: String): Int =
        if (!view.javaClass.name.contains("NotificationBackgroundView")) 0
        else runCatching { Xp.getObjectField(view, name) as Int }.getOrDefault(0)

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
        if (Main.keyguardLocked() && !dozing) for ((view, item) in worn) {
            val part = parts[item.key] ?: continue
            if (!view.isAttachedToWindow || !view.isShown || view.width <= 0) continue
            val alpha = alphaOf(view)
            if (alpha <= 0.01f) continue
            // Through the matrix: the pill is scaled by its parents, not only moved.
            matrix.reset()
            view.transformMatrixToGlobal(matrix)
            // A notification's background draws less than the view it sits in.
            val tall = intOf(view, "mActualHeight").takeIf { it > 0 } ?: view.height
            box.set(0f, intOf(view, "mClipTopAmount").toFloat(), view.width.toFloat(),
                (tall - intOf(view, "mClipBottomAmount")).toFloat())
            if (box.height() <= 1f) continue
            val whole = box.width()
            matrix.mapRect(box)
            values.add(box.left)
            values.add(box.top)
            values.add(box.width())
            values.add(box.height())
            values.add(minOf(item.radius * box.width() / whole, box.height() / 2f, box.width() / 2f))
            // bevel, refraction and blur are dp in the app.
            values.add(part[1] * d)
            values.add(part[2] * d)
            values.add(part[3] * d)
            for (i in 4..8) values.add(part[i])
            values.add(minOf(alpha, 1f))
            values.add(item.mask.toFloat())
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
