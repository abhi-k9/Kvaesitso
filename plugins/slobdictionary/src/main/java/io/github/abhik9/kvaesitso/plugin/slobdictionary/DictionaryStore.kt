package io.github.abhik9.kvaesitso.plugin.slobdictionary

import android.content.Context
import android.system.Os
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile

internal object DictionaryStore {
    private val changes = Mutex()
    private fun file(context: Context) = File(context.filesDir, "dictionary.slob")

    fun installed(context: Context) = file(context).isFile

    fun <T> read(context: Context, block: (SlobReader) -> T): T =
        RandomAccessFile(file(context), "r").use { block(SlobReader(it)) }

    suspend fun importFile(context: Context, input: InputStream) = withContext(Dispatchers.IO) {
        changes.withLock {
            val temp = File.createTempFile("dictionary-", ".tmp", context.filesDir)
            try {
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                    }
                    output.fd.sync()
                }
                RandomAccessFile(temp, "r").use { SlobReader(it) }
                currentCoroutineContext().ensureActive()
                Os.rename(temp.path, file(context).path)
            } finally {
                temp.delete()
            }
        }
    }

    suspend fun remove(context: Context) = changes.withLock {
        val file = file(context)
        if (file.exists()) Os.remove(file.path)
    }
}
