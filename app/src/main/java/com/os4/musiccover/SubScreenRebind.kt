// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover

import android.content.Context
import android.content.ServiceConnection

/**
 * Keeps SystemUI linked to the rear screen after its launcher restarts.
 *
 * When com.xiaomi.subscreencenter dies, SystemUI's rear controller binds again with the same
 * connection without unbinding the dead one. The bind call succeeds but onServiceConnected never
 * comes, so no music card reaches the rear until SystemUI restarts (17 Pro, OS4.0.6, measured
 * 2026-12-07 with one killall). Unbinding first makes each retry a fresh binding.
 */
internal object SubScreenRebind {
    private const val TAG = "MCSubScreen: "

    fun install(cl: ClassLoader) {
        val controller = runCatching {
            Xp.findClass("com.miui.systemui.subscreen.SubScreenNotificationController", cl)
        }.getOrElse { return } // No rear screen controller on this build.
        val helper = runCatching {
            Xp.findClass("com.miui.systemui.notification.NotificationSettingsHelper", cl)
        }.getOrElse { Xp.log(TAG + "no user context helper: $it"); return }
        runCatching {
            Xp.hookAll(controller, "bindService") { chain ->
                runCatching {
                    val self = chain.thisObject
                    if (Xp.getObjectField(self, "serviceConnected") != true) {
                        // The same context the controller binds with, or the unbind misses.
                        val context = helper.getMethod("getUserContext").invoke(null) as Context
                        context.unbindService(Xp.getObjectField(self, "connection") as ServiceConnection)
                        Xp.log(TAG + "dropped the stale binding before rebinding")
                    }
                } // IllegalArgumentException when nothing was bound: the first bind.
                chain.proceed()
            }
        }.onFailure { Xp.log(TAG + "unhookable: $it") }
    }
}
