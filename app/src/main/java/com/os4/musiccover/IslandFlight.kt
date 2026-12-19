package com.os4.musiccover

import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.Rect
import android.util.SparseArray
import android.view.SurfaceControl
import java.lang.ref.WeakReference

/**
 * Throws a closing app into the camera hole, as on iPhone. The launcher (Flutter and
 * Rust, out of reach) flies the window, but the layer it moves is made by SystemUI's shell: for the flight that layer
 * goes into one of ours, which leans it and shrinks it on into the hole.
 */
internal object IslandFlight {
    private const val TRANSITIONS = "com.android.wm.shell.shared.TransitionUtil"
    private const val TOUCHES =
        "com.android.wm.shell.multitasking.miuimultiwinswitch.miuiwindowdecor.MulWinSwitchEventController"
    private const val ANIM = "com.android.systemui.statusbar.notification.DynamicIslandWindowAnimController"
    /** Above home and the wallpaper, the only other layers left in a closing transition. */
    private const val LAYER = 1_000_000

    private class App(val pkg: String, val leash: SurfaceControl, val root: SurfaceControl, val startX: Float?)
    class Flight internal constructor(val layer: SurfaceControl, val moved: List<SurfaceControl>,
        val root: SurfaceControl, val degrees: Float, val fromX: Float, val fromY: Float, val camera: Rect)

    @Volatile private var app: App? = null
    /** The copy of the island HyperOS lays under the closing app, by package. */
    private val copies = java.util.concurrent.ConcurrentHashMap<String, WeakReference<Any>>()
    private var touches: Any? = null
    private var installed = false

    fun install(loader: ClassLoader) {
        if (installed) return
        val util = runCatching { Xp.findClass(TRANSITIONS, loader) }.getOrNull() ?: return
        installed = true
        touches = runCatching {
            Xp.findClass(TOUCHES, loader).getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
        }.getOrNull()
        runCatching {
            Xp.hookAll(util, "createLeash") { chain ->
                val leash = chain.proceed()
                if (IslandIphoneGestures.enabled()) runCatching { remember(chain.args[0]!!, chain.args[1]!!, leash) }
                leash
            }
            Xp.hookAll(Xp.findClass(ANIM, loader), "buildElementSurfaceThings") { chain ->
                val model = chain.proceed()
                val pkg = chain.args.getOrNull(1) as? String
                if (model != null && pkg != null) copies[pkg] = WeakReference(model)
                model
            }
            Xp.log("Island flight installed, touches=${touches != null}")
        }.onFailure { Xp.w("Island flight unavailable: $it") }
    }

    private fun remember(info: Any, change: Any, leash: Any?) {
        val mode = Xp.callMethod(change, "getMode") as Int
        if (mode != 2 && mode != 4) return // TRANSIT_CLOSE, TRANSIT_TO_BACK
        val task = Xp.callMethod(change, "getTaskInfo") as? android.app.TaskInfo ?: return
        val pkg = (task.topActivity ?: task.baseActivity)?.packageName ?: return
        val root = Xp.callMethod(Xp.callMethod(info, "getRoot", 0)!!, "getLeash") as SurfaceControl
        // The gesture has only just passed its slop here, so this is where the finger went down.
        app = App(pkg, leash as SurfaceControl, root, finger()?.x)
    }

    private fun finger(): PointF? = runCatching {
        val receivers = Xp.getObjectField(touches!!, "mEventReceiversByDisplay") as SparseArray<*>
        (Xp.callMethod(receivers.get(0)!!, "getLastPoint") as PointF).let { PointF(it.x, it.y) }
    }.getOrNull()

    /** [camera] is in screen pixels. */
    fun start(pkg: String?, camera: Rect, screenWidth: Int): Flight? = runCatching {
        val from = app?.takeIf { it.pkg == pkg } ?: return null
        app = null
        // Without the touches, or closed with a key, it goes straight up.
        val up = finger()
        val moved = if (up != null && from.startX != null) up.x - from.startX else 0f
        val degrees = IslandGesturePolicy.flightDegrees(moved, screenWidth)
        if (!from.leash.isValid || !from.root.isValid) return null
        val builder = SurfaceControl.Builder().setName("HMC-E island flight").setParent(from.root)
        Xp.callMethod(builder, "setContainerLayer")
        val layer = builder.build()
        val copy = copies[pkg]?.get()?.let {
            runCatching { Xp.getObjectField(it, "mElementSurfaceControlParent") as? SurfaceControl }.getOrNull()
        }?.takeIf { it.isValid }
        val leashes = listOfNotNull(copy, from.leash)
        SurfaceControl.Transaction().use { t ->
            t.setLayer(layer, LAYER).setVisibility(layer, true)
            leashes.forEach { t.reparent(it, layer) }
            t.apply()
        }
        Flight(layer, leashes, from.root, degrees, screenWidth / 2f + moved * 0.75f,
            (up?.y ?: 0f) * 0.6f, camera)
    }.onFailure { Xp.w("Island flight failed to start: $it") }.getOrNull()

    private val values = FloatArray(9)
    private val matrix = Matrix()

    /** [hole] is how much of the island's width the camera spans. */
    fun frame(flight: Flight, ms: Long, hole: Float) {
        runCatching {
            val p = IslandGesturePolicy.flightProgress(ms)
            matrix.setRotate(flight.degrees * IslandGesturePolicy.flightTilt(ms),
                flight.fromX + (flight.camera.exactCenterX() - flight.fromX) * p,
                flight.fromY + (flight.camera.exactCenterY() - flight.fromY) * p)
            val scale = IslandGesturePolicy.flightScale(ms, hole)
            matrix.postScale(scale, scale, flight.camera.exactCenterX(), flight.camera.exactCenterY())
            SurfaceControl.Transaction().use { t ->
                Xp.callMethod(t, "setMatrix", flight.layer, matrix, values)
                t.apply()
            }
        }
    }

    /** It is in the hole; HyperOS goes on drawing it, as big as the island, for another half second. */
    fun hide(flight: Flight) {
        runCatching { SurfaceControl.Transaction().use { it.setVisibility(flight.layer, false).apply() } }
    }

    /** Hands the layers back where the launcher and the shell expect them. */
    fun end(flight: Flight) {
        runCatching {
            SurfaceControl.Transaction().use { t ->
                if (flight.root.isValid) flight.moved.filter { it.isValid }.forEach { t.reparent(it, flight.root) }
                t.reparent(flight.layer, null)
                t.apply()
            }
            flight.layer.release()
        }.onFailure { Xp.w("Island flight failed to end: $it") }
    }
}