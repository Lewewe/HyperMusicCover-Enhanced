package com.os4.musiccover

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.FileProvider
import com.os4.musiccover.updater.UpdateJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The "Send logs" item on the home screen icon's menu. No window of its own: it uploads the log
 * to the developer, and when that fails (no network, relay blocked) it posts a notification whose
 * Share button hands the same log to the system share sheet.
 */
class SendLogsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Toast.makeText(this, R.string.logs_sending, Toast.LENGTH_SHORT).show()
        val app = applicationContext
        CoroutineScope(Dispatchers.Main).launch {
            val bytes = LogExport.collectAsync()
            when {
                bytes == null -> Toast.makeText(app, R.string.logs_no_root, Toast.LENGTH_LONG).show()
                LogExport.send(bytes) -> Toast.makeText(app, R.string.logs_sent, Toast.LENGTH_LONG).show()
                else -> share(bytes)
            }
        }
        finish()
    }

    private suspend fun share(bytes: ByteArray) {
        val app = applicationContext
        val file = withContext(Dispatchers.IO) {
            File(app.cacheDir, "logs").apply { mkdirs() }.resolve("HyperMusicCover_log.txt").apply { writeBytes(bytes) }
        }
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        val chooser = Intent.createChooser(send, app.getString(R.string.logs_share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // A notification rather than the share sheet itself: a sheet popping up unasked is easy to
        // swipe away by mistake. With notifications off, the sheet is all that is left.
        val nm = app.getSystemService(NotificationManager::class.java)
        withContext(Dispatchers.IO) { UpdateJob.grantNotificationsOnce(app) }
        if (!nm.areNotificationsEnabled()) {
            app.startActivity(chooser)
            return
        }
        nm.createNotificationChannel(NotificationChannel(CHANNEL, app.getString(R.string.shortcut_logs),
            NotificationManager.IMPORTANCE_HIGH))
        val tap = PendingIntent.getActivity(app, 0, chooser,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = app.getString(R.string.logs_send_failed_share)
        nm.notify(NOTIFICATION, Notification.Builder(app, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(app.getString(R.string.logs_send_failed_title))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, app.getString(R.string.logs_share_action), tap).build())
            .build())
    }

    private companion object {
        const val CHANNEL = "logs"
        const val NOTIFICATION = 2
    }
}
