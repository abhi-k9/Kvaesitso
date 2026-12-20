package de.mm20.launcher2.ui.settings.log

import org.junit.Assert.*
import org.junit.Test

class LogScreenTest {
    @Test
    fun keepsOnlyRecentLinesAndPreservesTheDisplayedSnapshot() {
        val text = "01-01 10:01:23.123 I/Example(  12): hello"
        val line = parseLogLine(text) as FormattedLogcatLine
        assertEquals("hello", line.message)
        assertEquals("Example", line.tag)
        val snapshot = List(2000) { parseLogLine(it.toString()) }
        val next = appendLogLines(snapshot, listOf(line))
        assertEquals(2000, next.size)
        assertEquals("1", next.first().text)
        assertEquals(text, next.last().text)
        assertEquals("0", snapshot.first().text)
    }
}
