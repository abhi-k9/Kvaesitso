package de.mm20.launcher2.backup

import de.mm20.launcher2.ktx.jsonObjectOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.InputStream

data class BackupMetadata(
    val deviceName: String,
    val timestamp: Long,
    val appVersionName: String,
    /**
     * Backup schema version in format x.y.
     */
    val format: String,
    val partial: Boolean = false,
    // Old writers emitted an empty "components" array even for a full backup.
    internal val files: Set<String>? = null,
) {

    internal suspend fun writeToFile(file: File) {
        val json = jsonObjectOf(
            "device" to deviceName,
            "timestamp" to timestamp,
            "format" to format,
            "versionName" to appVersionName,
            "components" to JSONArray(files.orEmpty().toList()),
            "partial" to partial
        )
        withContext(Dispatchers.IO) {
            file.outputStream().bufferedWriter().use {
                it.write(json.toString())
            }
        }
    }

    companion object {
        internal suspend fun fromInputStream(inputStream: InputStream): BackupMetadata? {
            return withContext(Dispatchers.IO) {
                val text = inputStream.reader().readText()
                try {
                    val json = JSONObject(text)
                    val entries = if (json.has("partial")) json.getJSONArray("components") else null
                    return@withContext BackupMetadata(
                        partial = json.optBoolean("partial"),
                        files = entries?.let { names ->
                            (0 until names.length()).map { names.getString(it) }.toSet()
                        },
                        deviceName = json.optString("device"),
                        timestamp = json.optLong("timestamp"),
                        format = json.optString("format"),
                        appVersionName = json.optString("versionName"),
                    )
                } catch (e: JSONException) {
                    return@withContext null
                }
            }
        }
    }
}