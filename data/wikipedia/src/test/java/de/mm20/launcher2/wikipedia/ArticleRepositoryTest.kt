package de.mm20.launcher2.wikipedia

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import de.mm20.launcher2.plugin.Plugin
import de.mm20.launcher2.plugin.PluginRepository
import de.mm20.launcher2.plugin.PluginType
import de.mm20.launcher2.search.Article
import de.mm20.launcher2.search.SearchableRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArticleRepositoryTest {
    class LocalProvider : ContentProvider() {
        val requests = mutableListOf<Uri>()
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
            selectionArgs: Array<out String>?, sortOrder: String?): MatrixCursor {
            requests.add(uri)
            return MatrixCursor(arrayOf("id", "title", "excerpt", "source", "uri")).apply {
                if (uri.pathSegments.first() == "search" || uri.pathSegments.last() == "dict/1") {
                    addRow(arrayOf("dict/1", "Ox", "A < B", "Local dictionary", "dict://test/1"))
                }
            }
        }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
    }

    private val context = RuntimeEnvironment.getApplication()
    private val plugin = Plugin(true, "Dictionary", packageName = "test", className = "LocalProvider",
        type = PluginType.ArticleSearch, authority = "article.test")

    @Test fun shortOfflineQueriesUseOnlySelectedInstalledProvidersAndOnlineResultsCoexist() = runBlocking {
        val provider = Robolectric.buildContentProvider(LocalProvider::class.java).create(plugin.authority).get()
        val installed = MutableStateFlow(listOf(plugin))
        val selected = MutableStateFlow(setOf(plugin.authority))
        val wiki = object : SearchableRepository<Article> {
            override fun search(query: String, allowNetwork: Boolean): Flow<List<Article>> {
                check(allowNetwork) { "Offline queries must never reach the network source" }
                return flowOf(listOf(Wikipedia("Online", 1, "", null,
                    "https://example.test", "Wikipedia", "https://example.test")))
            }
        }
        fun repository() = ArticleRepository(wiki, flowOf(installed.value), flowOf(selected.value)) { authority, query, network ->
            ArticlePluginApi(context, authority).search(query, network)
        }
        val offline = repository().search("ox", false).first { it.isNotEmpty() }.single()
        assertEquals("Local dictionary", offline.sourceName)
        assertEquals("A &lt; B", offline.text)
        assertEquals("false", provider.requests.single().getQueryParameter("network"))
        assertEquals(setOf("Ox", "Online"), repository().search("term", true).first { it.size == 2 }.map { it.label }.toSet())
        assertEquals("true", provider.requests.last().getQueryParameter("network"))

        selected.value = emptySet()
        assertTrue(repository().search("ox", false).last().isEmpty())
        selected.value = setOf(plugin.authority)
        installed.value = emptyList()
        assertTrue(repository().search("ox", false).last().isEmpty())
        assertEquals(2, provider.requests.size)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun dictionaryResultsArriveFirstAndTogglingThemReusesWikipediaResults() = runTest {
        val dictionary = PluginArticle(plugin.authority, "dict/1", "Ox", "", "Dictionary", "dict://test/1")
        val online = Wikipedia("Ox", 1, "", null, "https://example.test/Ox", "Wiki", "https://example.test")
        val selected = MutableStateFlow(setOf(plugin.authority))
        var wikiRequests = 0
        val wiki = object : SearchableRepository<Article> {
            override fun search(query: String, allowNetwork: Boolean) = flow {
                wikiRequests++
                emit(listOf(online))
            }
        }
        val repository = ArticleRepository(wiki, flowOf(listOf(plugin)), selected) { _, _, _ ->
            listOf(dictionary)
        }
        var visible = emptyList<Article>()
        backgroundScope.launch { repository.search("oxen", true).collect { visible = it } }

        advanceTimeBy(150)
        runCurrent()
        assertEquals(listOf(dictionary), visible)
        assertEquals(0, wikiRequests)
        advanceTimeBy(600)
        runCurrent()
        assertEquals(listOf(dictionary, online), visible)

        selected.value = emptySet()
        runCurrent()
        assertEquals(listOf(online), visible)
        advanceTimeBy(750)
        runCurrent()
        assertEquals(1, wikiRequests)
    }

    @Test fun pinnedReferencesRestoreByAuthorityAndIdAndSurviveDisablement() = runBlocking {
        val provider = Robolectric.buildContentProvider(LocalProvider::class.java).create(plugin.authority).get()
        val api = ArticlePluginApi(context, plugin.authority)
        val item = api.search("ox", false).single()
        val registered = MutableStateFlow<Plugin?>(plugin)
        val inventory = object : PluginRepository {
            override fun get(authority: String) = registered.also { assertEquals(plugin.authority, authority) }
            override fun findMany(type: PluginType?, enabled: Boolean?, packageName: String?) = flowOf(listOf(plugin))
            override suspend fun setPackageEnabled(packageName: String, enabled: Boolean) = Unit
            override suspend fun reconcile(discovered: List<Plugin>, unavailableOwners: Map<String, String>) = Unit
        }
        val saved = item.getSerializer().serialize(item)
        val deserializer = PluginArticleDeserializer(context, inventory)
        assertEquals(item, deserializer.deserialize(saved))
        assertEquals(listOf("root", "dict/1"), provider.requests.last().pathSegments)
        registered.value = plugin.copy(enabled = false)
        assertTrue(runCatching { deserializer.deserialize(saved) }.exceptionOrNull() is IllegalStateException)
        assertNull(api.get("missing").getOrThrow())
    }
}
