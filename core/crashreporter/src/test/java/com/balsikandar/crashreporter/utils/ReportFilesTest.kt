package com.balsikandar.crashreporter.utils

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

class ReportFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun migrationKeepsAgeAndNeverFollowsLinks() {
        val old = tmp.newFolder()
        val current = tmp.newFolder()
        val now = System.currentTimeMillis()
        val recent = File(old, "1_crash.txt").apply {
            writeText("example")
            setLastModified(now - TimeUnit.DAYS.toMillis(6))
        }
        val expired = File(old, "2_exception.txt").apply {
            writeText("expired")
            setLastModified(now - TimeUnit.DAYS.toMillis(8))
        }
        val link = Files.createSymbolicLink(File(old, "3_crash.txt").toPath(), recent.toPath())
        assertFalse(ReportFiles.isCurrent(link.toFile(), old, now))
        assertFalse(ReportFiles.isCurrent(recent, current, now))
        ReportFiles.prune(old, current, now)
        assertFalse(expired.exists())
        assertFalse(recent.exists())
        val moved = current.listFiles()!!.single()
        assertEquals("example", moved.readText())
        assertTrue(ReportFiles.isCurrent(moved, current, now))
        ReportFiles.prune(current, current, now + TimeUnit.DAYS.toMillis(2))
        assertFalse(moved.exists())
    }
}
