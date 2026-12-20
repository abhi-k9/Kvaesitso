package de.mm20.launcher2.plugin

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.util.Log
import de.mm20.launcher2.plugin.config.QueryPluginConfig
import de.mm20.launcher2.plugin.config.WeatherPluginConfig
import de.mm20.launcher2.plugin.contracts.PluginContract
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** Own the Android IPC boundary so weather and search handle broken providers consistently. */
class PluginApi(
    private val pluginAuthority: String,
    private val contentResolver: ContentResolver,
) {
    private val root = Uri.Builder().scheme("content").authority(pluginAuthority).build()

    fun getSearchPluginConfig(): QueryPluginConfig? = config { QueryPluginConfig(it) }

    fun getWeatherPluginConfig(): WeatherPluginConfig? = config { WeatherPluginConfig(it) }

    private fun <T> config(decode: (Bundle) -> T): T? = try {
        contentResolver.call(root, PluginContract.Methods.GetConfig, null, null)?.let(decode)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        Log.w("PluginApi", "Could not read plugin configuration")
        null
    }

    /**
     * A successful empty cursor and a failed request have different meanings for saved items.
     * Keep decoding inside the error boundary. Remote cursors can fail on any read, and the
     * exception text may include a user's query, document ID or coordinates.
     */
    suspend fun <T> query(uri: Uri, args: Bundle? = null, read: Cursor.() -> T): Result<T> =
        withContext(Dispatchers.IO) {
            suspendCancellableCoroutine { continuation ->
                val signal = CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                val result = try {
                    val cursor = checkNotNull(contentResolver.query(uri, null, args, signal)) {
                        "Plugin returned a null cursor"
                    }
                    Result.success(cursor.use { it.read() })
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (continuation.isActive) Log.w("PluginApi", "Plugin query failed")
                    Result.failure(e)
                }
                continuation.resume(result)
            }
        }
}
