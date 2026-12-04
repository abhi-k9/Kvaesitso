package de.mm20.launcher2.contacts

import android.content.Context
import de.mm20.launcher2.contacts.providers.AndroidContactProvider
import de.mm20.launcher2.contacts.providers.PluginContactProvider
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.preferences.search.ContactSearchSettings
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.SearchableRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

internal class ContactRepository(
    private val context: Context,
    private val permissionsManager: PermissionsManager,
    private val settings: ContactSearchSettings,
) : SearchableRepository<Contact> {

    override fun search(query: String, allowNetwork: Boolean): Flow<List<Contact>> {
        if (query.length < 2) return flowOf(emptyList())
        return permissionsManager.hasPermission(PermissionGroup.Contacts)
            .combine(settings.enabledProviders) { permission, ids ->
                ids.mapNotNull { id ->
                    if (id == "local") {
                        if (permission) AndroidContactProvider(context) else null
                    } else PluginContactProvider(context, id)
                }
            }.flatMapLatest { providers ->
                if (providers.isEmpty()) return@flatMapLatest flowOf(emptyList())
                val searches = providers.map { provider ->
                    flow {
                        emit(emptyList())
                        val contacts = try {
                            provider.search(query, allowNetwork)
                        } catch (_: SecurityException) {
                            // Permission can be revoked between the settings emission and the query.
                            emptyList()
                        }
                        emit(contacts)
                    }
                }
                combine(searches) { it.toList().flatten() }
            }
    }
}
