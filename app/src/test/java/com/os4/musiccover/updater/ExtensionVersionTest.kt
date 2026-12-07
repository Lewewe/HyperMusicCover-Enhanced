// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.updater
import org.junit.Assert.*
import org.junit.Test
class ExtensionVersionTest {
    @Test fun installedAndDownloadedVersionsAreNotOfferedAgain() {
        assertFalse(ExtensionVersion.isNewer("0.1.0-beta", "0.1.0-beta"))
        assertFalse(ExtensionVersion.isNewer("0.1.0-beta", "0.2.0"))
        assertTrue(ExtensionVersion.isNewer("0.1.0-beta", null))
    }
    @Test fun betaAndStableUpdatesAreOrderedNumerically() {
        assertTrue(ExtensionVersion.isNewer("0.1.0-beta.10", "0.1.0-beta.2"))
        assertTrue(ExtensionVersion.isNewer("0.1.0", "0.1.0-beta"))
        assertFalse(ExtensionVersion.isNewer("0.1.0-beta", "0.1.0"))
        assertTrue(ExtensionVersion.isNewer("0.10.0-beta", "0.9.0"))
    }
}
class ExtensionNotesTest {
    @Test fun latestNotesKeepSeparatorsInsideTheReleaseWithoutIncludingOlderReleases() {
        val release = ExtensionRelease.Release("0.1.7-beta", GithubAsset("app.apk", "u"), listOf(
            "0.1.7-beta" to "Fix B\n\n---\n\nMore details\n\n**Full Changelog**: x",
            "0.1.6-beta" to "Fix A"))
        assertEquals("# v0.1.7-beta\n\nFix B\n\n---\n\nMore details", release.latestNotes())
    }

    @Test fun absentReleaseNotesAreEmpty() {
        assertEquals("", ExtensionRelease.Release("0.1.7-beta", GithubAsset("app.apk", "u")).latestNotes())
    }

    @Test fun changelogStacksOnlyVersionsNewerThanTheInstalledOne() {
        val release = ExtensionRelease.Release("0.1.7-beta", GithubAsset("HyperCanvas-0.1.7-beta.apk", "u"), listOf(
            "0.1.7-beta" to "Fix B\n\n**Full Changelog**: x", "0.1.6-beta" to "Fix A", "0.1.5-beta" to "Old"))
        assertEquals("# v0.1.7-beta\n\nFix B\n\n---\n\n# v0.1.6-beta\n\nFix A", release.notesSince("0.1.5-beta"))
    }
}
