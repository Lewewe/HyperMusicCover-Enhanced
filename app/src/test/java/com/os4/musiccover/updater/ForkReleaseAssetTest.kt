// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.updater

import org.junit.Assert.*
import org.junit.Test

class ForkReleaseAssetTest {
    private fun legacyApk(release: GithubRelease) = PackageMigrationPolicy.releaseApk(release, true)
    private fun release(vararg names: String) = GithubRelease(
        tagName = "v0.1.0", prerelease = false, body = "",
        htmlUrl = "https://github.com/Lewewe/HyperMusicCover-Enhanced/releases/tag/v0.1.0",
        assets = names.map { GithubAsset(it, "https://example.com/$it") },
    )

    @Test fun selectsPublishedEnhancedAssetEvenWhenAnUpstreamApkComesFirst() {
        val selected = legacyApk(release(
            "HyperMusicCover-v0.1.0.apk", "HyperMusicCover-Enhanced-v0.1.0.apk",
        ))
        assertEquals("HyperMusicCover-Enhanced-v0.1.0.apk", selected?.name)
    }

    @Test fun upstreamAssetsAndNonApkAttachmentsDoNotBecomeForkUpdates() {
        assertNull(legacyApk(release("HyperMusicCover-v0.1.0.apk")))
        assertNull(legacyApk(release("HyperMusicCover-Enhanced-v0.1.0.apk.sha256")))
        assertNull(legacyApk(release()))
    }

    @Test fun aSmallUpdateIsNewerThanItsBaseAndOlderThanTheNextVersion() {
        assertEquals(true, isNewerVersion("1.1.0-1", "1.1.0"))
        assertEquals(true, isNewerVersion("1.1.0-2", "1.1.0-1"))
        assertEquals(true, isNewerVersion("1.1.0-10", "1.1.0-9"))
        assertEquals(true, isNewerVersion("1.1.0-rev2", "1.1.0-rev1"))
        assertEquals(true, isNewerVersion("1.1.1", "1.1.0-5"))
        assertEquals(false, isNewerVersion("1.1.0-1", "1.1.0-1"))
        assertEquals(false, isNewerVersion("1.1.0", "1.1.0-1"))
        assertEquals(false, isNewerVersion("1.1.0-1", "1.1.1"))
    }

    @Test fun devAndNightlySuffixesAreNotSmallUpdates() {
        assertEquals(true, isNewerVersion("1.1.0-1", "1.1.0-dev 925"))
        assertEquals(false, isNewerVersion("1.1.0", "1.1.0-dev 925"))
        assertEquals(true, isNewerVersion("1.1.0-1", "1.1.0-nightly.20261014.abc1234"))
        assertNull(isNewerVersion("1.1.0-1", "local"))
    }

    @Test fun smallUpdateTagsMatchTheirOwnAsset() {
        val small = GithubRelease("v1.1.0-1", false, "", "", listOf(
            GithubAsset("HyperMusicCover-Enhanced-v1.1.0.apk", "a"),
            GithubAsset("HyperMusicCover-Enhanced-v1.1.0-1.apk", "b"),
        ))
        assertEquals("b", legacyApk(small)?.url)
    }

    @Test fun nightliesAreOfferedOnlyOnTheNightlyChannel() {
        val tag = "v${com.os4.musiccover.BuildConfig.VERSION_NAME}-nightly.3"
        val nightly = GithubRelease(tag, true, "- fix (abc1234)", "",
            listOf(GithubAsset("HMCEnhanced-$tag.apk", "n")))
        assertNull(UpdateApi.toUpdateInfo(listOf(nightly), nightly = false))
        val info = UpdateApi.toUpdateInfo(listOf(nightly), nightly = true)
        assertEquals("n", info?.apkUrl)
        assertEquals(com.os4.musiccover.BuildConfig.VERSION_CODE + 3, info?.versionCode)
        // The build it would replace is not offered again.
        val same = GithubRelease("v${com.os4.musiccover.BuildConfig.VERSION_NAME}-nightly.0", true, "", "",
            listOf(GithubAsset("HMCEnhanced-v0.apk", "s")))
        assertNull(UpdateApi.toUpdateInfo(listOf(same), nightly = true))
    }

    @Test fun matchingTagTakesPrecedenceOverFallbackAssets() {
        val selected = legacyApk(release(
            "HyperMusicCover-Enhanced-v0.0.9.apk", "HyperMusicCover-Enhanced-v0.1.0.apk",
        ))
        assertEquals("HyperMusicCover-Enhanced-v0.1.0.apk", selected?.name)
    }
}
