package de.mm20.launcher2.backup

import java.io.File

/**
 * Owns a component’s files inside the shared backup directory. Keep their names stable across
 * versions. Leave existing data intact when the archive lacks this component (old or partial
 * backup). Throw on malformed data so BackupManager can report a partial restore. Only publish
 * replacement data after every page has been validated or inside a transaction.
 */
interface Backupable {
    suspend fun backup(toDir: File)
    suspend fun restore(fromDir: File)
}