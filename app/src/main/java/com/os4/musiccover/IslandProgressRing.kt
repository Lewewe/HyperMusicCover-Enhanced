package com.os4.musiccover

import android.content.Context
import android.graphics.Canvas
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
 * The track's progress run round the edge of the compact music island (request 14): from the
 * top's middle, clockwise, drawn over the rim by the island's own background view.
 */
object IslandProgressRing {
    private const val BASE = "miui.systemui.dynamicisland.window.content.DynamicIslandBaseContentView"
    private const val BACKGROUND = "miui.systemui.dynamicisland.DynamicIslandBackgroundView"

    @Volatile private var on = false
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
    private val measure by lazy { PathMeasure() }
    private var sessions: List<MediaController> = emptyList()
    private var sessionsAt = 0L

    @JvmStatic fun wanted(): Boolean = on

    @JvmStatic fun configure(value: Boolean) {
        if (on == value) return
        on = value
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
        val id = view.resources.getIdentifier("island_radius", "dimen", "miui.systemui.plugin")
        // The expanded card is far taller than the capsule: it has a bar of its own.
        if (id == 0 || (b - t) / 2f > view.resources.getDimension(id)) return
        val data = Xp.callMethod(island, "getCurrentIslandData") ?: return
        val extras = Xp.callMethod(data, "getExtras") as? Bundle ?: return
        if (extras.getBundle("miui.focus.pics")?.containsKey("miui_media_album_icon") != true) return
        val pkg = extras.getParcelable("miui.sbn", StatusBarNotification::class.java)?.packageName
        val controller = controller(view.context, pkg) ?: return
        val state = controller.playbackState ?: return
        val duration = controller.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val playing = state.state == PlaybackState.STATE_PLAYING
        // No redraw of its own: the position is read again a few times a second while it shows.
        view.postInvalidateDelayed(if (playing) 250L else 1000L)
        if (duration <= 0L) return
        var position = state.position
        if (playing) position += ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) *
            state.playbackSpeed).toLong()
        val width = 1.5f * view.resources.displayMetrics.density
        val out = stroke - width / 2f
        val pct = IslandRoundEnds.wanted()
        val share = if (pct in 1..99) pct / 100f else 1f
        capsule(outline, l - out, t - out, r + out, b + out, share)
        measure.setPath(outline, false)
        part.rewind()
        measure.getSegment(0f, measure.length * fraction(position, duration), part, true)
        paint.strokeWidth = width
        canvas.drawPath(part, paint)
    }

    internal fun fraction(position: Long, duration: Long): Float =
        if (duration <= 0L) 0f else (position.toFloat() / duration).coerceIn(0f, 1f)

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