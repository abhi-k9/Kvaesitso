package de.mm20.launcher2.weather

import android.Manifest
import android.content.Context
import android.location.LocationManager
import android.os.SystemClock
import android.util.Log
import androidx.core.content.getSystemService
import androidx.core.location.LocationManagerCompat
import androidx.work.*
import de.mm20.launcher2.database.AppDatabase
import de.mm20.launcher2.devicepose.DevicePoseProvider
import de.mm20.launcher2.ktx.checkPermission
import de.mm20.launcher2.ktx.or
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.plugin.PluginApi
import de.mm20.launcher2.plugin.PluginRepository
import de.mm20.launcher2.plugin.PluginType
import de.mm20.launcher2.preferences.LatLon
import de.mm20.launcher2.preferences.weather.WeatherLocation
import de.mm20.launcher2.preferences.weather.WeatherSettings
import de.mm20.launcher2.preferences.weather.WeatherSettingsData
import de.mm20.launcher2.weather.breezy.BreezyWeatherProvider
import de.mm20.launcher2.weather.brightsky.BrightSkyProvider
import de.mm20.launcher2.weather.metno.MetNoProvider
import de.mm20.launcher2.weather.openweathermap.OpenWeatherMapProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.Duration
import java.util.*
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds

/** Supplies widgets and settings with the forecasts cached in Room while WorkManager refreshes them. */
interface WeatherRepository {
    fun getActiveProvider(): Flow<WeatherProviderInfo?>
    fun getProviders(): Flow<List<WeatherProviderInfo>>
    fun searchLocations(query: String): Flow<List<WeatherLocation>>

    fun getForecasts(limit: Int? = null): Flow<List<Forecast>>
    fun getDailyForecasts(): Flow<List<DailyForecast>>

    fun deleteForecasts()
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class WeatherRepositoryImpl(
    private val context: Context,
    private val database: AppDatabase,
    private val settings: WeatherSettings,
    private val pluginRepository: PluginRepository
) : WeatherRepository, KoinComponent {

    private val scope = CoroutineScope(Job() + Dispatchers.Default)

    private val permissionsManager: PermissionsManager by inject()

    private val hasLocationPermission = permissionsManager.hasPermission(PermissionGroup.Location)

    override fun getForecasts(limit: Int?): Flow<List<Forecast>> {
        return database.weatherDao().getForecasts(limit ?: 99999)
            .map { it.map { Forecast(it) } }
    }

    override fun getDailyForecasts(): Flow<List<DailyForecast>> {
        return database.weatherDao().getForecasts()
            .map { it.map { Forecast(it) } }
            .map {
                groupForecastsPerDay(it)
            }
    }

    private val activeSettings = combine(settings, pluginRepository.enabledWeatherIds()) { current, ids ->
        current.takeIf { it.provider in ids }
    }.distinctUntilChanged()

    override fun searchLocations(query: String): Flow<List<WeatherLocation>> {
        return activeSettings.map { it?.provider }.distinctUntilChanged().mapLatest { provider ->
            if (provider == null) emptyList() else WeatherProvider.getInstance(provider).findLocation(query)
        }
    }

    init {
        scope.launch {
            // A provider change can also reset lastUpdate. Consume both in the same snapshot
            // so they cannot start two workers that immediately cancel one another.
            val work = WorkManager.getInstance(context)
            var previous: WeatherSettingsData? = null
            var hadPermission = false
            combine(activeSettings, hasLocationPermission) { current, granted -> current to granted }
                .collect { (current, granted) ->
                    val old = previous
                    val gainedLocation = granted && !hadPermission
                    previous = current
                    hadPermission = granted
                    if (current == null) {
                        work.cancelUniqueWork("weather_update")
                        work.cancelUniqueWork("weather")
                        return@collect
                    }
                    val changed = old?.withoutUpdateState() != current.withoutUpdateState()
                    if (old?.provider != current.provider) {
                        val provider = WeatherProvider.getInstance(current.provider)
                        val interval = Duration.ofMillis(provider.getUpdateInterval())
                        work.enqueueUniquePeriodicWork(
                            "weather", ExistingPeriodicWorkPolicy.UPDATE,
                            PeriodicWorkRequestBuilder<WeatherUpdateWorker>(interval).build()
                        )
                    }
                    val reset = current.lastUpdate == 0L && old?.lastUpdate != 0L
                    if (changed || reset || (current.autoLocation && gainedLocation)) requestUpdate()
                }
        }
    }

    private fun requestUpdate() {
        val weatherRequest = OneTimeWorkRequestBuilder<WeatherUpdateWorker>()
            .addTag("weather")
            .build()
        // Unique, so requests made close together (e.g. permission and settings at startup) don't run
        // in parallel. REPLACE, so an update started with old settings is restarted with the new ones.
        WorkManager.getInstance(context).enqueueUniqueWork(
            "weather_update",
            ExistingWorkPolicy.REPLACE, weatherRequest
        )
    }

    override fun deleteForecasts() {
        scope.launch(Dispatchers.IO) {
            // Serialize clearing with a fetch so its completion cannot mark deleted data fresh.
            weatherUpdateLock.withLock {
                database.weatherDao().deleteAll()
                val alreadyStale = activeSettings.first()?.lastUpdate == 0L
                settings.clearLastUpdate()
                if (alreadyStale) requestUpdate() // No timestamp change to observe.
            }
        }
    }

    override fun getActiveProvider(): Flow<WeatherProviderInfo?> {
        return settings.providerId.flatMapLatest { id ->
            getProviders().map {
                it.find { it.id == id }
            }
        }
    }

    override fun getProviders(): Flow<List<WeatherProviderInfo>> {
        val providers = mutableListOf<WeatherProviderInfo>()
        providers.add(
            WeatherProviderInfo(
                BrightSkyProvider.Id,
                context.getString(R.string.provider_brightsky)
            )
        )
        if (OpenWeatherMapProvider.isAvailable(context)) {
            providers.add(
                WeatherProviderInfo(
                    OpenWeatherMapProvider.Id,
                    context.getString(R.string.provider_openweathermap)
                )
            )
        }
        if (MetNoProvider.isAvailable(context)) {
            providers.add(
                WeatherProviderInfo(
                    MetNoProvider.Id,
                    context.getString(R.string.provider_metno)
                )
            )
        }
        if (BreezyWeatherProvider.isAvailable(context)) {
            providers.add(
                WeatherProviderInfo(
                    BreezyWeatherProvider.Id,
                    context.getString(R.string.provider_breezy),
                    managedLocation = true
                )
            )
        }
        val pluginProviders = pluginRepository.findMany(type = PluginType.Weather, enabled = true)
        return pluginProviders.map {
            providers + it.mapNotNull {
                val config = PluginApi(it.authority, context.contentResolver).getWeatherPluginConfig() ?: return@mapNotNull null
                WeatherProviderInfo(it.authority, it.label, config.managedLocation)
            }
        }
    }
}

// WorkManager can wake a fresh process before a settings screen or widget has been opened.
internal fun PluginRepository.enabledWeatherIds(): Flow<Set<String>> =
    findMany(type = PluginType.Weather, enabled = true).map { plugins ->
        plugins.mapTo(mutableSetOf(
            BrightSkyProvider.Id, OpenWeatherMapProvider.Id, MetNoProvider.Id, BreezyWeatherProvider.Id
        )) { it.authority }
    }.distinctUntilChanged()

// The settings that decide what weather is fetched, without the values the update worker writes.
private fun WeatherSettingsData.withoutUpdateState() = copy(lastLocation = null, lastUpdate = 0L)

// WorkManager schedules periodic and immediate requests under different names. Hold this lock
// from the freshness check until the timestamp is committed so the next worker can reuse it.
private val weatherUpdateLock = Mutex()

class WeatherUpdateWorker(
    val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params), KoinComponent {

    private val appDatabase: AppDatabase by inject()
    private val settings: WeatherSettings by inject()
    private val locationProvider: DevicePoseProvider by inject()
    private val plugins: PluginRepository by inject()

    override suspend fun doWork(): Result = weatherUpdateLock.withLock { update() }

    private suspend fun stillSelected(request: WeatherSettingsData): Boolean {
        val current = settings.first()
        return current.withoutUpdateState() == request.withoutUpdateState() &&
            current.lastUpdate == request.lastUpdate && request.provider in plugins.enabledWeatherIds().first()
    }

    private suspend fun update(): Result {
        Log.d("WeatherUpdateWorker", "Requesting weather data")
        val settingsData = settings.first()
        if (settingsData.provider !in plugins.enabledWeatherIds().first()) return Result.success()
        val provider = WeatherProvider.getInstance(settingsData.provider)

        val updateInterval = provider.getUpdateInterval()
        val lastUpdate = settingsData.lastUpdate

        val now = System.currentTimeMillis()
        // A lastUpdate in the future means the clock was set back since: treat the data as stale,
        // otherwise updates would stop until the clock catches up.
        if (lastUpdate in 1..now && now - lastUpdate < updateInterval) {
            Log.d("WeatherUpdateWorker", "No weather update required")
            return Result.success()
        }

        val weatherData = if (settingsData.autoLocation) {
            val latLon = getLastKnownLocation() ?: settingsData.lastLocation
            if (latLon == null) {
                Log.e("WeatherUpdateWorker", "Could not get location")
                return Result.failure()
            }
            // A location fix may have taken minutes. Check authorization again before sharing it.
            if (!stillSelected(settingsData)) return Result.success()
            settings.setLastLocation(latLon)
            provider.getWeatherData(latLon.lat, latLon.lon)
        } else {
            val location = settings.location.first()
            if (location == null) {
                Log.e("WeatherUpdateWorker", "Location not set")
                return Result.failure()
            }
            if (!stillSelected(settingsData)) return Result.success()
            provider.getWeatherData(location)
        }

        return if (weatherData == null) {
            Log.w("WeatherUpdateWorker", "Weather update failed")
            Result.retry()
        } else {
            // Settings can change during the network request. Leave the cache alone when the
            // replacement worker is already waiting to fetch for the new settings.
            if (!stillSelected(settingsData)) {
                Log.i("WeatherUpdateWorker", "Weather settings changed during the update, discarding the result")
                return Result.success()
            }
            Log.i("WeatherUpdateWorker", "Weather update succeeded")
            val in7Days = System.currentTimeMillis() + Duration.ofDays(7).toMillis()
            appDatabase.weatherDao()
                .replaceAll(weatherData.takeWhile { it.timestamp < in7Days }.map { it.toDatabaseEntity() })
            settings.markUpdated(settingsData, System.currentTimeMillis())
            Result.success()
        }
    }

    // Leave time for the network request within the WorkManager execution window.
    private suspend fun getLastKnownLocation(): LatLon? {
        // With location turned off or without location permission (e.g. an update that started
        // before the permission was granted) no location will arrive, so don't wait for one.
        val locationManager = context.getSystemService<LocationManager>()
        val hasLocationPermission =
            context.checkPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ||
                    context.checkPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        if (!hasLocationPermission ||
            locationManager == null || !LocationManagerCompat.isLocationEnabled(locationManager)
        ) {
            return locationProvider.lastCachedLocation?.let { LatLon(it.latitude, it.longitude) }
        }
        // A recent cached location is good enough for weather: only wait briefly for a better one,
        // so GPS isn't kept searching (e.g. indoors) when we already know roughly where we are.
        val cached = locationProvider.lastCachedLocation
        val cacheIsRecent = cached != null &&
                (SystemClock.elapsedRealtimeNanos() - cached.elapsedRealtimeNanos).nanoseconds < 30.minutes
        val location = withTimeoutOrNull(if (cacheIsRecent) 10.seconds else 2.minutes) {
            locationProvider.getLocation(skipCache = true).firstOrNull()
        }.or { locationProvider.lastCachedLocation }
        return location?.let { LatLon(it.latitude, it.longitude) }
    }
}
