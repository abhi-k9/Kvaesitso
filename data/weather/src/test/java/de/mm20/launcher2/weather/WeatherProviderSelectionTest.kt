package de.mm20.launcher2.weather

import de.mm20.launcher2.plugin.Plugin
import de.mm20.launcher2.plugin.PluginRepository
import de.mm20.launcher2.plugin.PluginType
import de.mm20.launcher2.weather.metno.MetNoProvider
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherProviderSelectionTest {
    @Test fun disablingPluginRemovesItFromRefreshAndLocationSearch() = runBlocking {
        val repository = mockk<PluginRepository>()
        val plugin = Plugin(true, "Weather", null, "test", "Provider", PluginType.Weather, "test.weather")
        every { repository.findMany(type = PluginType.Weather, enabled = true) } returns
            flowOf(listOf(plugin), emptyList(), emptyList(), listOf(plugin))

        val available = repository.enabledWeatherIds().toList()
        assertEquals(listOf(true, false, true), available.map { plugin.authority in it })
        assertTrue(available.all { MetNoProvider.Id in it })
    }
}
