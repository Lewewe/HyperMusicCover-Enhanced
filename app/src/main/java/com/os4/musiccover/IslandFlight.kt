package com.os4.musiccover

import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.SurfaceControl
import java.lang.ref.WeakReference

/**
 * Throws a closing app into the camera hole, as on iPhone. The launcher (Flutter and
 * Rust, out of reach) flies the window, but the layer it moves is made by SystemUI's shell: for the flight that layer
 * goes into one of ours, which leans it. Where the window ends up, and in what shape, the launcher
 * asks SystemUI: an upright one behind the camera, where HyperOS answers with the island's own.
 */
internal object IslandFlight {
    private const val TRANSITIONS = "com.android.wm.shell.shared.TransitionUtil"
    private const val TOUCHES =
        "com.android.wm.shell.multitasking.miuimultiwinswitch.miuiwindowdecor.MulWinSwitchEventController\$EventReceiver"
    private const val ANIM = "com.android.systemui.statusbar.notification.DynamicIslandWindowAnimController"
    private const val END = "com.android.systemui.statusbar.notification.utils." +
        "ElementSurfaceModel\$getElementSurfaceTransitionInfo\$1"
    /** The launcher fades the window out on its way; this many of it on top of each other do not. */
    private const val COPIES = 10
    /** Above home and the wallpaper, the only other layers left in a closing transition. */
    private const val LAYER = 1_000_000
    /** How soon after the finger lifts a flight still belongs to its swipe. */
    private const val SWIPE_MS = 600L

    private class App(val task: SurfaceControl, val leash: SurfaceControl, val root: SurfaceControl)
    class Flight internal constructor(val layer: SurfaceControl, val moved: List<SurfaceControl>,
        val blurs: List<SurfaceControl>, val copies: List<SurfaceControl>, val root: SurfaceControl, val degrees: Float, val fromX: Float, val fromY: Float, val camera: Rect)

    /** The layer of each app last opened or closed. */
    private val apps = android.util.LruCache<String, App>(4)
    /** The island the window was last sent to, in screen pixels. */
    @Volatile var island: Rect? = null
        private set
    /** Where the window is sent, on screen. */
    @Volatile private var aimed: RectF? = null
    /** The copy of the island HyperOS lays under the closing app, by package. */
    private val copies = java.util.concurrent.ConcurrentHashMap<String, WeakReference<Any>>()
    /** The last touch: where it went down, where it is or was lifted, and when that was. */
    @Volatile private var downX = 0f
    @Volatile private var lastX = 0f
    @Volatile private var lastY = 0f
    @Volatile private var liftedAt = 0L
    private var installed = false

    private const val CONTROLLER = "com.android.systemui.statusbar.notification.DynamicIslandController"
    private const val HOSTS = "com.android.systemui.statusbar.notification.utils.SurfaceViewHostUtils"
    /** Apps without an island that were registered as if they had one, with their user; oldest first. */
    private val others = java.util.Collections.synchronizedMap(LinkedHashMap<String, Int>())
    /** How many stay registered: each holds a surface of its own. */
    private const val KEPT = 2
    /** The height of HyperOS's compact island. */
    private const val ISLAND_DP = 33f
    /** With no island to hurry to, the launcher is slower: the black waits for it, and takes it in later. */
    private const val LATE_MS = 150L
    private const val TAKEN_MS = 580L
    /** The one the launcher was just sent to the camera with, and where that is on screen. */
    @Volatile private var flying: Pair<String, Rect>? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    fun install(loader: ClassLoader) {
        if (installed) return
        val util = runCatching { Xp.findClass(TRANSITIONS, loader) }.getOrNull() ?: return
        installed = true
        runCatching {
            // HyperOS's own watch on transitions: the only word that an app without an island is opening.
            Xp.hookAll(Xp.findClass("$CONTROLLER\$2", loader), "onTransitionReady") { chain ->
                val result = chain.proceed()
                if (IslandIphoneGestures.otherLanding()) runCatching {
                    watch(Xp.getObjectField(chain.thisObject, "this\$0")!!, chain.args[1]!!, loader)
                }.onFailure { Xp.w("Island flight cannot watch apps: $it") }
                result
            }
        }.onFailure { Xp.w("Island flight keeps to apps with an island: $it") }
        runCatching {
            Xp.hookAll(Xp.findClass(TOUCHES, loader), "onInputEvent") { chain ->
                (chain.args[0] as? MotionEvent)?.let(::follow)
                chain.proceed()
            }
        }.onFailure { Xp.w("Island flight cannot lean: $it") }
        runCatching {
            Xp.hookAll(util, "createLeash") { chain ->
                val leash = chain.proceed()
                if (IslandIphoneGestures.landingEnabled()) runCatching { remember(chain.args[0]!!, chain.args[1]!!, leash) }
                leash
            }
            Xp.hookAll(Xp.findClass(ANIM, loader), "buildElementSurfaceThings") { chain ->
                val model = chain.proceed()
                val pkg = chain.args.getOrNull(1) as? String
                if (model != null && pkg != null) copies[pkg] = WeakReference(model)
                model
            }
            Xp.hookAll(Xp.findClass(END, loader), "updateSurfaceInfo") { chain ->
                val result = chain.proceed()
                island = null
                if (IslandIphoneGestures.capsuleLanding()) runCatching { aim(chain.args[1]!!) }
                    .onFailure { Xp.w("Island flight has no target: $it") }
                if (IslandIphoneGestures.otherLanding()) runCatching { aimOther(chain.args[0] as String, chain.args[1]!!) }
                    .onFailure { Xp.w("Island flight has no target: $it") }
                result
            }
            Xp.log("Island flight installed")
        }.onFailure { Xp.w("Island flight unavailable: $it") }
    }

    private fun watch(controller: Any, transition: Any, loader: ClassLoader) {
        for (change in Xp.callMethod(transition, "getChanges") as List<*>) {
            val mode = Xp.callMethod(change!!, "getMode") as Int
            // Opened or brought to the front.
            if (mode != 1 && mode != 3) continue
            val task = Xp.callMethod(change, "getTaskInfo") as? android.app.TaskInfo ?: continue
            val pkg = (task.topActivity ?: task.baseActivity)?.packageName ?: continue
            if (pkg == "com.miui.home" || pkg == "com.android.systemui") continue
            val user = Xp.getObjectField(task, "userId") as Int
            main.post { runCatching { register(controller, pkg, user, loader) }
                .onFailure { Xp.w("Island flight cannot take $pkg: $it") } }
        }
    }

    private fun hosts(loader: ClassLoader): Any? =
        Xp.findClass(HOSTS, loader).getDeclaredField("instance").apply { isAccessible = true }.get(null)

    private fun announce(method: String, pkg: String, user: Int, surface: Any) {
        val data = Class.forName("miui.dynamicisland.DynamicIslandData")
        val manager = Class.forName("miui.dynamicisland.DynamicIslandManager")
        manager.getMethod(method, data).invoke(manager.getMethod("getInstance").invoke(null),
            data.constructors.first { it.parameterTypes.size == 3 }.newInstance(pkg, user, surface))
    }

    /** An app on the island is HyperOS's to announce and to take back. */
    private fun onIsland(pkg: String, loader: ClassLoader): Boolean {
        val keys = hosts(loader)?.let { Xp.getObjectField(it, "mIslandDataMap") as Map<*, *> }?.get(pkg)
        return !(keys as? Collection<*>).isNullOrEmpty()
    }

    private fun register(controller: Any, pkg: String, user: Int, loader: ClassLoader) {
        others.remove(pkg)
        if (onIsland(pkg, loader)) return
        val anim = Xp.callMethod(controller, "getOrCreateAnimController", user, pkg)!!
        val model = Xp.callMethod(anim, "buildElementSurfaceThings", 0, pkg)!!
        announce("notifyIslandInfoAdd", pkg, user, Xp.getObjectField(model, "mElementSurfaceTransition")!!)
        others[pkg] = user
        while (others.size > KEPT) {
            val (old, oldUser) = others.entries.first().toPair()
            others.remove(old)
            if (onIsland(old, loader)) continue
            val models = Xp.getObjectField(hosts(loader)!!, "mElementMap") as MutableMap<*, *>
            val stale = models.remove(old) ?: continue
            announce("notifyIslandInfoDel", old, oldUser, Xp.getObjectField(stale, "mElementSurfaceTransition")!!)
            (Xp.getObjectField(stale, "mSurfaceControlViewHost") as? android.view.SurfaceControlViewHost)?.release()
            (Xp.getObjectField(controller, "mAnimControllerMap") as MutableMap<*, *>).remove("$old-$oldUser")
        }
    }

    /** HyperOS has no island for it, so it names no place: the camera is named instead. */
    private fun aimOther(pkg: String, info: Any) {
        flying = null
        if (pkg !in others || (Xp.callMethod(info, "getRect") as Rect).width() > 1) return
        val app = context() ?: return
        // None at the top when the phone is turned.
        val hole = app.getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics
            .windowInsets.displayCutout?.boundingRectTop?.takeIf { !it.isEmpty } ?: return
        val size = hole.width()
        // The cutout can be a strip down from the top edge, its foot well under the camera itself.
        val y = IslandIphoneGestures.cameraCentreY() ?: (hole.bottom - size / 2f)
        val top = (y - size / 2f).toInt()
        val camera = Rect(hole.left, top, hole.right, top + size)
        val width = IslandGesturePolicy.flightWidth(size.toFloat())
        val to = Rect((camera.exactCenterX() - width / 2).toInt(), camera.top,
            (camera.exactCenterX() + width / 2).toInt(), camera.bottom)
        Xp.callMethod(info, "setRect", to)
        Xp.callMethod(info, "setRoundCorner", width * 0.4f)
        Xp.callMethod(info, "setUseElement", true)
        flying = pkg to camera
    }

    /** What [IslandIphoneGestures] does for an island's app, without the island. */
    private fun flyOther(pkg: String, camera: Rect) {
        val app = context() ?: return
        val flight = start(pkg, camera, app.resources.displayMetrics.widthPixels) ?: return
        val drop = runCatching { Drop(app, camera) }.onFailure { Xp.w("Island flight has no bounce: $it") }.getOrNull()
        val from = SystemClock.uptimeMillis()
        var swallowed = false
        android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = IslandGesturePolicy.ABSORB_END_MS + LATE_MS
            addUpdateListener {
                val ms = SystemClock.uptimeMillis() - from
                if (ms < TAKEN_MS) frame(flight, ms, false)
                else if (!swallowed) {
                    swallowed = true
                    hide(flight)
                }
                drop?.show(ms - LATE_MS)
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    hide(flight)
                    drop?.remove()
                    main.postDelayed({ end(flight) },
                        IslandGesturePolicy.LAND_END_MS - IslandGesturePolicy.ABSORB_END_MS - LATE_MS)
                }
            })
            start()
        }
    }

    /** The black that swells out of the camera and back, in a window of its own above the status bar. */
    private class Drop(context: android.content.Context, private val camera: Rect) : android.view.View(context) {
        private val windows = context.getSystemService(android.view.WindowManager::class.java)
        private val island = ISLAND_DP * context.resources.displayMetrics.density
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            .apply { color = android.graphics.Color.BLACK }
        private var ms = 0L

        init {
            val flags = android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                android.view.WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
            // 2017 is TYPE_STATUS_BAR_SUB_PANEL, SystemUI's own, which is above the status bar.
            val params = android.view.WindowManager.LayoutParams(-1, camera.bottom + island.toInt(), 2017,
                flags, android.graphics.PixelFormat.TRANSLUCENT)
            params.title = "HMC-E island drop"
            params.gravity = android.view.Gravity.TOP
            params.layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            params.fitInsetsTypes = 0
            windows.addView(this, params)
        }

        fun show(at: Long) {
            ms = at
            invalidate()
        }

        fun remove() {
            runCatching { windows.removeView(this) }
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            if (ms < IslandGesturePolicy.LAND_START_MS) return
            val (w, h) = IslandGesturePolicy.absorbSize(ms, camera.width().toFloat(), island)
            val x = camera.exactCenterX()
            val y = camera.exactCenterY()
            canvas.drawRoundRect(x - w / 2, y - h / 2, x + w / 2, y + h / 2, h / 2, h / 2, paint)
        }
    }

    private fun context() = Class.forName("android.app.ActivityThread").getMethod("currentApplication")
        .invoke(null) as? android.content.Context

    private fun aim(info: Any) {
        val rect = Rect(Xp.callMethod(info, "getRect") as Rect)
        if (rect.width() < 2 || rect.height() < 2 || rect.height() >= rect.width() * 2) return
        island = rect
        // Beside another island, both run together at the camera first.
        val x = IslandIphoneGestures.cameraOnScreen() ?: rect.exactCenterX()
        val width = IslandGesturePolicy.flightWidth(rect.height().toFloat())
        val to = Rect((x - width / 2).toInt(), rect.top - rect.height() / 10, (x + width / 2).toInt(), rect.bottom + rect.height() / 10)
        Xp.callMethod(info, "setRect", to)
        aimed = RectF(to)
        Xp.callMethod(info, "setRoundCorner", width * 0.4f)
    }

    private fun remember(info: Any, change: Any, leash: Any?) {
        val mode = Xp.callMethod(change, "getMode") as Int
        // Opened, closed, to front or to back. An app sent home before it has finished opening gets no
        // closing layer: the launcher turns the opening one around.
        if (mode !in 1..4) return
        val task = Xp.callMethod(change, "getTaskInfo") as? android.app.TaskInfo ?: return
        val pkg = (task.topActivity ?: task.baseActivity)?.packageName ?: return
        val root = Xp.callMethod(Xp.callMethod(info, "getRoot", 0)!!, "getLeash") as SurfaceControl
        apps.put(pkg, App(Xp.callMethod(change, "getLeash") as SurfaceControl, leash as SurfaceControl, root))
        val other = flying
        if ((mode == 2 || mode == 4) && other?.first == pkg) {
            flying = null
            main.post { flyOther(pkg, other.second) }
        }
    }

    private fun follow(event: MotionEvent) {
        lastX = event.x
        lastY = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = event.x; liftedAt = 0L }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> liftedAt = SystemClock.uptimeMillis()
        }
    }

    /** [camera] is in screen pixels. */
    fun start(pkg: String?, camera: Rect, screenWidth: Int): Flight? = runCatching {
        val from = apps.remove(pkg ?: return null) ?: return null
        // Closed with a key, long after the last touch, it goes straight up.
        val swiped = liftedAt == 0L || SystemClock.uptimeMillis() - liftedAt < SWIPE_MS
        val moved = if (swiped) lastX - downX else 0f
        val degrees = IslandGesturePolicy.flightDegrees(moved, screenWidth)
        if (!from.leash.isValid || !from.root.isValid) return null
        val builder = SurfaceControl.Builder().setName("HMC-E island flight").setParent(from.root)
        Xp.callMethod(builder, "setContainerLayer")
        val layer = builder.build()
        val copy = copies[pkg]?.get()?.let {
            runCatching { Xp.getObjectField(it, "mElementSurfaceControlParent") as? SurfaceControl }.getOrNull()
        }?.takeIf { it.isValid }
        val leashes = listOfNotNull(copy, from.leash)
        // Inside the launcher's layer, so it keeps to the window's own shape.
        // Two, each blurring what the other left: HyperOS caps one at 400, and the window keeps shrinking under it.
        val blurs = List(2) { runCatching {
            val b = SurfaceControl.Builder().setName("HMC-E island flight blur").setParent(from.leash)
            Xp.callMethod(b, "setEffectLayer")
            b.build()
        }.getOrNull() }.filterNotNull()
        val windows = runCatching {
            val mirror = SurfaceControl::class.java.getMethod("mirrorSurface", SurfaceControl::class.java)
            List(COPIES) { mirror.invoke(null, from.task) as SurfaceControl }
        }.onFailure { Xp.w("Island flight stays see-through: $it") }.getOrDefault(emptyList())
        SurfaceControl.Transaction().use { t ->
            t.setLayer(layer, LAYER).setVisibility(layer, true)
            leashes.forEach { t.reparent(it, layer) }
            windows.forEachIndexed { i, it -> t.reparent(it, from.leash).setLayer(it, i + 1).setVisibility(it, true) }
            blurs.forEachIndexed { i, it -> t.setLayer(it, LAYER + i).setVisibility(it, true) }
            t.apply()
        }
        Flight(layer, leashes, blurs, windows, from.root, degrees, screenWidth / 2f + moved * 0.75f,
            if (swiped) lastY * 0.6f else 0f, camera)
    }.onFailure { Xp.w("Island flight failed to start: $it") }.getOrNull()

    private val values = FloatArray(9)
    private val matrix = Matrix()

    /** [drawnIn]: another island waits at the camera, and the window must be gone under it before it turns see-through. */
    fun frame(flight: Flight, ms: Long, drawnIn: Boolean) {
        runCatching {
            val p = IslandGesturePolicy.flightProgress(ms)
            matrix.setRotate(flight.degrees * IslandGesturePolicy.flightTilt(ms),
                flight.fromX + (flight.camera.exactCenterX() - flight.fromX) * p,
                flight.fromY + (flight.camera.exactCenterY() - flight.fromY) * p)
            SurfaceControl.Transaction().use { t ->
                if (drawnIn) IslandGesturePolicy.flightSwallow(ms).let {
                    matrix.postScale(it, it, flight.camera.exactCenterX(), flight.camera.exactCenterY())
                }
                Xp.callMethod(t, "setMatrix", flight.layer, matrix, values)
                if (drawnIn) t.setAlpha(flight.layer, IslandGesturePolicy.flightFade(ms))
                flight.blurs.forEach { Xp.callMethod(t, "setBackgroundBlurRadius", it, IslandGesturePolicy.flightBlur(ms, flight.blurs.size)) }
                t.apply()
            }
        }
    }

    /** About where the window is now, on screen, as it comes in beside another island; HyperOS moves it itself. */
    fun drop(ms: Long): RectF? {
        val to = aimed ?: return null
        val d = android.content.res.Resources.getSystem().displayMetrics
        val p = IslandGesturePolicy.flightProgress(ms)
        val s = IslandGesturePolicy.flightSwallow(ms)
        val r = RectF(to.left * p, to.top * p, d.widthPixels + (to.right - d.widthPixels) * p, d.heightPixels + (to.bottom - d.heightPixels) * p)
        return RectF(to.centerX() + (r.left - to.centerX()) * s, to.centerY() + (r.top - to.centerY()) * s,
            to.centerX() + (r.right - to.centerX()) * s, to.centerY() + (r.bottom - to.centerY()) * s)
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
                (flight.copies + flight.blurs).forEach { t.reparent(it, null) }
                t.reparent(flight.layer, null)
                t.apply()
            }
            (flight.copies + flight.blurs).forEach { it.release() }
            flight.layer.release()
        }.onFailure { Xp.w("Island flight failed to end: $it") }
    }
}