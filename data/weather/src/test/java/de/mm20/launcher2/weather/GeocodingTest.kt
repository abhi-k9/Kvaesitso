package de.mm20.launcher2.weather

import de.mm20.launcher2.location.CoordinateQuery
import de.mm20.launcher2.location.formatCoordinates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class GeocodingTest {
    @Test
    fun coordinateQueriesKeepLabelsAndRecognizeInvalidNumbers() {
        assertEquals(CoordinateQuery(2.5, -7.0, "My place"), CoordinateQuery.parse("  2.5   -7\tMy place  "))
        assertFalse(CoordinateQuery.parse("NaN 28 private")!!.isValid)
        assertFalse(CoordinateQuery.parse("0 -181")!!.isValid)
        assertNull(CoordinateQuery.parse("London"))
    }

    @Test
    fun roundingCarriesSixtyMinutesIntoTheNextDegree() {
        assertEquals("13°0'N 180°0'W", formatCoordinates(12.9999, -179.9999))
    }
}
