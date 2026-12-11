package de.mm20.launcher2.backup

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.*
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Coordinates the Backupable components registered in Koin. Restore extracts the archive
 * before handing the staging directory to components. A readable archive can contain a
 * component that fails to restore.
 */
class BackupManager(
    private val context: Context,
    private val components: List<Backupable>,
) {
    private val scope = CoroutineScope(Dispatchers.Default + Job())

    /**
     * Create a backup
     * @return false if the backup couldn't be written
     */
    suspend fun backup(
        uri: Uri
    ): Boolean {

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)

        val meta = BackupMetadata(
            appVersionName = packageInfo.versionName ?: "",
            timestamp = System.currentTimeMillis(),
            deviceName = Build.MODEL,
            format = BackupFormat,
        )

        return withContext(Dispatchers.IO) {
            // Writing can fail, e.g. if the storage is full or the target app (e.g. a cloud
            // storage provider) throws.
            try {
                val outputStream = context.contentResolver.openOutputStream(uri)
                    ?: return@withContext false
                outputStream.use {
                    val backupDir = File(context.cacheDir, "backup")
                    if (backupDir.exists()) {
                        backupDir.deleteRecursively()
                    }
                    backupDir.mkdirs()

                    val metaFile = File(backupDir, "meta")
                    meta.writeToFile(metaFile)

                    for (component in components) {
                        try {
                            component.backup(backupDir)
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            Log.e("BackupManager", "Failed to back up ${component::class.java.name}", e)
                        }
                    }

                    createArchive(backupDir, it)
                }
                true
            } catch (e: IOException) {
                Log.e("BackupManager", "Failed to create backup", e)
                false
            } catch (e: SecurityException) {
                Log.e("BackupManager", "Failed to create backup", e)
                false
            }
        }
    }

    /**
     * Restore a backup
     * @return false if the backup couldn't be read (e.g. because it is corrupt); nothing has been
     * restored then
     */
    suspend fun restore(
        uri: Uri,
    ): Boolean {
        var success = false
        val job = scope.launch {
            withContext(Dispatchers.IO) {
                val restoreDir = File(context.cacheDir, "restore")
                if (restoreDir.exists()) {
                    restoreDir.deleteRecursively()
                }
                restoreDir.mkdirs()
                try {
                    val inputStream = context.contentResolver.openInputStream(uri)
                        ?: return@withContext
                    inputStream.use { extractArchive(it, restoreDir) }
                } catch (e: IOException) {
                    // e.g. a truncated archive, whose meta entry could still be read
                    Log.e("BackupManager", "Failed to read backup", e)
                    return@withContext
                } catch (e: SecurityException) {
                    Log.e("BackupManager", "Failed to read backup", e)
                    return@withContext
                }

                for (component in components) {
                    // Don't let a single broken component abort the restore (or crash the app)
                    try {
                        component.restore(restoreDir)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        Log.e("BackupManager", "Failed to restore ${component::class.java.name}", e)
                    }
                }
                success = true
            }
        }
        job.join()
        return success
    }

    suspend fun readBackupMeta(uri: Uri): BackupMetadata? {
        return withContext(Dispatchers.IO) {
            try {
                val inputStream =
                    context.contentResolver.openInputStream(uri) ?: return@withContext null
                ZipInputStream(inputStream).use { zipStream ->
                    var entry = zipStream.nextEntry
                    while (entry != null) {
                        if (entry.name == "meta") {
                            return@withContext BackupMetadata.fromInputStream(zipStream)
                        }

                        zipStream.closeEntry()

                        entry = zipStream.nextEntry
                    }
                }
            } catch (e: IOException) {
                Log.e("BackupManager", "Failed to read backup metadata", e)
            } catch (e: SecurityException) {
                Log.e("BackupManager", "Failed to read backup metadata", e)
            }
            return@withContext null
        }
    }

    private suspend fun createArchive(dir: File, outputStream: OutputStream) = withContext(Dispatchers.IO){
        val zipStream = ZipOutputStream(outputStream)

        val fileList = dir.listFiles()

        for (file in fileList) {
            zipStream.putNextEntry(ZipEntry(file.name))
            file.inputStream().use {
                it.copyTo(zipStream)
            }
            zipStream.closeEntry()
        }
        zipStream.close()
    }

    private suspend fun extractArchive(inputStream: InputStream, outDir: File) = withContext(Dispatchers.IO) {
        val zipStream = ZipInputStream(inputStream)
        val canonicalOutDir = outDir.canonicalFile
        var entry = zipStream.nextEntry
        while(entry != null) {
            val file = File(outDir, entry.name)
            // Backups are flat archives. Skip everything else, in particular entries like
            // "../foo" that would be written outside of outDir (zip path traversal).
            if (!entry.isDirectory && file.canonicalFile.parentFile == canonicalOutDir) {
                file.outputStream().use {
                    zipStream.copyTo(it)
                }
            }
            zipStream.closeEntry()

            entry = zipStream.nextEntry
        }
    }

    fun checkCompatibility(meta: BackupMetadata): BackupCompatibility {
        val format = meta.format.split(".")
        val x = format.getOrNull(0)?.toIntOrNull() ?: return BackupCompatibility.Incompatible
        val y = format.getOrNull(1)?.toIntOrNull() ?: return BackupCompatibility.Incompatible
        if (x != BackupFormatMajor) return BackupCompatibility.Incompatible
        if (y != BackupFormatMinor) return BackupCompatibility.PartiallyCompatible
        return BackupCompatibility.Compatible
    }

    companion object {
        /**
         * Format changelog:
         * - 1.5: added `weight` to favorites
         * - 1.9: migrate from proto to json data store
         */

        private const val BackupFormatMajor = 1
        private const val BackupFormatMinor = 9
        internal const val BackupFormat = "$BackupFormatMajor.$BackupFormatMinor"
    }
}

enum class BackupCompatibility {
    /**
     * Fully compatible, can be fully restored
     */
    Compatible,

    /**
     * Incompatible, cannot be restored
     */
    Incompatible,

    /**
     * Compatible but has been created on a different version and parts of the backup use a different format
     * or were not supported / are not supported anymore so parts of the backup might not be restored.
     */
    PartiallyCompatible
}