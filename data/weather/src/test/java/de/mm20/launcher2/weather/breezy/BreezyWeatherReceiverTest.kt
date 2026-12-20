package de.mm20.launcher2.weather.breezy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class BreezyWeatherReceiverTest {
    private val payload = """{"timestamp":123,"location":"Town","hourly":[{"timestamp":124,"temp":287,"conditionCode":800}]}"""

    private fun gzip(text: String): ByteArray = ByteArrayOutputStream().also { bytes ->
        GZIPOutputStream(bytes).use { it.write(text.toByteArray()) }
    }.toByteArray()

    @Test
    fun bothFormatsChooseTheSameLocation() {
        val data = decodeWeather(null, payload)
        assertEquals("Town", data?.location)
        assertEquals(data, decodeWeather(gzip("[$payload,{}]"), null))
    }

    @Test
    fun rejectsEmptyCorruptOrOversizedBroadcasts() {
        assertNull(decodeWeather(null, "{}"))
        assertNull(decodeWeather(null, "{"))
        assertNull(decodeWeather(byteArrayOf(1, 2), null))
        assertNull(decodeWeather(gzip("[]"), null))
        val padding = " ".repeat(5_000_000)
        assertNull(decodeWeather(null, padding + payload))
        assertNull(decodeWeather(gzip("$padding[$payload]"), null))
    }
}
