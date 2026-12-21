package io.github.abhik9.kvaesitso.plugin.calendarfeeds

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FeedRepositoryTest {
    @Test fun calendarLimitCountsBytesIncludingTheLastChunk() {
        val data = "a".repeat(16 * 1024) + "é"
        val size = data.toByteArray().size
        assertEquals(data, runBlocking { FeedRepository.readLimited(data.byteInputStream(), size) })
        assertThrows(java.io.IOException::class.java) {
            runBlocking { FeedRepository.readLimited(data.byteInputStream(), size - 1) }
        }
    }

    @Test fun incompleteResponseKeepsCopyAndLateResponseCannotUndoDelete() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val valid = "BEGIN:VCALENDAR\nVERSION:2.0\nBEGIN:VEVENT\nUID:1\nDTSTART:20261215T110000Z\nSUMMARY:One\nEND:VEVENT\nEND:VCALENDAR\n"
        var count = 0
        server.createContext("/events") { exchange ->
            count += 1
            if (count == 3 && exchange.requestHeaders.getFirst("If-None-Match") == "v1" &&
                exchange.requestHeaders.getFirst("If-Modified-Since") != null) {
                exchange.sendResponseHeaders(304, -1)
                exchange.close()
                return@createContext
            }
            if (count == 4) {
                started.countDown()
                finish.await(10, TimeUnit.SECONDS)
            }
            val bytes = (if (count == 2 || count == 3) valid.substringBefore("END:VEVENT") else valid).toByteArray()
            exchange.responseHeaders.add("ETag", "v1")
            exchange.responseHeaders.add("Last-Modified", "Sun, 01 Nov 2026 00:00:00 GMT")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        val feed = Feed("rail", "Rail", "http://127.0.0.1:${server.address.port}/events", 0)
        val store = FeedStore(context)
        store.setFeeds(listOf(feed))
        try {
            assertNull(FeedRepository.refresh(context, feed))
            val before = FeedRepository.getCalendar(context, feed)!!.events.size
            // Age the copy so the next read would retry immediately without the backoff.
            val copy = java.io.File(context.filesDir, "feeds/${feed.id}.ics")
            assertTrue(copy.setLastModified(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)))
            val error = FeedRepository.refresh(context, feed)
            val after = FeedRepository.getCalendar(context, feed)!!.events.size
            assertEquals(1, before)
            assertEquals(before, after)
            assertNotNull(error)
            assertNotNull(FeedRepository.lastError(context, feed))
            assertEquals(2, count)
            // Manual retry can revalidate a cached copy even during the automatic backoff.
            assertNull(FeedRepository.refresh(context, feed))
            assertNull(FeedRepository.lastError(context, feed))
            assertEquals(1, FeedRepository.getCalendar(context, feed)!!.events.size)
            val request = async(Dispatchers.IO) { FeedRepository.refresh(context, feed) }
            assertTrue(started.await(10, TimeUnit.SECONDS))
            FeedRepository.delete(context, feed)
            assertNull(FeedRepository.lastUpdated(context, feed))
            finish.countDown()
            request.await()
            assertTrue(store.getFeeds().isEmpty())
            assertNull(FeedRepository.lastUpdated(context, feed))
            assertNull(FeedRepository.lastError(context, feed))
        } finally {
            finish.countDown()
            server.stop(0)
        }
    }
}
