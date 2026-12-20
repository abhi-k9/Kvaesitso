package de.mm20.launcher2.ktx

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Give each share a new file. A previous recipient's grant must never point at new content.
 * Display names can come from imported themes and third-party APKs. Never use them as paths.
 */
internal fun writeShare(directory: File, now: Long, type: String = "", write: (File) -> Unit): File {
    if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
        throw IOException("Share directory unavailable")
    }
    // Receivers can read asynchronously after the chooser returns.
    directory.listFiles()?.forEach {
        if (it.isFile && it.lastModified() < now - 24 * 60 * 60 * 1000L) it.delete()
    }
    // FileProvider infers the MIME type from the physical file, independently of DISPLAY_NAME.
    val extension = when (type) {
        "application/vnd.android.package-archive" -> ".apk"
        "application/json" -> ".json"
        "text/plain" -> ".txt"
        else -> ".tmp"
    }
    val file = File.createTempFile("export-", extension, directory)
    try {
        write(file)
        return file
    } catch (error: Exception) {
        file.delete()
        throw error
    }
}

internal fun shareName(name: String) =
    name.replace(Regex("""[/\\\p{Cc}\p{Cf}]"""), "_").trim().trimStart('.').takeLast(120).ifBlank { "export" }

/** Only the named, successfully written export is granted for reading. */
suspend fun Context.shareGeneratedFile(name: String, type: String, write: (File) -> Unit): Boolean {
    val uri = try {
        withContext(Dispatchers.IO) {
            val file = writeShare(File(cacheDir, "exports"), System.currentTimeMillis(), type, write)
            FileProvider.getUriForFile(this@shareGeneratedFile, "$packageName.fileprovider", file, shareName(name))
        }
    } catch (_: IOException) {
        Log.w("Sharing", "Could not create export")
        return false
    } catch (_: SecurityException) {
        Log.w("Sharing", "Export access denied")
        return false
    }
    return withContext(Dispatchers.Main) {
        val send = Intent(Intent.ACTION_SEND).apply {
            this.type = type
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra(Intent.EXTRA_STREAM, uri)
        }
        tryStartActivity(Intent.createChooser(send, null))
    }
}
