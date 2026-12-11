package de.mm20.launcher2.weather

import de.mm20.launcher2.preferences.weather.WeatherLocation
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.parameter.parametersOf

/**
 * A provider supplies forecasts in time order. The worker keeps the first seven days and uses
 * the provider’s minimum update interval in milliseconds to schedule the next fetch. A null
 * forecast asks the worker to retry.
 */
interface WeatherProvider {

    suspend fun getUpdateInterval(): Long {
        return 1000 * 60 * 60L
    }

    suspend fun getWeatherData(location: WeatherLocation): List<Forecast>?
    suspend fun getWeatherData(lat: Double, lon: Double): List<Forecast>?
    suspend fun findLocation(query: String): List<WeatherLocation>

    companion object: KoinComponent {
        internal fun getInstance(providerId: String): WeatherProvider {
            return get { parametersOf(providerId) }
        }
    }
}