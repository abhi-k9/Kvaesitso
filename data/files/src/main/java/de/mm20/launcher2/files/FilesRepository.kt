package de.mm20.launcher2.files

import android.content.Context
import de.mm20.launcher2.files.providers.LocalFileProvider
import de.mm20.launcher2.files.providers.NextcloudFileProvider
import de.mm20.launcher2.files.providers.OwncloudFileProvider
import de.mm20.launcher2.files.providers.PluginFileProvider
import de.mm20.launcher2.nextcloud.NextcloudApiHelper
import de.mm20.launcher2.owncloud.OwncloudClient
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.plugin.PluginRepository
import de.mm20.launcher2.plugin.PluginType
import de.mm20.launcher2.plugin.queryProviders
import de.mm20.launcher2.plugin.selectedProviders
import de.mm20.launcher2.preferences.search.FileSearchSettings
import de.mm20.launcher2.search.File
import de.mm20.launcher2.search.SearchableRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Combines partial results from enabled file providers. The local provider needs storage
 * access. Each remote or plugin provider receives the per-query network setting.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class FileRepository(
    private val context: Context,
    private val plugins: PluginRepository,
    private val permissionsManager: PermissionsManager,
    private val settings: FileSearchSettings,
) : SearchableRepository<File> {

    private val nextcloudClient by lazy {
        NextcloudApiHelper(context)
    }
    private val owncloudClient by lazy {
        OwncloudClient(context)
    }

    override fun search(
        query: String,
        allowNetwork: Boolean,
    ): Flow<ImmutableList<File>> {
        if (query.isBlank()) {
            return flowOf(persistentListOf())
        }

        val selected = plugins.selectedProviders(
            PluginType.FileSearch, settings.enabledProviders, "local", "nextcloud", "owncloud"
        )
        return combine(
            selected,
            permissionsManager.hasPermission(PermissionGroup.ExternalStorage),
            settings.skipNoMediaFolders,
        ) { ids, permission, skipNoMedia ->
            ids.mapNotNull { id ->
                when (id) {
                    "local" -> if (permission) LocalFileProvider(context, permissionsManager, skipNoMedia) else null
                    "nextcloud" -> NextcloudFileProvider(nextcloudClient)
                    "owncloud" -> OwncloudFileProvider(owncloudClient)
                    else -> PluginFileProvider(context, id)
                }
            }
        }.flatMapLatest { providers ->
            providers.queryProviders { it.search(query, allowNetwork) }
        }.map { it.toPersistentList() }
    }
}
