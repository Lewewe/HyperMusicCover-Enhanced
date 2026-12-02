package com.os4.musiccover

import android.content.Context
import android.net.Uri
import android.os.Bundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The optional rear screen extension (HyperRear), an LSPosed module in the rear screen's launcher
 * with no screen of its own: its settings live on the Extensions page and reach it through its
 * provider. An empty bundle means it is not installed, or not signed like this app.
 */
internal object HyperRearBridge {
    const val PACKAGE = "com.yzc26623.HyperRear"
    const val HOST = "com.xiaomi.subscreencenter"
    private val uri = Uri.parse("content://$PACKAGE.bridge")

    private suspend fun call(context: Context, method: String, extras: Bundle? = null): Bundle =
        withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.call(uri, method, null, extras) }.getOrNull() ?: Bundle()
        }

    suspend fun query(context: Context) = call(context, "query")
    suspend fun requestScope(context: Context) = call(context, "requestScopes")
    suspend fun configure(context: Context, values: Bundle) = call(context, "configure", values)
    /** Its settings page as data (ExtensionSchema.kt), in [locale]; empty from a HyperRear older than this. */
    suspend fun schema(context: Context, locale: String) =
        call(context, "schema", Bundle().apply { putString("locale", locale) })

    private suspend fun su(command: String, seconds: Long = 10): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            if (!process.waitFor(seconds, java.util.concurrent.TimeUnit.SECONDS)) {
                process.destroyForcibly()
                false
            } else process.exitValue() == 0
        }.getOrDefault(false)
    }

    private val user get() = android.os.Process.myUid() / 100000

    /**
     * Start its process without root: HyperOS's AutoStart check rejects a cold start of its
     * provider from this app, but lets the foreground app open its (invisible, self-closing)
     * activity. False from a HyperRear without one, or when Android refuses the start.
     */
    fun wakeWithoutRoot(context: Context): Boolean = runCatching {
        val intent = android.content.Intent().setClassName(PACKAGE, "com.os4.rear.Wake")
        if (context !is android.app.Activity) intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.isSuccess

    /** Its app info page, where HyperOS has the Autostart switch that lets this app start it. */
    fun openAppInfo(context: Context): Boolean = runCatching {
        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$PACKAGE")).apply {
            if (context !is android.app.Activity) addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }.isSuccess

    /** Let root start its provider when HyperOS blocks an ordinary cross-app cold start. */
    suspend fun wake() = su("content call --user $user --uri $uri --method wake")

    /** Reopen the extension process so LSPosed can deliver its service after activation. */
    suspend fun refreshActivation() = su("am force-stop --user $user $PACKAGE") && wake()

    /** The rear screen's launcher comes straight back, with the hook LSPosed now gives it. */
    suspend fun restartHost() = su("killall $HOST")

    /** Root: 2 when it is gone and the rear launcher has dropped its hook, 1 if only the first, 0 otherwise. */
    fun uninstall(context: Context): Int = try {
        val process = ProcessBuilder("su", "-c", "pm uninstall $PACKAGE").redirectErrorStream(true).start()
        if (!process.waitFor(30, java.util.concurrent.TimeUnit.SECONDS)) {
            process.destroyForcibly()
            0
        } else if (process.exitValue() != 0 || !process.inputStream.bufferedReader().readText().contains("Success")) {
            0
        } else {
            context.getSharedPreferences("extension_downloads", 0).edit().remove(PACKAGE).commit()
            val restarted = runCatching {
                ProcessBuilder("su", "-c", "killall $HOST").start().waitFor(10, java.util.concurrent.TimeUnit.SECONDS)
            }.getOrDefault(false)
            if (restarted) 2 else 1
        }
    } catch (_: Exception) { 0 }
}
