// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.ui.component

import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.os4.musiccover.R
import com.os4.musiccover.ui.screen.features.ValueSlider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yzc26623.hyperliquidglass.GlassStyle

/**
 * Hidden tuning of the app's liquid glass, opened from the line at the bottom of the A/B page.
 * Until then every value is the original one.
 * Order: bevel dp, refraction dp, blur dp, dispersion, saturation, tint, highlight, light angle.
 */
object GlassDebug {
    private val ranges = listOf(0f..60f, 0f..80f, 0f..30f, 0f..1f, 0f..3f, 0f..1f, 0f..1f, 0f..360f)

    private val cardDefaults = listOf(20f, 28f, 2f, .05f, 1.5f, 0f, 0f, 225f)
    private val barDefaults = listOf(24f, 24f, 4f, 0f, 1.5f, .4f, 0f, 225f)
    private val dotDefaults = listOf(10f, 14f, 0f, .1f, 1f, 0f, 0f, 225f)

    val card = mutableStateListOf<Float>().apply { addAll(cardDefaults) }
    val bar = mutableStateListOf<Float>().apply { addAll(barDefaults) }
    val indicator = mutableStateListOf<Float>().apply { addAll(dotDefaults) }

    var unlocked by mutableStateOf(false)
        private set
    private var loaded = false

    private fun prefs(context: Context) = context.getSharedPreferences("glass_debug", Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val saved = prefs(context)
        unlocked = saved.getBoolean("unlocked", false)
        if (!unlocked) return
        for ((key, list) in listOf("card" to card, "bar" to bar, "indicator" to indicator))
            for (i in list.indices) list[i] = saved.getFloat("$key$i", list[i])
    }

    fun unlock(context: Context) {
        prefs(context).edit().putBoolean("unlocked", true).apply()
        // Read again: whatever was saved applies from now on.
        loaded = false
        load(context)
    }

    fun DrawScope.style(k: List<Float>, radius: Float, tint: Color = Color.White, press: Float = 1f) = GlassStyle(
        cornerRadius = radius,
        bevel = k[0].dp.toPx() * press, refraction = k[1].dp.toPx() * press, blur = k[2].dp.toPx(),
        dispersion = k[3], saturation = k[4], tint = tint.copy(alpha = k[5]).toArgb(),
        highlight = k[6], lightAngle = k[7],
    )

    @Composable
    fun Sliders(context: Context) {
        load(context)
        val groups = stringArrayResource(R.array.glass_groups)
        val names = stringArrayResource(R.array.glass_slider_names)
        listOf(Triple(groups[0], "card", card to cardDefaults), Triple(groups[1], "bar", bar to barDefaults),
            Triple(groups[2], "indicator", indicator to dotDefaults))
            .forEach { (title, key, pair) ->
                val (values, defaults) = pair
                SmallTitle(title)
                GlassPanel(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    top.yukonga.miuix.kmp.preference.ArrowPreference(title = stringResource(R.string.glass_reset), onClick = {
                        val edit = prefs(context).edit()
                        defaults.forEachIndexed { i, original -> values[i] = original; edit.remove("$key$i") }
                        edit.apply()
                    })
                    names.forEachIndexed { i, name ->
                        ValueSlider(title = name, value = values[i], valueRange = ranges[i], enabled = true,
                            detent = defaults[i], decimal = ranges[i].endInclusive <= 3f) {
                            values[i] = it
                            prefs(context).edit().putFloat("$key$i", it).apply()
                        }
                    }
                }
            }
    }
}
