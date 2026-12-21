package de.mm20.launcher2.weather

import android.content.Context
import de.mm20.launcher2.location.CoordinateQuery
import de.mm20.launcher2.location.displayLocality
import de.mm20.launcher2.location.findPlaces
import de.mm20.launcher2.location.formatCoordinates
import de.mm20.launcher2.location.lookupLocality
import de.mm20.launcher2.preferences.weather.WeatherLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal abstract class GeocoderWeatherProvider(
    private val context: Context,
): WeatherProvider {
    override suspend fun findLocation(query: String): List<WeatherLocation> {
        val coordinates = CoordinateQuery.parse(query)
        if (coordinates != null) {
            if (!coordinates.isValid) return emptyList()
            val (lat, lon, label) = coordinates
            return listOf(WeatherLocation.LatLon(label ?: getLocationName(lat, lon), lat, lon))
        }
        return findPlaces(context, query).map {
            val name = it.displayLocality().ifBlank { formatCoordinates(it.latitude, it.longitude) }
            WeatherLocation.LatLon(name, it.latitude, it.longitude)
        }
    }

    internal suspend fun getLocationName(lat: Double, lon: Double): String {
        return withContext(Dispatchers.IO) {
            lookupLocality(context, lat, lon) ?: formatCoordinates(lat, lon)
        }
    }
}
