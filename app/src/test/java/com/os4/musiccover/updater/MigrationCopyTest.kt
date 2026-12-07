// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.updater

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Runs only the file-copy plan, in a local sandbox with fake root/ownership commands. */
class MigrationCopyTest {
    private fun runCopy(failCopy: Boolean): Triple<File, File, File> {
        val windows = System.getProperty("os.name").orEmpty().startsWith("Windows")
        val shell = if (windows)
            File("C:/Program Files/Git/bin/bash.exe") else File("/bin/sh")
        assumeTrue(shell.isFile)
        val root = Files.createTempDirectory("hmce-copy-test-").toFile()
        val source = File(root, "old user's app").apply { mkdirs() }
        val target = File(root, "new app").apply { mkdirs() }
        val backup = File(root, "private backup")
        File(source, "shared_prefs").mkdirs()
        File(source, "shared_prefs/theme.xml").writeText("saved preferences")
        File(source, "files/mc-japanese").mkdirs()
        File(source, "files/mc-japanese/cache.bin").writeText("dictionary")
        File(source, "files/setting.txt").writeText("saved file")
        fun path(file: File): String {
            val native = file.absolutePath.replace('\\', '/')
            return if (windows) "/" + native[0].lowercaseChar() + native.substring(2) else native
        }
        val script = File(root, "copy.sh").apply {
            val mocks = "export PATH=/usr/bin:/bin:\"\${PATH}\"\n" +
                "id() { echo 0; }; stat() { echo 11000; }; chown() { :; }; restorecon() { :; };\n" +
                (if (windows) "mkdir() { if [ \"\${1}\" = -m ]; then shift 2; fi; command mkdir \"\${@}\"; };\n" else "") +
                (if (failCopy) "cp() { return 1; };\n" else if (windows)
                    "cp() { if [ \"\${1}\" = -a ]; then shift; fi; command cp -r \"\${@}\"; };\n" else "")
            writeText(mocks + PackageMigration.copyScript(path(source), path(target), path(backup), hiddenIcon = true))
        }
        val process = ProcessBuilder(shell.absolutePath, path(script)).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        assertEquals(output, if (failCopy) 1 else 0, process.waitFor())
        assertEquals("saved preferences", File(source, "shared_prefs/theme.xml").readText())
        return Triple(source, target, backup)
    }

    @Test fun copiesPreferencesAndFilesButKeepsDictionariesOutOfTheBackup() {
        val (_, target, backup) = runCopy(false)
        assertEquals("saved preferences", File(target, "shared_prefs/theme.xml").readText())
        assertEquals("saved preferences", File(backup, "shared_prefs/theme.xml").readText())
        assertEquals("saved file", File(target, "files/setting.txt").readText())
        assertEquals("hidden", File(target, "files/migrated_from_legacy").readText().trim())
        assertFalse(File(backup, "files/mc-japanese").exists())
        assertFalse(File(target, "files/mc-japanese").exists())
    }

    @Test fun aFailedBackupDoesNotWriteSettingsOrAMigrationMarkerToTheNewApp() {
        val (_, target, _) = runCopy(true)
        assertFalse(File(target, "shared_prefs/theme.xml").exists())
        assertFalse(File(target, "files/migrated_from_legacy").exists())
    }
}
