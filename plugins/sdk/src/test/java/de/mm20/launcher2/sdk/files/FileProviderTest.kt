package de.mm20.launcher2.sdk.files

import android.os.Bundle
import de.mm20.launcher2.plugin.config.QueryPluginConfig
import de.mm20.launcher2.plugin.contracts.FilePluginContract.FileColumns
import de.mm20.launcher2.plugin.data.set
import de.mm20.launcher2.plugin.data.withColumns
import de.mm20.launcher2.sdk.base.SearchParams
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileProviderTest {
    private val provider = object : FileProvider(QueryPluginConfig()) {
        override suspend fun search(query: String, params: SearchParams) = emptyList<File>()
    }

    @Test
    fun refreshBundleAndResultCursorPreserveFileAndDirectoryFlags() {
        for (flag in listOf(true, false, null)) {
            val bundle = Bundle().apply {
                set(FileColumns.Id, "item")
                set(FileColumns.DisplayName, "Item")
                set(FileColumns.MimeType, "application/octet-stream")
                set(FileColumns.ContentUri, "content://files/item")
                set(FileColumns.IsDirectory, flag)
            }
            with(provider) {
                val item = checkNotNull(bundle.toResult())
                assertEquals(flag == true, item.isDirectory)
                listOf(item).toCursor().use { cursor ->
                    cursor.moveToFirst()
                    cursor.withColumns(FileColumns) {
                        assertEquals(flag == true, cursor[FileColumns.IsDirectory])
                    }
                }
            }
        }
    }
}
