package io.github.abhik9.kvaesitso.plugin.slobdictionary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.Assert.assertThrows
import java.io.RandomAccessFile
import java.util.concurrent.CancellationException

class SlobReaderTest {
    private fun read(html: String, fragment: String = "", preview: Boolean = true): String {
        val bytes = html.toByteArray()
        return articleText(bytes, 0, bytes.size, Charsets.UTF_8, "text/html", fragment, preview)
    }

    @Test fun longArticlesAndDeepAnchorsAgreeWithFullText() {
        val text = "A café &amp; a shop. ".repeat(1000)
        val html = "<p>$text</p><p id='anchor'>second definition</p>"
        assertEquals(read(html, preview = false).take(360), read(html))
        assertEquals("second definition", read(html, "anchor"))
        assertEquals("After header", read("<head><style>$text</style></head><body>After header</body>"))
    }

    @Test fun previewsNeverSplitSurrogatePairs() {
        val prefix = "x".repeat(359)
        for (suffix in listOf("short", "x".repeat(9000))) {
            assertEquals(prefix, read("$prefix🌍$suffix"))
            assertEquals(prefix.drop(1) + "🌍", read("${prefix.drop(1)}🌍$suffix"))
        }
    }

    @Test fun compressionFormatsSurviveCancellationAndRetry() {
        for (codec in listOf("plain", "zlib", "bz2", "bz2-legacy", "lzma2")) {
            RandomAccessFile("src/androidTest/assets/$codec.slob", "r").use { file ->
                val reader = SlobReader(file)
                var checks = 0
                assertThrows(CancellationException::class.java) {
                    reader.get(0) { if (++checks == 2) throw CancellationException() }
                }
                assertEquals(codec, "A small coffeehouse.", reader.get(0)?.body)
            }
        }
    }

    @Test fun binCacheIsBoundedAndIsolatedBetweenInstalls() {
        val cache = BinCache()
        val data = byteArrayOf(1)
        cache.put(1, data)
        assertSame(data, cache.get(1))
        assertNull(BinCache().get(1))
        cache.put(2, data)
        assertNull(cache.get(1))
        cache.put(3, ByteArray(4 * 1024 * 1024 + 1))
        assertNull(cache.get(3))
    }
}
