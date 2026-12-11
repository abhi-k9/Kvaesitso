package de.mm20.launcher2.data.plugins

import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import de.mm20.launcher2.database.AppDatabase
import de.mm20.launcher2.plugin.Plugin
import de.mm20.launcher2.plugin.PluginType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PluginDiscoveryTest {
    private lateinit var db: AppDatabase
    private lateinit var repository: PluginRepositoryImpl

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .setDriver(AndroidSQLiteDriver())
            .addCallback(object : RoomDatabase.Callback() {
                override suspend fun onCreate(connection: SQLiteConnection) {
                    connection.execSQL("""
                        CREATE TRIGGER fail_insert BEFORE INSERT ON Plugins WHEN NEW.label = 'fail'
                        BEGIN SELECT RAISE(ABORT, 'failed scan'); END
                    """.trimIndent())
                }
            })
            .build()
        repository = PluginRepositoryImpl(db.pluginDao())
    }

    @After
    fun tearDown() = db.close()

    private fun provider(authority: String, pkg: String = "notes") = Plugin(
        authority = authority, packageName = pkg, className = "Provider",
        label = authority, type = PluginType.FileSearch, enabled = false,
    )

    @Test
    fun aToggleDuringDiscoveryAppliesToCurrentAndNewAuthorities() = runBlocking {
        val old = provider("files")
        val removed = provider("removed")
        repository.reconcile(listOf(old, removed), emptyMap())

        // The scan started before the user enabled the package.
        val renamed = old.copy(label = "Renamed")
        val extra = provider("markdown")
        val other = provider("other", "other.package")
        val scan = listOf(renamed, extra, other)
        repository.setPackageEnabled("notes", true)
        repository.reconcile(scan, emptyMap())
        assertEquals(setOf(renamed.copy(enabled = true), extra.copy(enabled = true), other),
            repository.findMany().first().toSet())

        // A disable after discovery must also cover the newly discovered authority.
        repository.setPackageEnabled("notes", false)
        repository.reconcile(scan, emptyMap())
        assertEquals(scan.toSet(), repository.findMany().first().toSet())
    }

    @Test
    fun installedUnresponsiveProviderRecoversAndANewOwnerStartsDisabled() = runBlocking {
        val old = provider("files")
        repository.reconcile(listOf(old), emptyMap())
        repository.setPackageEnabled("notes", true)
        repository.reconcile(emptyList(), mapOf("files" to "notes"))
        assertEquals(old.copy(enabled = true), repository.get("files").first())
        repository.reconcile(listOf(old), emptyMap())
        assertEquals(old.copy(enabled = true), repository.get("files").first())

        val replacement = old.copy(packageName = "different")
        repository.reconcile(listOf(replacement), emptyMap())
        assertEquals(replacement, repository.get("files").first())
        repository.reconcile(emptyList(), emptyMap())
        assertTrue(repository.findMany().first().isEmpty())
    }

    @Test
    fun failedScanRollsBackRemovalsAndPartialWrites() = runBlocking {
        val old = provider("old")
        repository.reconcile(listOf(old), emptyMap())
        repository.setPackageEnabled("notes", true)
        val result = runCatching {
            repository.reconcile(listOf(provider("added"), provider("bad").copy(label = "fail")), emptyMap())
        }
        assertTrue(result.isFailure)
        assertEquals(listOf(old.copy(enabled = true)), repository.findMany().first())
    }
}
