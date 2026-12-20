package de.mm20.launcher2.ktx

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class SharingTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun untrustedNamesAreOnlyLabels() {
        val name = shareName("../local/\\hidden\nfile.kvtheme")
        assertFalse(name.contains('/'))
        assertFalse(name.contains('\\'))
        assertFalse(name.contains('\n'))
        assertTrue(name.endsWith(".kvtheme"))
        assertEquals("export", shareName(".."))
    }

    @Test fun oldGrantsCannotReadNewExportsAndFailedWritesLeaveNoCopy() {
        val dir = tmp.newFolder()
        val now = System.currentTimeMillis()
        val first = writeShare(dir, now, "text/plain") { it.writeText("first") }
        assertEquals("txt", first.extension)
        val second = writeShare(dir, now) { it.writeText("second") }
        assertNotEquals(first, second)
        assertEquals("first", first.readText())
        assertTrue(runCatching { writeShare(dir, now) { throw IOException() } }.isFailure)
        assertEquals(2, dir.listFiles()!!.size)
        writeShare(dir, now + 90_000_000) { it.writeText("last") }
        assertEquals(1, dir.listFiles()!!.size)
    }
}
