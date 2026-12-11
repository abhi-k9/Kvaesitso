package de.mm20.launcher2.sdk.articles

import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import de.mm20.launcher2.plugin.PluginType
import de.mm20.launcher2.plugin.config.QueryPluginConfig
import de.mm20.launcher2.plugin.config.StorageStrategy
import de.mm20.launcher2.plugin.contracts.ArticlePluginContract.ArticleColumns
import de.mm20.launcher2.plugin.data.buildCursor
import de.mm20.launcher2.plugin.data.get
import de.mm20.launcher2.sdk.base.GetParams
import de.mm20.launcher2.sdk.base.StringPluginProvider

/** A result with a stable provider-local ID, plain-text preview and a URI to the full article. */
data class Article(
    val id: String,
    val title: String,
    val excerpt: String,
    val source: String,
    val uri: Uri,
)

/** Pinned articles are stored by reference. Implement get() as an offline lookup. */
abstract class ArticleProvider : StringPluginProvider<Article>(
    QueryPluginConfig(storageStrategy = StorageStrategy.StoreReference)
) {
    final override fun getPluginType() = PluginType.ArticleSearch
    abstract override suspend fun get(id: String, params: GetParams): Article?

    final override fun List<Article>.toCursor(): Cursor = buildCursor(ArticleColumns, this) {
        put(ArticleColumns.Id, it.id)
        put(ArticleColumns.Title, it.title)
        put(ArticleColumns.Excerpt, it.excerpt)
        put(ArticleColumns.Source, it.source)
        put(ArticleColumns.Uri, it.uri.toString())
    }

    final override fun Bundle.toResult(): Article? {
        return Article(
            id = get(ArticleColumns.Id) ?: return null,
            title = get(ArticleColumns.Title) ?: return null,
            excerpt = get(ArticleColumns.Excerpt).orEmpty(),
            source = get(ArticleColumns.Source) ?: return null,
            uri = Uri.parse(get(ArticleColumns.Uri) ?: return null),
        )
    }
}
