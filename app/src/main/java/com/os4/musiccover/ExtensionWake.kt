package com.os4.musiccover

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Starts an extension's process without root: HyperOS's AutoStart check rejects a cold start of
 * its provider from this app, but lets the foreground app open its (invisible, self-closing)
 * [activity], asking the user once. False from an extension without one.
 */
internal fun wakeExtension(context: Context, pkg: String, activity: String): Boolean = runCatching {
    context.startActivity(Intent().setClassName(pkg, activity).newTaskOutsideActivity(context))
}.isSuccess

/** Its app info page, where HyperOS has the Autostart switch that lets this app start it. */
internal fun openExtensionAppInfo(context: Context, pkg: String): Boolean = runCatching {
    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
        .newTaskOutsideActivity(context))
}.isSuccess

private fun Intent.newTaskOutsideActivity(context: Context) =
    if (context is Activity) this else addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
