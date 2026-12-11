package de.mm20.launcher2.plugin

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.util.Log
import de.mm20.launcher2.plugin.config.QueryPluginConfig
import de.mm20.launcher2.plugin.contracts.PluginContract
import de.mm20.launcher2.plugin.contracts.SearchPluginContract
import de.mm20.launcher2.search.UpdateResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Launcher side of the search plugin protocol. Each subclass maps its result type to a cursor
 * and bundle. A cancelled query signals the remote content provider so it can stop its work.
 */
abstract class QueryPluginApi<TQuery, TResult>(
    private val context: Context,
    private val pluginAuthority: String,
) {
    private fun getLanguage() = context.resources.configuration.locales[0].language

    fun getConfig(): QueryPluginConfig? {
        val configBundle = try {
            context.contentResolver.call(
                Uri.Builder()
                    .scheme("content")
                    .authority(pluginAuthority)
                    .build(),
                PluginContract.Methods.GetConfig,
                null,
                null
            ) ?: return null
        } catch (e: Exception) {
            Log.e("MM20", "Plugin $pluginAuthority threw exception", e)
            return null
        }
        return QueryPluginConfig(configBundle)
    }

    private fun uri(path: String): Uri.Builder = Uri.Builder()
        .scheme("content")
        .authority(pluginAuthority)
        .path(path)
        .appendQueryParameter(SearchPluginContract.Params.Lang, getLanguage())

    suspend fun search(query: TQuery, allowNetwork: Boolean): List<TResult> {
        val uri = uri(SearchPluginContract.Paths.Search)
            .appendQueryParameters(query)
            .appendQueryParameter(SearchPluginContract.Params.AllowNetwork, allowNetwork.toString())
            .build()
        return queryProvider(uri) { getData().orEmpty() }.getOrDefault(emptyList())
    }

    suspend fun get(id: String): Result<TResult?> {
        val uri = uri(SearchPluginContract.Paths.Root).appendPath(id).build()
        return queryProvider(uri) { readItem() }
    }

    suspend fun refresh(item: TResult, lastUpdate: Long): UpdateResult<TResult> {
        val uri = uri(SearchPluginContract.Paths.Refresh)
            .appendQueryParameter(SearchPluginContract.Params.UpdatedAt, lastUpdate.toString())
            .build()
        return queryProvider<UpdateResult<TResult>>(uri, item.toBundle()) {
            if (extras?.getBoolean(SearchPluginContract.Extras.NotUpdated) == true) {
                UpdateResult.Unchanged
            } else {
                val refreshed = readItem()
                if (refreshed == null) UpdateResult.PermanentlyUnavailable()
                else UpdateResult.Success(refreshed)
            }
        }.getOrElse { UpdateResult.TemporarilyUnavailable(it) }
    }

    // The SDK returns an empty cursor when the item no longer exists. A row we cannot
    // decode (including an unavailable plugin config) is a failed read and can be retried.
    private fun Cursor.readItem(): TResult? {
        if (count == 0) return null
        return checkNotNull(getData()?.firstOrNull()) { "Invalid item from $pluginAuthority" }
    }

    private suspend fun <T> queryProvider(
        uri: Uri,
        args: Bundle? = null,
        read: Cursor.() -> T,
    ): Result<T> = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            val result = try {
                val cursor = checkNotNull(context.contentResolver.query(uri, null, args, signal)) {
                    "Plugin $pluginAuthority returned a null cursor"
                }
                Result.success(cursor.use { it.read() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MM20", "Could not read from plugin $pluginAuthority", e)
                Result.failure(e)
            }
            continuation.resume(result)
        }
    }

    protected abstract fun Uri.Builder.appendQueryParameters(query: TQuery): Uri.Builder

    protected abstract fun Cursor.getData(): List<TResult>?

    protected abstract fun TResult.toBundle(): Bundle
}
