package de.mm20.launcher2.ui.launcher.widgets.notes

import de.mm20.launcher2.widgets.NotesWidgetConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class NoteSyncTest {
    private val pending = NotesWidgetConfig(storedText = "draft", linkedFile = "content://notes/a")
    private val synced = pending.copy(lastSyncSuccessful = true)

    @Test fun failedReadsAreDistinctFromAnEmptyFile() {
        assertEquals(NoteSyncAction.ReadError, noteSyncAction(synced, null))
        assertEquals(NoteSyncAction.ReadError, noteSyncAction(pending, null))
        assertEquals(NoteSyncAction.AcceptFile, noteSyncAction(synced, ""))
        assertEquals(NoteSyncAction.WriteLocal, noteSyncAction(pending, ""))
    }

    @Test fun externalEditsAreNeverWrittenBackOnRead() {
        assertEquals(NoteSyncAction.AcceptFile, noteSyncAction(synced, "external"))
        assertEquals(NoteSyncAction.AcceptFile, noteSyncAction(pending, "draft"))
        assertEquals(NoteSyncAction.Conflict, noteSyncAction(pending, "external"))
        assertEquals(NoteSyncAction.Conflict, noteSyncAction(pending, " "))
    }
}
