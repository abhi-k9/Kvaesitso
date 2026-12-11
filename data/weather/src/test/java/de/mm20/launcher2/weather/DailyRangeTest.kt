package de.mm20.launcher2.weather

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneOffset

class DailyRangeTest {
    @Test
    fun partialDayKeepsProviderRangeAndOtherDaysUseHourlyFallback() {
        val hour = Forecast(1000, 290.0, 280.0, 300.0, icon = 0, condition = "", location = "", provider = "", updateTime = 1)
        val next = hour.copy(timestamp = 86400000, minTemp = null, maxTemp = null)
        val days = groupForecastsPerDay(listOf(hour, next), ZoneOffset.UTC)
        assertEquals(listOf(280.0, 290.0), days.map { it.minTemp })
        assertEquals(listOf(300.0, 290.0), days.map { it.maxTemp })
        assertEquals(hour, days.first().hourlyForecasts.single())
    }
}
