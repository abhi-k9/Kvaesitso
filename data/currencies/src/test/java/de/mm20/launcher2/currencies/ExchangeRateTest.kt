package de.mm20.launcher2.currencies

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class ExchangeRateTest {
    private fun feed(rows: String, date: String = "2026-01-19") =
        """<Envelope><Cube><Cube time="$date">$rows</Cube></Cube></Envelope>"""

    private val usd = """<Cube currency="USD" rate="1.25"/>"""

    @Test
    fun isoDateIgnoresTheDefaultCalendar() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("th-TH-u-ca-buddhist"))
            val timestamp = LocalDate.of(2026, 1, 19).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            assertEquals(
                listOf(Currency("EUR", 1.0, timestamp), Currency("USD", 1.25, timestamp)),
                parseExchangeRates(feed(usd))
            )
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun rejectsIncompleteOrInconsistentSnapshots() {
        assertNull(parseExchangeRates(feed("")))
        assertNull(parseExchangeRates(feed(usd, "2026-02-30")))
        assertNull(parseExchangeRates(feed(usd + usd)))
        for (rate in listOf("0", "-1", "NaN", "Infinity", "invalid")) {
            assertNull(parseExchangeRates(feed(usd + """<Cube currency="GBP" rate="$rate"/>""")))
        }
    }

    @Test
    fun rejectsOversizedInputAndDoctypesBeforeParsing() {
        assertNull(parseExchangeRates(" ".repeat(256 * 1024) + feed(usd)))
        assertNull(parseExchangeRates("<!DOCTYPE Envelope>" + feed(usd)))
    }
}
