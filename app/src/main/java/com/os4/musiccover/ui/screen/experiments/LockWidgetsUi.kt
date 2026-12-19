// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.ui.screen.experiments

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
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
    var face by remember { mutableStateOf<ModuleBridge.LockFace?>(null) }
    var editing by remember { mutableStateOf(false) }
    // The sheet covers the lower half: the preview rises, as iOS's does, till its row is clear of it.
    val windowH = LocalWindowInfo.current.containerSize.height
    val density = LocalDensity.current
    var previewTop by remember { mutableStateOf(0f) }
    var rowBottom by remember { mutableStateOf(0f) }
    var sheetH by remember { mutableStateOf(0) }
    val rise by animateFloatAsState(if (!editing || sheetH == 0) 0f else with(density) {
        (previewTop + rowBottom.dp.toPx() + 24.dp.toPx() - (windowH - sheetH - SHEET_HEAD.toPx())).coerceAtLeast(0f)
    })
    var pick by remember { mutableStateOf<DevicePick?>(null) }
    // Again as the picker opens: one may have connected since.
    LaunchedEffect(module.alive, pick != null) { devices = ModuleBridge.lockWidgetDevices(context) }
    LaunchedEffect(module.alive) {
        wallpaper = ModuleBridge.lockWallpaper(context)?.asImageBitmap()
        face = ModuleBridge.lockFace(context)
    }
    fun push(m: ModuleBridge.State) {
        onChange(m)
        ModuleBridge.setLockWidgets(context, m.lockWidgets, m.lockWidgetsTop, m.lockWidgetSpec, m.lockWidgetsBacked)
    }
    fun save(next: List<LockWidgetSlot>) = push(module.copy(lockWidgetSpec = LockWidgetSpec.encode(next)))
    SmallTitle(text = stringResource(R.string.lock_widgets_title))
    CompositionLocalProvider(LocalDevices provides devices) {
        LockScreenPreview(top, slots, module.lockWidgetsBacked, module.lockWidgets, wallpaper, face,
            Modifier.onGloballyPositioned { previewTop = it.positionInWindow().y }
                .graphicsLayer { translationY = -rise }
                .padding(horizontal = 12.dp).padding(bottom = 12.dp),
            onRow = { rowBottom = it },
            onEdit = { editing = true },
            onRemove = { i -> save(slots.filterIndexed { k, _ -> k != i }) },
            onDevice = { i -> pick = DevicePick(i, slots[i]) })
    }
    GlassBottomSheet(
        onDismissRequest = { editing = false },
        show = editing,
        backdrop = LocalPopupBackdrop.current,
        title = stringResource(R.string.lock_widgets_add),
        // The row above stays bright: it shows what each tap adds.
        enableWindowDim = false,
    ) {
        // The sheet is drawn by the page's popup host, out of reach of the provider above.
        CompositionLocalProvider(LocalDevices provides devices) {
            WidgetGallery(slots, Modifier.onSizeChanged { sheetH = it.height }, ::save) { pick = it }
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
 * The whole lock screen at the phone's own proportions: its wallpaper, its clock at 12:00 and its
 * row of buttons, all from SystemUI, with the widgets in their outline to add, change and remove.
 */
@Composable
private fun LockScreenPreview(top: Boolean, slots: List<LockWidgetSlot>, backed: Boolean, on: Boolean,
                              wallpaper: ImageBitmap?, face: ModuleBridge.LockFace?, modifier: Modifier,
                              onRow: (Float) -> Unit, onEdit: () -> Unit, onRemove: (Int) -> Unit, onDevice: (Int) -> Unit) {
    val context = LocalContext.current
    val screen = remember {
        context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
    }
    val w = screen.width().toFloat()
    val h = screen.height().toFloat()
    val d = context.resources.displayMetrics.density
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        BoxWithConstraints(
            Modifier
                .width(220.dp)
                .aspectRatio(w / h)
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF3A4E7A), Color(0xFF7A5C8E), Color(0xFFD39A7A)))),
        ) {
            if (wallpaper != null) Image(wallpaper, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            val density = LocalDensity.current
            // What one real pixel is drawn at here.
            val scale = with(density) { maxWidth.toPx() } / w
            fun dp(px: Float) = maxWidth * (px / w)
            fun place(cx: Float, cy: Float, pw: Float, ph: Float) = Modifier.offset(dp(cx - pw / 2), dp(cy - ph / 2)).size(dp(pw), dp(ph))

            val lift = if (on && top) face?.lift ?: 0f else 0f
            val clock = face?.clock
            if (clock != null) Image(clock.bitmap.asImageBitmap(), null, place(clock.l + clock.w / 2f,
                clock.t + lift + clock.h / 2f, clock.w.toFloat(), clock.h.toFloat()), contentScale = ContentScale.FillBounds)

            // The pill's centre and size, the discs' diameter and centres; about right with the capsule off.
            val r = face?.row ?: floatArrayOf(w / 2, h - 55 * d, 0f, 0f, 43 * d, w * 0.14f, w * 0.86f, 0f)
            val buttonsTop = r[1] - maxOf(r[3], r[4]) / 2
            // Only their shapes, in glass over the blurred wallpaper.
            val shapes = listOf(floatArrayOf(r[0], r[2], r[3]), floatArrayOf(r[5], r[4], r[4]), floatArrayOf(r[6], r[4], r[4]))
                .filter { it[0] > 0f && it[1] > 0f }
            if (wallpaper != null) Image(wallpaper, null, Modifier.fillMaxSize().clip(GenericShape { _, _ ->
                for ((cx, sw, sh) in shapes) addRoundRect(RoundRect((cx - sw / 2) * scale, (r[1] - sh / 2) * scale,
                    (cx + sw / 2) * scale, (r[1] + sh / 2) * scale, CornerRadius(sh / 2 * scale)))
            }).blur(8.dp), contentScale = ContentScale.Crop)
            for ((cx, sw, sh) in shapes) Box(place(cx, r[1], sw, sh).clearGlass(CircleShape, 0.6.dp))
            if (r[7] == 1f) Canvas(Modifier.fillMaxSize()) {
                // ColorOS's brackets, round the pill's ends.
                val radius = (r[3] / 2 + 6.5f * d) * scale
                for (side in listOf(-1f, 1f)) {
                    val cx = (r[0] + side * (r[2] - r[3]) / 2) * scale
                    drawArc(Color.White.copy(alpha = 0.3f), if (side < 0) 156f else -24f, 48f, false,
                        Offset(cx - radius, r[1] * scale - radius), Size(radius * 2, radius * 2),
                        style = Stroke(5f * d * scale, cap = StrokeCap.Round))
                }
            }
            if (on) {
                val full = (LockWidgetSpec.MAX_UNITS * (LockWidgets.CELL_DP + LockWidgets.GAP_DP) - LockWidgets.GAP_DP) * d
                // As LockWidgets.frame: over the buttons the row is as wide as they are.
                val k = if (top || face?.row == null || r[5] == 0f || r[6] == 0f) 1f
                    else ((r[6] - r[5] + r[4]) / full).coerceIn(0.85f, 1.15f)
                val rowH = LockWidgets.CELL_DP * d * k
                val y = if (top) (if (clock != null) clock.t + clock.h + lift else h * 0.25f) + LockWidgets.EDGE_DP * d
                    else buttonsTop - LockWidgets.BUTTONS_DP * d - rowH
                val shape = RoundedCornerShape(9.dp)
                val density1 = with(density) { 1.dp.toPx() }
                LaunchedEffect(y) { onRow((y + rowH) * scale / density1) }
                Box(Modifier.align(Alignment.TopCenter)
                    .offset(y = dp(y) - OUTLINE_PAD)
                    .size(dp(full * k) + OUTLINE_PAD * 2, dp(rowH) + OUTLINE_PAD * 2)
                    .clearGlass(shape, 1.dp)
                    .clickable(onClickLabel = stringResource(R.string.lock_widgets_add), onClick = onEdit),
                    contentAlignment = Alignment.Center) {
                    if (slots.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AddCircle, null, Modifier.size(14.dp), tint = Color.White)
                        MiuixText(stringResource(R.string.lock_widgets_add).uppercase(), color = Color.White,
                            fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Row(Modifier.align(Alignment.TopCenter).offset(y = dp(y) - TILE_PAD),
                    horizontalArrangement = Arrangement.spacedBy(dp(LockWidgets.GAP_DP * d * k) - TILE_PAD * 2)) {
                    slots.forEachIndexed { i, s ->
                        RowTile(s, backed, scale * k, { onRemove(i) },
                            if (s.id == LockWidgetSpec.BATTERY) ({ onDevice(i) }) else onEdit)
                    }
                }
            }
        }
    }
}

private val OUTLINE_PAD = 6.dp
private val TILE_PAD = 3.dp

/** iOS 26's clear glass: the wallpaper stays in sight, the rim catches the light at two corners. */
private fun Modifier.clearGlass(shape: Shape, rim: Dp) = clip(shape)
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.07f))))
    .border(rim, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.22f),
        Color.White.copy(alpha = 0.55f))), shape)

/** A widget in the preview's outline, as iOS has it while editing: on a tile, a minus at its corner. */
@Composable
private fun RowTile(slot: LockWidgetSlot, backed: Boolean, scale: Float, onRemove: () -> Unit, onClick: () -> Unit) {
    Box {
        Box(Modifier.clearGlass(RoundedCornerShape(6.dp), 0.5.dp).padding(TILE_PAD)) {
            WidgetRowView(listOf(slot), backed, scale)
        }
        // Over the widget, which is an Android view: the whole tile takes the tap.
        Box(Modifier.matchParentSize().clickable(onClickLabel = stringResource(widgetName(slot.id)), onClick = onClick))
        // A touch target larger than the badge, reaching out of the tile's corner.
        Box(Modifier.offset((-14).dp, (-14).dp).size(26.dp).clip(CircleShape).clickable(
            onClickLabel = stringResource(R.string.lock_widgets_remove), onClick = onRemove), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.RemoveCircle, stringResource(R.string.lock_widgets_remove) + " " + stringResource(widgetName(slot.id)),
                Modifier.size(12.dp).background(Color(0xFF3A3A3C), CircleShape), tint = Color(0xFFE5E5EA))
        }
    }
}

private fun widgetName(id: String) = when (id) {
    LockWidgetSpec.BATTERY -> R.string.lock_widget_battery
    LockWidgetSpec.ALARM -> R.string.lock_widget_alarm
    else -> R.string.lock_widget_weather
}

/** The sheet's contents: every widget in both sizes, to tap. */
@Composable
private fun WidgetGallery(slots: List<LockWidgetSlot>, modifier: Modifier,
                          save: (List<LockWidgetSlot>) -> Unit, onPick: (DevicePick) -> Unit) {
    val context = LocalContext.current
    val used = LockWidgetSpec.units(slots)
    val full = stringResource(R.string.lock_widgets_full)
    Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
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
        MiuixText(
            text = stringResource(R.string.lock_widgets_battery_note),
            fontSize = 13.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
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

/** The sheet over its contents: the handle and the title. */
private val SHEET_HEAD = 84.dp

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
