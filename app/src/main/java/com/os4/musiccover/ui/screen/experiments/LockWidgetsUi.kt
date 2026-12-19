// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.ui.screen.experiments

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.os4.musiccover.LockWidgetData
import com.os4.musiccover.LockWidgetPower
import com.os4.musiccover.LockWidgetRow
import com.os4.musiccover.LockWidgetSlot
import com.os4.musiccover.LockWidgetSpec
import com.os4.musiccover.LockWidgets
import com.os4.musiccover.MiniPlayerConfig
import com.os4.musiccover.ModuleBridge
import com.os4.musiccover.R
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import com.os4.musiccover.ui.component.GlassTextButton
import top.yukonga.miuix.kmp.theme.LocalDismissState
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import com.os4.musiccover.ui.util.LocalPopupBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import org.json.JSONObject

/** The paired Bluetooth devices, for every preview on the page. */
private val LocalDevices = compositionLocalOf<Map<String, LockWidgetPower>> { emptyMap() }

/** Battery and alarm as the phone has them now; the weather is a sample, SystemUI reads the real one. */
private fun previewData(context: Context, devices: Map<String, LockWidgetPower>) = LockWidgetData().apply {
    context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { phone = LockWidgets.phonePower(context, it) }
    bluetooth = devices
    noDevice = LockWidgets.devicePower(context, -1, false, "", "ic_bt_bluetooth", false)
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
    val devices = LocalDevices.current
    val data = remember(devices) { previewData(context, devices) }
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
    var devices by remember { mutableStateOf(emptyMap<String, LockWidgetPower>()) }
    var wallpaper by remember { mutableStateOf<ImageBitmap?>(null) }
    var editing by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf<DevicePick?>(null) }
    // Again as the picker opens: one may have connected since.
    LaunchedEffect(module.alive, pick != null) { devices = ModuleBridge.lockWidgetDevices(context) }
    LaunchedEffect(module.alive) { wallpaper = ModuleBridge.lockWallpaper(context)?.asImageBitmap() }
    fun push(m: ModuleBridge.State) {
        onChange(m)
        ModuleBridge.setLockWidgets(context, m.lockWidgets, m.lockWidgetsTop, m.lockWidgetSpec, m.lockWidgetsBacked)
    }
    fun save(next: List<LockWidgetSlot>) = push(module.copy(lockWidgetSpec = LockWidgetSpec.encode(next)))
    SmallTitle(text = stringResource(R.string.lock_widgets_title))
    CompositionLocalProvider(LocalDevices provides devices) {
        LockScreenPreview(top, slots, module.lockWidgetsBacked, module.lockWidgets, wallpaper,
            Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) { editing = true }
    }
    GlassBottomSheet(
        onDismissRequest = { editing = false },
        show = editing,
        backdrop = LocalPopupBackdrop.current,
        title = stringResource(R.string.lock_widgets_add),
    ) {
        // The sheet is drawn by the page's popup host, out of reach of the provider above.
        CompositionLocalProvider(LocalDevices provides devices) {
            WidgetEditor(slots, devices, ::save) { pick = it }
        }
    }
    DeviceDialog(pick != null, devices, { pick = null }) { device ->
        pick?.let { p -> save(slots.take(p.index) + p.slot.copy(device = device) + slots.drop(p.index + 1)) }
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
private fun LockScreenPreview(top: Boolean, slots: List<LockWidgetSlot>, backed: Boolean, on: Boolean,
                              wallpaper: ImageBitmap?, modifier: Modifier, onEdit: () -> Unit) {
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
            if (wallpaper != null) Image(wallpaper, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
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
            if (on) {
                val shape = RoundedCornerShape(9.dp)
                Box(Modifier.align(Alignment.TopCenter)
                    .offset(y = (if (top) h * 0.255f else buttonTop - 13.dp - rowH) - OUTLINE_PAD)
                    .size(maxWidth - 14.dp, rowH + OUTLINE_PAD * 2)
                    .clip(shape).border(1.2.dp, Color.White.copy(alpha = 0.75f), shape),
                    contentAlignment = Alignment.Center) {
                    if (slots.isNotEmpty()) WidgetRowView(slots, backed, scale)
                    else Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AddCircle, null, Modifier.size(14.dp), tint = Color.White)
                        MiuixText(stringResource(R.string.lock_widgets_add).uppercase(), color = Color.White,
                            fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                    // Over the widgets, which are Android views: the whole outline takes the tap.
                    Box(Modifier.matchParentSize().clickable(onClickLabel = stringResource(R.string.lock_widgets_add), onClick = onEdit))
                }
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

private fun widgetName(id: String) = when (id) {
    LockWidgetSpec.BATTERY -> R.string.lock_widget_battery
    LockWidgetSpec.ALARM -> R.string.lock_widget_alarm
    else -> R.string.lock_widget_weather
}

private val OUTLINE_PAD = 6.dp

/** The sheet's contents: every widget in both sizes to tap, then the row as it stands. */
@Composable
private fun WidgetEditor(slots: List<LockWidgetSlot>, devices: Map<String, LockWidgetPower>,
                         save: (List<LockWidgetSlot>) -> Unit, onPick: (DevicePick) -> Unit) {
    val context = LocalContext.current
    val used = LockWidgetSpec.units(slots)
    val full = stringResource(R.string.lock_widgets_full)
    // One height whatever the list holds: a sheet that grew with it moved the tiles from under the finger.
    Column(Modifier.height(540.dp).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            val tile = (maxWidth - TILE_GAP * 3) / 4
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ADD_ROWS.forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(TILE_GAP)) {
                        line.forEach { slot ->
                            val fits = used + slot.units <= LockWidgetSpec.MAX_UNITS
                            AddTile(slot, tile, fits) {
                                if (!fits) Toast.makeText(context, full, Toast.LENGTH_SHORT).show()
                                else if (slot.id == LockWidgetSpec.BATTERY) onPick(DevicePick(slots.size, slot))
                                else save(slots + slot)
                            }
                        }
                    }
                }
            }
        }
        if (slots.isEmpty()) return@Column
        SmallTitle(text = stringResource(R.string.lock_widgets_in_use, used, LockWidgetSpec.MAX_UNITS),
            insideMargin = PaddingValues(horizontal = 4.dp, vertical = 8.dp))
        Card {
            slots.forEachIndexed { i, s ->
                val size = stringResource(if (s.wide) R.string.lock_widget_size_wide else R.string.lock_widget_size_small)
                val battery = s.id == LockWidgetSpec.BATTERY
                BasicComponent(
                    title = stringResource(widgetName(s.id)),
                    summary = if (!battery) size else size + " · " + when {
                        s.device.isEmpty() -> stringResource(R.string.lock_widgets_this_phone)
                        else -> devices[s.device]?.name ?: stringResource(R.string.lock_widgets_device_gone)
                    },
                    onClick = if (battery) { { onPick(DevicePick(i, s)) } } else null,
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
        if (slots.any { it.id == LockWidgetSpec.BATTERY }) MiuixText(
            text = stringResource(R.string.lock_widgets_battery_note),
            fontSize = 13.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

/** A battery at [index] of the row, new or already there, waiting for its device. */
private class DevicePick(val index: Int, val slot: LockWidgetSlot)

@Composable
private fun DeviceDialog(show: Boolean, devices: Map<String, LockWidgetPower>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    GlassDialog(backdrop = LocalPopupBackdrop.current,
        show = show,
        title = stringResource(R.string.lock_widgets_pick_device),
        onDismissRequest = onDismiss,
    ) {
        val dismiss = LocalDismissState.current
        Column {
            Card(Modifier.padding(bottom = 8.dp).heightIn(max = 380.dp)) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    BasicComponent(title = stringResource(R.string.lock_widgets_this_phone),
                        onClick = { onPick(""); dismiss?.invoke() })
                    devices.forEach { (id, d) ->
                        BasicComponent(
                            title = d.name,
                            summary = stringResource(if (d.connected) R.string.lock_widgets_connected else R.string.lock_widgets_not_connected) +
                                if (d.level >= 0) " · ${d.level}%" else "",
                            onClick = { onPick(id); dismiss?.invoke() },
                        )
                    }
                    if (devices.isEmpty()) BasicComponent(summary = stringResource(R.string.lock_widgets_no_devices))
                }
            }
            GlassTextButton(modifier = Modifier.fillMaxWidth(), text = stringResource(R.string.update_cancel),
                onClick = { dismiss?.invoke() })
        }
    }
}

private val TILE_GAP = 12.dp

/** Every widget in both sizes, packed four units to a line as iOS's gallery is. */
private val ADD_ROWS = listOf(
    listOf(LockWidgetSlot(LockWidgetSpec.WEATHER, true), LockWidgetSlot(LockWidgetSpec.BATTERY, false),
        LockWidgetSlot(LockWidgetSpec.ALARM, false)),
    listOf(LockWidgetSlot(LockWidgetSpec.BATTERY, true), LockWidgetSlot(LockWidgetSpec.ALARM, true)),
    listOf(LockWidgetSlot(LockWidgetSpec.WEATHER, false)),
)

/** One widget to add, its name under it. Dimmed when the row has no room for it. */
@Composable
private fun AddTile(slot: LockWidgetSlot, tile: Dp, fits: Boolean, onAdd: () -> Unit) {
    val wide = tile * 2 + TILE_GAP
    // One scale for both sizes: the one the 1x2 fits its tile at.
    val scale = (wide - 14.dp).value / (2 * LockWidgets.CELL_DP + LockWidgets.GAP_DP)
    val shape = RoundedCornerShape(tile * 0.17f)
    Box(Modifier.alpha(if (fits) 1f else 0.4f).clip(shape)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(if (slot.wide) wide else tile, tile).clip(shape).background(Color(0xFF6B7C82)),
                contentAlignment = Alignment.Center) {
                WidgetRowView(listOf(slot), false, scale)
            }
            MiuixText(stringResource(widgetName(slot.id)), fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp))
        }
        // Over the widget, which is an Android view: the whole tile takes the tap.
        Box(Modifier.matchParentSize().clickable(onClick = onAdd))
    }
}
