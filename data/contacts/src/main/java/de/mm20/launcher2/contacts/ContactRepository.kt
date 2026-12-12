package de.mm20.launcher2.contacts

import android.content.Context
import de.mm20.launcher2.contacts.providers.AndroidContactProvider
import de.mm20.launcher2.contacts.providers.PluginContactProvider
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.plugin.PluginRepository
import de.mm20.launcher2.plugin.PluginType
import de.mm20.launcher2.plugin.queryProviders
import de.mm20.launcher2.plugin.selectedProviders
import de.mm20.launcher2.preferences.search.ContactSearchSettings
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.SearchableRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

@OptIn(ExperimentalCoroutinesApi::class)
internal class ContactRepository(
    private val context: Context,
    private val plugins: PluginRepository,
    private val permissionsManager: PermissionsManager,
    private val settings: ContactSearchSettings,
) : SearchableRepository<Contact> {

    override fun search(query: String, allowNetwork: Boolean): Flow<List<Contact>> {
        if (query.length < 2) return flowOf(emptyList())
        return permissionsManager.hasPermission(PermissionGroup.Contacts)
            .combine(plugins.selectedProviders(PluginType.ContactSearch, settings.enabledProviders, "local")) { permission, ids ->
                ids.mapNotNull { id ->
                    if (id == "local") {
                        if (permission) AndroidContactProvider(context) else null
                    } else PluginContactProvider(context, id)
                }
            }.flatMapLatest { providers ->
                providers.queryProviders { it.search(query, allowNetwork) }
            }
    }
}
