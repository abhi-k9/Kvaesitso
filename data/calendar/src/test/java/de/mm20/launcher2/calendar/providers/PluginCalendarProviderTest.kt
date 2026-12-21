package de.mm20.launcher2.calendar.providers

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import de.mm20.launcher2.plugin.contracts.PluginContract
import de.mm20.launcher2.plugin.contracts.SearchPluginContract
import de.mm20.launcher2.search.UpdateResult
import de.mm20.launcher2.calendar.CalendarRepositoryImpl
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.preferences.search.CalendarSearchSettings
import de.mm20.launcher2.plugin.Plugin
import de.mm20.launcher2.plugin.PluginType
import de.mm20.launcher2.plugin.PluginRepository
import io.mockk.mockk
import io.mockk.every
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PluginCalendarProviderTest {
    class CalendarPlugin : ContentProvider() {
        var config: Bundle? = Bundle()
        var response: () -> Cursor? = { events(1, 0) }

        override fun onCreate() = true
        override fun call(method: String, arg: String?, extras: Bundle?): Bundle? =
            if (method == PluginContract.Methods.GetConfig) config else null

        override fun query(
            uri: Uri, projection: Array<out String>?, selection: String?,
            selectionArgs: Array<out String>?, sortOrder: String?,
        ): Cursor? = response()

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(
            uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?,
        ) = 0
    }

    private lateinit var plugin: CalendarPlugin
    private lateinit var host: PluginCalendarProvider

    @Before
    fun setUp() {
        val authority = "calendar.test"
        plugin = Robolectric.buildContentProvider(CalendarPlugin::class.java).create(authority).get()
        host = PluginCalendarProvider(RuntimeEnvironment.getApplication(), authority)
    }

    @Test
    fun allDayFilterWorksWithExistingPluginsAndKeepsTimedEvents() = runBlocking {
        assertEquals(listOf("Event 1", "Event 0"), host.search(excludeAllDayEvents = false).map { it.label })
        assertEquals(listOf("Event 1"), host.search(excludeAllDayEvents = true).map { it.label })
    }

    @Test
    fun refreshDistinguishesAnUpdateNoChangeAndRemoval() = runBlocking {
        val saved = host.get("event-1").getOrThrow()!!
        plugin.response = { events(1, title = "Updated") }
        assertEquals("Updated", (host.refresh(saved, 0) as UpdateResult.Success).result.label)

        plugin.response = { events().apply {
            extras = Bundle().apply { putBoolean(SearchPluginContract.Extras.NotUpdated, true) }
        } }
        assertEquals(UpdateResult.Unchanged, host.refresh(saved, 0))

        plugin.response = { events() }
        assertTrue(host.refresh(saved, 0) is UpdateResult.PermanentlyUnavailable)
        assertNull(host.get("deleted").getOrThrow())
    }

    @Test
    fun failedCalendarListReadClosesTheCursorAndAllowsRetry() = runBlocking {
        val broken = object : MatrixCursor(arrayOf("id")) {
            override fun onMove(oldPosition: Int, newPosition: Int): Boolean {
                throw IllegalStateException("Provider disconnected")
            }
        }.apply { addRow(arrayOf("broken")) }
        plugin.response = { broken }
        assertTrue(host.getCalendarLists().isEmpty())
        assertTrue(broken.isClosed)

        plugin.response = {
            MatrixCursor(arrayOf("id", "name", "content_types")).apply {
                addRow(arrayOf("work", "Work", "[]"))
            }
        }
        assertEquals("calendar.test:work", host.getCalendarLists().single().id)
    }

    @Test
    fun configAndDecodeFailuresPreserveSavedCopiesAndReferences() = runBlocking {
        val saved = host.get("event-1").getOrThrow()!!
        plugin.config = null
        assertTrue(host.refresh(saved, 0) is UpdateResult.TemporarilyUnavailable)
        assertTrue(host.get(saved.id).isFailure)

        plugin.config = Bundle()
        plugin.response = { MatrixCursor(arrayOf("id")).apply { addRow(arrayOf("invalid")) } }
        assertTrue(host.refresh(saved, 0) is UpdateResult.TemporarilyUnavailable)
        assertTrue(host.get(saved.id).isFailure)

        plugin.response = { null }
        assertTrue(host.refresh(saved, 0) is UpdateResult.TemporarilyUnavailable)
        assertTrue(host.get(saved.id).isFailure)
        plugin.response = { throw IllegalStateException("Provider unavailable") }
        assertTrue(host.refresh(saved, 0) is UpdateResult.TemporarilyUnavailable)
    }

    @Test
    fun packageAndSearchSwitchesControlAnActiveQuery() = runBlocking {
        val authority = "calendar.test"
        val permissions = mockk<PermissionsManager> { every { hasPermission(any()) } returns flowOf(false) }
        val selected = MutableStateFlow(setOf(authority))
        val settings = mockk<CalendarSearchSettings> {
            every { providers } returns selected
            every { excludedCalendars } returns flowOf(emptySet())
        }
        val enabled = MutableStateFlow(emptyList<Plugin>())
        val inventory = mockk<PluginRepository> {
            every { findMany(PluginType.Calendar, true, null) } returns enabled
        }
        val repo = CalendarRepositoryImpl(RuntimeEnvironment.getApplication(), permissions, inventory, settings)
        var queries = 0
        plugin.response = {
            queries++
            events(1)
        }
        var received = false
        withTimeout(5000) {
            repo.search("any", false).onEach { results ->
                if (enabled.value.isEmpty()) {
                    assertTrue(results.isEmpty())
                    assertEquals(0, queries)
                    enabled.value = listOf(Plugin(true, "Calendar", packageName = "calendar",
                        className = "CalendarPlugin", type = PluginType.Calendar, authority = authority))
                } else if (results.isNotEmpty()) {
                    received = true
                    selected.value = emptySet()
                }
            }.first { received && it.isEmpty() }
        }
        assertEquals(1, queries)
    }

    companion object {
        private fun events(vararg includeTime: Int, title: String? = null): MatrixCursor =
            MatrixCursor(arrayOf("id", "title", "uri", "end_time", "include_time")).apply {
                for (flag in includeTime) {
                    addRow(arrayOf<Any>("event-$flag", title ?: "Event $flag", "content://calendar/$flag", 100L, flag))
                }
            }
    }
}
