package io.github.abhik9.kvaesitso.plugin.slobdictionary

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import de.mm20.launcher2.sdk.permissions.PluginPermissionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class DictionaryIntegrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val provider = "content://${context.packageName}.search"

    private suspend fun importFile(name: String) {
        instrumentation.context.assets.open("$name.slob").use { DictionaryStore.importFile(context, it) }
    }

    @After fun cleanUp() = runBlocking {
        PluginPermissionManager(context).revokePermission("com.android.shell")
        DictionaryStore.remove(context)
    }

    @Test fun readsReferenceWriterFixturesAcrossCompressionModes() = runBlocking {
        for (codec in listOf("plain", "zlib", "bz2", "lzma2")) {
            importFile(codec)
            DictionaryStore.read(context) { reader ->
                assertEquals("Mini dictionary", reader.label)
                val hits = reader.search("CAFE") {}
                assertEquals(listOf("Café", "cafeteria"), hits.map { it.title })
                assertEquals("A small coffeehouse.", hits.first().body)
                assertEquals(hits.first().body, reader.search("coffee") {}.single().body)
                assertEquals(hits.first(), reader.get(hits.first().index))
                assertTrue(reader.search("no-such-headword") {}.isEmpty())
                val long = reader.search("length") {}.single()
                assertEquals(360, long.body.length)
                assertTrue(reader.get(long.index)!!.body.length > long.body.length)
            }
        }
    }

    @Test fun cancelledLookupLeavesTheDictionaryReadable() = runBlocking {
        importFile("lzma2")
        DictionaryStore.read(context) { reader ->
            var checks = 0
            val failure = runCatching {
                reader.get(0) {
                    if (++checks == 2) throw CancellationException()
                }
            }.exceptionOrNull()
            assertTrue(failure is CancellationException)
            assertNotNull(reader.get(0))
        }
    }

    @Test fun invalidImportKeepsExistingDictionary() = runBlocking {
        importFile("lzma2")
        val original = DictionaryStore.read(context) { it.uuid }
        val fixture = instrumentation.context.assets.open("zlib.slob").use { it.readBytes() }
        for (bad in listOf(byteArrayOf(1, 2), fixture.copyOf(fixture.size - 1))) {
            val error = runCatching { DictionaryStore.importFile(context, bad.inputStream()) }.exceptionOrNull()
            assertTrue(error is IOException)
            assertEquals(original, DictionaryStore.read(context) { it.uuid })
        }
    }

    @Test fun permissionsOfflineSearchPinsAndOpeningUseTheSameEntry() = runBlocking {
        assertEquals(PackageManager.PERMISSION_DENIED,
            context.packageManager.checkPermission(android.Manifest.permission.INTERNET, context.packageName))
        importFile("lzma2")
        val grant = PluginPermissionManager(context)
        val search = "content query --uri '$provider/search?query=CAFE&network=false'"
        assertTrue(device.executeShellCommand("content call --uri '$provider' --method getType").contains("ArticleSearch"))
        grant.revokePermission("com.android.shell")
        assertFalse(device.executeShellCommand(search).contains("A small coffeehouse."))
        grant.grantPermission("com.android.shell")
        val rows = device.executeShellCommand(search)
        assertTrue(rows, rows.contains("A small coffeehouse."))
        val id = DictionaryStore.read(context) { reader ->
            "${reader.uuid}/${reader.search("café") {}.first().index}"
        }
        val get = "content query --uri '$provider/root/${Uri.encode(id)}'"
        assertTrue(device.executeShellCommand(get).contains("Mini dictionary"))

        val uri = Uri.parse("kvaesitso-dictionary://${context.packageName}/$id")
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        assertTrue(device.wait(Until.hasObject(By.text("A small coffeehouse.")), 10000))

        importFile("plain") // Different UUID at the same reference index.
        assertFalse(device.executeShellCommand(get).contains("A small coffeehouse."))
        assertTrue(device.executeShellCommand(search).contains("A small coffeehouse."))
        importFile("lzma2")
        assertTrue(device.executeShellCommand(get).contains("A small coffeehouse."))
    }
}
