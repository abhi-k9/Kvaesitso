package de.mm20.launcher2.backup

import java.io.File

/**
 * Owns a component’s files inside the shared backup directory. Keep their names stable across
 * versions. A restore can encounter an older archive created before this component existed.
 */
interface Backupable {
    suspend fun backup(toDir: File)
    suspend fun restore(fromDir: File)
}