package com.os4.musiccover

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.view.View
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap

/**
 * The track's progress run round the edge of the compact music island (request 14), drawn over
 * the rim by the island's own background view.
 */
object IslandProgressRing {
    private const val BASE = "miui.systemui.dynamicisland.window.content.DynamicIslandBaseContentView"
    private const val BACKGROUND = "miui.systemui.dynamicisland.DynamicIslandBackgroundView"

    const val WHITE = 0
    const val COVER = 1
    const val GRADIENT = 2
    const val CUSTOM = 3
    const val CLOCKWISE = 0
    const val COUNTER = 1
    const val BOTH_FROM_TOP = 2
    const val BOTH_FROM_BOTTOM = 3

    @Volatile private var on = false
    @Volatile @JvmStatic var colorMode = WHITE
        private set
    @Volatile @JvmStatic var custom = -1
        private set
    @Volatile @JvmStatic var direction = CLOCKWISE
        private set
    /** Thickness, as a percentage of 1.5dp. */
    @Volatile @JvmStatic var width = 100
        private set
    private var artKey = 0
    private var art: IntArray = intArrayOf()
    @Volatile private var installed = false
    /** Each island's background view, and the content view that says what the island holds. */
    private val owners = Collections.synchronizedMap(WeakHashMap<View, WeakReference<View>>())
    private val paint by lazy { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = -1
    } }
    private val outline by lazy { Path() }
    private val part by lazy { Path() }
    private val bounds by lazy { RectF() }
    private val measure by lazy { PathMeasure() }
    private var sessions: List<MediaController> = emptyList()
    private var sessionsAt = 0L
    /** When each view's next redraw is due, so that only one is ever queued. */
    private val due = WeakHashMap<View, Long>()
    private var meta: MediaMetadata? = null
    private var metaOf: MediaController? = null
    private var metaAt = 0L
    private var colouredFrom: MediaMetadata? = null

    @JvmStatic fun wanted(): Boolean = on

    @JvmStatic fun configureStyle(color: Int, customColor: Int, dir: Int, widthPct: Int) {
        colorMode = color.coerceIn(WHITE, CUSTOM)
        custom = customColor
        direction = dir.coerceIn(CLOCKWISE, BOTH_FROM_BOTTOM)
        width = widthPct.coerceIn(50, 100)
        redraw()
    }

    @JvmStatic fun configure(value: Boolean) {
        if (on == value) return
        on = value
        redraw()
    }

    private fun redraw() {
        Main.main().post { synchronized(owners) { owners.keys.toList() }.forEach { it.invalidate() } }
    }

    @JvmStatic fun install(loader: ClassLoader) {
        if (installed) return
        runCatching {
            Xp.hookAll(Xp.findClass(BASE, loader), "setState") { chain ->
                val result = chain.proceed()
                (chain.thisObject as? View)?.let { island ->
                    runCatching {
                        (Xp.callMethod(island, "getBackgroundView") as? View)?.let {
                            owners[it] = WeakReference(island)
                            it.invalidate()
                        }
                    }.onFailure { e -> Xp.w("Island progress: no background: $e") }
                }
                result
            }
            val background = Xp.findClass(BACKGROUND, loader)
            fun field(name: String) = background.getDeclaredField(name).apply { isAccessible = true }
            val left = field("actualLeft")
            val top = field("actualTop")
            val right = field("actualWidth")
            val bottom = field("actualHeight")
            val stroke = field("stokeWidth")
            Xp.hookAll(background, "onDraw") { chain ->
                val result = chain.proceed()
                if (!on) return@hookAll result
                runCatching {
                    val view = chain.thisObject as View
                    // actualWidth and actualHeight are the right and bottom edges.
                    draw(view, chain.args[0] as Canvas, left.getInt(view), top.getInt(view),
                        right.getInt(view), bottom.getInt(view), stroke.getInt(view))
                }.onFailure { Xp.w("Island progress failed: $it") }
                result
            }
            installed = true
        }.onFailure { Xp.w("Island progress unavailable: $it") }
    }

    private fun draw(view: View, canvas: Canvas, l: Int, t: Int, r: Int, b: Int, stroke: Int) {
        val island = owners[view]?.get() ?: return
        val id = IslandRoundEnds.islandRadius(view.resources)
        // The expanded card is far taller than the capsule: it has a bar of its own.
        if (id == 0 || (b - t) / 2f > view.resources.getDimension(id)) return
        val data = Xp.callMethod(island, "getCurrentIslandData") ?: return
        val extras = Xp.callMethod(data, "getExtras") as? Bundle ?: return
        if (extras.getBundle("miui.focus.pics")?.containsKey("miui_media_album_icon") != true) return
        val pkg = extras.getParcelable("miui.sbn", StatusBarNotification::class.java)?.packageName
        val controller = controller(view.context, pkg) ?: return
        val state = controller.playbackState ?: return
        val duration = metadata(controller)?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val playing = state.state == PlaybackState.STATE_PLAYING
        // No redraw of its own: the position is read again a few times a second while it shows.
        // A draw from elsewhere must not start a second chain of redraws.
        val now = SystemClock.uptimeMillis()
        val delay = if (playing) 250L else 1000L
        val next = due[view] ?: 0L
        if (now >= next || now + delay < next) {
            due[view] = now + delay
            view.postInvalidateDelayed(delay)
        }
        if (duration <= 0L) return
        var position = state.position
        if (playing) position += ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) *
            state.playbackSpeed).toLong()
        val line = 1.5f * view.resources.displayMetrics.density * width / 100f
        val out = stroke - line / 2f
        val pct = IslandRoundEnds.wanted()
        val share = if (pct in 1..99) pct / 100f else 1f
        var box = RectF(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat())
        // The background already has its full size while the island opens out of the camera:
        // follow what shows of the island instead, frame by frame.
        if (IslandIphoneGestures.landing(island)) {
            view.postInvalidateOnAnimation()
            box = shown(island, view) ?: return
        }
        capsule(outline, box.left - out, box.top - out, box.right + out, box.bottom + out, share)
        measure.setPath(outline, false)
        part.rewind()
        for ((from, to) in segments(direction, fraction(position, duration))) {
            measure.getSegment(measure.length * from, measure.length * to, part, true)
        }
        paint.strokeWidth = line
        colour(controller)
        canvas.drawPath(part, paint)
    }

    /** The island's clip as it is drawn now, scale and all, in the background's coordinates. */
    private fun shown(island: View, background: View): RectF? {
        if (!island.isShown) return null
        val clip = android.graphics.Outline()
        island.outlineProvider?.getOutline(island, clip) ?: return null
        val rect = android.graphics.Rect()
        if (!clip.getRect(rect)) return null
        val matrix = android.graphics.Matrix()
        island.transformMatrixToGlobal(matrix)
        background.transformMatrixToLocal(matrix)
        return RectF(rect).also(matrix::mapRect)
    }

    internal fun fraction(position: Long, duration: Long): Float =
        if (duration <= 0L) 0f else (position.toFloat() / duration).coerceIn(0f, 1f)

    /** The stretches of the outline to draw, in shares of it: 0 is the top's middle, clockwise. */
    internal fun segments(direction: Int, f: Float): List<Pair<Float, Float>> = when (direction) {
        COUNTER -> listOf(1f - f to 1f)
        BOTH_FROM_TOP -> listOf(0f to f / 2f, 1f - f / 2f to 1f)
        BOTH_FROM_BOTTOM -> listOf(.5f - f / 2f to .5f + f / 2f)
        else -> listOf(0f to f)
    }

    private fun colour(controller: MediaController) {
        paint.shader = null
        paint.color = if (colorMode == CUSTOM) custom else -1
        if (colorMode != COVER && colorMode != GRADIENT) return
        val colors = coverColors(controller)
        if (colors.isEmpty()) return
        paint.color = colors[0]
        if (colorMode == GRADIENT && colors.size > 1) {
            // Across what is drawn, so both colours show however far the song is.
            part.computeBounds(bounds, true)
            paint.shader = LinearGradient(bounds.left, 0f, bounds.right, 0f, colors[0], colors[1],
                Shader.TileMode.CLAMP)
        }
    }

    /**
     * The cover's own colours, the most vivid first and lifted enough to read on black. Kept by
     * the picture itself: a player may name the new song while still handing out the old cover.
     */
    private fun coverColors(controller: MediaController): IntArray {
        val data = metadata(controller) ?: return intArrayOf()
        if (data === colouredFrom) return art
        val bitmap = data.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: data.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: return intArrayOf()
        colouredFrom = data
        runCatching {
            val readable = if (bitmap.config == Bitmap.Config.HARDWARE)
                bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
            val pixels = IntArray(32 * 32)
            Bitmap.createScaledBitmap(readable, 32, 32, true).getPixels(pixels, 0, 32, 0, 0, 32, 32)
            val key = pixels.contentHashCode()
            if (key != artKey) {
                artKey = key
                val hsv = FloatArray(3)
                art = CoverBackdropPalette.colors(pixels)
                    .sortedByDescending { Color.colorToHSV(it, hsv); hsv[1] * hsv[2] }
                    .take(2)
                    .map { Color.colorToHSV(it, hsv); hsv[2] = maxOf(hsv[2], .75f); Color.HSVToColor(hsv) }
                    .toIntArray()
            }
        }.onFailure { Xp.w("Island progress cover colours failed: $it") }
        return art
    }
    private fun capsule(p: Path, l: Float, t: Float, r: Float, b: Float, share: Float) {
        val d = (b - t) * share
        val cx = (l + r) / 2f
        p.rewind()
        p.moveTo(cx, t)
        p.lineTo(r - d / 2f, t)
        p.arcTo(r - d, t, r, t + d, -90f, 90f, false)
        p.arcTo(r - d, b - d, r, b, 0f, 90f, false)
        p.arcTo(l, b - d, l + d, b, 90f, 90f, false)
        p.arcTo(l, t, l + d, t + d, 180f, 90f, false)
        p.lineTo(cx, t)
    }

    /** Read over Binder with the cover inside, so once a second at most. */
    private fun metadata(controller: MediaController): MediaMetadata? {
        val now = SystemClock.uptimeMillis()
        if (controller !== metaOf || now - metaAt > 1000L) {
            metaOf = controller
            metaAt = now
            meta = controller.metadata
        }
        return meta
    }

    /** The island's player; the list is asked for once a second at most. */
    private fun controller(context: Context, pkg: String?): MediaController? {
        val now = SystemClock.uptimeMillis()
        if (now - sessionsAt > 1000L) {
            sessionsAt = now
            sessions = context.getSystemService(MediaSessionManager::class.java)
                ?.getActiveSessions(null).orEmpty()
        }
        return sessions.firstOrNull { it.packageName == pkg }
            ?: sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
    }
}