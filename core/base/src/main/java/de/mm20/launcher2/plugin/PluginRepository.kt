package de.mm20.launcher2.plugin

import kotlinx.coroutines.flow.Flow

interface PluginRepository {
    fun findMany(
        type: PluginType? = null,
        enabled: Boolean? = null,
        packageName: String? = null,
    ): Flow<List<Plugin>>
    fun get(authority: String): Flow<Plugin?>

    suspend fun reconcile(discovered: List<Plugin>, unavailableOwners: Map<String, String>)
    suspend fun setPackageEnabled(packageName: String, enabled: Boolean)
}
