package de.mm20.launcher2.plugin

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

/**
 * The package switch and the search preference are independent. Keep the preference when a
 * package is disabled, but only send queries to installed, enabled providers of the right type.
 */
fun PluginRepository.selectedProviders(
    type: PluginType,
    selection: Flow<Set<String>>,
    vararg builtIns: String,
): Flow<Set<String>> = combine(findMany(type = type, enabled = true), selection) { plugins, selected ->
    val available = plugins.mapTo(mutableSetOf()) { it.authority }
    available.addAll(builtIns)
    selected.intersect(available)
}.distinctUntilChanged()

/**
 * Publish partial results in provider order. Each request completes, so a settings change can
 * replace the whole group with flatMapLatest. One failing source leaves the others usable.
 */
fun <P, T> List<P>.queryProviders(search: suspend (P) -> List<T>): Flow<List<T>> {
    if (isEmpty()) return flowOf(emptyList())
    val requests = map { provider ->
        flow {
            emit(emptyList<T>())
            val results = try {
                search(provider)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Provider exception messages can contain the query or a private URI.
                Log.w("ProviderQueries", "Search provider failed: ${e.javaClass.simpleName}")
                emptyList()
            }
            emit(results)
        }
    }
    return combine(requests) { groups -> groups.flatMap { it } }.distinctUntilChanged()
}
