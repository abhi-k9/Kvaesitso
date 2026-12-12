package de.mm20.launcher2.locations

import android.content.Context
import de.mm20.launcher2.devicepose.DevicePoseProvider
import de.mm20.launcher2.locations.providers.PluginLocationProvider
import de.mm20.launcher2.locations.providers.openstreetmaps.OsmLocationProvider
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.plugin.PluginRepository
import de.mm20.launcher2.plugin.PluginType
import de.mm20.launcher2.plugin.queryProviders
import de.mm20.launcher2.plugin.selectedProviders
import de.mm20.launcher2.preferences.search.LocationSearchSettings
import de.mm20.launcher2.search.Location
import de.mm20.launcher2.search.SearchableRepository
import kotlin.time.Duration.Companion.seconds
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.timeout

/**
 * Runs enabled place providers around the device location. A better fix can change both the
 * search area and the distances returned for the same text.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
internal class LocationsRepository(
    private val context: Context,
    private val plugins: PluginRepository,
    private val settings: LocationSearchSettings,
    private val poseProvider: DevicePoseProvider,
    private val permissionsManager: PermissionsManager,
    private val osmLocationProvider: OsmLocationProvider,
) : SearchableRepository<Location> {

    override fun search(
        query: String,
        allowNetwork: Boolean
    ): Flow<ImmutableList<Location>> {
        if (query.isBlank() || query.length <= 1) {
            return flowOf(persistentListOf())
        }
        val selected = plugins.selectedProviders(
            PluginType.LocationSearch, settings.enabledProviders, "openstreetmaps"
        )
        return combine(
            permissionsManager.hasPermission(PermissionGroup.Location),
            settings.data.distinctUntilChanged(),
            selected,
        ) { permission, config, ids ->
            config.copy(providers = if (permission) ids.intersect(config.providers) else emptySet())
        }.distinctUntilChanged().flatMapLatest { config ->
            if (config.providers.isEmpty()) return@flatMapLatest flowOf(emptyList<Location>())
            val providers = config.providers.map { id ->
                if (id == "openstreetmaps") osmLocationProvider else PluginLocationProvider(context, id)
            }
            // Replace the previous request when a better fix arrives. A stale fix can put
            // nearby results in the wrong order, or even search the wrong neighborhood.
            poseProvider.getLocation(minTimeMs = 2000, minDistanceM = 50.0f)
                .take(3)
                .timeout(30.seconds)
                .catch { if (it !is TimeoutCancellationException) throw it }
                .flatMapLatest { location ->
                    providers.queryProviders {
                        it.search(query, location, allowNetwork, config.searchRadius, config.hideUncategorized)
                    }
                }
                .onStart { emit(emptyList()) } // Clear results while waiting for the next fix.
        }.map { it.toPersistentList() }
    }
}
