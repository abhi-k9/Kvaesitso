package io.github.abhik9.kvaesitso.plugin.calendarfeeds

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Downloads the feeds and keeps a copy of each, so that the calendar doesn't wait for the network
 * and works offline. A copy that's older than [MaxAge] is updated in the background when it's used.
 */
internal object FeedRepository {
    private const val Tag = "CalendarFeeds"
    private const val MaxAge = 6 * 60 * 60 * 1000L
    private const val MaxSize = 20 * 1024 * 1024
    private const val UserAgent = "KvaesitsoCalendarFeeds/1.0 (+https://github.com/abhi-k9/Kvaesitso)"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Parsed copies by feed ID, with the time when the copy was saved
    private val parsed = ConcurrentHashMap<String, Pair<Long, IcsCalendar>>()
    // Serialize requests for the same subscription. A short separate lock lets the UI remove
    // a feed without waiting on the network, and protects the check-and-publish step below.
    private val locks = Array(32) { Mutex() }
    private val publication = Any()
    private val refreshing: MutableSet<String> = ConcurrentHashMap.newKeySet()

    suspend fun getCalendar(context: Context, feed: Feed): IcsCalendar? = withContext(Dispatchers.IO) {
        val file = fileOf(context, feed)
        if (due(context, feed)) {
            if (file.exists()) refreshInBackground(context, feed)
            else update(context, feed, automatic = true)
        }
        readCopy(context, file, feed)
    }

    private fun due(context: Context, feed: Feed): Boolean {
        val now = System.currentTimeMillis()
        val retry = status(context).getLong("retry:${feed.id}", 0L)
        if (retry - now in 1..MaxAge) return false
        val last = lastUpdated(context, feed) ?: return true
        return now - last !in 0..MaxAge
    }

    /** A manual request bypasses the automatic retry delay. */
    suspend fun refresh(context: Context, feed: Feed) = update(context, feed)

    suspend fun save(context: Context, feed: Feed, previous: Feed?) =
        update(context, feed, expected = previous, saving = true)

    private suspend fun update(
        context: Context,
        feed: Feed,
        expected: Feed? = feed,
        saving: Boolean = false,
        automatic: Boolean = false,
    ): String? = withContext(Dispatchers.IO) {
        val id = feed.id
        val file = fileOf(context, feed)
        val store = FeedStore(context)
        val prefs = status(context)
        fun current() = store.getFeeds().find { it.id == id }
        locks[id.hashCode().mod(locks.size)].withLock {
            if (current() != expected || (automatic && !due(context, feed))) return@withLock null
            val temp = File(file.path + ".tmp")
            val error = try {
                val conditional = file.isFile && expected?.url == feed.url
                val result = download(feed.url,
                    if (conditional) prefs.getString("etag:$id", null) else null,
                    if (conditional) prefs.getString("modified:$id", null) else null)
                val calendar = result.text?.let { text ->
                    val parsedCalendar = IcsParser.parse(text, requireComplete = true)
                    file.parentFile?.mkdirs()
                    temp.writeText(text)
                    parsedCalendar
                }
                currentCoroutineContext().ensureActive()
                synchronized(publication) {
                    // A deletion or edit made while the request was in flight wins.
                    if (current() != expected) return@withLock null
                    if (calendar != null) {
                        java.nio.file.Files.move(temp.toPath(), file.toPath(),
                            java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                        parsed[id] = file.lastModified() to calendar
                    } else {
                        if (!file.setLastModified(System.currentTimeMillis())) throw IOException("Missing copy")
                        parsed[id]?.let { parsed[id] = file.lastModified() to it.second }
                    }
                    if (saving) {
                        val name = feed.name.ifBlank {
                            calendar?.name ?: parsed[id]?.second?.name ?: Uri.parse(feed.url).host ?: context.getString(R.string.app_name)
                        }
                        val saved = feed.copy(name = name)
                        val feeds = store.getFeeds()
                        store.setFeeds(if (expected == null) feeds + saved else feeds.map { if (it.id == id) saved else it })
                    }
                    prefs.edit().remove(id).remove("retry:$id").remove("delay:$id")
                        .putString("etag:$id", result.etag).putString("modified:$id", result.modified).apply()
                }
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpFailure) {
                when (e.status) {
                    401, 403 -> FeedError.Access
                    404, 410 -> FeedError.Missing
                    else -> FeedError.Network
                }
            } catch (e: IOException) {
                FeedError.Network
            } catch (e: IllegalArgumentException) {
                FeedError.Address
            } catch (e: RuntimeException) {
                FeedError.Calendar
            } finally {
                temp.delete()
            }
            if (error != null) {
                // Subscription URLs can contain bearer tokens, including in exception messages.
                Log.w(Tag, "Feed $id: ${error.name}")
                synchronized(publication) {
                    if (!saving && current() == feed) {
                        val delay = (prefs.getLong("delay:$id", 150_000L) * 2).coerceAtMost(MaxAge)
                        prefs.edit().putString(id, error.name).putLong("delay:$id", delay)
                            .putLong("retry:$id", System.currentTimeMillis() + delay).apply()
                    }
                }
            }
            error?.let { context.getString(it.messageId) }
        }
    }

    private class HttpFailure(val status: Int) : IOException()

    private enum class FeedError(val messageId: Int) {
        Network(R.string.error_network),
        Access(R.string.error_feed_access),
        Missing(R.string.error_feed_missing),
        Address(R.string.error_invalid_url),
        Calendar(R.string.error_not_a_calendar)
    }

    fun status(context: Context) = context.getSharedPreferences("feed_status", Context.MODE_PRIVATE)

    fun lastError(context: Context, feed: Feed): String? {
        val code = status(context).getString(feed.id, null)
        return FeedError.entries.firstOrNull { it.name == code }?.let { context.getString(it.messageId) }
    }

    private fun refreshInBackground(context: Context, feed: Feed) {
        val appContext = context.applicationContext
        if (!refreshing.add(feed.id)) return
        scope.launch {
            try {
                update(appContext, feed, automatic = true)
            } finally {
                refreshing.remove(feed.id)
            }
        }
    }

    /**
     * When [feed] was last successfully checked, null if it never was
     */
    fun lastUpdated(context: Context, feed: Feed): Long? {
        val file = fileOf(context, feed)
        return if (file.exists()) file.lastModified() else null
    }

    /**
     * Forgets the copy of a feed that was removed
     */
    fun delete(context: Context, feed: Feed) = synchronized(publication) {
        val store = FeedStore(context)
        store.setFeeds(store.getFeeds().filter { it.id != feed.id })
        val id = feed.id
        status(context).edit().remove(id).remove("retry:$id").remove("delay:$id")
            .remove("etag:$id").remove("modified:$id").apply()
        parsed.remove(feed.id)
        fileOf(context, feed).delete()
    }

    private fun readCopy(context: Context, file: File, feed: Feed): IcsCalendar? {
        fun current() = FeedStore(context).getFeeds().contains(feed)
        if (!file.exists()) return null
        val modified = file.lastModified()
        parsed[feed.id]?.let { (time, calendar) ->
            if (time == modified && current()) return calendar
        }
        val calendar = try {
            IcsParser.parse(file.readText(), requireComplete = true)
        } catch (e: IOException) {
            Log.w(Tag, "Couldn't read the copy of feed ${feed.id}")
            return null
        } catch (e: RuntimeException) {
            Log.e(Tag, "Couldn't read the copy of feed ${feed.id}")
            return null
        }
        synchronized(publication) {
            if (file.lastModified() != modified || !current()) return null
            parsed[feed.id] = modified to calendar
        }
        return calendar
    }

    private fun fileOf(context: Context, feed: Feed): File {
        return File(context.filesDir, "feeds/${feed.id}.ics")
    }

    /**
     * webcal:// links are calendar subscriptions over https
     */
    fun normalizeUrl(url: String): String {
        val trimmed = url.trim()
        return when {
            trimmed.startsWith("webcals://", ignoreCase = true) -> "https://" + trimmed.substring(10)
            trimmed.startsWith("webcal://", ignoreCase = true) -> "https://" + trimmed.substring(9)
            else -> trimmed
        }
    }

    fun isValidUrl(url: String): Boolean {
        val normalized = normalizeUrl(url)
        if (!normalized.startsWith("https://", ignoreCase = true) &&
            !normalized.startsWith("http://", ignoreCase = true)
        ) return false
        return try {
            URL(normalized).host.isNotEmpty()
        } catch (e: IOException) {
            false
        }
    }

    private data class Download(val text: String?, val etag: String?, val modified: String?)

    private suspend fun download(url: String, etag: String?, modified: String?): Download {
        var location = URL(normalizeUrl(url))
        // Redirects are followed by hand: HttpURLConnection doesn't follow them from http to https
        repeat(5) {
            currentCoroutineContext().ensureActive()
            val connection = location.openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("User-Agent", UserAgent)
                connection.setRequestProperty("Accept", "text/calendar, */*")
                // Never forward a validator to a redirect target. A null body means a 304.
                val conditional = it == 0 && (etag != null || modified != null)
                if (conditional) {
                    etag?.let { connection.setRequestProperty("If-None-Match", it) }
                    modified?.let { connection.setRequestProperty("If-Modified-Since", it) }
                }
                when (val code = connection.responseCode) {
                    HttpURLConnection.HTTP_OK -> return Download(connection.inputStream.use { input -> readLimited(input) },
                        if (it == 0) connection.getHeaderField("ETag") else null,
                        if (it == 0) connection.getHeaderField("Last-Modified") else null)
                    HttpURLConnection.HTTP_NOT_MODIFIED -> {
                        if (!conditional) throw HttpFailure(code)
                        return Download(null, etag, modified)
                    }
                    HttpURLConnection.HTTP_MOVED_PERM, HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER, 307, 308 -> {
                        val next = connection.getHeaderField("Location")
                            ?: throw IOException("HTTP $code without a location")
                        val target = URL(location, next)
                        if (target.protocol != "https" && !(location.protocol == "http" && target.protocol == "http")) {
                            throw IOException("Unsupported redirect")
                        }
                        location = target
                    }

                    else -> throw HttpFailure(code)
                }
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Too many redirects")
    }

    internal suspend fun readLimited(input: InputStream, limit: Int = MaxSize): String {
        val job = currentCoroutineContext()
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            job.ensureActive()
            val read = input.read(buffer)
            if (read < 0) break
            if (read > limit - output.size()) throw IOException("The calendar is too large")
            output.write(buffer, 0, read)
        }
        return output.toString("UTF-8")
    }
}
