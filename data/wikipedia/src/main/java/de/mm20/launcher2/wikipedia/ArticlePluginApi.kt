package de.mm20.launcher2.wikipedia

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import de.mm20.launcher2.plugin.QueryPluginApi
import de.mm20.launcher2.plugin.contracts.ArticlePluginContract.ArticleColumns
import de.mm20.launcher2.plugin.contracts.SearchPluginContract
import de.mm20.launcher2.plugin.data.set
import de.mm20.launcher2.plugin.data.withColumns

internal class ArticlePluginApi(context: Context, private val authority: String) :
    QueryPluginApi<String, PluginArticle>(context, authority) {

    override fun Uri.Builder.appendQueryParameters(query: String): Uri.Builder =
        appendQueryParameter(SearchPluginContract.Params.Query, query)

    override fun Cursor.getData(): List<PluginArticle> {
        val cursor = this
        return buildList {
            cursor.withColumns(ArticleColumns) {
                while (cursor.moveToNext()) {
                    add(PluginArticle(
                        authority = authority,
                        id = cursor[ArticleColumns.Id] ?: continue,
                        label = cursor[ArticleColumns.Title] ?: continue,
                        excerpt = cursor[ArticleColumns.Excerpt].orEmpty(),
                        sourceName = cursor[ArticleColumns.Source] ?: continue,
                        sourceUrl = cursor[ArticleColumns.Uri] ?: continue,
                    ))
                }
            }
        }
    }

    override fun PluginArticle.toBundle() = Bundle().apply {
        set(ArticleColumns.Id, id)
        set(ArticleColumns.Title, label)
        set(ArticleColumns.Excerpt, excerpt)
        set(ArticleColumns.Source, sourceName)
        set(ArticleColumns.Uri, sourceUrl)
    }
}
