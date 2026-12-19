// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.ui.screen.experiments

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.os4.musiccover.LockWidgetData
import com.os4.musiccover.LockWidgetRow
import com.os4.musiccover.LockWidgetSlot
import com.os4.musiccover.LockWidgetSpec
import com.os4.musiccover.LockWidgets
import com.os4.musiccover.LockWidgetsActivity
import com.os4.musiccover.MiniPlayerConfig
import com.os4.musiccover.ModuleBridge
import com.os4.musiccover.R
import com.os4.musiccover.ui.util.PageScaffold
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import com.os4.musiccover.ui.component.GlassTextButton
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import com.os4.musiccover.ui.util.LocalPopupBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import org.json.JSONObject

/** Battery and alarm as the phone has them now; the weather is a sample, SystemUI reads the real one. */
private fun previewData(context: Context) = LockWidgetData().apply {
    context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { i ->
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        batteryLevel = if (level < 0) -1 else level * 100 / scale
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    }
    alarmAt = runCatching {
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).nextAlarmClock?.triggerTime ?: 0L
    }.getOrDefault(0L)
    temperature = 24
    condition = if (Locale.getDefault().language == "zh") "晴" else "Sunny"
    high = 28
    low = 19
}

/** The widgets as SystemUI draws them, at the given scale. */
@Composable
private fun WidgetRowView(slots: List<LockWidgetSlot>, backed: Boolean, scale: Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val data = remember { previewData(context) }
    AndroidView(
        factory = { LockWidgetRow(it, slots, data, scale, backed = backed) },
        update = { row ->
            row.removeAllViews()
            val fresh = LockWidgetRow(row.context, slots, data, scale, backed = backed)
            while (fresh.childCount > 0) {
                val v = fresh.getChildAt(0)
                val lp = v.layoutParams
                fresh.removeViewAt(0)
                row.addView(v, lp)
            }
        },
        modifier = modifier,
    )
}

/** The A/B tab's section: the preview, the widgets in use, the switch and the place. */
@Composable
internal fun LockWidgetsSection(module: ModuleBridge.State, onChange: (ModuleBridge.State) -> Unit) {
    val context = LocalContext.current
    val slots = remember(module.lockWidgetSpec) { LockWidgetSpec.parse(module.lockWidgetSpec) }
    val capsule = remember(module.miniConfig) { JSONObject(module.miniConfig).optBoolean(MiniPlayerConfig.ENABLED) }
    // The place above the buttons needs the capsule.
    val top = module.lockWidgetsTop || !capsule
    fun push(m: ModuleBridge.State) {
        onChange(m)
        ModuleBridge.setLockWidgets(context, m.lockWidgets, m.lockWidgetsTop, m.lockWidgetSpec, m.lockWidgetsBacked)
    }
    SmallTitle(text = stringResource(R.string.lock_widgets_title))
    LockScreenPreview(top, slots, module.lockWidgetsBacked, module.lockWidgets,
        Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp))
    WidgetsInUseBox(slots, module.lockWidgetsBacked, Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
        context.startActivity(Intent(context, LockWidgetsActivity::class.java))
    }
    Card(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
        SwitchPreference(
            title = stringResource(R.string.lock_widgets_title),
            summary = stringResource(R.string.lock_widgets_summary),
            checked = module.lockWidgets,
            enabled = module.alive,
            onCheckedChange = { push(module.copy(lockWidgets = it)) },
        )
        GlassDropdownPreference(backdrop = LocalPopupBackdrop.current,
            title = stringResource(R.string.lock_widgets_position),
            items = listOf(stringResource(R.string.lock_widgets_position_top),
                stringResource(R.string.lock_widgets_position_bottom)),
            selectedIndex = if (top) 0 else 1,
            enabled = module.alive && module.lockWidgets && capsule,
            onSelectedIndexChange = { push(module.copy(lockWidgetsTop = it == 0)) },
        )
        SwitchPreference(
            title = stringResource(R.string.lock_widgets_backed),
            summary = stringResource(R.string.lock_widgets_backed_summary),
            checked = module.lockWidgetsBacked,
            enabled = module.alive && module.lockWidgets,
            onCheckedChange = { push(module.copy(lockWidgetsBacked = it)) },
        )
    }
    MiuixText(
        text = stringResource(R.string.lock_widgets_position_note),
        fontSize = 13.sp,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(horizontal = 28.dp).padding(bottom = 16.dp),
    )
}

/**
 * The whole lock screen at the phone's own proportions, with the row where it goes. The clock
 * and buttons are stand-ins at their usual HyperOS places; the widgets are the real views.
 */
@Composable
private fun LockScreenPreview(top: Boolean, slots: List<LockWidgetSlot>, backed: Boolean, on: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val bounds = remember {
        context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
    }
    val ratio = bounds.width().toFloat() / bounds.height().coerceAtLeast(1)
    val now = remember { Date() }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        BoxWithConstraints(
            Modifier
                .width(220.dp)
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF3A4E7A), Color(0xFF7A5C8E), Color(0xFFD39A7A)))),
        ) {
            val density = LocalDensity.current
            // The preview's width over the screen's, in dp: what one real dp is drawn at here.
            val scale = with(density) { maxWidth.toPx() } / bounds.width()
            val h = maxHeight
            Column(Modifier.fillMaxWidth().padding(top = h * 0.085f), horizontalAlignment = Alignment.CenterHorizontally) {
                MiuixText(SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now),
                    color = Color.White.copy(alpha = 0.9f), fontSize = 9.sp)
                MiuixText(SimpleDateFormat("H:mm", Locale.getDefault()).format(now),
                    color = Color.White, fontSize = 50.sp, fontWeight = FontWeight.SemiBold)
            }
            // Under the clock as SystemUI's all_in_one leaves it; above the buttons' row.
            val buttonTop = h * 0.895f
            val rowH = with(density) { (LockWidgets.CELL_DP * scale * context.resources.displayMetrics.density).toDp() }
            if (on && slots.isNotEmpty()) {
                WidgetRowView(slots, backed, scale, Modifier.align(Alignment.TopCenter)
                    .offset(y = if (top) h * 0.255f else buttonTop - 13.dp - rowH))
            }
            Row(Modifier.fillMaxWidth().offset(y = buttonTop).padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
                Box(Modifier.width(64.dp).height(18.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)))
                Box(Modifier.size(26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
            }
        }
    }
}

/** The widgets in use, on the lock screen's dark: opens the editor. */
@Composable
private fun WidgetsInUseBox(slots: List<LockWidgetSlot>, backed: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)?) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF2B3550), Color(0xFF4A3A5C))))
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (slots.isEmpty()) {
            MiuixText(stringResource(R.string.lock_widgets_none), color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
        } else {
            WidgetRowView(slots, backed, 0.82f)
        }
    }
}

private fun widgetName(id: String) = when (id) {
    LockWidgetSpec.BATTERY -> R.string.lock_widget_battery
    LockWidgetSpec.ALARM -> R.string.lock_widget_alarm
    else -> R.string.lock_widget_weather
}

/** The editor: what is in the row, in order, and what can still be added. */
@Composable
internal fun LockWidgetsPageView(isBlurEnabled: Boolean, refreshKey: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    var module by remember { mutableStateOf(ModuleBridge.State()) }
    LaunchedEffect(refreshKey) { module = ModuleBridge.queryAlive(context) }
    val slots = LockWidgetSpec.parse(module.lockWidgetSpec)
    val used = LockWidgetSpec.units(slots)
    fun save(next: List<LockWidgetSlot>) {
        module = module.copy(lockWidgetSpec = LockWidgetSpec.encode(next))
        ModuleBridge.setLockWidgets(context, module.lockWidgets, module.lockWidgetsTop, module.lockWidgetSpec,
            module.lockWidgetsBacked)
    }
    PageScaffold(title = stringResource(R.string.lock_widgets_edit_title), isBlurEnabled = isBlurEnabled, onBack = onBack) {
        item {
            WidgetsInUseBox(slots, module.lockWidgetsBacked, Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp), null)
            SmallTitle(text = stringResource(R.string.lock_widgets_in_use, used, LockWidgetSpec.MAX_UNITS))
            Card(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                if (slots.isEmpty()) BasicComponent(title = stringResource(R.string.lock_widgets_none))
                slots.forEachIndexed { i, s ->
                    BasicComponent(
                        title = stringResource(widgetName(s.id)),
                        summary = stringResource(if (s.wide) R.string.lock_widget_size_wide else R.string.lock_widget_size_small),
                        endActions = {
                            if (i > 0) GlassTextButton(text = "↑", onClick = {
                                save(slots.toMutableList().apply { add(i - 1, removeAt(i)) })
                            })
                            GlassTextButton(text = stringResource(R.string.lock_widgets_remove), onClick = {
                                save(slots.filterIndexed { k, _ -> k != i })
                            }, modifier = Modifier.padding(start = 8.dp))
                        },
                    )
                }
            }
            val free = LockWidgetSpec.IDS.filter { id -> slots.none { it.id == id } }
            if (free.isNotEmpty()) {
                SmallTitle(text = stringResource(R.string.lock_widgets_add))
                Card(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    free.forEach { id ->
                        BasicComponent(
                            title = stringResource(widgetName(id)),
                            endActions = {
                                GlassTextButton(text = stringResource(R.string.lock_widget_size_small),
                                    enabled = used + 1 <= LockWidgetSpec.MAX_UNITS,
                                    onClick = { save(slots + LockWidgetSlot(id, false)) })
                                GlassTextButton(text = stringResource(R.string.lock_widget_size_wide),
                                    enabled = used + 2 <= LockWidgetSpec.MAX_UNITS,
                                    onClick = { save(slots + LockWidgetSlot(id, true)) },
                                    modifier = Modifier.padding(start = 8.dp))
                            },
                        )
                    }
                }
            }
        }
    }
}
