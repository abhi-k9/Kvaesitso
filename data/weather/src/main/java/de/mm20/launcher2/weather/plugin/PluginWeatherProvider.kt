package de.mm20.launcher2.weather.plugin

import android.content.Context
import android.database.Cursor
import android.net.Uri
import de.mm20.launcher2.plugin.PluginApi
import de.mm20.launcher2.plugin.config.WeatherPluginConfig
import de.mm20.launcher2.plugin.contracts.WeatherPluginContract
import de.mm20.launcher2.plugin.contracts.WeatherPluginContract.ForecastColumns
import de.mm20.launcher2.plugin.contracts.WeatherPluginContract.LocationColumns
import de.mm20.launcher2.plugin.data.withColumns
import de.mm20.launcher2.preferences.weather.WeatherLocation
import de.mm20.launcher2.weather.Forecast
import de.mm20.launcher2.weather.WeatherProvider

internal class PluginWeatherProvider(
    private val context: Context,
    private val pluginAuthority: String,
) : WeatherProvider {
    private val plugin = PluginApi(pluginAuthority, context.contentResolver)

    override suspend fun getWeatherData(location: WeatherLocation): List<Forecast>? {
        val config = getPluginConfig()
        val uri = Uri.Builder()
            .scheme("content")
            .authority(pluginAuthority)
            .path(WeatherPluginContract.Paths.Forecasts).apply {
                if (config?.managedLocation == true || location is WeatherLocation.Managed) {
                    // no parameters
                } else if (location is WeatherLocation.LatLon) {
                    appendQueryParameter(
                        WeatherPluginContract.ForecastParams.Lat,
                        location.lat.toString()
                    )
                    appendQueryParameter(
                        WeatherPluginContract.ForecastParams.Lon,
                        location.lon.toString()
                    )
                    appendQueryParameter(WeatherPluginContract.ForecastParams.LocationName, location.name)
                } else if (location is WeatherLocation.Id) {
                    appendQueryParameter(
                        WeatherPluginContract.ForecastParams.Id,
                        location.locationId
                    )
                    appendQueryParameter(WeatherPluginContract.ForecastParams.LocationName, location.name)
                }
            }
            .appendQueryParameter(WeatherPluginContract.ForecastParams.Language, getLang())
            .build()

        return getWeatherData(uri)
    }

    override suspend fun getWeatherData(lat: Double, lon: Double): List<Forecast>? {
        val uri = Uri.Builder()
            .scheme("content")
            .authority(pluginAuthority)
            .path(WeatherPluginContract.Paths.Forecasts)
            .appendQueryParameter(WeatherPluginContract.ForecastParams.Lat, lat.toString())
            .appendQueryParameter(WeatherPluginContract.ForecastParams.Lon, lon.toString())
            .appendQueryParameter(WeatherPluginContract.ForecastParams.Language, getLang())
            .build()

        return getWeatherData(uri)
    }

    private suspend fun getWeatherData(uri: Uri): List<Forecast>? =
        plugin.query(uri) { forecastsFromCursor(this) }.getOrNull()

    private fun forecastsFromCursor(cursor: Cursor): List<Forecast> {
        val results = mutableListOf<Forecast>()

        cursor.withColumns(ForecastColumns) {

            while (cursor.moveToNext()) {
                results += Forecast(
                    timestamp = cursor[ForecastColumns.Timestamp] ?: continue,
                    temperature = cursor[ForecastColumns.Temperature] ?: continue,
                    updateTime = cursor[ForecastColumns.CreatedAt] ?: continue,
                    condition = cursor[ForecastColumns.Condition] ?: continue,
                    icon = getIcon(cursor[ForecastColumns.Icon]?.name ?: continue),
                    location = cursor[ForecastColumns.Location] ?: continue,
                    provider = cursor[ForecastColumns.Provider] ?: continue,
                    providerUrl = cursor[ForecastColumns.ProviderUrl] ?: "",
                    clouds = cursor[ForecastColumns.Clouds],
                    uvIndex = cursor[ForecastColumns.UvIndex],
                    humidity = cursor[ForecastColumns.Humidity]?.toDouble(),
                    precipitation = cursor[ForecastColumns.Precipitation],
                    precipProbability = cursor[ForecastColumns.RainProbability],
                    windSpeed = cursor[ForecastColumns.WindSpeed],
                    windDirection = cursor[ForecastColumns.WindDirection],
                    pressure = cursor[ForecastColumns.Pressure],
                    night = cursor[ForecastColumns.Night] ?: false,
                    minTemp = cursor[ForecastColumns.TemperatureMin],
                    maxTemp =  cursor[ForecastColumns.TemperatureMax],
                )
            }
        }
        return results
    }

    private fun getIcon(icon: String): Int {
        return when (icon) {
            "Clear" -> Forecast.CLEAR
            "Haze" -> Forecast.HAZE
            "Fog" -> Forecast.FOG
            "PartlyCloudy" -> Forecast.PARTLY_CLOUDY
            "Overcast" -> Forecast.OVERCAST
            "Rain" -> Forecast.RAIN
            "LightRain" -> Forecast.LIGHT_RAIN
            "HeavyRain" -> Forecast.HEAVY_RAIN
            "Sleet" -> Forecast.SLEET
            "Snow" -> Forecast.SNOW
            "Hail" -> Forecast.HAIL
            "Thunder" -> Forecast.THUNDER
            "Thunderstorm" -> Forecast.THUNDERSTORM
            "Wind" -> Forecast.WIND
            "ExtremeHeat" -> Forecast.EXTREME_HEAT
            "ExtremeCold" -> Forecast.EXTREME_COLD

            // Deprecated values
            "Cloudy" -> Forecast.OVERCAST
            "Storm" -> Forecast.WIND
            "HeavyThunderstorm" -> Forecast.THUNDER
            "HeavyThunderstormWithRain" -> Forecast.THUNDERSTORM
            "ThunderstormWithRain" -> Forecast.THUNDERSTORM
            "MostlyCloudy" -> Forecast.PARTLY_CLOUDY
            "BrokenClouds" -> Forecast.PARTLY_CLOUDY
            "Hot" -> Forecast.EXTREME_HEAT
            "Cold" -> Forecast.EXTREME_COLD
            "Showers" -> Forecast.RAIN
            "Drizzle" -> Forecast.LIGHT_RAIN
            else -> Forecast.UNKNOWN
        }
    }

    private fun getLang(): String {
        return (androidx.appcompat.app.AppCompatDelegate.getApplicationLocales()[0]
            ?: context.resources.configuration.locales[0]).language
    }

    override suspend fun findLocation(query: String): List<WeatherLocation> {
        val uri = Uri.Builder()
            .scheme("content")
            .authority(pluginAuthority)
            .path(WeatherPluginContract.Paths.Locations)
            .appendQueryParameter(WeatherPluginContract.LocationParams.Query, query)
            .appendQueryParameter(WeatherPluginContract.LocationParams.Language, getLang())
            .build()
        return plugin.query(uri) { locationsFromCursor(this) }.getOrDefault(emptyList())
    }

    private fun locationsFromCursor(cursor: Cursor): List<WeatherLocation> {
        val results = mutableListOf<WeatherLocation>()

        cursor.withColumns(LocationColumns) {
            while (cursor.moveToNext()) {
                val lat = cursor[LocationColumns.Lat]
                val lon = cursor[LocationColumns.Lon]
                val locationId = cursor[LocationColumns.Id]
                val name = cursor[LocationColumns.Name] ?: continue

                if (lat != null && lon != null) {
                    results += WeatherLocation.LatLon(lat = lat, lon = lon, name = name)
                } else if (locationId != null) {
                    results += WeatherLocation.Id(locationId = locationId, name = name)
                }
            }
        }
        return results
    }

    override suspend fun getUpdateInterval(): Long {
        return getPluginConfig()?.minUpdateInterval ?: super.getUpdateInterval()
    }

    private fun getPluginConfig(): WeatherPluginConfig? {
        return plugin.getWeatherPluginConfig()
    }
}
