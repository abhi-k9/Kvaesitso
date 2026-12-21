package io.github.abhik9.kvaesitso.plugin.slobdictionary

import android.content.Context
import android.content.Intent
import android.net.Uri
import de.mm20.launcher2.sdk.PluginState
import de.mm20.launcher2.sdk.articles.Article
import de.mm20.launcher2.sdk.articles.ArticleProvider
import de.mm20.launcher2.sdk.base.GetParams
import de.mm20.launcher2.sdk.base.SearchParams
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class DictionaryProvider : ArticleProvider() {
    override suspend fun getPluginState(): PluginState {
        val context = requireNotNull(context)
        return if (DictionaryStore.installed(context)) PluginState.Ready()
        else PluginState.SetupRequired(Intent(context, DictionarySettingsActivity::class.java),
            context.getString(R.string.choose_dictionary))
    }

    override suspend fun search(query: String, params: SearchParams): List<Article> {
        val context = requireNotNull(context)
        if (query.isBlank() || !DictionaryStore.installed(context)) return emptyList()
        val job = currentCoroutineContext()
        return DictionaryStore.read(context) { reader ->
            reader.search(query) { job.ensureActive() }.map { reader.article(context, it) }
        }
    }

    override suspend fun get(id: String, params: GetParams): Article? {
        val context = requireNotNull(context)
        val job = currentCoroutineContext()
        val index = id.substringAfter('/', "").toIntOrNull() ?: return null
        return DictionaryStore.read(context) { reader ->
            // Pins from a different dictionary become available again if it is reimported.
            check(reader.uuid.toString() == id.substringBefore('/')) { "Dictionary unavailable" }
            reader.get(index, preview = true) { job.ensureActive() }?.let { reader.article(context, it) }
        }
    }

    private fun SlobReader.article(context: Context, entry: SlobReader.Entry): Article {
        val uri = Uri.Builder().scheme("kvaesitso-dictionary").authority(context.packageName)
            .appendPath(uuid.toString()).appendPath(entry.index.toString()).build()
        return Article("$uuid/${entry.index}", entry.title, entry.body,
            label.ifBlank { context.getString(R.string.app_name) }, uri)
    }
}
