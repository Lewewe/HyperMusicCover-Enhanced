// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
// The data readers follow HyperChanger's lock screen widgets (btm_m, AGPL-3.0-or-later,
// https://github.com/ColdP/HyperChanger): SystemUI's own DataUtils for the weather.
// Portions Copyright 2026 btm_m
package com.os4.musiccover

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.LinearLayout
import java.lang.ref.WeakReference
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.round

/** One widget in the row: what it shows, and 1x2 (wide) or 1x1. */
data class LockWidgetSlot(val id: String, val wide: Boolean) {
    val units get() = if (wide) 2 else 1
    /** Without a background unless every widget is given one: the weather, and the 1x1 battery, all ring. */
    val bareByDefault get() = id == LockWidgetSpec.WEATHER || id == LockWidgetSpec.BATTERY && !wide
}

/** The row as the app stores it: "battery:2,alarm:1". Shared by the app and SystemUI. */
object LockWidgetSpec {
    const val BATTERY = "battery"
    const val ALARM = "alarm"
    const val WEATHER = "weather"
    val IDS = listOf(BATTERY, ALARM, WEATHER)
    /** Four 1x1 places, like iOS: a 1x2 takes two. */
    const val MAX_UNITS = 4
    const val DEFAULT = "battery:1,alarm:1,weather:2"

    /** Unknown ids, repeats and anything past four units are dropped. */
    fun parse(s: String?): List<LockWidgetSlot> {
        val out = ArrayList<LockWidgetSlot>()
        var units = 0
        for (part in s.orEmpty().split(',')) {
            val bits = part.trim().split(':')
            val id = bits[0]
            if (id !in IDS || out.any { it.id == id }) continue
            val slot = LockWidgetSlot(id, bits.getOrNull(1) == "2")
            if (units + slot.units > MAX_UNITS) continue
            units += slot.units
            out += slot
        }
        return out
    }

    fun encode(slots: List<LockWidgetSlot>): String =
        slots.joinToString(",") { "${it.id}:${it.units}" }

    fun units(slots: List<LockWidgetSlot>) = slots.sumOf { it.units }
}

/** What the cells show. Filled in SystemUI from the system; the app's preview fills its own. */
class LockWidgetData {
    var batteryLevel = -1
    var charging = false
    /** The next alarm's time, or 0 for none. */
    var alarmAt = 0L
    var temperature: Int? = null
    var condition = ""
    var high: Int? = null
    var low: Int? = null
    var weatherIcon: Drawable? = null
}

/**
 * One widget, drawn by hand so SystemUI needs none of the app's resources, and the app's preview
 * hosts the same view. Monochrome white, the iOS lock screen look, on the [LockWidgetRow]'s glass
 * or, in the preview, a light fill of its own.
 */
class LockWidgetCell(context: Context, val slot: LockWidgetSlot, private val data: LockWidgetData,
                     scale: Float = 1f, private val filled: Boolean = true,
                     backed: Boolean = false) : View(context) {
    /** No background; the 1x1 battery's ring is then the whole widget. */
    val bare = slot.bareByDefault && !backed

    /** dp, times the preview's scale. */
    private val d = resources.displayMetrics.density * scale
    /** The cells do not grow with the font size, so the text only follows it a little. */
    private val sp = minOf(resources.displayMetrics.scaledDensity, resources.displayMetrics.density * 1.1f) * scale
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(0x38, 255, 255, 255) }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val icon = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val box = RectF()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = (LockWidgets.CELL_DP * d).toInt()
        val w = if (slot.wide) (2 * LockWidgets.CELL_DP * d + LockWidgets.GAP_DP * d).toInt() else h
        setMeasuredDimension(w, h)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        box.set(0f, 0f, w, h)
        val r = if (slot.wide) LockWidgets.WIDE_CORNER_DP * d else h / 2f
        if (filled && !bare) c.drawRoundRect(box, r, r, fill)
        when (slot.id) {
            LockWidgetSpec.BATTERY -> battery(c, w, h)
            LockWidgetSpec.ALARM -> alarm(c, w, h)
            LockWidgetSpec.WEATHER -> weather(c, w, h)
        }
    }

    private fun battery(c: Canvas, w: Float, h: Float) {
        val level = data.batteryLevel
        val cx = if (slot.wide) h / 2f else w / 2f
        ring.strokeWidth = (if (bare) LockWidgets.RING_DP else 3.5f) * d
        val radius = if (bare) (h - ring.strokeWidth) / 2f else h / 2f - 6.5f * d
        box.set(cx - radius, h / 2f - radius, cx + radius, h / 2f + radius)
        ring.color = Color.argb(0x4D, 255, 255, 255)
        // Bare in SystemUI: the track is the glass itself (LockWidgetRow).
        if (!bare || filled) c.drawOval(box, ring)
        ring.color = Color.WHITE
        if (level > 0) c.drawArc(box, -90f, 360f * level / 100f, false, ring)
        if (data.charging) {
            drawPath(c, BOLT, cx, h / 2f, if (slot.wide || bare) 14f else 12f,
                if (slot.wide) 0f else -radius * if (bare) 0.38f else 0.42f)
            if (!slot.wide) label(c, if (level < 0) "--" else "$level", cx,
                h / 2f + radius * (if (bare) 0.38f else 0.42f), if (bare) 14f else 11f, true)
        } else if (!slot.wide) {
            label(c, if (level < 0) "--" else "$level", cx, h / 2f, if (bare) 17f else 14f, true)
        }
        if (slot.wide) {
            val x = h + 2f * d
            label(c, if (level < 0) "--" else "$level%", x, h / 2f - 8f * d, 18f, true, left = true)
            label(c, if (data.charging) SystemUiLanguage.text("充电中", "Charging")
                else SystemUiLanguage.text("电池", "Battery"), x, h / 2f + 9.5f * d, 12f, false, left = true)
        }
    }

    private fun alarm(c: Canvas, w: Float, h: Float) {
        val time = if (data.alarmAt > 0) clock(data.alarmAt) else "--"
        if (!slot.wide) {
            drawPath(c, ALARM_ICON, w / 2f, h / 2f - 8f * d, 16f)
            label(c, time, w / 2f, h / 2f + 11f * d, 12f, true)
            return
        }
        drawPath(c, ALARM_ICON, h / 2f, h / 2f, 22f)
        val x = h - 2f * d
        label(c, time, x, h / 2f - 8f * d, 18f, true, left = true)
        val sub = if (data.alarmAt > 0) day(data.alarmAt) else SystemUiLanguage.text("无闹钟", "No alarm")
        label(c, sub, x, h / 2f + 9.5f * d, 12f, false, left = true)
    }

    private fun weather(c: Canvas, w: Float, h: Float) {
        val temp = data.temperature?.let { "$it°" } ?: "--°"
        if (!slot.wide) {
            weatherIcon(c, w / 2f, h / 2f - 8f * d, 20f)
            label(c, temp, w / 2f, h / 2f + 12f * d, 14f, true)
            return
        }
        // As iOS has it: the icon and the temperature, the condition, the range, all from one left edge.
        // On a background the three lines need room over and under them.
        val k = if (bare) 1f else 0.82f
        val iconSize = 19f * k
        val tempX = iconSize * d + 5f * k * d
        val lines = listOfNotNull(data.condition.ifBlank { null },
            if (data.high != null && data.low != null) "H:${data.high}° L:${data.low}°" else null)
        val x = if (bare) 0f else 14f * d
        var y = h / 2f - lines.size * 8.25f * k * d
        weatherIcon(c, x + iconSize * d / 2f, y, iconSize)
        label(c, temp, x + tempX, y, 16f * k, true, left = true)
        for (line in lines) {
            y += 16.5f * k * d
            label(c, line, x, y, 13f * k, false, left = true)
        }
    }

    private fun weatherIcon(c: Canvas, cx: Float, cy: Float, sizeDp: Float) {
        val drawable = data.weatherIcon ?: return drawPath(c, SUN, cx, cy, sizeDp)
        val half = sizeDp * d / 2f
        drawable.setBounds((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt())
        drawable.setTint(Color.WHITE)
        drawable.draw(c)
    }

    private fun label(c: Canvas, s: String, x: Float, baselineMid: Float, sp: Float, bold: Boolean,
                      left: Boolean = false) {
        text.textSize = sp * this.sp
        text.alpha = if (bold) 255 else 190
        text.isFakeBoldText = bold
        text.textAlign = if (left) Paint.Align.LEFT else Paint.Align.CENTER
        val fm = text.fontMetrics
        val room = width - x - if (bare) 0f else 10f * d
        var shown = s
        if (left) while (shown.length > 1 && text.measureText(shown) > room) shown = shown.dropLast(1)
        c.drawText(shown, x, baselineMid - (fm.ascent + fm.descent) / 2f, text)
    }

    /** A 24-unit Material path, centred at (cx, cy + dy) and sized dp. */
    private fun drawPath(c: Canvas, path: Path, cx: Float, cy: Float, sizeDp: Float, dy: Float = 0f) {
        val s = sizeDp * d / 24f
        c.save()
        c.translate(cx - 12f * s, cy + dy - 12f * s)
        c.scale(s, s)
        c.drawPath(path, icon)
        c.restore()
    }

    private fun clock(at: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = at }
        val h24 = android.text.format.DateFormat.is24HourFormat(context)
        val hour = cal.get(Calendar.HOUR_OF_DAY).let { if (h24) it else (it + 11) % 12 + 1 }
        return "%d:%02d".format(hour, cal.get(Calendar.MINUTE))
    }

    private fun day(at: Long): String {
        val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "EEE" else "EEE a"
        return android.text.format.DateFormat.format(pattern, at).toString()
    }

    companion object {
        private fun p(data: String): Path = androidx.core.graphics.PathParser.createPathFromPathData(data)
        private val BOLT by lazy { p("M7,2v11h3v9l7,-12h-4l4,-8z") }
        private val ALARM_ICON by lazy { p("M22,5.72l-4.6,-3.86 -1.29,1.53 4.6,3.86L22,5.72zM7.88,3.39L6.6,1.86 2,5.71l1.29,1.53 4.59,-3.85zM12.5,8L11,8v6l4.75,2.85 0.75,-1.23 -4,-2.37L12.5,8zM12,4c-4.97,0 -9,4.03 -9,9s4.02,9 9,9c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9zM12,20c-3.87,0 -7,-3.13 -7,-7s3.13,-7 7,-7 7,3.13 7,7 -3.13,7 -7,7z") }
        private val SUN by lazy { p("M6.76,4.84l-1.8,-1.79 -1.41,1.41 1.79,1.79 1.42,-1.41zM4,10.5L1,10.5v2h3v-2zM13,0.55h-2L11,3.5h2L13,0.55zM20.45,4.46l-1.41,-1.41 -1.79,1.79 1.41,1.41 1.79,-1.79zM17.24,18.16l1.79,1.8 1.41,-1.41 -1.8,-1.79 -1.4,1.4zM20,10.5v2h3v-2h-3zM12,5.5c-3.31,0 -6,2.69 -6,6s2.69,6 6,6 6,-2.69 6,-6 -2.69,-6 -6,-6zM11,22.45h2L13,19.5h-2v2.95zM3.55,18.54l1.41,1.41 1.79,-1.8 -1.41,-1.41 -1.79,1.8z") }
    }
}

/** The row as a view: the cells side by side, centred. [glass]: on the capsule's glass, in SystemUI
 * only; [backed]: every widget has a background. */
class LockWidgetRow(context: Context, slots: List<LockWidgetSlot>, data: LockWidgetData,
                    scale: Float = 1f, glass: Boolean = false, backed: Boolean = false) : LinearLayout(context) {
    private val glasses = ArrayList<() -> Unit>()

    init {
        orientation = HORIZONTAL
        val gap = (LockWidgets.GAP_DP * resources.displayMetrics.density * scale).toInt()
        slots.forEachIndexed { i, s ->
            val cell = LockWidgetCell(context, s, data, scale, filled = !glass, backed = backed)
            addView(if (glass && !(cell.bare && s.id == LockWidgetSpec.WEATHER)) onGlass(cell, scale) else cell,
                LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
                .apply { if (i > 0) marginStart = gap })
        }
    }

    private fun onGlass(cell: LockWidgetCell, scale: Float): View {
        cell.measure(0, 0)
        val size = FrameLayout.LayoutParams(cell.measuredWidth, cell.measuredHeight)
        if (cell.bare) {
            val w = cell.measuredWidth.toFloat()
            val inner = w / 2f - LockWidgets.RING_DP * resources.displayMetrics.density * scale
            val track = GooGlass(context)
            track.setPath(Path().apply {
                fillType = Path.FillType.EVEN_ODD
                addCircle(w / 2f, w / 2f, w / 2f, Path.Direction.CW)
                addCircle(w / 2f, w / 2f, inner, Path.Direction.CW)
            }, 0f, 0f)
            glasses += { MiniPlayerRuntime.dress(track) }
            return FrameLayout(context).apply { addView(track, size); addView(cell) }
        }
        val corner = if (cell.slot.wide) LockWidgets.WIDE_CORNER_DP * resources.displayMetrics.density * scale else Float.MAX_VALUE
        val disc = ShortcutDisc(context, corner).apply { setShape(cell.measuredWidth, cell.measuredHeight) }
        glasses += { MiniPlayerRuntime.dress(disc) }
        return FrameLayout(context).apply {
            addView(disc, size)
            addView(cell)
        }
    }

    /** The glass follows the capsule's style and settings; cheap when nothing changed. */
    fun dress() = glasses.forEach { it() }

    fun redraw() {
        for (i in 0 until childCount) getChildAt(i).let { (it as? ViewGroup)?.getChildAt(1) ?: it }.invalidate()
    }

    // The fade goes to each piece: the blur behind a glass is lost in a layer of its own.
    override fun hasOverlappingRendering() = false
}

/**
 * iOS-style lock screen widgets: one row under the clock (top) or over the shortcut buttons
 * (bottom). Both places keep the notifications clear of it - under the clock the stack starts
 * below the row, at the bottom the stack (and the media card in it) ends above it.
 *
 * Shown on the lock screen with the capsule or the media card. A full-screen or square cover
 * fades it out and gives the room back; the lyrics page keeps it only at the top, under the
 * small clock. Never in the AOD.
 */
object LockWidgets {
    // iOS 26's proportions: small cells, far apart.
    const val CELL_DP = 52f
    const val GAP_DP = 34f
    const val WIDE_CORNER_DP = 18f
    /** The 1x1 battery's ring, which is the whole widget. */
    const val RING_DP = 5f
    /** Between the row and what it sits against. */
    private const val EDGE_DP = 14f
    /** Between the bottom row and the buttons under it. */
    private const val BUTTONS_DP = 22f

    @Volatile private var enabled = false
    @Volatile private var backed = false
    /** The chosen place, and the one in use: without the capsule the row is always under the clock. */
    @Volatile private var topChosen = true
    @Volatile private var top = true
    @Volatile private var slots: List<LockWidgetSlot> = LockWidgetSpec.parse(LockWidgetSpec.DEFAULT)

    private val data = LockWidgetData()
    private var row: WeakReference<LockWidgetRow>? = null
    private var rowScale = 1f
    private var host: WeakReference<ViewGroup>? = null
    private var shown = false
    /** What the clock container last answered before we added the row's room. */
    @Volatile private var rawClockBottom = -1
    /** The room the row holds, as last pushed: under the clock, and over the buttons. */
    @Volatile private var reserveTop = 0
    /** Row at the bottom: where the stack has to end, in screen px; 0 without one. */
    @Volatile private var stackEnd = 0
    /** Where the notifications start with the row under the clock, in the root's pixels. */
    @Volatile private var notifTop = 0
    /** How far the clock container is lifted to anchor the clock at the top. */
    private var clockShift = 0f
    private var shiftAnim: android.animation.ValueAnimator? = null
    private var boundsVm: Any? = null
    private var boundsArg = 0f
    private var weatherAt = 0L

    @JvmStatic fun enabled() = enabled
    @JvmStatic fun top() = topChosen
    @JvmStatic fun spec(): String = LockWidgetSpec.encode(slots)

    @JvmStatic fun backed() = backed

    @JvmStatic fun configure(on: Boolean, atTop: Boolean, spec: String?, allBacked: Boolean) {
        enabled = on
        backed = allBacked
        topChosen = atTop
        slots = LockWidgetSpec.parse(spec)
        Main.main().post { rebuild() }
    }

    /** The room under the clock the notifications and lyrics have to leave free. */
    @JvmStatic fun reserveTopPx(): Int = reserveTop

    // ------------------------------------------------------------------ hooks

    /** Widgets on top: the clock sits still above them, unsqueezed and unmoved by the OEM. */
    @JvmStatic fun anchorsClock(): Boolean = enabled && top && slots.isNotEmpty()

    /** The lift is on the clock now, so its resting place is the anchor. */
    @JvmStatic fun clockLifted(): Boolean = anchorsClock() && clockShift < 0f

    /** The container's clock bottom is where SystemUI starts the notifications: the row's room is added. */
    @JvmStatic fun install(containerCls: Class<*>, cl: ClassLoader) {
        runCatching {
            Xp.hookAll(containerCls, "getClockBottom") { chain ->
                val r = chain.proceed()
                if (r is Int) {
                    rawClockBottom = r
                    // The notifications start under the row, wherever the anchored clock put it.
                    if (reserveTop > 0 && notifTop > 0) return@hookAll notifTop
                }
                r
            }
        }.onFailure { Xp.w("LockWidgets: no clock bottom: $it") }
        runCatching {
            Xp.hookAll(Xp.findClass("com.android.systemui.keyguard.ui.viewmodel.KeyguardRootViewModel", cl),
                "onNotificationContainerBoundsChanged") { chain ->
                boundsVm = chain.thisObject
                (chain.args.getOrNull(0) as? Number)?.let { boundsArg = it.toFloat() }
                chain.proceed()
            }
        }.onFailure { Xp.w("LockWidgets: no notification bounds: $it") }
        runCatching {
            // Anchored, the OEM must not push the clock up for the stack: it did so in snaps on the
            // cover's exit, and the lift, one frame behind each, showed the clock drop then jump.
            Xp.hookAll(Xp.findClass("com.android.keyguard.clock.animation.ClockTranslationAnimator", cl),
                "computeTranslationY") { chain ->
                if (anchorsClock()) 0f else chain.proceed()
            }
        }.onFailure { Xp.w("LockWidgets: no clock translation: $it") }
    }

    /**
     * The stack's bound (nsslLockYPosition) comes out as a Triple(_, bottom, _) through this
     * collector: with the row at the bottom it is held above the row, whichever branch (the
     * fingerprint icon's or the indication area's) it came from.
     */
    @JvmStatic fun wrapStackCollector(collector: Any?): Any? {
        if (collector == null) return null
        val iface = collector.javaClass.interfaces.firstOrNull { it.name == "kotlinx.coroutines.flow.FlowCollector" }
            ?: return collector
        return java.lang.reflect.Proxy.newProxyInstance(iface.classLoader, arrayOf(iface)) { _, m, a ->
            val args = a ?: emptyArray()
            if (m.name == "emit" && args.size == 2 && stackEnd > 0) {
                runCatching {
                    val t = args[0]!!
                    val second = Xp.callMethod(t, "getSecond") as Int
                    args[0] = t.javaClass.getConstructor(Any::class.java, Any::class.java, Any::class.java)
                        .newInstance(Xp.callMethod(t, "getFirst"), second.coerceAtMost(stackEnd), Xp.callMethod(t, "getThird"))
                }.onFailure { Xp.w("LockWidgets: stack bound: $it") }
            }
            m.invoke(collector, *args)
        }
    }

    @JvmStatic fun attach(clockContainer: View) {
        val root = clockContainer.rootView as? ViewGroup ?: return
        val id = root.resources.getIdentifier("keyguard_root_view", "id", "com.android.systemui")
        val parent = (if (id != 0) root.findViewById<View>(id) as? ViewGroup else null) ?: root
        if (host?.get() === parent) return
        host = WeakReference(parent)
        listen(parent.context.applicationContext)
        parent.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (host?.get() !== parent) {
                    parent.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
                runCatching { frame(parent) }.onFailure { Xp.w("LockWidgets: frame: $it") }
                return true
            }
        })
        rebuild()
        Xp.log("LockWidgets: attached to $parent")
    }

    /** The capsule was switched on or off. */
    @JvmStatic fun capsuleChanged(context: Context) {
        if (top != placeTop(context)) Main.main().post { rebuild() }
    }

    private fun placeTop(context: Context) = topChosen || !MiniPlayerRuntime.capsuleEnabled(context)

    private fun rebuild() {
        val parent = host?.get() ?: return
        top = placeTop(parent.context)
        row?.get()?.let { parent.removeView(it) }
        row = null
        if (!enabled || slots.isEmpty()) {
            setReserve(0, 0)
            shiftClock(0f, animate = true)
            return
        }
        val r = LockWidgetRow(parent.context, slots, data, rowScale, glass = true, backed = backed).apply {
            // keyguard_root_view is a ConstraintLayout: ConstraintSet.clone throws on a child without one.
            id = View.generateViewId()
            alpha = 0f
            visibility = View.INVISIBLE
            elevation = 1f
        }
        parent.addView(r, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        row = WeakReference(r)
        shown = false
        refreshWeather(parent.context, force = true)
    }

    /** Where the row goes this frame, and whether it is wanted at all. */
    private fun frame(parent: ViewGroup) {
        val r = row?.get() ?: return
        val dens = parent.resources.displayMetrics.density
        val buttons = if (top) null else MiniPlayerRuntime.rowBoxOnScreen()
        // Over the buttons, a full row reaches from the torch's outer edge to the camera's.
        // shortcut: at most 15% larger, so a wide screen's far-apart buttons are not reached.
        val full = (LockWidgetSpec.MAX_UNITS * (CELL_DP + GAP_DP) - GAP_DP) * dens
        val k = buttons?.width()?.takeIf { it > 0f }?.let { (it / full).coerceIn(0.85f, 1.15f) } ?: 1f
        // Built at that size, not scaled to it: the glass's edge is cut into steps under a scale.
        if (abs(k - rowScale) > 0.001f) {
            rowScale = k
            return rebuild()
        }
        val rowH = r.measuredHeight.takeIf { it > 0 } ?: (CELL_DP * k * dens).toInt()
        val coverOn = Main.coverModeOn()
        // The player alone, blurred backdrop or not, has the room the big cover would take.
        val modeShow = !coverOn || top && (LockLyrics.wantsAttached() || LockLyrics.playerPage())
        val want = modeShow && !MiniPlayerScene.aodActive && Main.keyguardLocked()
        val room = rowH + (2 * EDGE_DP * dens).toInt()
        // Until the buttons are laid out, about where they will be.
        val buttonsTop = buttons?.let { it.top - parentTop(parent) } ?: (parent.height - 80f * dens)
        val over = buttonsTop - BUTTONS_DP * dens - rowH
        setReserve(if (want && top) room else 0,
            if (want && !top) (over + parentTop(parent) - EDGE_DP * dens).toInt() else 0)
        if (want != shown) {
            shown = want
            r.animate().cancel()
            if (want) {
                Xp.log("LockWidgets: show top=$top under=${ClockCollapse.contentBottomFor(r)} drawn=" +
                    "${ClockCollapse.contentBottomDrawn()} raw=$rawClockBottom glyph=${Main.glyphBox(true)}" +
                    " parentTop=${parentTop(parent)} buttons=$buttons scale=$k")
                r.visibility = View.VISIBLE
                r.translationZ = 0f
                r.animate().alpha(1f).setDuration(320).start()
            } else {
                r.animate().alpha(0f).setDuration(220).withEndAction { if (!shown) r.visibility = View.INVISIBLE }.start()
            }
        }
        anchorClock(want)
        if (r.visibility != View.VISIBLE) return
        if (r.width > 0) r.dress()
        // Whole pixels, for the glass's edge too.
        r.x = ((parent.width - r.width) / 2).toFloat()
        val y = round(if (top) {
            val clock = ClockCollapse.contentBottomFor(r).takeIf { !it.isNaN() }
                ?: (ClockCollapse.contentBottomDrawn() - parentTop(parent)).takeIf { !it.isNaN() }
            (clock ?: rawClockBottom.takeIf { it > 0 }?.toFloat() ?: (parent.height * 0.3f)) + EDGE_DP * dens
        } else {
            over
        })
        // The bottom row glides after the pill, which springs when it is lifted off the fingerprint sensor.
        r.y = if (top || r.alpha == 0f || abs(r.y - y) < 1f) y else r.y + (y - r.y) * 0.2f
        val notif = (y + rowH + EDGE_DP * dens).toInt()
        if (top && abs(notif - notifTop) > 2) {
            notifTop = notif
            pushNotificationTop()
        }
    }

    /**
     * Under the clock, the clock is anchored at the top - on the date line the cover uses - and
     * the row hangs under it, so a clock the user resizes or moves keeps the same gap. Only while
     * the OEM has the clock (ClockCollapse OFF): the cover's own pose is measured through this lift.
     * Back to the OEM's place with the row off or at the bottom.
     */
    private fun anchorClock(want: Boolean) {
        if (!anchorsClock()) {
            shiftClock(0f, animate = true)
            return
        }
        // Kept through the AOD (no jump on every wake), measured again only on the lit lock screen.
        if (MiniPlayerScene.aodActive || ClockCollapse.phase() != ClockCollapse.Phase.OFF
            || shiftAnim?.isRunning == true) return
        val roots = Main.clockRoots()
        if (roots.isEmpty()) return
        // A rebuilt keyguard brings fresh containers at 0: put the lift back on them first.
        for (v in roots) if (v.translationY != clockShift) v.translationY = clockShift
        // Unlocking drops the cover's hold with the clock still squeezed: measured then, the lift was
        // 122px off, and the first cover exit after the next wake landed there and jumped.
        if (clockShift != 0f && (Main.coverModeOn() || !Main.keyguardLocked())) return
        val drawn = ClockCollapse.clockTopDrawn()
        if (drawn.isNaN()) return
        val native = drawn - clockShift
        val target = ClockCollapse.coverDateY(Main.visibleDate())
        val shift = (target - native).coerceAtMost(0f)
        if (abs(shift - clockShift) >= 1f) {
            Xp.log("LockWidgets: lift ${clockShift.toInt()} -> ${shift.toInt()} drawn=${drawn.toInt()} target=${target.toInt()}" +
                " cover=${Main.coverModeOn()} t=${android.os.SystemClock.uptimeMillis()}")
            shiftClock(shift, animate = want && clockShift == 0f)
        }
    }

    /** Both clock layers - the clock and its depth copy in front of the subject - move together. */
    private fun shiftClock(to: Float, animate: Boolean) {
        if (to == clockShift && shiftAnim?.isRunning != true) return
        val roots = Main.clockRoots()
        shiftAnim?.cancel()
        val from = clockShift
        clockShift = to
        if (!animate || roots.isEmpty()) {
            for (v in roots) v.translationY = to
            return
        }
        shiftAnim = android.animation.ValueAnimator.ofFloat(from, to).apply {
            duration = 380
            interpolator = android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f)
            addUpdateListener { a -> for (v in roots) v.translationY = a.animatedValue as Float }
            start()
        }
    }

    private fun pushNotificationTop() {
        boundsVm?.let { vm ->
            runCatching { Xp.callMethod(vm, "onNotificationContainerBoundsChanged", boundsArg, true) }
                .onFailure { Xp.w("LockWidgets: notification bounds: $it") }
        }
    }

    private fun parentTop(v: View): Float = IntArray(2).also(v::getLocationOnScreen)[1].toFloat()

    private fun setReserve(topPx: Int, endPx: Int) {
        if (topPx == reserveTop && endPx == stackEnd) return
        val topChanged = topPx != reserveTop
        val endChanged = endPx != stackEnd
        reserveTop = topPx
        stackEnd = endPx
        Xp.log("LockWidgets: room top=$topPx stackEnd=$endPx")
        if (topChanged) pushNotificationTop()
        if (endChanged) {
            Main.animateStack()
            host?.get()?.let { MiniPlayerRuntime.limitStackEnd(endPx.takeIf { e -> e > 0 }, it.resources) }
        }
    }

    // ------------------------------------------------------------------ data

    private var receiver: BroadcastReceiver? = null

    private fun listen(ctx: Context) {
        if (receiver != null) return
        val rec = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    Intent.ACTION_BATTERY_CHANGED -> battery(i)
                    Intent.ACTION_SCREEN_ON -> refreshWeather(c, force = false)
                }
                alarm(c)
                row?.get()?.redraw()
            }
        }
        receiver = rec
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_TIME_CHANGED)
        }
        ctx.registerReceiver(rec, filter, Context.RECEIVER_EXPORTED)?.let(::battery)
        alarm(ctx)
    }

    private fun battery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        data.batteryLevel = if (level < 0) -1 else level * 100 / scale
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        data.charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun alarm(ctx: Context) {
        data.alarmAt = runCatching {
            (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).nextAlarmClock?.triggerTime ?: 0L
        }.getOrDefault(0L)
    }

    /** SystemUI's own weather (DataUtils, a provider query): off the main thread, every 15 minutes at most. */
    private fun refreshWeather(ctx: Context, force: Boolean) {
        if (slots.none { it.id == LockWidgetSpec.WEATHER }) return
        val now = System.currentTimeMillis()
        if (!force && now - weatherAt < 15 * 60_000L) return
        weatherAt = now
        Thread {
            val read = runCatching { readWeather(ctx) }.onFailure { Xp.w("LockWidgets: weather: $it") }.getOrNull()
            Main.main().post {
                if (read != null) {
                    data.temperature = read.temperature
                    data.condition = read.condition
                    data.high = read.high
                    data.low = read.low
                    data.weatherIcon = read.weatherIcon
                }
                Xp.log("LockWidgets: weather ${data.temperature} ${data.condition} H${data.high} L${data.low} icon=${data.weatherIcon != null}")
                row?.get()?.redraw()
            }
        }.start()
    }

    private fun readWeather(ctx: Context): LockWidgetData? {
        val utils = Class.forName("com.miui.clock.utils.DataUtils", false, ctx.classLoader)
        val getter = utils.getMethod("getWeatherBean", String::class.java, WeakReference::class.java)
        val bean = listOf("2", "1").firstNotNullOfOrNull { t ->
            runCatching { getter.invoke(null, t, WeakReference(ctx)) }.getOrNull()
        } ?: return null
        fun call(name: String, vararg args: Any?): Any? = runCatching {
            bean.javaClass.methods.firstOrNull { it.name == name && it.parameterCount == args.size }?.invoke(bean, *args)
        }.getOrNull()
        val out = LockWidgetData()
        if (call("getTemperatureValid") as? Boolean != false) out.temperature = (call("getTemperature") as? Number)?.toInt()
        out.condition = (call("getDescription") as? String).orEmpty()
        out.high = (call("getHighestTemperature") as? Number)?.toInt()
        out.low = (call("getLowestTemperature") as? Number)?.toInt()
        val now = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
        val rise = (call("getSunriseMinuteTime") as? Number)?.toInt() ?: 0
        val set = (call("getSunsetMinuteTime") as? Number)?.toInt() ?: 0
        val night = rise > 0 && set > 0 && (now < rise || now > set)
        out.weatherIcon = (call("getIconResId", night, false) as? Number)?.toInt()?.takeIf { it != 0 }
            ?.let { runCatching { ctx.getDrawable(it)?.mutate() }.getOrNull() }
        return out
    }

    /** For `op` dumps. */
    @JvmStatic fun describe(): String = "on=$enabled top=$top spec=${spec()} shown=$shown shift=$clockShift notif=$notifTop" +
        " room=$reserveTop/$stackEnd rawClock=$rawClockBottom battery=${data.batteryLevel}" +
        " alarm=${data.alarmAt} temp=${data.temperature}"
}
