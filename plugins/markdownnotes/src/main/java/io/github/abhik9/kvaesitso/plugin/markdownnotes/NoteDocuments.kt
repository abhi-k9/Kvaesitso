package io.github.abhik9.kvaesitso.plugin.markdownnotes

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.runBlocking
import java.io.FileNotFoundException

/** A viewer receives a temporary read grant to one result. Recheck the selected tree on every open. */
class NoteDocuments : ContentProvider() {
    override fun onCreate() = true

    private fun note(uri: Uri): Note {
        val parts = uri.pathSegments
        if (parts.size != 2 || parts[0] != "note") throw FileNotFoundException()
        val context = requireNotNull(context)
        return runBlocking { NotesIndex.read(context)[Uri.parse(parts[1])] } ?: throw FileNotFoundException()
    }

    override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("Read access only")
        return requireNotNull(context).contentResolver.openFileDescriptor(note(uri).uri, "r")
            ?: throw FileNotFoundException()
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?): MatrixCursor {
        val note = note(uri)
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(columns, 1).apply {
            addRow(columns.map {
                when (it) {
                    OpenableColumns.DISPLAY_NAME -> note.filename
                    OpenableColumns.SIZE -> note.size
                    else -> null
                }
            })
        }
    }

    override fun getType(uri: Uri) = "text/markdown"
    override fun insert(uri: Uri, values: ContentValues?): Uri = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
}
