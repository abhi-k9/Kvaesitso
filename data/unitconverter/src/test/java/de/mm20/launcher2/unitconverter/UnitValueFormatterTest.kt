package de.mm20.launcher2.unitconverter

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class UnitValueFormatterTest {
    @Test fun formatterFollowsTheLauncherLocaleAndKeepsZeroInDecimalNotation() {
        val formatter = UnitValueFormatter(Locale.GERMANY)
        assertEquals("0", formatter.format(0.0))
        assertEquals("0,001", formatter.format(0.001))
        assertEquals("1,2E-4", formatter.format(0.00012))
        assertEquals("-2,5", formatter.format(-2.5))
        assertEquals("1E6", formatter.format(1000000.0))
    }
}
