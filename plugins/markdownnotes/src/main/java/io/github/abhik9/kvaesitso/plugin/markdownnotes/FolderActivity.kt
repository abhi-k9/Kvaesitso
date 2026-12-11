package io.github.abhik9.kvaesitso.plugin.markdownnotes

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.DocumentsContract
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.IOException

class FolderActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var scan: Job? = null
    private lateinit var status: TextView
    private lateinit var folder: TextView
    private lateinit var choose: Button
    private lateinit var refresh: Button
    private lateinit var remove: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.plugin_label)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (16 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding, padding, padding)
        }
        folder = TextView(this).also { content.addView(it) }
        status = TextView(this).also {
            it.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            content.addView(it)
        }
        fun button(label: Int, action: () -> Unit) = Button(this).apply {
            setText(label)
            setOnClickListener { action() }
            content.addView(this)
        }
        choose = button(R.string.choose) {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            val initial = NotesIndex.selected(this) ?: DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents", "primary:Documents")
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, initial)
            startActivityForResult(intent, PickFolder)
        }
        refresh = button(R.string.rescan) { showFolder(force = true) }
        remove = button(R.string.remove) { NotesIndex.select(this, null); showFolder() }
        setContentView(ScrollView(this).apply {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                setOnApplyWindowInsetsListener { view, insets ->
                    val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                    insets
                }
            }
            addView(content)
        })
    }

    override fun onResume() {
        super.onResume()
        showFolder()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PickFolder || resultCode != RESULT_OK) return
        val tree = data?.data ?: return
        try {
            NotesIndex.select(this, tree)
        } catch (_: SecurityException) {
            android.widget.Toast.makeText(this, R.string.lost_access, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private fun showFolder(force: Boolean = false) {
        scan?.cancel()
        val tree = NotesIndex.selected(this)
        val accessible = tree != null && NotesIndex.accessible(this, tree)
        choose.setText(if (tree == null) R.string.choose else R.string.change)
        remove.visibility = if (tree != null) View.VISIBLE else View.GONE
        refresh.visibility = if (accessible) View.VISIBLE else View.GONE
        folder.text = tree?.let { DocumentsContract.getTreeDocumentId(it) }.orEmpty()
        if (!accessible) {
            status.setText(if (tree == null) R.string.select_hint else R.string.lost_access)
            return
        }
        status.setText(R.string.scanning)
        refresh.isEnabled = false
        scan = scope.launch {
            try {
                val size = NotesIndex.read(this@FolderActivity, force).size
                status.text = resources.getQuantityString(R.plurals.indexed, size, size)
            } catch (_: IOException) {
                status.setText(R.string.read_failed)
            } catch (_: SecurityException) {
                status.setText(R.string.lost_access)
            } catch (_: IllegalArgumentException) {
                status.setText(R.string.read_failed)
            } finally {
                refresh.isEnabled = true
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val PickFolder = 1
    }
}
