package com.os4.musiccover

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import com.android.provision.renderengine.ReusableBitmapShader
import dalvik.system.PathClassLoader
import kotlin.math.ceil
import kotlin.math.min

/**
 * HyperOS setup's moving mesh-gradient background and glass logo, run from the phone's own
 * Provision app rather than copied: its classes are loaded from the installed APK (no root
 * needed, the APK is world-readable), so no Xiaomi code ships in this AGPL app. Only the logo
 * bitmaps are swapped for this app's name. Returns null wherever that is not possible.
 */
internal class ProvisionGlow private constructor(
    val view: View,
    private val controller: Any,
    private val cls: Class<*>,
) {
    fun call(name: String) { cls.getMethod(name).invoke(controller) }

    fun start(admission: Boolean) {
        cls.getMethod("start", Boolean::class.javaPrimitiveType).invoke(controller, admission)
    }

    /** 0..1 on the start button's shadow; Provision holds it at 0 while the button enters. */
    fun setButtonShadowFade(f: Float) {
        cls.getMethod("setButtonShadowFade", Float::class.javaPrimitiveType).invoke(controller, f)
    }

    fun stop() { runCatching { call("stop") } }

    /** Runs the glow [seconds] ahead (after [start]), in Provision's own 50ms steps. */
    fun fastForward(seconds: Float) = runCatching {
        val painter = cls.getDeclaredField("mGlowPainter").apply { isAccessible = true }.get(controller)!!
        val update = painter.javaClass.getMethod("update", Float::class.javaPrimitiveType)
        repeat((seconds / 0.05f).toInt()) { update.invoke(painter, 0.05f) }
    }.onFailure { Log.w(TAG, "no fast-forward", it) }

    /** The glow paints the start button's soft shadow under [button], as on the real welcome page. */
    fun setStartButton(button: View) {
        cls.getMethod("setStartButtons", Array<View>::class.java).invoke(controller, arrayOf(button))
    }

    companion object {
        private const val TAG = "ProvisionGlow"
        private const val PKG = "com.android.provision"
        private const val RE = "$PKG.renderengine"

        /** [home]: the welcome scene (admission + idle glow); otherwise the "all set" scene. */
        private var loaded: Pair<Context, ClassLoader>? = null

        /** Provision's resources and its dex, loaded once per process. */
        private fun provision(context: Context): Pair<Context, ClassLoader> = loaded ?: run {
            val pc = context.applicationContext.createPackageContext(PKG, 0) // resources; code below
            // Provision's dex in a loader of our own, so its Utils (whose static init needs the
            // system uid) and ReusableBitmapShader (a hidden API) resolve to this app's stand-ins.
            val app = ProvisionGlow::class.java.classLoader!!
            val cl = object : PathClassLoader(pc.applicationInfo.sourceDir, Context::class.java.classLoader) {
                override fun loadClass(name: String, resolve: Boolean): Class<*> =
                    if (name in STAND_INS) app.loadClass(name) else super.loadClass(name, resolve)
            }
            (pc to cl as ClassLoader).also { loaded = it }
        }

        private val STAND_INS = setOf("$PKG.Utils", "$RE.ReusableBitmapShader")
        private const val MORPH = "$PKG.ui40.widget.MorphingButton"

        /**
         * Provision's start button: a glass circle (HyperOS's own glass material) that, tapped,
         * would stretch into a white 60dp card [targetWidth] wide; here it is a plain glass button.
         */
        fun morphButton(context: Context, targetWidth: Int, onClick: () -> Unit): View? = runCatching {
            val (pc, cl) = provision(context)
            // Everything it touches from attach and draw, initialised here where a failure is caught.
            cl.loadClass("$PKG.ui40.widget.GlassMaterialHelper")
                .getMethod("isSupported", Context::class.java).invoke(null, pc)
            cl.loadClass("miuix.provision.ProvisionLibUtils").getMethod("isLowDevice").invoke(null)
            Class.forName("$PKG.ui40.animation.AnimationConfig", true, cl)
            val cls = cl.loadClass(MORPH)
            (cls.getConstructor(Context::class.java).newInstance(pc) as View).apply {
                cls.getMethod("setTargetWidth", Int::class.javaPrimitiveType).invoke(this, targetWidth)
                setOnClickListener { onClick() }
            }
        }.onFailure { Log.w(TAG, "no Provision start button", it) }.getOrNull()

        fun create(context: Context, home: Boolean, logoText: String): ProvisionGlow? = runCatching {
            if (Build.VERSION.SDK_INT < 34) return null // Canvas.drawMesh
            val (pc, cl) = provision(context)
            val f = Float::class.javaPrimitiveType
            val rvl = cl.loadClass("$RE.RenderViewLayout")
            val mode = cl.loadClass("$RE.RenderViewLayout\$Mode")
            val gc = cl.loadClass("$RE.GlowController")
            val logoCls = cl.loadClass("$RE.LogoOverlayView")
            // Provision's own setup: hardware mode at 0.3 scale (StartupLanguageActivity).
            val layout = rvl.getConstructor(Context::class.java).newInstance(pc) as View
            rvl.getMethod("setScaleMode", mode).invoke(layout,
                mode.enumConstants!!.first { (it as Enum<*>).name == "HARDWARE" })
            rvl.getMethod("setRenderScale", f).invoke(layout, 0.3f)
            val controller = if (home) gc.getConstructor(rvl, f).newInstance(layout, 1f)
                // Palette 1 (lavender): where Provision's glow is by the time "Setup complete" shows,
                // after its ~3s "Preparing system" that this app has no use for.
                else gc.getConstructor(rvl, f, Int::class.javaPrimitiveType).newInstance(layout, 0f, 1)
            gc.getDeclaredField("mGlowPainter").apply { isAccessible = true }.get(controller)
                ?.let { ReusableBitmapShader.PAINTERS.add(it) }
            val logo = logoCls.getConstructor(Context::class.java).newInstance(pc) as View
            swapLogo(logoCls, logo, logoText)
            gc.getMethod("setLogoOverlay", logoCls).invoke(controller, logo)
            val root = FrameLayout(context).apply {
                addView(layout, MATCH_PARENT, MATCH_PARENT)
                addView(logo, MATCH_PARENT, MATCH_PARENT)
            }
            ProvisionGlow(root, controller!!, gc)
        }.onFailure { Log.w(TAG, "falling back to the static background", it) }.getOrNull()

        private fun swapLogo(cls: Class<*>, logo: Any, text: String) {
            fun field(n: String) = cls.getDeclaredField(n).apply { isAccessible = true }
            val (mask, udf) = logoBitmaps(text)
            (field("mLogoBitmap").get(logo) as Bitmap?)?.recycle()
            (field("mUdfBitmap").get(logo) as Bitmap?)?.recycle()
            val shader = field("mLogoShader").get(logo) as RuntimeShader
            fun bs(b: Bitmap) = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                .apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }
            val ms = bs(mask)
            val us = bs(udf)
            shader.setInputShader("uMainLogo", ms)
            shader.setInputShader("uMainLogoUdf", us)
            field("mLogoBitmap").set(logo, mask)
            field("mUdfBitmap").set(logo, udf)
            field("mMainLogoShader").set(logo, ms)
            field("mMainLogoUdfShader").set(logo, us)
            field("mLogoTexWidth").setFloat(logo, mask.width.toFloat())
            field("mLogoTexHeight").setFloat(logo, mask.height.toFloat())
        }

        /**
         * White alpha mask of [text] plus its inner distance field, in Provision's encoding
         * (main_logo_udf.png): red = 16/255 per pixel from the glyph's edge, 0 outside.
         */
        internal fun logoBitmaps(text: String): Pair<Bitmap, Bitmap> {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 112f
                typeface = Typeface.create(Typeface.DEFAULT, 500, false)
            }
            val pad = 12
            val w = ceil(p.measureText(text)).toInt() + pad * 2
            val h = 141 // Provision's own logo height
            val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val fm = p.fontMetrics
            Canvas(mask).drawText(text, pad.toFloat(), (h - fm.ascent - fm.descent) / 2, p)
            val px = IntArray(w * h).also { mask.getPixels(it, 0, w, 0, 0, w, h) }
            // Two-pass chamfer distance to the nearest outside pixel.
            val d = FloatArray(w * h) { if ((px[it] ushr 24) > 127) 1e6f else 0f }
            val diag = 1.4142f
            for (y in 0 until h) for (x in 0 until w) {
                val i = y * w + x
                if (d[i] == 0f) continue
                var v = d[i]
                if (x > 0) v = min(v, d[i - 1] + 1)
                if (y > 0) {
                    v = min(v, d[i - w] + 1)
                    if (x > 0) v = min(v, d[i - w - 1] + diag)
                    if (x < w - 1) v = min(v, d[i - w + 1] + diag)
                }
                d[i] = if (x == 0 || y == 0) min(v, 1f) else v
            }
            for (y in h - 1 downTo 0) for (x in w - 1 downTo 0) {
                val i = y * w + x
                if (d[i] == 0f) continue
                var v = d[i]
                if (x < w - 1) v = min(v, d[i + 1] + 1)
                if (y < h - 1) {
                    v = min(v, d[i + w] + 1)
                    if (x < w - 1) v = min(v, d[i + w + 1] + diag)
                    if (x > 0) v = min(v, d[i + w - 1] + diag)
                }
                d[i] = v
            }
            for (i in px.indices) {
                val r = min((d[i] - 1).coerceAtLeast(0f) * 16f, 255f).toInt()
                px[i] = Color.argb(255, r, 0, 0)
            }
            val udf = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
            return mask to udf
        }
    }
}
