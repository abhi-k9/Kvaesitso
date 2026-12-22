package de.mm20.launcher2.data.customattrs

import androidx.room3.withWriteTransaction
import de.mm20.launcher2.database.AppDatabase
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.search.SearchableKeyMigrator
import de.mm20.launcher2.searchable.SavableSearchableRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * A saved item and its custom attributes live in different tables. When two keys describe the
 * same item, merge both sets of records so its pins, tags and custom icon follow it.
 */
internal class SearchableKeyMigratorImpl(
    private val appDatabase: AppDatabase,
    private val searchableRepository: SavableSearchableRepository,
) : SearchableKeyMigrator {
    private val scope = CoroutineScope(Job() + Dispatchers.Default)

    override fun migrate(oldKey: String, newSearchable: SavableSearchable) {
        if (oldKey == newSearchable.key) return
        searchableRepository.replace(oldKey, newSearchable)
        scope.launch {
            appDatabase.customAttrsDao().replaceKey(oldKey, newSearchable.key)
        }
    }

    override suspend fun merge(oldKey: String, newSearchable: SavableSearchable) {
        if (oldKey == newSearchable.key) return
        // Room can restart the collector that requested this merge as soon as the pin changes.
        appDatabase.withWriteTransaction {
            searchableRepository.merge(oldKey, newSearchable)
            appDatabase.customAttrsDao().mergeKey(oldKey, newSearchable.key)
        }
    }
}
