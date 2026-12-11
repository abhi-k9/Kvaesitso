package io.github.abhik9.kvaesitso.plugin.markdownnotes

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import de.mm20.launcher2.sdk.permissions.PluginPermissionManager
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

@RunWith(AndroidJUnit4::class)
class NotesIntegrationTest {
    @Test fun chosenFolderSharesOnlyIndexedNotesAndDisconnectInvalidatesResult() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        val name = "NotesTest" + System.currentTimeMillis()
        val directory = "/sdcard/Documents/$name"
        fun tap(label: String) {
            val node = device.wait(Until.findObject(By.text(Pattern.compile(Pattern.quote(label), Pattern.CASE_INSENSITIVE))), 12000)
            requireNotNull(node) { "Missing control: $label" }.click()
        }
        val granted = PluginPermissionManager(context)
        val query = "content query --uri 'content://${context.packageName}.search/search?query=boarding' --projection display_name"
        try {
            device.executeShellCommand("mkdir -p $directory/sub")
            device.executeShellCommand("echo '# Train trip' > $directory/sub/trip.md")
            device.executeShellCommand("echo '## Boarding pass' >> $directory/sub/trip.md")
            device.executeShellCommand("echo 'Private attachment' > $directory/sub/attachment.txt")
            context.startActivity(Intent(context, FolderActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            tap("Choose notes folder")
            tap(name)
            tap("Use this folder")
            tap("Allow")
            assertTrue(device.wait(Until.hasObject(By.text("1 note indexed")), 20000))
            granted.grantPermission("com.android.shell")
            assertTrue(device.executeShellCommand(query).contains("Train trip"))

            val tree = requireNotNull(NotesIndex.selected(context))
            fun document(filename: String): Uri {
                val child = DocumentsContract.buildDocumentUriUsingTree(tree, "primary:Documents/$name/sub/$filename")
                return Uri.Builder().scheme("content").authority(context.packageName + ".documents")
                    .appendPath("note").appendPath(child.toString()).build()
            }
            val result = document("trip.md")
            assertTrue(device.executeShellCommand("content read --uri '$result'").contains("Boarding pass"))
            assertFalse(device.executeShellCommand("content read --uri '${document("attachment.txt")}'").contains("Private attachment"))
            tap("Disconnect folder")
            assertTrue(device.wait(Until.hasObject(By.text(context.getString(R.string.select_hint))), 10000))
            assertFalse(device.executeShellCommand("content read --uri '$result'").contains("Boarding pass"))
        } finally {
            granted.revokePermission("com.android.shell")
            NotesIndex.select(context, null)
            device.executeShellCommand("rm -r $directory")
        }
    }
}
