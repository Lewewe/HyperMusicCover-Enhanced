// SPDX-License-Identifier: AGPL-3.0-only
package com.os4.musiccover

import kotlin.math.roundToInt

internal object MediaSeekPosition {
    fun progress(x: Float, width: Int, left: Int, right: Int, min: Int, max: Int, rtl: Boolean): Int? {
        val length = width - left - right
        if (!x.isFinite() || length <= 0 || max < min) return null
        val fraction = ((x - left) / length).coerceIn(0f, 1f)
        val directed = if (rtl) 1f - fraction else fraction
        return (min + (max.toDouble() - min) * directed).roundToInt().coerceIn(min, max)
    }
}
