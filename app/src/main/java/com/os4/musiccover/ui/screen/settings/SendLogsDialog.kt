package com.os4.musiccover.ui.screen.settings

import android.media.MediaMetadataRetriever
import android.net.Uri
import android.text.format.Formatter
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.os4.musiccover.LogExport
import com.os4.musiccover.LogSender
import com.os4.musiccover.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.LocalDismissState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * Send logs: any photos or videos, what went wrong, and Send. Send waits for a reason or
 * the "no reason" tick, so a report never arrives with nothing to go on. Settings and the home
 * screen shortcut (SendLogsActivity) both open this.
 */
@Composable
fun SendLogsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var media by remember { mutableStateOf(listOf<Uri>()) }
    var reason by remember { mutableStateOf("") }
    var noReason by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICKS)) { picked ->
        media = (media + picked).distinct().take(MAX_PICKS)
    }
    val size by produceState(0L, media) {
        value = withContext(Dispatchers.IO) { media.sumOf { LogExport.mediaSize(context, it).coerceAtLeast(0L) } }
    }
    val tooBig = size > LogExport.MAX_MEDIA
    WindowDialog(
        show = true,
        title = stringResource(R.string.logs_send),
        summary = stringResource(R.string.logs_send_popup_summary),
        onDismissRequest = onDismiss,
    ) {
        val dismiss = LocalDismissState.current
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            if (media.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    media.forEach { uri -> key(uri) { Thumb(uri, onRemove = { media = media - uri }) } }
                }
            }
            TextButton(text = stringResource(R.string.logs_media_add), modifier = Modifier.fillMaxWidth(),
                enabled = media.size < MAX_PICKS,
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) })
            if (media.isNotEmpty()) {
                Text(text = Formatter.formatShortFileSize(context, size) + " / " +
                        Formatter.formatShortFileSize(context, LogExport.MAX_MEDIA), fontSize = 13.sp,
                    color = if (tooBig) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 6.dp))
                if (tooBig) {
                    Text(text = stringResource(R.string.logs_media_too_big), fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.error)
                }
            }
            TextField(
                value = reason,
                onValueChange = { reason = it },
                label = stringResource(R.string.logs_reason_hint),
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            Tick(stringResource(R.string.logs_no_reason), noReason) { noReason = it }
            TextField(
                value = name,
                onValueChange = { name = it },
                label = stringResource(R.string.logs_name_hint),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
            TextButton(
                text = stringResource(R.string.logs_send_action),
                enabled = (reason.isNotBlank() || noReason) && !tooBig,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                onClick = {
                    LogSender.start(context, reason.trim(), name.trim(), media)
                    dismiss?.invoke()
                },
            )
            TextButton(text = stringResource(android.R.string.cancel), modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                onClick = { dismiss?.invoke() })
        }
    }
}

private const val MAX_PICKS = 10

/** A checkbox and its label, both tappable, with no pressed shade over the row. */
@Composable
private fun Tick(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)
        .clickable(remember { MutableInteractionSource() }, indication = null) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(state = ToggleableState(checked), onClick = { onChange(!checked) })
        Text(text = label, modifier = Modifier.padding(start = 10.dp))
    }
}

/** One picked photo or video, small and at its own aspect ratio, with an x to drop it. */
@Composable
private fun Thumb(uri: Uri, onRemove: () -> Unit) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.loadThumbnail(uri, Size(480, 480), null) }
                .recoverCatching { // a video the provider has no thumbnail for: its first frame
                    MediaMetadataRetriever().use { r -> r.setDataSource(context, uri); r.frameAtTime!! }
                }.getOrNull()?.asImageBitmap()
        }
    }
    val ratio = bitmap?.let { it.width.toFloat() / it.height }?.coerceIn(0.3f, 3f) ?: 1f
    Box(Modifier.height(110.dp).aspectRatio(ratio).clip(RoundedCornerShape(12.dp))
        .background(MiuixTheme.colorScheme.secondaryContainer)) {
        bitmap?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(24.dp).clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f)).clickable(onClick = onRemove),
            contentAlignment = Alignment.Center) {
            Text(text = "\u2715", fontSize = 12.sp, color = Color.White)
        }
    }
}
