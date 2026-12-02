package com.os4.musiccover

import android.app.Application
import com.os4.musiccover.updater.UpdateJob

class HyperMusicCoverApp : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching { UpdateJob.schedulePeriodic(this) }
        // A crash in this app's own UI asks GitHub straight away: the fix may already be out, and
        // its notification can install it without opening the UI that crashed.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { UpdateJob.checkAfterCrash(this) }
            previous?.uncaughtException(thread, error)
        }
    }
}
