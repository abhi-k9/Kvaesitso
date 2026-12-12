package de.mm20.launcher2.backup

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class BackupResult { Complete, Partial, Failed }

/**
 * A component owns a set of flat files. Stage each export independently so a failure halfway
 * through a page never leaks into a usable archive. Validate the entire archive before calling
 * any restorer. Individual restorers are responsible for their own database transactions.
 */
class BackupManager(
    private val context: Context,
    private val components: List<Backupable>,
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val operations = Mutex()

    private suspend fun staged(block: suspend (File) -> BackupResult): BackupResult = operations.withLock {
        try {
            val dir = Files.createTempDirectory(context.cacheDir.toPath(), "backup-").toFile()
            try {
                block(dir)
            } finally {
                dir.deleteRecursively()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("BackupManager", "Backup operation failed", e)
            BackupResult.Failed
        }
    }

    private suspend fun runComponent(component: Backupable, action: suspend () -> Unit): Boolean =
        try {
            action()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("BackupManager", "Failed to process ${component::class.java.name}", e)
            false
        }

    suspend fun backup(uri: Uri): BackupResult = withContext(Dispatchers.IO) {
        staged { dir ->
            val files = linkedMapOf<String, File>()
            var partial = false
            for ((index, component) in components.withIndex()) {
                val part = File(dir, index.toString())
                check(part.mkdir())
                if (!runComponent(component) { component.backup(part) }) {
                    partial = true
                    continue
                }
                for (file in checkNotNull(part.listFiles())) {
                    check(file.isFile && file.name != "meta" && files.put(file.name, file) == null)
                }
            }
            if (files.isEmpty()) return@staged BackupResult.Failed
            val meta = File(dir, "meta")
            BackupMetadata(
                appVersionName = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty(),
                timestamp = System.currentTimeMillis(),
                deviceName = Build.MODEL,
                format = BackupFormat,
                partial = partial,
                files = files.keys,
            ).writeToFile(meta)
            val output = context.contentResolver.openOutputStream(uri) ?: return@staged BackupResult.Failed
            ZipOutputStream(output).use { zip ->
                for (file in listOf(meta) + files.values) {
                    zip.putNextEntry(ZipEntry(file.name))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            if (partial) BackupResult.Partial else BackupResult.Complete
        }
    }

    // Restoring launcher preferences can recreate the activity. Finish the operation even if
    // the sheet's view model is destroyed while it waits for the result.
    suspend fun restore(uri: Uri): BackupResult = scope.async {
        staged { dir ->
            val input = context.contentResolver.openInputStream(uri) ?: return@staged BackupResult.Failed
            val files = input.use { extractArchive(it, dir) }
            if ("meta" !in files || files.size < 2) return@staged BackupResult.Failed
            val meta = File(dir, "meta").inputStream().use { BackupMetadata.fromInputStream(it) }
                ?: return@staged BackupResult.Failed
            if (checkCompatibility(meta) == BackupCompatibility.Incompatible ||
                (meta.files != null && meta.files != files - "meta")
            ) return@staged BackupResult.Failed

            var partial = meta.partial
            for (component in components) {
                if (!runComponent(component) { component.restore(dir) }) partial = true
            }
            if (partial) BackupResult.Partial else BackupResult.Complete
        }
    }.await()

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

    private fun extractArchive(input: InputStream, dir: File): Set<String> {
        val names = mutableSetOf<String>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                require(!entry.isDirectory && name !in listOf("", ".", "..") &&
                    name == File(name).name && names.add(name)) { "Invalid or duplicate backup entry" }
                File(dir, name).outputStream().use { zip.copyTo(it) }
                zip.closeEntry()
            }
        }
        return names
    }

    fun checkCompatibility(meta: BackupMetadata): BackupCompatibility {
        val format = meta.format.split(".")
        val x = format.getOrNull(0)?.toIntOrNull() ?: return BackupCompatibility.Incompatible
        val y = format.getOrNull(1)?.toIntOrNull() ?: return BackupCompatibility.Incompatible
        if (format.size != 2 || x != BackupFormatMajor || y < 0) return BackupCompatibility.Incompatible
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