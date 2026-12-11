package de.mm20.launcher2.wikipedia

import de.mm20.launcher2.plugin.Plugin
import de.mm20.launcher2.search.Article
import de.mm20.launcher2.search.SearchableRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart

internal class ArticleRepository(
    private val wikipedia: SearchableRepository<Article>,
    installed: Flow<List<Plugin>>,
    selected: Flow<Set<String>>,
    private val searchPlugin: suspend (String, String, Boolean) -> List<Article>,
) : SearchableRepository<Article> {
    private val authorities = combine(installed, selected) { plugins, enabled ->
        plugins.map { it.authority }.filter { it in enabled }
    }.distinctUntilChanged()

    override fun search(query: String, allowNetwork: Boolean): Flow<List<Article>> {
        if (query.isBlank()) return flowOf(emptyList())
        return authorities.flatMapLatest { providers ->
            val searches = providers.map { authority ->
                flow {
                    emit(emptyList())
                    emit(searchPlugin(authority, query, allowNetwork))
                }
            }
            val wiki = if (allowNetwork) {
                wikipedia.search(query, true).onStart { emit(emptyList()) }
            } else flowOf(emptyList())
            combine(searches + wiki) { groups -> groups.flatMap { it } }
        }
    }
}
