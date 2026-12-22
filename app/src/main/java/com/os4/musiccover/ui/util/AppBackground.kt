// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.ui.util

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** The picture the user put behind the app's own pages: a copy of theirs in the app's files. */
object AppBackground {
    private var loaded = false
    var picture by mutableStateOf<ImageBitmap?>(null)
        private set

    private fun file(context: Context) = File(context.filesDir, "app_background")

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        picture = decode(file(context))
    }

    /** False when [uri] is not a picture Android can read; the old background stays. */
    suspend fun set(context: Context, uri: Uri): Boolean {
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val next = File(context.filesDir, "app_background.new")
                context.contentResolver.openInputStream(uri)!!.use { input -> next.outputStream().use(input::copyTo) }
                decode(next)?.takeIf { next.renameTo(file(context)) }
            }.getOrNull()
        } ?: return false
        picture = bitmap
        return true
    }

    fun clear(context: Context) {
        file(context).delete()
        picture = null
    }

    // No wider than a screen needs, so a huge photo does not sit in memory at full size.
    private fun decode(file: File): ImageBitmap? = if (!file.exists()) null else runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.setTargetSampleSize(max(1, minOf(info.size.width, info.size.height) / 1200))
        }.asImageBitmap()
    }.getOrNull()
}

@Composable
fun appBackground(): ImageBitmap? {
    AppBackground.load(LocalContext.current)
    return AppBackground.picture
}

/** [picture] filling the whole area, centre-cropped. */
fun DrawScope.drawCover(picture: ImageBitmap) {
    val scale = max(size.width / picture.width, size.height / picture.height)
    val w = (picture.width * scale).roundToInt()
    val h = (picture.height * scale).roundToInt()
    clipRect {
        drawImage(picture, dstOffset = IntOffset((size.width.roundToInt() - w) / 2, (size.height.roundToInt() - h) / 2),
            dstSize = IntSize(w, h))
    }
}
