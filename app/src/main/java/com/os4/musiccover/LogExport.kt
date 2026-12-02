package com.os4.musiccover

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One file a user can attach to a report, so nobody has to find LSPosed's log directory.
 *
 * Module output reaches LSPosed's own files, not logcat (logd keeps nothing under error on these
 * phones), so the module log is read from there, previous boot first. Only lines from our own
 * packages are kept: other modules' lines in the same file can carry the user's private data.
 * The crash buffer is taken whole, since a SystemUI or app crash is what most reports need.
 */
object LogExport {
    /**
     * The relay (tools/log-relay) that hands a log to the maintainer's Telegram bot. The bot token
     * lives only in the relay: anyone can pull a token out of this public APK.
     */
    const val RELAY = "https://log.yzc26623.top"

    private val SCRIPT = """
        echo "== device"
        getprop ro.product.model; getprop ro.mi.os.version.incremental; getprop ro.build.version.incremental
        echo "== packages"
        for p in com.yzc26623.HyperMusicCoverEnhanced com.yzc26623.HyperImmersive com.yzc26623.HyperCanvas com.yzc26623.HyperRear; do
          echo "${'$'}p ${'$'}(dumpsys package ${'$'}p 2>/dev/null | grep -m1 versionName)"
        done
        echo "== module log"
        for f in ${'$'}(ls -tr /data/adb/lspd/log.old/modules_* /data/adb/lspd/log/modules_* 2>/dev/null); do
          grep -F com.yzc26623.Hyper "${'$'}f"
        done | tail -n 20000
        echo "== crash"
        logcat -d -b crash
        exit 0
    """.trimIndent()

    /** The report, or null when root was refused or nothing came back. */
    private fun collect(): ByteArray? = runCatching {
        val process = ProcessBuilder("su").redirectErrorStream(true).start()
        process.outputStream.use { it.write((SCRIPT + "\n").toByteArray()) }
        val bytes = process.inputStream.use { it.readBytes() }
        bytes.takeIf { process.waitFor() == 0 && it.isNotEmpty() }
    }.getOrNull()

    /** False when root was refused or nothing was written. */
    suspend fun write(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val bytes = collect() ?: return@withContext false
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } != null
        }.getOrDefault(false)
    }

    /** The report off the main thread, or null when root was refused. */
    suspend fun collectAsync(): ByteArray? = withContext(Dispatchers.IO) { collect() }

    /** Sends the report to the maintainer through [RELAY]. False on no root, no network or a refused upload. */
    suspend fun send(): Boolean = collectAsync()?.let { send(it) } ?: false

    /** Sends [bytes] through [RELAY]. False on no network or a refused upload. */
    suspend fun send(bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val conn = java.net.URL(RELAY).openConnection() as java.net.HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 15_000
                conn.readTimeout = 60_000
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.setRequestProperty("Content-Type", "text/plain; charset=utf-8")
                conn.setRequestProperty("X-HMC-Version", BuildConfig.VERSION_NAME)
                conn.setRequestProperty("X-HMC-Device", android.os.Build.MODEL)
                conn.outputStream.use { it.write(bytes) }
                conn.responseCode == 200
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }
}
