package io.github.abhik9.kvaesitso.plugin.markdownnotes

import android.content.Context
import android.net.Uri
import de.mm20.launcher2.sdk.permissions.PluginPermissionManager
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoteReferenceTest {
    @Test fun missingFolderPermissionDoesNotDeleteReference() {
        val context = RuntimeEnvironment.getApplication()
        val authority = context.packageName + ".search"
        val provider = Robolectric.buildContentProvider(NotesProvider::class.java).create(authority).get()
        val folder = Uri.parse("content://test.storage/tree/folder")
        context.getSharedPreferences("notes", Context.MODE_PRIVATE).edit().putString("tree", folder.toString()).commit()
        shadowOf(provider).setCallingPackage("launcher.test")
        PluginPermissionManager(context).grantPermission("launcher.test")
        assertEquals(folder, NotesIndex.selected(context))
        assertFalse(NotesIndex.accessible(context, folder))
        val uri = Uri.parse("content://$authority/root").buildUpon().appendPath("$folder/document/foo.md").build()
        val result = runCatching { provider.query(uri, null, null, null)?.use { it.count } }
        assertTrue("A missing grant must signal a retryable lookup failure", result.getOrNull() == null)
    }

    @Test fun bestNotesRetainsTheHighestRankedMatchesInStableOrder() = kotlinx.coroutines.runBlocking {
        val notes = (99 downTo 0).map {
            val name = "page-$it.md"
            Note(Uri.parse("content://storage/$it"), name, "", 0, 0,
                Markdown("page-$it", emptyList(), setOf("red")))
        }
        assertEquals(notes.sortedBy { it.metadata.title }.take(50), bestNotes(notes, listOf("#red")))
    }
}
