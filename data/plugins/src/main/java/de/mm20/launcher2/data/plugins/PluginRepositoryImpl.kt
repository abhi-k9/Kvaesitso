package de.mm20.launcher2.data.plugins

import de.mm20.launcher2.database.daos.PluginDao
import de.mm20.launcher2.plugin.Plugin
import de.mm20.launcher2.plugin.PluginRepository
import de.mm20.launcher2.plugin.PluginType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Persists the plugin inventory discovered by PluginScanner. Launcher features query enabled
 * providers by type and use their content authority to contact the installed APK.
 */
internal class PluginRepositoryImpl(
    private val dao: PluginDao,
) : PluginRepository {

    override fun findMany(
        type: PluginType?,
        enabled: Boolean?,
        packageName: String?
    ): Flow<List<Plugin>> {
        return dao.findMany(
            type = type?.name,
            enabled = enabled,
            packageName = packageName,
        ).map {
            it.mapNotNull { Plugin(it) }
        }
    }

    override fun get(authority: String): Flow<Plugin?> {
        return dao.get(authority).map { it?.let { Plugin(it) } }
    }

    override suspend fun reconcile(discovered: List<Plugin>, unavailableOwners: Map<String, String>) {
        dao.reconcile(discovered.map { PluginEntity(it) }, unavailableOwners)
    }

    override suspend fun setPackageEnabled(packageName: String, enabled: Boolean) {
        dao.setPackageEnabled(packageName, enabled)
    }
}
