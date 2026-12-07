// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.updater

import org.junit.Assert.*
import org.junit.Test

class PackageMigrationTest {
    private fun release(vararg names: String) = GithubRelease("v1.1.7", false, "", "",
        names.map { GithubAsset(it, "http://127.0.0.1:8765/$it") })

    @Test fun oldAndNewAppsChooseTheirOwnApksFromTheSameRelease() {
        val release = release("HMCEnhanced-v1.1.7.apk", "HyperMusicCover-Enhanced-v1.1.7.apk")
        assertEquals("HyperMusicCover-Enhanced-v1.1.7.apk", PackageMigrationPolicy.releaseApk(release, true)?.name)
        assertEquals("HMCEnhanced-v1.1.7.apk", PackageMigrationPolicy.releaseApk(release, false)?.name)
    }

    @Test fun theLegacyAppStopsOfferingUpdatesOnceOnlyTheNewApkIsPublished() {
        assertNull(PackageMigrationPolicy.releaseApk(release("HMCEnhanced-v1.1.8.apk"), true))
        assertNull(PackageMigrationPolicy.releaseApk(release("HyperMusicCover-Enhanced-v1.1.7.apk"), false))
        assertNull(PackageMigrationPolicy.releaseApk(release("HMCEnhanced-v1.1.7.apk.sha256"), false))
    }

    @Test fun theNewPackageContinuesReceivingNormalUpdatesAfter117() {
        val release = GithubRelease("v1.1.8", false, "", "", listOf(GithubAsset("HMCEnhanced-v1.1.8.apk", "update")))
        assertEquals("update", PackageMigrationPolicy.releaseApk(release, false)?.url)
        assertNull(PackageMigrationPolicy.releaseApk(release, true))
        assertEquals("HMCEnhanced-v1.1.8.apk", PackageMigrationPolicy.assetName("v1.1.8", false))
    }

    @Test fun migrationForcesSetupEvenWhenCopiedPreferencesSayDoneAndTheAppWasUpdated() {
        for (done in listOf(true, false)) for (updated in listOf(true, false)) {
            assertTrue(PackageMigrationPolicy.needsSetup(done, updated, true))
            assertEquals(!done && !updated, PackageMigrationPolicy.needsSetup(done, updated, false))
        }
    }

    @Test fun privateDataPathsAreQuotedInsteadOfBecomingShellCommands() {
        assertEquals("'/data/user/0/a'\"'\"'b'", PackageMigrationPolicy.quote("/data/user/0/a'b"))
        val script = PackageMigration.copyScript("/old path", "/new path", "/backup path")
        assertTrue(script.contains("set -e"))
        assertTrue(script.indexOf("cp -a '/old path/shared_prefs'") < script.indexOf("cp -a '/backup path/shared_prefs/.'"))
        assertTrue(script.indexOf("'visible' > '/new path/files/migrated_from_legacy'") > script.indexOf("cp -a '/backup path/files/.'"))
        assertTrue(script.contains("mkdir -m 700 '/backup path'"))
        assertTrue(script.contains("restorecon -RF '/new path'"))
        assertFalse(script.contains("pm uninstall"))
        assertFalse(script.contains("killall"))
    }
}
