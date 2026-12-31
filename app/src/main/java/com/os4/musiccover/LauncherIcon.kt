// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 zyl6932 (HyperMusicCover, https://github.com/zyl6932/HyperMusicCover)
// Modifications Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager

/** The icons the desktop can show. [style] is the splash that goes with it. */
enum class AppIcon(val alias: String, val label: Int, val background: Int, val foreground: Int,
    val style: Int, val splashEnd: Int) {
    NEW_YEAR("LauncherAliasNewYear", R.string.app_icon_newyear, R.drawable.ic_launcher_newyear_background,
        R.drawable.ic_launcher_newyear_foreground, R.style.Theme_HyperMusicCover_NewYear, R.drawable.splash_newyear_end),
    CLASSIC("LauncherAliasClassic", R.string.app_icon_classic, R.drawable.ic_launcher_background,
        R.drawable.ic_launcher_foreground, R.style.Theme_HyperMusicCover_Classic, R.drawable.splash_classic_end),
    NIGHTLY("LauncherAliasNightly", R.string.update_channel_nightly, R.drawable.ic_launcher_nightly_background,
        R.drawable.ic_launcher_nightly_foreground, R.style.Theme_HyperMusicCover_Nightly, R.drawable.splash_nightly_end),
}

/**
 * The desktop icon: one of the `.LauncherAlias*` entries in the manifest. `.LauncherAlias` itself is
 * the build's own icon, on until one is picked; hidden is all of them off. Hiding leaves
 * MainActivity reachable two ways: the MODULE_SETTINGS filter LSPosed opens a module through,
 * and [SecretCodeReceiver].
 */
object LauncherIcon {
    /** HMCENHANCED on the keypad, dialled as `*#*#46236426233#*#*`. Must match the receiver's host in the manifest. */
    const val SECRET_CODE = "46236426233"
    private const val DEFAULT_ALIAS = "LauncherAlias"

    // Class names come from the namespace (com.os4.musiccover), not the application id, so the
    // alias is looked up next to MainActivity rather than under context.packageName.
    private fun component(context: Context, alias: String) = ComponentName(
        context.packageName,
        MainActivity::class.java.name.substringBeforeLast('.') + "." + alias,
    )

    private fun prefs(context: Context) = context.getSharedPreferences("launcher_icon", Context.MODE_PRIVATE)

    private fun picked(context: Context) =
        AppIcon.entries.firstOrNull { it.name == prefs(context).getString("icon", null) }

    /** The icon on show: the one picked, else the build's own. */
    fun current(context: Context): AppIcon = picked(context)
        ?: if (BuildConfig.VERSION_NAME.contains("-nightly")) AppIcon.NIGHTLY else AppIcon.NEW_YEAR

    private fun state(context: Context, alias: String) =
        context.packageManager.getComponentEnabledSetting(component(context, alias))

    fun isHidden(context: Context): Boolean =
        state(context, DEFAULT_ALIAS) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED &&
            AppIcon.entries.none { state(context, it.alias) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED }

    fun setHidden(context: Context, hidden: Boolean) = show(context, if (hidden) null else picked(context)?.alias ?: DEFAULT_ALIAS)

    fun pick(context: Context, icon: AppIcon) {
        val hidden = isHidden(context)
        prefs(context).edit().putString("icon", icon.name).apply()
        if (!hidden) show(context, icon.alias)
        // Now, not at the next launch: the system only uses this from the launch after the call.
        nextSplash(context)
    }

    /** New Year's splashes: the same picture, its small things scattered differently. */
    private val newYear = listOf(
        R.style.Theme_HyperMusicCover_NewYear to R.drawable.splash_newyear_end,
        R.style.Theme_HyperMusicCover_NewYear1 to R.drawable.splash_newyear1_end,
        R.style.Theme_HyperMusicCover_NewYear2 to R.drawable.splash_newyear2_end,
        R.style.Theme_HyperMusicCover_NewYear3 to R.drawable.splash_newyear3_end,
        R.style.Theme_HyperMusicCover_NewYear4 to R.drawable.splash_newyear4_end,
        R.style.Theme_HyperMusicCover_NewYear5 to R.drawable.splash_newyear5_end,
    )

    private fun variant(context: Context) = prefs(context).getInt("splash", 0).coerceIn(newYear.indices)

    /** The last frame of the splash this launch is showing. Read before [nextSplash]. */
    fun splashEnd(context: Context): Int = current(context).let {
        if (it == AppIcon.NEW_YEAR) newYear[variant(context)].second else it.splashEnd
    }

    /** Sets the splash of the next launch; New Year gets another scatter each time. */
    fun nextSplash(context: Context) {
        var activity = context
        while (activity !is Activity && activity is ContextWrapper) activity = activity.baseContext
        val screen = (activity as? Activity)?.splashScreen ?: return
        val icon = current(context)
        if (icon != AppIcon.NEW_YEAR) return screen.setSplashScreenTheme(icon.style)
        val next = (variant(context) + (1 until newYear.size).random()) % newYear.size
        prefs(context).edit().putInt("splash", next).apply()
        screen.setSplashScreenTheme(newYear[next].first)
    }

    private fun show(context: Context, alias: String?) {
        fun set(name: String, on: Boolean) = context.packageManager.setComponentEnabledSetting(
            component(context, name),
            // ENABLED, not DEFAULT, as InstallerX Revived does: going back to DEFAULT left the alias
            // resolvable but the HyperOS launcher never put the icon back.
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            // Without this the package is killed on the change, closing the page the switch is on.
            PackageManager.DONT_KILL_APP,
        )
        // The new one first, so that the desktop is never without an entry in between.
        if (alias != null) set(alias, true)
        (AppIcon.entries.map { it.alias } + DEFAULT_ALIAS).filter { it != alias }.forEach { set(it, false) }
    }
}

/**
 * Whether the module has its row in the system Settings app, off unless switched on. Like the icon,
 * a component's enabled state is the only record: [SettingsEntry], inside Settings, can read it.
 */
object SettingsEntryToggle {
    private fun component(context: Context) =
        ComponentName(context.packageName, "com.os4.musiccover.SystemSettingsEntry")

    fun isShown(context: Context): Boolean =
        context.packageManager.getComponentEnabledSetting(component(context)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    fun setShown(context: Context, shown: Boolean) {
        context.packageManager.setComponentEnabledSetting(
            component(context),
            if (shown) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }
}

/**
 * Opens the app when [LauncherIcon.SECRET_CODE] is dialled, where the dialler delivers to us.
 *
 * On this phone it never does, and the module in SystemUI answers the same broadcast instead -
 * see `Main.registerSecretCode`, which also records what was measured. This is kept because the
 * two do not conflict: where the dialler does deliver to an app, this is the shorter path and
 * works without the module being enabled; where it does not, this simply never fires.
 *
 * The manifest filter already restricts the action and the code, so anything that arrives here
 * is ours.
 */
class SecretCodeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
