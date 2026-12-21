package io.github.abhik9.kvaesitso.plugin.slobdictionary

import android.app.Activity
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class EntryActivity : Activity() {
    private val scope = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = TextView(this).apply {
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
            setTextIsSelectable(true)
            textSize = 18f
        }
        setContentView(ScrollView(this).apply { addView(text) })
        val uri = intent.data
        scope.launch {
            val entry = try {
                withContext(Dispatchers.IO) {
                    if (uri?.scheme != "kvaesitso-dictionary" || uri.authority != packageName ||
                        uri.pathSegments.size != 2) return@withContext null
                    val index = uri.pathSegments[1].toIntOrNull() ?: return@withContext null
                    DictionaryStore.read(this@EntryActivity) {
                        if (it.uuid.toString() == uri.pathSegments[0]) it.get(index) { ensureActive() } else null
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            title = entry?.title ?: getString(R.string.app_name)
            text.text = entry?.body ?: getString(R.string.entry_unavailable)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
