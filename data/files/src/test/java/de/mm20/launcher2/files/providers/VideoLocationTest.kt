package de.mm20.launcher2.files.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoLocationTest {
    @Test
    fun coordinatesKeepTheirOrderWithOrWithoutAltitude() {
        assertEquals(12.5 to -123.75, parseVideoLocation("+12.5-123.75/"))
        assertEquals(-4.5 to 1.25, parseVideoLocation("-04.5+001.25-8.0/"))
        assertNull(parseVideoLocation("invalid"))
        assertNull(parseVideoLocation("+91.0+015.0/"))
    }
}
