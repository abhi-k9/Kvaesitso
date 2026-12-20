package de.mm20.launcher2.weather.breezy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import de.mm20.launcher2.ktx.readTextOrNull
import de.mm20.launcher2.preferences.weather.WeatherSettings
import de.mm20.launcher2.serialization.Json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.IOException
import java.util.zip.GZIPInputStream

class BreezyWeatherReceiver : BroadcastReceiver(), KoinComponent {
    private val settings: WeatherSettings by inject()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "nodomain.freeyourgadget.gadgetbridge.ACTION_GENERIC_WEATHER") return

        // BroadcastReceiver instances are short lived. Hold the Android delivery until the
        // database transaction completes, and serialize updates across receiver instances.
        val delivery = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(8_000) {
                    updates.withLock {
                        if (settings.providerId.first() != BreezyWeatherProvider.Id) return@withLock
                        val data = decodeWeather(
                            intent.getByteArrayExtra("WeatherGz"),
                            intent.getStringExtra("WeatherJson"),
                        ) ?: return@withLock
                        if (settings.providerId.first() == BreezyWeatherProvider.Id) {
                            BreezyWeatherProvider(context.applicationContext).pushWeatherData(data)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // An exported receiver can be sent arbitrary extras, including broken parcels.
                Log.w("BreezyWeatherReceiver", "Could not process weather broadcast")
            } finally {
                delivery.finish()
            }
        }
    }

    private companion object {
        val updates = Mutex()
    }
}

private const val MaxWeatherDataLength = 5_000_000

/** Gadgetbridge sends either a gzipped list of locations or a single plain JSON object. */
internal fun decodeWeather(compressed: ByteArray?, plain: String?): BreezyWeatherData? {
    val data = try {
        if (compressed != null) {
            val json = GZIPInputStream(compressed.inputStream()).bufferedReader().use {
                it.readTextOrNull(MaxWeatherDataLength)
            } ?: return null
            Json.Lenient.decodeFromString<List<BreezyWeatherData>>(json).firstOrNull()
        } else {
            if (plain == null || plain.length > MaxWeatherDataLength) return null
            Json.Lenient.decodeFromString<BreezyWeatherData>(plain)
        }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        // Serialization errors can contain the sender's payload. Keep them out of crash reports.
        null
    } ?: return null

    // Cap both dimensions before matching hourly observations to daily sunrise/sunset times.
    return data.takeIf {
        it.timestamp != null && it.timestamp in 1..Long.MAX_VALUE / 1000 &&
            !it.location.isNullOrBlank() && it.location.length <= 1024 &&
            it.hourly.orEmpty().size in 1..1000 && it.forecasts.orEmpty().size <= 100
    }
}
