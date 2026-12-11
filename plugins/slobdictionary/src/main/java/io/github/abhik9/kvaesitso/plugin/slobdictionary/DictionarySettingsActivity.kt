package io.github.abhik9.kvaesitso.plugin.slobdictionary

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

class DictionarySettingsActivity : Activity() {
    private val scope: CoroutineScope = MainScope()
    private lateinit var status: TextView
    private lateinit var choose: Button
    private lateinit var remove: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        status = TextView(this)
        choose = Button(this).apply {
            setText(R.string.choose_dictionary)
            setOnClickListener {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }, PickFile)
            }
        }
        remove = Button(this).apply {
            setText(R.string.remove_dictionary)
            setOnClickListener { update { DictionaryStore.remove(this@DictionarySettingsActivity) } }
        }
        layout.addView(status)
        layout.addView(choose)
        layout.addView(remove)
        setContentView(layout)
        update {}
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (requestCode != PickFile || resultCode != RESULT_OK) return
        status.setText(R.string.importing)
        update {
            val input = contentResolver.openInputStream(uri) ?: throw IOException()
            input.use { DictionaryStore.importFile(this, it) }
        }
    }

    private fun update(change: suspend () -> Unit) {
        choose.isEnabled = false
        remove.isEnabled = false
        scope.launch {
            try {
                val message = withContext(Dispatchers.IO) {
                    change()
                    if (DictionaryStore.installed(this@DictionarySettingsActivity)) {
                        DictionaryStore.read(this@DictionarySettingsActivity) {
                            getString(R.string.active_dictionary, it.label.ifBlank { it.uuid.toString() })
                        }
                    } else getString(R.string.import_help)
                }
                status.text = message
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status.setText(R.string.import_error)
            } finally {
                choose.isEnabled = true
                remove.isEnabled = DictionaryStore.installed(this@DictionarySettingsActivity)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object { const val PickFile = 1 }
}
