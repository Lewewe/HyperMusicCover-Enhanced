package com.os4.musiccover

import android.view.View
import android.view.ViewGroup
import java.lang.reflect.Field
import java.util.Collections
import java.util.WeakHashMap

/**
 * Round capsule ends: HyperOS draws the whole island window with Xiaomi's renderer smooth
 * corner, a superellipse that flattens both ends of a full capsule. Forcing that per-view flag
 * off makes the renderer draw a plain round rect, so the pill's ends are true half circles.
 * The expanded card keeps the smooth corner, which suits a rounded rectangle. It is flipped
 * once per island state change, nothing per frame.
 */
object IslandRoundEnds {
    private const val BASE = "miui.systemui.dynamicisland.window.content.DynamicIslandBaseContentView"
    // View.mSmoothCornerState: 4 forces it on, 8 forces it off; neither follows the window.
    private const val FORCED = 4 or 8
    private val SET_STATE_CALLERS = listOf(
        "miui.systemui.dynamicisland.event.DynamicIslandEventCoordinator",
        "miui.systemui.dynamicisland.event.DynamicIslandEventCoordinator\$rebuildStateKeeper\$2",
        "miui.systemui.dynamicisland.event.EventCoordinator",
        "miui.systemui.dynamicisland.event.handler.BigIslandStateHandler",
        "miui.systemui.dynamicisland.event.handler.StateHandler",
        "miui.systemui.dynamicisland.event.SwipeEventCoordinator",
        "miui.systemui.dynamicisland.window.DynamicIslandWindowView",
    )

    @Volatile private var enabled = false
    @Volatile private var installed = false
    private val state: Field? = runCatching {
        View::class.java.getDeclaredField("mSmoothCornerState").apply { isAccessible = true }
    }.getOrNull()
    private val islands: MutableMap<View, Boolean> = Collections.synchronizedMap(WeakHashMap())

    @JvmStatic fun wanted(): Boolean = enabled

    @JvmStatic fun configure(on: Boolean) {
        if (enabled == on) return
        enabled = on
        Main.main().post { synchronized(islands) { islands.strongCopy() }.forEach { (view, compact) -> apply(view, compact) } }
    }

    @JvmStatic fun install(loader: ClassLoader) {
        if (state == null) return Xp.log("Round capsule ends unavailable: no smooth corner state")
        val base = runCatching { Xp.findClass(BASE, loader) }.getOrNull() ?: return
        if (installed) return
        installed = true
        // setState() is a one-line setter ART inlines into its compiled callers (OS4.0.10), so
        // its hooks here and in IslandIphoneGestures never ran: run those callers interpreted.
        // They run on island events, not per frame.
        for (name in SET_STATE_CALLERS) {
            val clazz = runCatching { Xp.findClass(name, loader) }.getOrNull() ?: continue
            for (m in clazz.declaredMethods) if (!java.lang.reflect.Modifier.isAbstract(m.modifiers))
                runCatching { Xp.api().deoptimize(m) }
        }
        runCatching {
            Xp.hookAll(base, "setState") { chain ->
                val result = chain.proceed()
                val view = chain.thisObject as? View
                if (view != null) {
                    val compact = chain.args.getOrNull(0)?.javaClass?.simpleName != "Expanded"
                    islands[view] = compact
                    apply(view, compact)
                }
                result
            }
        }.onFailure { Xp.w("Round capsule ends unavailable: $it") }
    }

    private fun apply(root: View, compact: Boolean) {
        val f = state ?: return
        // The ColorOS 17 capsule is its own shape; leave it alone.
        val off = enabled && compact && !MediaCardRuntime.colorOs()
        walk(root) { view ->
            val node = renderNode?.get(view)
            val saved = original[view]
            if (off) {
                if (saved != null) return@walk
                // HyperOS may force it on itself (bit 4), so keep the exact state to put back.
                original[view] = f.getInt(view) to (node?.let { getNode?.invoke(it) } as? Boolean ?: false)
                f.setInt(view, (f.getInt(view) and FORCED.inv()) or 8)
                // The canvas reads the state on the next recording; the RenderNode, which clips
                // to the outline, only reads it on attach, so set it here too.
                node?.let { setNode?.invoke(it, false) }
            } else {
                saved ?: return@walk
                original.remove(view)
                f.setInt(view, saved.first)
                node?.let { setNode?.invoke(it, saved.second) }
            }
            view.invalidateOutline()
            view.invalidate()
        }
    }

    private val original: MutableMap<View, Pair<Int, Boolean>> = Collections.synchronizedMap(WeakHashMap())
    private val getNode = runCatching {
        android.graphics.RenderNode::class.java.getDeclaredMethod("getSmoothCornerEnabled").apply { isAccessible = true }
    }.getOrNull()

    private val renderNode: Field? = runCatching {
        View::class.java.getDeclaredField("mRenderNode").apply { isAccessible = true }
    }.getOrNull()
    private val setNode = runCatching {
        android.graphics.RenderNode::class.java.getDeclaredMethod("setSmoothCornerEnabled", Boolean::class.javaPrimitiveType)
            .apply { isAccessible = true }
    }.getOrNull()

    private fun walk(view: View, block: (View) -> Unit) {
        runCatching { block(view) }
        if (view is ViewGroup) for (i in 0 until view.childCount) walk(view.getChildAt(i), block)
    }
}
