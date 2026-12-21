package de.mm20.launcher2.sdk.permissions

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

class PluginPermissionManager(
    context: Context,
) {
    private val dataStore = context.applicationContext.permissionsDataStore

    fun hasPermission(pluginPackage: String): Flow<Boolean> {
        return dataStore.data.map { it.granted.contains(pluginPackage) }
    }

    internal suspend fun setPermission(pluginPackage: String, granted: Boolean) {
        dataStore.updateData { permissions ->
            val packages = permissions.granted
            permissions.copy(granted = if (granted) packages + pluginPackage else packages - pluginPackage)
        }
    }

    fun grantPermission(pluginPackage: String) {
        runBlocking { setPermission(pluginPackage, true) }
    }

    fun revokePermission(pluginPackage: String) {
        runBlocking { setPermission(pluginPackage, false) }
    }
}
