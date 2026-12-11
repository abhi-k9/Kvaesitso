package de.mm20.launcher2.wikipedia

import de.mm20.launcher2.plugin.Plugin
import de.mm20.launcher2.search.Article
import de.mm20.launcher2.search.SearchableRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart

private const val PluginTypingDelayMillis = 150L
private const val WikipediaTypingDelayMillis = 750L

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
        val plugins = authorities.flatMapLatest { providers ->
            if (providers.isEmpty()) return@flatMapLatest flowOf(emptyList())

            val searches = providers.map { authority ->
                flow {
                    emit(emptyList())
                    delay(PluginTypingDelayMillis)
                    emit(searchPlugin(authority, query, allowNetwork))
                }
            }
            combine(searches) { groups -> groups.flatMap { it } }
        }
        if (!allowNetwork) return plugins

        // Keep one Wikipedia request per query, even if the enabled plugin set changes.
        val wiki = wikipedia.search(query, true).onStart {
            emit(emptyList())
            delay(WikipediaTypingDelayMillis)
        }
        return combine(plugins.onStart { emit(emptyList()) }, wiki) { local, online -> local + online }
    }
}
