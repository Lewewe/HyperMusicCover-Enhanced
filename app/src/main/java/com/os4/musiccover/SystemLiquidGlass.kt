// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
// Developed with the assistance of Anthropic Claude.
package com.os4.musiccover

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.SurfaceControl
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.function.ObjIntConsumer
import kotlin.math.cos
import kotlin.math.sin

/**
 * Liquid glass for SystemUI's lock screen parts. The glass is each part's own background, so it
 * moves, fades and is clipped with the part; what it bends is [GlassBehind]'s picture.
 */
internal object SystemLiquidGlass {
    /** Per part: on, then the eight numbers in the app's order (see GlassDebug). */
    private val parts = ConcurrentHashMap<String, FloatArray>()

    private class Worn(val key: String, val radius: Float, val stop: () -> Unit) {
        val shader = RuntimeShader(LENS)
        val paint = Paint().also { it.shader = shader }
        /** Where the part was when it was last drawn: view to screen. */
        val at = FloatArray(9)
        /** The clock's digits: their shape, and what it was made from. */
        var mask: BitmapShader? = null
        var drawn = 0
        var read = 0L
        var later: Runnable? = null
    }

    private class Glass(val view: View, val before: Drawable?) : Drawable() {
        override fun draw(canvas: Canvas) = paint(view, canvas)
        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(filter: ColorFilter?) = Unit
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    private val worn = WeakHashMap<View, Worn>()
    private val clocks: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private var pending: Bitmap? = null
    private val nowhere by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }
    @Volatile private var dozing = false

    /** Whether there is anything to take a picture for. */
    fun wanted() = !dozing && parts.values.any { it[0] == 1f } && Main.keyguardLocked()

    /** On the always-on display there is no glass: the clock draws itself again. */
    @JvmStatic fun aod(on: Boolean) {
        val changed = dozing != on
        dozing = on
        // The wallpaper zooms into place for a while after waking.
        if (!on) GlassBehind.refresh(1500)
        if (changed) Main.main().post { redrawAll() }
    }

    /** The wallpaper process drew a new frame. */
    @JvmStatic fun wallpaperDrew() = GlassBehind.refresh(100)

    fun redrawAll() {
        worn.keys.toList().forEach { it.invalidate() }
        clocks.toList().forEach { it.invalidate() }
    }

    fun set(key: String, on: Boolean, values: FloatArray) {
        if (values.size != 8) return
        parts[key] = floatArrayOf(if (on) 1f else 0f) + values
        resend()
    }

    fun on(key: String) = parts[key]?.get(0) == 1f

    /** Lines for the hook's state file. */
    fun state(): String = parts.entries.joinToString("") { "\nglass_${it.key}=" + it.value.joinToString(",") }

    fun restore(key: String, value: String) {
        val all = value.split(',').mapNotNull { it.toFloatOrNull() }
        if (all.size == 9) parts[key] = all.toFloatArray()
    }

    /** Has the wallpaper process say when it draws; it asks again each time it starts. */
    @JvmStatic fun resend() {
        val context = Main.appContext() ?: return
        ProbeGuard.send(context, Intent("com.os4.musiccover.WPROBE").setPackage("com.miui.miwallpaper")
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            .putExtra("op", "glass").putExtra("on", parts.values.any { it[0] == 1f }))
        GlassBehind.refresh(300)
    }

    fun isWorn(view: View) = view in worn

    /**
     * Puts [key]'s glass on [view]. False when it is off. [background] off is for a view whose own
     * onDraw is hooked and calls [paint].
     */
    fun wear(view: View, key: String, radius: Float = Float.MAX_VALUE, background: Boolean = true): Boolean {
        unwear(view)
        if (!on(key)) return false
        val now = FloatArray(9)
        val follow = object : ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
            // Moved by a parent, the view is not drawn again, and would show what was behind it before.
            override fun onPreDraw(): Boolean {
                val item = worn[view] ?: return true
                if (view.isShown) {
                    toScreen(view).getValues(now)
                    if (!now.contentEquals(item.at)) view.invalidate()
                }
                return true
            }

            override fun onViewAttachedToWindow(v: View) = v.viewTreeObserver.addOnPreDrawListener(this)
            override fun onViewDetachedFromWindow(v: View) = v.viewTreeObserver.removeOnPreDrawListener(this)
        }
        view.addOnAttachStateChangeListener(follow)
        if (view.isAttachedToWindow) view.viewTreeObserver.addOnPreDrawListener(follow)
        worn[view] = Worn(key, radius) {
            view.removeOnAttachStateChangeListener(follow)
            view.viewTreeObserver.removeOnPreDrawListener(follow)
            (view.background as? Glass)?.let { view.background = it.before }
        }
        if (background) view.background = Glass(view, view.background)
        view.invalidate()
        GlassBehind.refresh(0)
        return true
    }

    fun unwear(view: View) {
        worn.remove(view)?.stop?.invoke()
    }

    fun cornerOf(view: View, fallbackDp: Float): Float =
        outlineRadius(view).takeIf { it > 0f } ?: (fallbackDp * view.resources.displayMetrics.density)

    private val outline = Outline()
    private fun outlineRadius(view: View): Float {
        outline.setEmpty()
        view.outlineProvider?.getOutline(view, outline)
        return outline.radius
    }

    private val matrix = Matrix()

    /** View to screen, with the animation matrices View's own version leaves out. */
    private fun toScreen(view: View): Matrix {
        matrix.reset()
        var at = view
        while (true) {
            matrix.postConcat(at.matrix)
            at.animationMatrix?.let(matrix::postConcat)
            matrix.postTranslate(at.left.toFloat(), at.top.toFloat())
            val parent = at.parent as? View ?: break
            matrix.postTranslate(-parent.scrollX.toFloat(), -parent.scrollY.toFloat())
            at = parent
        }
        return matrix
    }

    private fun intOf(view: View, name: String): Int =
        runCatching { Xp.getObjectField(view, name) as Int }.getOrDefault(0)

    private val box = RectF()

    /** Draws [view]'s glass. */
    fun paint(view: View, canvas: Canvas) {
        val item = worn[view] ?: return
        val part = parts[item.key] ?: return
        val art = GlassBehind.picture ?: return
        if (dozing || !canvas.isHardwareAccelerated) return
        val d = view.resources.displayMetrics.density
        box.set(0f, 0f, view.width.toFloat(), view.height.toFloat())
        var radius = item.radius
        if (item.key == "notification") {
            // The card draws less than the view it sits in, and a morph gives it a window and corners.
            val tall = intOf(view, "mActualHeight").takeIf { it > 0 } ?: view.height
            box.set(0f, intOf(view, "mClipTopAmount").toFloat(), box.right,
                (tall - intOf(view, "mClipBottomAmount")).toFloat())
            view.clipBounds?.let { if (!box.intersect(RectF(it))) return }
            if (view.clipToOutline) outlineRadius(view).let { if (it >= 0f) radius = it }
        }
        if (box.width() < 1f || box.height() < 1f) return
        toScreen(view).getValues(item.at)
        val m = item.at
        item.shader.run {
            setInputShader("art", art)
            item.mask?.let { setInputShader("mask", it) }
            setFloatUniform("shaped", if (item.mask == null) 0f else 1f)
            setFloatUniform("artScale", GlassBehind.SCALE)
            setFloatUniform("turn", floatArrayOf(m[0], m[3], m[1], m[4]))
            setFloatUniform("move", m[2], m[5])
            setFloatUniform("box", box.left, box.top, box.width(), box.height())
            val half = minOf(box.width(), box.height()) / 2f
            setFloatUniform("radius", minOf(radius, half))
            // bevel, refraction and blur are dp in the app.
            setFloatUniform("bevel", (part[1] * d).coerceIn(1f, half.coerceAtLeast(1f)))
            setFloatUniform("refraction", part[2] * d)
            setFloatUniform("blur", part[3] * d)
            setFloatUniform("dispersion", part[4])
            setFloatUniform("saturation", part[5])
            setFloatUniform("tint", part[6])
            setFloatUniform("highlight", part[7])
            val angle = Math.toRadians(part[8].toDouble())
            setFloatUniform("light", cos(angle).toFloat(), sin(angle).toFloat())
        }
        // A changed shader is only read again when it is set again.
        item.paint.shader = item.shader
        canvas.drawRect(box, item.paint)
    }

    // --- the clock ---

    /**
     * For the clock's own onDraw: a canvas of ours to draw into, so the digits stay off the screen
     * and only their shape is taken. Null to draw as usual.
     */
    @JvmStatic fun clockCanvas(view: View): Canvas? {
        clocks.add(view)
        pending = null
        if (!on("clock") || dozing || view.width <= 1 || view.height <= 1 || !Main.keyguardLocked() ||
            GlassBehind.picture == null) {
            unwear(view)
            return null
        }
        // The clock redraws every frame while it animates: reading each one stutters the lock screen.
        worn[view]?.let { item ->
            if (item.mask != null && SystemClock.uptimeMillis() - item.read < 66) {
                val later = item.later ?: Runnable { view.invalidate() }.also { item.later = it }
                view.removeCallbacks(later)
                view.postDelayed(later, 66)
                return Canvas(nowhere)
            }
        }
        val bitmap = Bitmap.createBitmap(view.width / 2, view.height / 2, Bitmap.Config.ARGB_8888)
        pending = bitmap
        return Canvas(bitmap).apply { scale(.5f, .5f) }
    }

    /** After the clock drew into [clockCanvas]: its glass, on the real [canvas]. */
    @JvmStatic fun clockDrawn(view: View, canvas: Canvas) {
        pending?.let { readDigits(view, it) }
        pending = null
        if (worn[view]?.mask != null) paint(view, canvas)
    }

    private fun readDigits(view: View, bitmap: Bitmap) {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        bitmap.recycle()
        var top = 0
        for (p in pixels) top = maxOf(top, p ushr 24)
        if (top == 0) return
        if (!isWorn(view) && !wear(view, "clock", background = false)) return
        val item = worn[view] ?: return
        item.read = SystemClock.uptimeMillis()
        val bevel = (parts["clock"]?.get(1) ?: 16f) * view.resources.displayMetrics.density
        val radius = (bevel / 8).toInt().coerceIn(3, 10)
        val print = pixels.contentHashCode() * 31 + radius
        if (print == item.drawn) return
        item.drawn = print
        // The OEM's colour can be faint; the shape is what is wanted.
        val shape = IntArray(pixels.size) { minOf((pixels[it] ushr 24) * 255 / top, 255) }
        // Red: how deep inside the digit, a smooth slope for the lens. Green: the shape.
        val depth = blur(blur(shape, width, radius), width, radius)
        for (i in pixels.indices) pixels[i] = -0x1000000 or (depth[i] shl 16) or (shape[i] shl 8)
        item.mask = BitmapShader(Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888),
            Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }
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

    /** The clock redraws only when told to: after a switch, or once there is a picture. */
    fun redrawClocks() = Main.main().post { clocks.toList().forEach { it.invalidate() } }

    // The lens of HyperLiquidGlass, drawn straight to the view: no layer of its own per part.
    // shortcut: twelve taps show as grain past a blur of about 15 dp.
    private const val LENS = """
uniform shader art;
uniform shader mask;
uniform float2x2 turn;
uniform float2 move, light;
uniform float4 box;
uniform float artScale, shaped, radius, bevel, refraction, blur, dispersion, saturation, tint, highlight;

float3 behind(float2 at) {
    at = turn * at + move;
    if (blur < 0.5) return art.eval(at * artScale).rgb;
    float3 sum = float3(0.0);
    for (int i = 0; i < 12; i++) {
        float a = float(i) * 2.39996;
        float r = blur * sqrt((float(i) + 0.5) / 12.0);
        sum += art.eval((at + float2(cos(a), sin(a)) * r) * artScale).rgb;
    }
    return sum / 12.0;
}

half4 main(float2 at) {
    float2 halfSize = box.zw * 0.5;
    float2 p = at - box.xy - halfSize;
    float cover, x, line;
    float2 normal;
    if (shaped > 0.5) {
        float2 m = (at - box.xy) * 0.5;
        float2 here = mask.eval(m).rg;
        cover = here.y;
        if (cover <= 0.0) return half4(0.0);
        float2 slant = float2(mask.eval(m + float2(2.0, 0.0)).r - mask.eval(m - float2(2.0, 0.0)).r,
            mask.eval(m + float2(0.0, 2.0)).r - mask.eval(m - float2(0.0, 2.0)).r);
        normal = length(slant) > 0.004 ? -normalize(slant) : float2(0.0);
        x = clamp(2.0 * (1.0 - here.x), 0.0, 1.0);
        line = smoothstep(0.55, 1.0, x) * step(0.001, length(normal));
    } else {
        float2 q = abs(p) - (halfSize - float2(radius));
        float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
        cover = clamp(0.5 - d, 0.0, 1.0);
        if (cover <= 0.0) return half4(0.0);
        x = 1.0 - clamp(-d / bevel, 0.0, 1.0);
        float r = min(radius * 1.5, min(halfSize.x, halfSize.y));
        float2 o = abs(p) - (halfSize - float2(r));
        float2 away = (o.x > 0.0 || o.y > 0.0) ? normalize(max(o, 0.0))
            : float2(step(o.y, o.x), 1.0 - step(o.y, o.x));
        normal = sign(p) * away;
        line = 1.0 - smoothstep(0.0, 2.5, -d);
    }
    float slope = 1.0 - sqrt(1.0 - x * x);
    // Never further than the part is thick: past that it shows a mirrored jumble.
    float reach = shaped > 0.5 ? bevel : min(halfSize.x, halfSize.y) * 0.6;
    float2 bend = -normal * slope * min(refraction, reach);
    float3 color = behind(at + bend);
    if (dispersion > 0.0 && slope > 0.01) {
        color.r = behind(at + bend * (1.0 - dispersion)).r;
        color.b = behind(at + bend * (1.0 + dispersion)).b;
    }
    color = mix(float3(dot(color, float3(0.213, 0.715, 0.072))), color, saturation);
    // Below zero it darkens.
    color = mix(color, float3(step(0.0, tint)), abs(tint));
    float facing = dot(normal, light);
    color += line * highlight * facing * facing * (facing > 0.0 ? 1.0 : 0.6);
    return half4(half3(clamp(color, 0.0, 1.0)) * half(cover), half(cover));
}
"""
}

/** What is on screen behind SystemUI's own windows: on the lock screen, the wallpaper. */
internal object GlassBehind {
    const val SCALE = 0.5f

    var picture: BitmapShader? = null
        private set
    private var bitmaps = ArrayDeque<Bitmap>()
    private var until = 0L
    private var busy = false
    private var broken = false

    /** A new picture now, and more for [ms] while the wallpaper moves. */
    fun refresh(ms: Long) {
        Main.main().post {
            until = maxOf(until, SystemClock.uptimeMillis() + ms)
            take()
        }
    }

    private fun take() {
        if (busy || broken || !SystemLiquidGlass.wanted()) return
        busy = true
        runCatching(::capture).onFailure {
            broken = true
            Xp.w("MCGlass: no screen capture: $it")
        }
    }

    private fun got(shot: Any?) {
        busy = false
        val bitmap = runCatching { shot?.let { Xp.callMethod(it, "asBitmap") as Bitmap? } }.getOrNull()
        if (bitmap != null) {
            picture = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                .apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }
            bitmaps.addLast(bitmap)
            // The last frames may still be on their way to the screen.
            if (bitmaps.size > 4) bitmaps.removeFirst().recycle()
            SystemLiquidGlass.redrawAll()
        }
        if (SystemClock.uptimeMillis() < until) Main.main().postDelayed(::take, 25)
    }

    private fun capture() {
        val api = runCatching { Class.forName("android.window.ScreenCaptureInternal") }
            .getOrElse { Class.forName("android.window.ScreenCapture") }.name
        val args = Class.forName("$api\$CaptureArgs")
        val builderClass = Class.forName("$api\$CaptureArgs\$Builder")
        val listenerClass = Class.forName("$api\$ScreenCaptureListener")
        val float = Float::class.javaPrimitiveType
        val windows = ourWindows()
        val builder = builderClass.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        builderClass.getMethod("setFrameScale", float, float).invoke(builder, SCALE, SCALE)
        builderClass.getMethod("setExcludeLayers", Array<SurfaceControl>::class.java)
            .invoke(builder, windows.mapNotNull { it.second }.toTypedArray())
        // HyperOS goes by layer names, and only in this mode: without it our own glass is in the
        // picture, bent again by every new one.
        runCatching {
            val int = Int::class.javaPrimitiveType
            builderClass.getMethod("setCaptureMode", int).invoke(builder, 1)
            builderClass.getMethod("setMiCaptureMode", int).invoke(builder, 1)
            builderClass.getMethod("setExcludeOrIncludeLayerNames", Array<String>::class.java)
                .invoke(builder, windows.map { it.first + "#" }.toTypedArray())
        }
        val listener = listenerClass.getConstructor(ObjIntConsumer::class.java)
            .newInstance(ObjIntConsumer<Any?> { shot, _ -> Main.main().post { got(shot) } })
        val global = Class.forName("android.view.WindowManagerGlobal")
        val service = global.getMethod("getWindowManagerService").invoke(null)!!
        Class.forName("android.view.IWindowManager")
            .getMethod("captureDisplay", Int::class.javaPrimitiveType, args, listenerClass)
            .invoke(service, 0, builderClass.getMethod("build").invoke(builder), listener)
    }

    /** Title and surface of every window of this process. */
    private fun ourWindows(): List<Pair<String, SurfaceControl?>> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val roots = Xp.getObjectField(global.getMethod("getInstance").invoke(null)!!, "mRoots") as List<*>
        return roots.filterNotNull().map { root ->
            val title = (Xp.getObjectField(root, "mWindowAttributes") as WindowManager.LayoutParams).title
            title.toString() to (Xp.callMethod(root, "getSurfaceControl") as? SurfaceControl)?.takeIf { it.isValid }
        }.filter { it.first.isNotEmpty() }
    }
}
