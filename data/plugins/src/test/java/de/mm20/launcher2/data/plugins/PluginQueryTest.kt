package de.mm20.launcher2.data.plugins

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import de.mm20.launcher2.plugin.PluginApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PluginQueryTest {
    class Provider : ContentProvider() {
        lateinit var lastCursor: MatrixCursor

        override fun onCreate() = true
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

        override fun query(
            uri: Uri, projection: Array<out String>?, selection: String?,
            selectionArgs: Array<out String>?, sortOrder: String?,
        ): Cursor? {
            if (uri.lastPathSegment == "offline") return null
            lastCursor = MatrixCursor(arrayOf("title"))
            return lastCursor
        }
    }

    @Test
    fun distinguishesEmptyFromFailureAndClosesEveryCursor() = runBlocking {
        val provider = Robolectric.buildContentProvider(Provider::class.java).create("example.plugin").get()
        val api = PluginApi("example.plugin", RuntimeEnvironment.getApplication().contentResolver)
        val uri = Uri.parse("content://example.plugin/search")
        assertEquals(0, api.query(uri) { count }.getOrThrow())
        assertTrue(provider.lastCursor.isClosed)
        assertTrue(api.query(Uri.parse("content://example.plugin/offline")) { count }.isFailure)
        assertTrue(api.query<Int>(uri) { getColumnIndexOrThrow("missing") }.isFailure)
        assertTrue(provider.lastCursor.isClosed)
        try {
            api.query<Int>(uri) { throw CancellationException() }
            fail("Cancellation was swallowed")
        } catch (_: CancellationException) {
            assertTrue(provider.lastCursor.isClosed)
        }
    }
}
