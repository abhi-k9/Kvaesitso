package de.mm20.launcher2.data.customattrs

import androidx.room3.withWriteTransaction
import de.mm20.launcher2.backup.Backupable
import de.mm20.launcher2.database.AppDatabase
import de.mm20.launcher2.database.entities.CustomAttributeEntity
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.ktx.jsonObjectOf
import de.mm20.launcher2.search.ResultScore
import de.mm20.launcher2.search.KeyboardLayout
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.search.StringNormalizer
import de.mm20.launcher2.search.isMatch
import de.mm20.launcher2.search.isStrongMatch
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import org.json.JSONArray
import java.io.File
import java.text.Collator
import java.util.concurrent.ConcurrentHashMap

interface CustomAttributesRepository: Backupable {

    fun search(query: String): Flow<ImmutableList<SavableSearchable>>

    fun getCustomIcon(searchable: SavableSearchable): Flow<CustomIcon?>
    fun setCustomIcon(searchable: SavableSearchable, icon: CustomIcon?)

    fun getCustomLabels(items: List<SavableSearchable>): Flow<List<CustomLabel>>
    fun setCustomLabel(searchable: SavableSearchable, label: String)
    fun clearCustomLabel(searchable: SavableSearchable)

    fun setTags(searchable: SavableSearchable, tags: List<String>)
    fun getTags(searchable: SavableSearchable): Flow<List<String>>
    fun getTaggedKeys(): Flow<Set<String>>
    fun addTagToItems(items: List<SavableSearchable>, tag: String): Job

    fun getAllTags(startsWith: String? = null): Flow<List<String>>
    fun getItemsForTag(tag: String): Flow<List<SavableSearchable>>
    fun setItemsForTag(tag: String, items: List<SavableSearchable>): Job
    fun addTag(item: SavableSearchable, tag: String)

    fun renameTag(oldName: String, newName: String): Job
    fun deleteTag(tag: String): Job
    suspend fun cleanupDatabase(): Int
}

internal class CustomAttributesRepositoryImpl(
    private val appDatabase: AppDatabase,
    private val searchableRepository: SavableSearchableRepository,
    private val stringNormalizer: StringNormalizer,
    private val keyboardLayouts: Flow<KeyboardLayout> = flowOf(KeyboardLayout.Qwerty),
) : CustomAttributesRepository {
    private val scope = CoroutineScope(Job() + Dispatchers.Default)

    /**
     * The custom icons of all items, by key. Every icon that is shown asks for its custom icon,
     * so one query for all of them replaces one query per icon, which all ran again whenever any
     * custom attribute changed, e.g. a tag.
     */
    private val customIcons: Flow<Map<String, CustomIcon>> by lazy {
        appDatabase.customAttrsDao()
            .getCustomAttributesOfType(CustomAttributeType.Icon.value)
            .map { entities ->
                entities.mapNotNull { entity ->
                    (CustomAttribute.fromDatabaseEntity(entity) as? CustomIcon)
                        ?.let { entity.key to it }
                }.toMap()
            }
            .shareIn(scope, SharingStarted.WhileSubscribed(5000), 1)
    }

    override fun getCustomIcon(searchable: SavableSearchable): Flow<CustomIcon?> {
        return customIcons.map { it[searchable.key] }.distinctUntilChanged()
    }

    override fun setCustomIcon(searchable: SavableSearchable, icon: CustomIcon?) {
        val dao = appDatabase.customAttrsDao()
        scope.launch {
            dao.clearCustomAttribute(searchable.key, CustomAttributeType.Icon.value)
            if (icon != null) {
                dao.setCustomAttribute(icon.toDatabaseEntity(searchable.key))
            }
        }
    }

    override fun getCustomLabels(items: List<SavableSearchable>): Flow<List<CustomLabel>> {
        // SQLite < 3.32 (Android 11 and older) allows at most 999 variables per query, and the
        // query has one more (the type)
        if (items.size <= 998) {
            val dao = appDatabase.customAttrsDao()
            return dao.getCustomAttributes(items.map { it.key }, CustomAttributeType.Label.value)
                .map { list ->
                    list.mapNotNull { CustomAttribute.fromDatabaseEntity(it) as? CustomLabel }
                }
        } else {
            val dao = appDatabase.customAttrsDao()
            return combine(items.chunked(998).map { chunk ->
                dao.getCustomAttributes(chunk.map { it.key }, CustomAttributeType.Label.value)
            }) { results ->
                results.flatMap { list ->
                    list.mapNotNull { CustomAttribute.fromDatabaseEntity(it) as? CustomLabel }
                }
            }
        }
    }

    override fun setCustomLabel(searchable: SavableSearchable, label: String) {
        val dao = appDatabase.customAttrsDao()
        scope.launch {
            searchableRepository.insert(searchable)
            appDatabase.withWriteTransaction {
                dao.clearCustomAttribute(searchable.key, CustomAttributeType.Label.value)
                dao.setCustomAttribute(
                    CustomLabel(
                        key = searchable.key,
                        label = label,
                    ).toDatabaseEntity(searchable.key)
                )
            }
        }
    }

    override fun clearCustomLabel(searchable: SavableSearchable) {
        val dao = appDatabase.customAttrsDao()
        scope.launch {
            dao.clearCustomAttribute(searchable.key, CustomAttributeType.Label.value)
        }
    }

    override fun setTags(searchable: SavableSearchable, tags: List<String>) {
        val dao = appDatabase.customAttrsDao()
        scope.launch {
            searchableRepository.insert(searchable)
            dao.setTags(searchable.key, tags.map {
                CustomTag(it).toDatabaseEntity(searchable.key)
            })
            // A tag that was removed from its last item doesn't exist anymore, so it isn't a
            // folder anymore either
            dao.deleteUnusedFolders()
        }
    }

    override fun getTags(searchable: SavableSearchable): Flow<List<String>> {
        val dao = appDatabase.customAttrsDao()
        return dao.getCustomAttributes(listOf(searchable.key), CustomAttributeType.Tag.value).map {
            it.map { it.value }
        }
    }

    override fun getTaggedKeys(): Flow<Set<String>> = appDatabase.customAttrsDao()
        .getKeysWithAttribute(CustomAttributeType.Tag.value)
        .map { it.toSet() }
        .distinctUntilChanged()

    override fun addTagToItems(items: List<SavableSearchable>, tag: String): Job = scope.launch {
        val name = tag.trim()
        if (name.isEmpty()) return@launch
        val uniqueItems = items.distinctBy { it.key }
        if (uniqueItems.isEmpty()) return@launch
        searchableRepository.insertAll(uniqueItems)
        appDatabase.customAttrsDao().addTagToItems(uniqueItems.map { it.key }, name)
    }

    override fun getAllTags(startsWith: String?): Flow<List<String>> {
        val dao = appDatabase.customAttrsDao()
        val tags = if (startsWith != null) {
            dao.getAllTagsLike("$startsWith%")
        } else {
            dao.getAllTags()
        }
        // The database sorts capital letters first
        return tags.map { it.sortedWith(Collator.getInstance().apply { strength = Collator.SECONDARY }) }
    }

    override fun getItemsForTag(tag: String): Flow<List<SavableSearchable>> {
        val dao = appDatabase.customAttrsDao()
        return dao.getItemsWithTag(tag).flatMapLatest {
            searchableRepository.getByKeys(it)
        }
    }

    override fun setItemsForTag(tag: String, items: List<SavableSearchable>): Job {
        val dao = appDatabase.customAttrsDao()
        return scope.launch {
            dao.setItemsWithTag(tag, items.map { it.key })
            for (item in items) {
                searchableRepository.insert(item)
            }
        }
    }


    override fun addTag(item: SavableSearchable, tag: String) {
        val dao = appDatabase.customAttrsDao()
        scope.launch {
            dao.addTag(item.key, tag)
        }
    }

    override fun renameTag(oldName: String, newName: String): Job {
        val dao = appDatabase.customAttrsDao()
        return scope.launch {
            dao.renameTag(oldName, newName)
        }
    }

    override fun deleteTag(tag: String): Job {
        val dao = appDatabase.customAttrsDao()
        return scope.launch {
            dao.deleteTag(tag)
        }
    }

    /**
     * Custom labels and tags, which are searched
     */
    private val labelsAndTags: Flow<List<CustomAttributeEntity>> by lazy {
        appDatabase.customAttrsDao().getLabelsAndTags()
            .shareIn(scope, SharingStarted.WhileSubscribed(5000), 1)
    }

    /**
     * Normalized labels and tags, by their text and the ID of the normalizer, so that they're not
     * normalized again on every keystroke.
     */
    private val normalizedValues = ConcurrentHashMap<String, Pair<String, String>>()

    private fun normalize(value: String): String {
        val normalizerId = stringNormalizer.id
        normalizedValues[value]?.takeIf { it.first == normalizerId }?.let { return it.second }
        if (normalizedValues.size > 2000) normalizedValues.clear()
        return stringNormalizer.normalize(value).also {
            normalizedValues[value] = normalizerId to it
        }
    }

    override fun search(query: String): Flow<ImmutableList<SavableSearchable>> {
        if (query.isBlank()) {
            return flow {
                emit(persistentListOf())
            }
        }
        val normalizedQuery = stringNormalizer.normalize(query)
        return labelsAndTags
            .combine(keyboardLayouts) { attributes, keyboardLayout ->
                val scorer = ResultScore.prepare(normalizedQuery, keyboardLayout)
                attributes.filter {
                    val score = scorer.score(
                        primaryFields = listOf(normalize(it.value)),
                    )
                    // A tag matches many items at once, so only a strong match counts there:
                    // "ga" in "navigation" would show every navigation app.
                    if (it.type == CustomAttributeType.Tag.value) score.isStrongMatch
                    else score.isMatch
                }.map { it.key }.distinct()
            }
            .distinctUntilChanged()
            .flatMapLatest {
                searchableRepository.getByKeys(it).map {
                    it.toImmutableList()
                }
            }
    }

    override suspend fun backup(toDir: File) = withContext(Dispatchers.IO) {
        val dao = appDatabase.backupDao()
        var page = 0
        do {
            val customAttrs = dao.exportCustomAttributes(limit = 100, offset = page * 100)
            val jsonArray = JSONArray()
            for (customAttr in customAttrs) {
                jsonArray.put(
                    jsonObjectOf(
                        "key" to customAttr.key,
                        "value" to customAttr.value,
                        "type" to customAttr.type,
                    )
                )
            }

            val file = File(toDir, "customizations.${page.toString().padStart(4, '0')}")
            file.bufferedWriter().use {
                it.write(jsonArray.toString())
            }
            page++
        } while (customAttrs.size == 100)
    }

    override suspend fun restore(fromDir: File) = withContext(Dispatchers.IO) {
        val dao = appDatabase.backupDao()

        val files =
            fromDir.listFiles { _, name -> name.startsWith("customizations.") }
                ?: return@withContext
        if (files.isEmpty()) return@withContext

        // A malformed later page must roll back the wipe and all earlier inserts.
        appDatabase.withWriteTransaction {
            dao.wipeCustomAttributes()
            for (file in files.sortedBy { it.name }) {
                val customAttrs = mutableListOf<CustomAttributeEntity>()
                val jsonArray = JSONArray(file.readText())

                for (i in 0 until jsonArray.length()) {
                    val json = jsonArray.getJSONObject(i)

                    val entity = CustomAttributeEntity(
                        id = null,
                        type = json.getString("type"),
                        value = json.optString("value"),
                        key = json.optString("key"),
                    )
                    customAttrs.add(entity)
                }

                dao.importCustomAttributes(customAttrs)
            }
        }
    }

    override suspend fun cleanupDatabase(): Int {
        val dao = appDatabase.backupDao()
        var removed = 0
        val job = scope.launch {
            removed = dao.cleanUp()
            removed += appDatabase.customAttrsDao().deleteUnusedFolders()
        }
        job.join()
        return removed
    }
}
