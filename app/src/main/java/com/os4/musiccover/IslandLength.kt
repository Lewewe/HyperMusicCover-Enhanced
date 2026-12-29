package com.os4.musiccover

import android.view.View
import java.util.Collections
import java.util.WeakHashMap

/**
 * A longer capsule. HyperOS sizes it as its two sides, the camera and a minimum, capped clear of
 * the clock and the battery; the extra goes into the sides and the minimum, so that cap still
 * holds. Not shorter: the music capsule is already at HyperOS's minimum, 14px over its content.
 * Phones only: a tablet sizes its capsule by other rules.
 *
 * The small island next to it is a circle; extra width makes it a short capsule (issue 58). HyperOS
 * reads one field for its shape, its place and the room left for the big one, so that is all we set.
 */
object IslandLength {
    private const val CONTENT = "miui.systemui.dynamicisland.window.content.DynamicIslandContentView"
    private const val BASE = "miui.systemui.dynamicisland.window.content.DynamicIslandBaseContentView"
    private const val HELPER = "miui.systemui.dynamicisland.window.content.helpers.DynamicIslandContentViewPhoneHelper"

    @Volatile private var extraDp = 0
    private val islands: MutableMap<View, Boolean> = Collections.synchronizedMap(WeakHashMap())

    @JvmStatic fun extraDp(): Int = extraDp

    @Volatile private var smallDp = 0
    /** Every island HyperOS has sized, with the small width it gave it. */
    private val smallBases: MutableMap<View, Int> = Collections.synchronizedMap(WeakHashMap())

    @JvmStatic fun smallDp(): Int = smallDp

    @JvmStatic fun configureSmall(dp: Int) {
        val next = IslandGesturePolicy.extraSmallWidth(dp)
        if (smallDp == next) return
        smallDp = next
        Main.main().post {
            val sized = synchronized(smallBases) { smallBases.strongCopy() }
            // All widths first: the big island's update is what lays both out again.
            sized.forEach { (view, base) ->
                runCatching { applySmall(view, base) }.onFailure { Xp.w("Small island width not applied: $it") }
            }
            sized.forEach { (view, _) ->
                if (view.isAttachedToWindow && view.javaClass.name == CONTENT) runCatching { Xp.callMethod(view, "updateBigIslandViewWidth") }
                    .onFailure { Xp.w("Small island width not applied: $it") }
            }
        }
    }

    private fun applySmall(view: View, base: Int) {
        val width = base + (smallDp * android.content.res.Resources.getSystem().displayMetrics.density).toInt()
        Xp.callMethod(view, "setSmallIslandViewWidth", width)
        // Only the width: HyperOS made the height the circle's own size.
        for (getter in arrayOf("getSmallIslandView", "getFakeSmallIsland")) {
            val child = runCatching { Xp.callMethod(view, getter) as? View }.getOrNull() ?: continue
            child.layoutParams?.let { it.width = width; child.layoutParams = it }
        }
    }

    private fun installSmall(loader: ClassLoader) {
        // HyperOS grows the big island's left side by half the small one, which moves its middle a
        // quarter of the small width left, but slides the content by a fixed padding. Make up the rest.
        runCatching {
            val base = Xp.findClass(BASE, loader)
            Xp.hookAll(base, "computeBigIslandTx") { chain ->
                val tx = chain.proceed() as Float
                val view = chain.thisObject as View
                // Args 0 and 2 are the big island's x alone and beside the small one.
                if (smallDp == 0 || chain.args[0] == chain.args[2] || view.layoutDirection == View.LAYOUT_DIRECTION_RTL) tx
                else tx - (smallDp * view.resources.displayMetrics.density).toInt() / 4
            }
            for (m in base.declaredMethods) if (m.name == "updateBigIslandLayoutWithAnim") Xp.api().deoptimize(m)
        }.onFailure { Xp.w("Big island content not centred: $it") }
        runCatching {
            Xp.hookAll(Xp.findClass(BASE, loader), "reset") { chain ->
                val result = chain.proceed()
                (chain.thisObject as? View)?.let { view ->
                    val base = Xp.callMethod(view, "getSmallIslandViewWidth") as Int
                    smallBases[view] = base
                    if (smallDp > 0) applySmall(view, base)
                }
                result
            }
        }.onFailure { Xp.w("Small island width unavailable: $it") }
    }

    @JvmStatic fun configure(dp: Int) {
        val next = IslandGesturePolicy.extraLength(dp)
        if (extraDp == next) return
        extraDp = next
        Main.main().post {
            synchronized(islands) { islands.strongCopy() }.forEach { (view, _) ->
                if (view.isAttachedToWindow) runCatching { Xp.callMethod(view, "updateBigIslandViewWidth") }
                    .onFailure { Xp.w("Capsule length not applied: $it") }
            }
        }
    }

    private fun extraPx(): Int = (extraDp * android.content.res.Resources.getSystem().displayMetrics.density).toInt()

    fun install(loader: ClassLoader) {
        if (!Main.sysProp("ro.build.characteristics").contains("tablet")) installSmall(loader)
        runCatching {
            val helper = Xp.findClass(HELPER, loader)
            Xp.hookAll(Xp.findClass(CONTENT, loader), "calculateBigIslandWidth") { chain ->
                (chain.thisObject as? View)?.let { islands[it] = true }
                chain.proceed()
            }
            Xp.hookAll(helper, "calculateBigIslandWidth") { chain ->
                val half = extraPx() / 2
                val params = chain.args.getOrNull(0)
                if (half > 0 && params != null) for (side in arrayOf("bigIslandAreaLeftWidth", "bigIslandAreaRightWidth"))
                    Xp.setObjectField(params, side, Xp.getObjectField(params, side) as Int + half)
                chain.proceed()
            }
            Xp.hookAll(helper, "getBigIslandMinWidth") { chain -> chain.proceed() as Int + extraPx() / 2 * 2 }
            // The minimum is a short getter ART inlines into the sizing.
            for (m in helper.declaredMethods) if (m.name == "calculateBigIslandWidth") Xp.api().deoptimize(m)
        }.onFailure { Xp.w("Capsule length unavailable: $it") }
    }
}