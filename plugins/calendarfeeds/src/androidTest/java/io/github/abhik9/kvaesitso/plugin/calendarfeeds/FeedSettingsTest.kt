package io.github.abhik9.kvaesitso.plugin.calendarfeeds

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean
import java.util.regex.Pattern
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class FeedSettingsTest {
    @Test fun addPreviewFailureAndRetryKeepLastGoodCalendar() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        val fail = AtomicBoolean(false)
        val date = LocalDate.now().plusDays(2).format(DateTimeFormatter.BASIC_ISO_DATE)
        val body = "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nX-WR-CALNAME:Rail club\r\nBEGIN:VEVENT\r\nUID:rail\r\nDTSTART;VALUE=DATE:$date\r\nSUMMARY:Club outing\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n"
        val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val worker = thread(isDaemon = true) {
            try {
                while (!server.isClosed) server.accept().use { socket ->
                    val reader = socket.getInputStream().bufferedReader()
                    while (!reader.readLine().isNullOrEmpty()) { /* consume headers */ }
                    val status = if (fail.get()) "503 Service Unavailable" else "200 OK"
                    val response = "HTTP/1.1 $status\r\nContent-Type: text/calendar\r\nConnection: close\r\nContent-Length: ${body.length}\r\n\r\n$body"
                    socket.getOutputStream().write(response.toByteArray())
                }
            } catch (e: SocketException) { if (!server.isClosed) throw e }
        }
        fun tap(text: String) {
            val label = By.text(Pattern.compile(Pattern.quote(text), Pattern.CASE_INSENSITIVE))
            requireNotNull(device.wait(Until.findObject(label), 12000)) { "Missing $text" }.click()
        }
        try {
            context.startActivity(Intent(context, FeedsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            tap(context.getString(R.string.add_feed))
            val fields = device.findObjects(By.clazz("android.widget.EditText"))
            fields.first().text = "http://127.0.0.1:${server.localPort}/calendar.ics"
            tap(context.getString(R.string.save))
            assertTrue(device.wait(Until.hasObject(By.textContains("Club outing")), 15000))
            tap("OK")
            fail.set(true)
            tap(context.getString(R.string.update_now))
            assertTrue(device.wait(Until.hasObject(By.desc("Retry Rail club")), 12000))
            val feed = FeedStore(context).getFeeds().single()
            assertNotNull(FeedRepository.lastUpdated(context, feed))
            assertEquals(context.getString(R.string.error_network), FeedRepository.lastError(context, feed))
            fail.set(false)
            device.findObject(By.desc("Retry Rail club")).click()
            assertTrue(device.wait(Until.gone(By.desc("Retry Rail club")), 12000))
            assertNull(FeedRepository.lastError(context, feed))
        } finally {
            server.close()
            worker.join(2000)
            val store = FeedStore(context)
            store.getFeeds().forEach { FeedRepository.delete(context, it) }
            store.setFeeds(emptyList())
        }
    }
}
