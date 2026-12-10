package de.mm20.launcher2.devicepose

import android.Manifest
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.util.Log
import androidx.core.content.getSystemService
import androidx.core.location.LocationListenerCompat
import de.mm20.launcher2.ktx.PI
import de.mm20.launcher2.ktx.checkPermission
import de.mm20.launcher2.ktx.declination
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import de.mm20.launcher2.ktx.isBetterThan
import kotlinx.coroutines.flow.combine
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

class DevicePoseProvider internal constructor(
    private val context: Context
) {
    private val lastLocationLock = ReentrantReadWriteLock()
    var lastCachedLocation: Location? = null
        get() { return lastLocationLock.read { field } }
        private set(value) {
            if (value == null) return
            lastLocationLock.write {
                if (value.isBetterThan(field)) {
                    field = value
                }
            }
        }

    /**
     * Emits progressively better fixes for this collector. With [skipCache], the first emission
     * must improve on the in-memory fix. Android's per-provider last known fixes still qualify.
     * A caller waiting for a single improvement should set its own deadline.
     */
    fun getLocation(minTimeMs: Long = 1000, minDistanceM: Float = 1f, skipCache: Boolean = false) = channelFlow {
        // Each collector compares against the last fix it received.
        var localLastLocation = lastCachedLocation

        fun updateLocation(update: Location) {
            if (!update.isBetterThan(localLastLocation)) return
            localLastLocation = update
            // first() can cancel this collector as soon as we send. Publish the fix to the
            // shared cache first so the next collector can reuse it.
            lastCachedLocation = update
            trySend(update)
        }

        val locationCallback = LocationListenerCompat {
            updateLocation(it)
        }

        if (!skipCache && localLastLocation != null) {
            trySend(localLastLocation)
        }

        val locationManager = context.getSystemService<LocationManager>()
        if (locationManager != null) {
            val hasFineAccess =
                context.checkPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            val hasCoarseAccess =
                context.checkPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
            val availableProviders = runCatching { locationManager.allProviders }.getOrNull()

            // Android 12+ lets apps with approximate location only use GPS too (it coarsens the
            // locations). Without it, they get no location when the network provider is missing, off,
            // or can't find a position. (The fused provider doesn't help: for these apps it only
            // uses network.)
            val useGps = hasFineAccess ||
                    (hasCoarseAccess && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)

            // Fused or passive may hold the only fix indoors. A missing or inaccessible provider
            // must leave the other candidates available. Compare timestamps as well as accuracy.
            val providers = buildList {
                if (useGps) add(LocationManager.GPS_PROVIDER)
                if (hasCoarseAccess) add(LocationManager.NETWORK_PROVIDER)
                if ((hasFineAccess || hasCoarseAccess) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(LocationManager.FUSED_PROVIDER)
                }
                if (hasFineAccess) add(LocationManager.PASSIVE_PROVIDER)
            }
            val previousLocation = providers
                .filter { availableProviders == null || it in availableProviders }
                .mapNotNull { provider ->
                    runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
                }
                .reduceOrNull { best, fix -> if (fix.isBetterThan(best)) fix else best }

            if (previousLocation != null) {
                updateLocation(previousLocation)
            }

            // A worker can collect from a thread without a Looper. Deliver callbacks on the
            // main looper and let each supported provider register independently.
            fun register(provider: String) {
                if (availableProviders != null && provider !in availableProviders) return
                locationManager.runCatching {
                    requestLocationUpdates(
                        provider,
                        minTimeMs,
                        minDistanceM,
                        locationCallback,
                        Looper.getMainLooper()
                    )
                }.onFailure {
                    Log.e("DevicePoseProvider", "Failed to register $provider location listener", it)
                }
            }

            if (useGps) register(LocationManager.GPS_PROVIDER)
            if (hasCoarseAccess) register(LocationManager.NETWORK_PROVIDER)
        }

        awaitClose {
            locationManager?.removeUpdates(locationCallback)
        }
    }

    fun getAzimuthDegrees(samplingPeriodUs: Int = SensorManager.SENSOR_DELAY_UI): Flow<Float> =
        callbackFlow {
            val azimuthCallback = object : SensorEventListener {
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
                override fun onSensorChanged(event: SensorEvent?) {
                    if (event?.sensor?.type != Sensor.TYPE_ROTATION_VECTOR)
                        return

                    val rotationMatrix = FloatArray(9)
                    val orientationAngles = FloatArray(3)

                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    SensorManager.getOrientation(rotationMatrix, orientationAngles)

                    trySend(orientationAngles[0] * 180f / Float.PI + (lastCachedLocation?.declination ?: 0f))
                }
            }

            context
                .getSystemService<SensorManager>()
                ?.runCatching {
                    this@runCatching.registerListener(
                        azimuthCallback,
                        this@runCatching.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                            ?: return@runCatching,
                        samplingPeriodUs
                    )
                }?.onFailure {
                    Log.e("DevicePoseProvider", "Failed to register ROTATION_VECTOR listener", it)
                }

            awaitClose {
                context.getSystemService<SensorManager>()?.unregisterListener(azimuthCallback)
            }
        }

    fun getHeadingToDegrees(
        headingEastwardDegrees: Float,
        samplingPeriodUs: Int = SensorManager.SENSOR_DELAY_UI
    ): Flow<Float> = combine(
        getAzimuthDegrees(samplingPeriodUs),
        callbackFlow {
            val upsideDownCallback = object : SensorEventListener {
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
                override fun onSensorChanged(event: SensorEvent?) {
                    if (event?.sensor?.type != Sensor.TYPE_GRAVITY)
                        return

                    val (_, _, z) = event.values
                    trySend(z < 0f)
                }
            }
            context
                .getSystemService<SensorManager>()
                ?.runCatching {
                    this@runCatching.registerListener(
                        upsideDownCallback,
                        this@runCatching.getDefaultSensor(Sensor.TYPE_GRAVITY)
                            ?: return@runCatching,
                        samplingPeriodUs
                    )
                }?.onFailure {
                    Log.e("SearchableItemVM", "Failed to register GRAVITY listener", it)
                }

            awaitClose {
                context.getSystemService<SensorManager>()?.unregisterListener(upsideDownCallback)
            }
        }) { azimuthDegrees, isUpsideDown ->

        if (isUpsideDown) {
            azimuthDegrees - headingEastwardDegrees
        } else {
            headingEastwardDegrees - azimuthDegrees
        }
    }
}
