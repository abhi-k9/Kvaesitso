package de.mm20.launcher2.preferences.weather

import de.mm20.launcher2.preferences.LatLon
import de.mm20.launcher2.preferences.LauncherDataStore
import de.mm20.launcher2.preferences.LauncherSettingsData
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherSettingsTest {
    private val saved = MutableStateFlow(LauncherSettingsData(weatherLastUpdate = 100L))
    private val store = mockk<LauncherDataStore> {
        every { data } returns saved
        coEvery { updateAndAwait(any()) } answers {
            saved.value = firstArg<(LauncherSettingsData) -> LauncherSettingsData>()(saved.value)
        }
    }
    private val settings = WeatherSettings(store)

    @Test
    fun aFixAcquiredByTheWorkerStillMatchesItsRequest() = runBlocking {
        val request = settings.first()
        saved.value = saved.value.copy(weatherLastLocation = LatLon(52.0, 13.0))
        settings.markUpdated(request, 200L)
        assertEquals(200L, settings.lastUpdate.first())
    }

    @Test
    fun changingProviderDuringAFetchLeavesTheNewProviderDue() = runBlocking {
        val request = settings.first()
        saved.value = saved.value.copy(weatherProvider = "brightsky", weatherLastUpdate = 0L)
        settings.markUpdated(request, 200L)
        assertEquals(0L, settings.lastUpdate.first())
    }

    @Test
    fun clearingForecastsInvalidatesAnEarlierRequestForTheSameLocation() = runBlocking {
        val request = settings.first()
        settings.clearLastUpdate()
        settings.markUpdated(request, 200L)
        assertEquals(0L, settings.lastUpdate.first())
    }
}
