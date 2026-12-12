package io.github.abhik9.kvaesitso.plugin.markdownnotes

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

internal data class Note(
    val uri: Uri,
    val filename: String,
    val folder: String,
    val size: Long,
    val modified: Long,
    val metadata: Markdown,
)

internal object NotesIndex {
    private const val FolderKey = "tree"
    private const val MaxAge = 60_000L
    // Reuse metadata for unchanged documents when checking for edits after a minute.
    private val scanLock = Mutex()
    private data class Snapshot(
        val tree: Uri,
        val time: Long,
        val notes: Map<Uri, Note>,
        val incomplete: Boolean,
    )

    @Volatile private var snapshot: Snapshot? = null
    private fun prefs(context: Context) = context.getSharedPreferences("notes", Context.MODE_PRIVATE)

    fun selected(context: Context): Uri? = prefs(context).getString(FolderKey, null)?.let(Uri::parse)

    fun accessible(context: Context, tree: Uri): Boolean =
        context.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isReadPermission }

    /** Acquire the new grant before dropping the previous one so a failed picker leaves it usable. */
    fun select(context: Context, tree: Uri?) {
        val previous = selected(context)
        if (tree != null) context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        prefs(context).edit().putString(FolderKey, tree?.toString()).apply()
        snapshot = null
        if (previous != null && previous != tree) {
            val sharedNotes = Uri.Builder().scheme("content").authority(context.packageName + ".documents")
                .appendPath("note").build()
            context.revokeUriPermission(sharedNotes, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (previous != null && previous != tree && accessible(context, previous)) {
            context.contentResolver.releasePersistableUriPermission(previous, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun read(context: Context, force: Boolean = false): Map<Uri, Note> =
        load(context, force)?.notes.orEmpty()

    /**
     * A successful empty get tells the launcher to drop a saved reference permanently. Only a
     * complete listing of the original tree can establish that the note really disappeared.
     */
    suspend fun lookup(context: Context, uri: Uri): Note? {
        val index = load(context, false) ?: throw IOException("Folder unavailable")
        if (uri.authority != index.tree.authority || !DocumentsContract.isTreeUri(uri) ||
            DocumentsContract.getTreeDocumentId(uri) != DocumentsContract.getTreeDocumentId(index.tree)
        ) throw IOException("Different folder selected")
        return index.notes[uri] ?: if (index.incomplete) throw IOException("Incomplete folder listing") else null
    }

    private suspend fun load(context: Context, force: Boolean): Snapshot? = withContext(Dispatchers.IO) {
        scanLock.withLock {
            val tree = selected(context) ?: return@withLock null
            if (!accessible(context, tree)) return@withLock null
            val previous = snapshot?.takeIf { it.tree == tree }
            if (!force && previous != null && SystemClock.elapsedRealtime() - previous.time < MaxAge) {
                return@withLock previous
            }
            val index = scan(context, tree, if (force) emptyMap() else previous?.notes.orEmpty())
            if (tree != selected(context) || !accessible(context, tree)) return@withLock null
            snapshot = index
            index
        }
    }

    private suspend fun scan(context: Context, tree: Uri, previous: Map<Uri, Note>): Snapshot {
        var incomplete = false
        val resolver = context.contentResolver
        val folders = ArrayDeque<Pair<String, String>>()
        folders.add(DocumentsContract.getTreeDocumentId(tree) to "")
        val seen = HashSet<String>()
        val notes = mutableMapOf<Uri, Note>()
        val projection = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
        val job = currentCoroutineContext()
        while (folders.isNotEmpty()) {
            job.ensureActive()
            val (parent, path) = folders.removeFirst()
            if (!seen.add(parent)) continue
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
            val cursor = resolver.query(children, projection, null, null, null) ?: throw IOException("Folder unavailable")
            cursor.use {
                val extras = it.extras
                if (extras.getBoolean(DocumentsContract.EXTRA_LOADING) ||
                    extras.containsKey(DocumentsContract.EXTRA_ERROR)
                ) incomplete = true
                while (it.moveToNext()) {
                    job.ensureActive()
                    if (it.isNull(0) || it.isNull(1)) {
                        incomplete = true
                        continue
                    }
                    val id = it.getString(0)
                    val name = it.getString(1)
                    if (it.getString(2) == Document.MIME_TYPE_DIR) {
                        folders.add(id to if (path.isEmpty()) name else "$path/$name")
                        continue
                    }
                    if (!name.endsWith(".md", true) && !name.endsWith(".markdown", true)) continue
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    val size = it.getLong(3)
                    val modified = it.getLong(4)
                    val existing = previous[uri]
                    val metadata = if (modified > 0 && existing?.modified == modified &&
                        existing.size == size && existing.filename == name) existing.metadata else try {
                        resolver.openInputStream(uri)?.bufferedReader()?.useLines { lines ->
                            readMarkdown(lines.onEach { job.ensureActive() }, name)
                        } ?: throw IOException("Note unavailable")
                    } catch (_: IOException) {
                        incomplete = true
                        continue // A document may disappear between listing and opening it.
                    }
                    notes[uri] = Note(uri, name, path, size, modified, metadata)
                }
            }
        }
        return Snapshot(tree, SystemClock.elapsedRealtime(), notes, incomplete)
    }
}
