package com.os4.musiccover.updater

import org.junit.Assert.assertEquals
import org.junit.Test

class ExtensionReleaseParseTest {
    /** The relay is not trusted with where an APK comes from: only the repository's own assets count. */
    @Test fun takesOnlyTheRepositorysOwnApk() {
        fun entry(tag: String, url: String) =
            """{"tag_name":"$tag","body":null,"assets":[{"name":"HyperCanvas-1.apk","browser_download_url":"$url"}]}"""
        val release = HyperCanvasRelease.parse("[" + entry("v2", "https://example.com/HyperCanvas-1.apk") + "," +
            entry("v1", "https://github.com/Lewewe/HyperCanvas/releases/download/v1/HyperCanvas-1.apk") + "]")
        assertEquals("1", release.version)
        assertEquals(listOf("2" to "", "1" to ""), release.notes)
    }
}
