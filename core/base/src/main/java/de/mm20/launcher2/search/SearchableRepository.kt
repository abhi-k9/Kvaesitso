package de.mm20.launcher2.search

import kotlinx.coroutines.flow.Flow

/**
 * A provider emits result lists for one query. SearchService collects several providers
 * concurrently. Propagate allowNetwork to backends so local-only searches can finish without
 * sending the query off device.
 */
interface SearchableRepository<T : Searchable> {
    fun search(query: String, allowNetwork: Boolean): Flow<List<T>>
}