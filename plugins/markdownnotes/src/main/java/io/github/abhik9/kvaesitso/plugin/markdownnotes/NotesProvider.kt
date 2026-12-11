package io.github.abhik9.kvaesitso.plugin.markdownnotes

import android.content.Context
import android.content.Intent
import android.net.Uri
import de.mm20.launcher2.plugin.config.QueryPluginConfig
import de.mm20.launcher2.plugin.config.StorageStrategy
import de.mm20.launcher2.sdk.PluginState
import de.mm20.launcher2.sdk.base.GetParams
import de.mm20.launcher2.sdk.base.SearchParams
import de.mm20.launcher2.sdk.files.File
import de.mm20.launcher2.sdk.files.FileProvider

class NotesProvider : FileProvider(QueryPluginConfig(storageStrategy = StorageStrategy.StoreReference)) {
    override suspend fun getPluginState(): PluginState {
        val context = requireNotNull(context)
        val tree = NotesIndex.selected(context)
        return if (tree != null && NotesIndex.accessible(context, tree)) PluginState.Ready()
        else PluginState.SetupRequired(Intent(context, FolderActivity::class.java), context.getString(R.string.choose))
    }

    override suspend fun search(query: String, params: SearchParams): List<File> {
        val context = context ?: return emptyList()
        // Binder caller identity is available before the first suspension.
        val caller = callingPackage ?: return emptyList()
        val words = queryWords(query)
        if (words.isEmpty()) return emptyList()
        return NotesIndex.read(context).values.mapNotNull { note ->
            note.metadata.rank(words, note.filename)?.let { it to note }
        }.sortedWith(compareBy({ it.first }, { it.second.metadata.title }, { it.second.uri.toString() }))
            .take(50).map { (_, note) -> result(context, caller, note) }
    }

    override suspend fun get(id: String, params: GetParams): File? {
        val context = context ?: return null
        val caller = callingPackage ?: return null
        return NotesIndex.read(context)[Uri.parse(id)]?.let { result(context, caller, it) }
    }

    private fun result(context: Context, caller: String, note: Note): File {
        // The SDK authenticates the caller before invoking search/get. Share just this note.
        val uri = Uri.Builder().scheme("content").authority(context.packageName + ".documents")
            .appendPath("note").appendPath(note.uri.toString()).build()
        context.grantUriPermission(caller, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return File(id = note.uri.toString(), uri = uri, displayName = note.metadata.title,
            mimeType = "text/markdown", size = note.size, path = listOf(note.folder, note.filename)
                .filter(String::isNotEmpty).joinToString("/"), isDirectory = false)
    }
}
