// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover

import android.view.View
import java.util.WeakHashMap

/**
 * A tablet's island sits by the clock on the left, but HyperOS opens its expanded card in the
 * middle of the screen. On, the card opens from the island's left edge instead.
 *
 * Everything that places the open card (clip, touch region, fake view) reads the field
 * expandedViewMarginHorizontal, which updateExpandedSize() centres; its getter is too small to
 * hook (ART inlines it), so the field itself is moved. The card's own view is laid out centred
 * and moved by the expanded state's expandedTransX, which takes the same shift.
 */
object TabletIslandLeft {
    private const val BASE = "miui.systemui.dynamicisland.window.content.DynamicIslandBaseContentView"
    private const val FACTORY = "miui.systemui.dynamicisland.anim.ui.animator.IslandAnimStateFactory"
    private const val COMMON = "miui.systemui.util.CommonUtils"
    private const val MARGIN = "expandedViewMarginHorizontal"

    @JvmField @Volatile var sEnabled = false
    /** HyperOS's centred margin per island, as updateExpandedSize() last set it. */
    private val centred = WeakHashMap<View, Int>()

    fun install(loader: ClassLoader) {
        val base = runCatching { Xp.findClass(BASE, loader) }.getOrNull() ?: return
        val factory = runCatching { Xp.findClass(FACTORY, loader) }.getOrNull() ?: return
        val tablet = runCatching {
            val common = Xp.findClass(COMMON, loader)
            Xp.callMethod(common.getField("INSTANCE").get(null), "getIS_TABLET") == true
        }.getOrDefault(false)
        if (!tablet) return
        runCatching {
            Xp.hookAll(base, "updateExpandedSize") { chain ->
                val result = chain.proceed()
                (chain.thisObject as? View)?.let { view -> runCatching {
                    centred[view] = Xp.getObjectField(view, MARGIN) as Int
                    place(view)
                }.onFailure { Xp.w("Tablet island left size failed: $it") } }
                result
            }
            // Every expansion: the field first, so the clip HyperOS builds here reads it.
            Xp.hookAll(factory, "createExpandedProperties") { chain ->
                val view = runCatching { Xp.getObjectField(chain.thisObject, "view") as View }.getOrNull()
                val shift = view?.let { runCatching { place(it) }.getOrNull() } ?: 0
                val props = chain.proceed() ?: return@hookAll null
                if (shift != 0) runCatching {
                    val x = Xp.getObjectField(props, "expandedTransX") as Float
                    Xp.setObjectField(props, "expandedTransX", x + shift)
                }.onFailure { Xp.w("Tablet island left failed: $it") }
                props
            }
            Xp.log("Tablet island left installed")
        }.onFailure { Xp.w("Tablet island left unavailable: $it") }
    }

    /** Sets the margin for the current toggle and returns how far it moved from HyperOS's. */
    private fun place(view: View): Int {
        val native = centred[view] ?: (Xp.getObjectField(view, MARGIN) as Int).also { centred[view] = it }
        val margin = left(view, native) ?: native
        Xp.setObjectField(view, MARGIN, margin)
        return margin - native
    }

    /** The island's left (the clock's date position), kept on screen; null leaves HyperOS's. */
    private fun left(view: View, native: Int): Int? {
        // shortcut: left-to-right layouts only, add the mirrored edge if an RTL tablet asks.
        if (!sEnabled || view.layoutDirection == View.LAYOUT_DIRECTION_RTL) return null
        val date = Xp.getObjectField(view, "statusBarDatePosX") as? Int ?: return null
        // native is (screen - card) / 2, so 2 * native is the furthest the card can go.
        return date.coerceIn(0, 2 * native).takeIf { it > 0 }
    }
}
