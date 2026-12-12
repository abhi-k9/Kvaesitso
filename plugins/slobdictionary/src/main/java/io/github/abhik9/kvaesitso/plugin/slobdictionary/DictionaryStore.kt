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

    // Pair the file descriptor and cache under the same lock as rename. A query that outlives
    // a replacement can only populate the old cache, even if both files use the same UUID.
    private val publication = Any()
    private var cache = BinCache()

    fun <T> read(context: Context, block: (SlobReader) -> T): T {
        val (file, bins) = synchronized(publication) { RandomAccessFile(file(context), "r") to cache }
        return file.use { block(SlobReader(it, bins)) }
    }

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
                synchronized(publication) {
                    Os.rename(temp.path, file(context).path)
                    cache = BinCache()
                }
            } finally {
                temp.delete()
            }
        }
    }

    suspend fun remove(context: Context) = changes.withLock {
        val file = file(context)
        synchronized(publication) {
            if (file.exists()) Os.remove(file.path)
            cache = BinCache()
        }
    }
}
