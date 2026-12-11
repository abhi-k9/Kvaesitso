package de.mm20.launcher2.search

/**
 * Reconstructs an item from a saved payload. Return null when it is gone. Propagate temporary
 * access failures, such as a paused work profile, so the repository can retain the row and try
 * again. The saved domain selects the Koin binding.
 */
interface SearchableDeserializer {
    suspend fun deserialize(serialized: String): SavableSearchable?
}

class NullDeserializer: SearchableDeserializer {
    override suspend fun deserialize(serialized: String): SavableSearchable? {
        return null
    }

}