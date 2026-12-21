package de.mm20.launcher2.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/** Coordinate input may have an optional private label. Never send that label to a geocoder. */
data class CoordinateQuery(val latitude: Double, val longitude: Double, val label: String?) {
    val isValid: Boolean get() = latitude in -90.0..90.0 && longitude in -180.0..180.0

    companion object {
        private val whitespace = Regex("""\s+""")

        fun parse(query: String): CoordinateQuery? {
            val parts = query.trim().split(whitespace, limit = 3)
            return CoordinateQuery(
                parts[0].toDoubleOrNull() ?: return null,
                parts.getOrNull(1)?.toDoubleOrNull() ?: return null,
                parts.getOrNull(2),
            )
        }
    }
}

fun formatCoordinates(latitude: Double, longitude: Double): String {
    fun component(value: Double, positive: Char, negative: Char): String {
        val minutes = (value.absoluteValue * 60).roundToInt()
        return "${minutes / 60}°${minutes % 60}'${if (value >= 0) positive else negative}"
    }
    return "${component(latitude, 'N', 'S')} ${component(longitude, 'E', 'W')}"
}

fun Address.displayLocality(): String =
    listOfNotNull(locality, countryCode).filter(String::isNotBlank).joinToString(", ")

// Framework geocoders can be absent, return incomplete addresses or fail between calls.
private inline fun geocode(context: Context, lookup: Geocoder.() -> List<Address>?): List<Address> {
    return try {
        if (Geocoder.isPresent()) Geocoder(context).lookup().orEmpty() else emptyList()
    } catch (e: CancellationException) {
        throw e
    } catch (_: IOException) {
        emptyList()
    } catch (_: RuntimeException) {
        emptyList()
    }
}

suspend fun findPlaces(context: Context, query: String): List<Address> = withContext(Dispatchers.IO) {
    geocode(context) { getFromLocationName(query, 10) }.filter {
        it.hasLatitude() && it.hasLongitude() &&
            it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0
    }
}

/** Blocking reverse lookup for callers already running on an I/O dispatcher. */
fun lookupLocality(context: Context, latitude: Double, longitude: Double): String? =
    geocode(context) { getFromLocation(latitude, longitude, 1) }
        .firstOrNull()?.displayLocality()?.takeIf(String::isNotBlank)
