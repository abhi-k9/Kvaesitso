package de.mm20.launcher2.currencies

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import de.mm20.launcher2.crashreporter.CrashReporter
import de.mm20.launcher2.database.AppDatabase
import de.mm20.launcher2.ktx.readTextOrNull
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.jvm.javaio.toInputStream
import kotlinx.coroutines.CancellationException
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.time.LocalDate
import java.time.ZoneId
import javax.xml.parsers.DocumentBuilderFactory

class ExchangeRateWorker(val context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Log.d("MM20", "Updating currency exchange rates")
        val httpClient = HttpClient()
        try {
            val response = httpClient.get {
                url("https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml")
            }
            if (!response.status.isSuccess()) {
                Log.w("MM20", "Couldn't update exchange rates: ${response.status}")
                return Result.retry()
            }
            val rates = response.bodyAsChannel().toInputStream().bufferedReader().use {
                it.readTextOrNull(MaxFeedLength)?.let(::parseExchangeRates)
            } ?: return Result.retry()
            AppDatabase.getInstance(context).currencyDao().insertAll(rates.map { it.toDatabaseEntity() })
            return Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CrashReporter.logException(e)
            return Result.retry()
        } finally {
            httpClient.close()
        }
    }
}

private const val MaxFeedLength = 256 * 1024
private val currencyCode = Regex("[A-Z]{3}")

/**
 * ECB daily rates are a single dated snapshot. Validate all rows before replacing any
 * cached rates. The ISO date must use the Gregorian calendar even on devices configured
 * with another calendar, while the local start of day preserves existing update semantics.
 */
internal fun parseExchangeRates(text: String): List<Currency>? {
    // The feed has no DTD. Parsing the validated characters prevents a conflicting XML
    // encoding declaration from reinterpreting the input or resolving external entities.
    if (text.length > MaxFeedLength || text.contains("<!DOCTYPE", ignoreCase = true)) return null
    val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(InputSource(StringReader(text)))
    val cubes = document.getElementsByTagName("Cube")
    val values = linkedMapOf("EUR" to 1.0)
    var date: LocalDate? = null
    for (i in 0 until cubes.length) {
        val cube = cubes.item(i) as? Element ?: continue
        if (cube.hasAttribute("time")) {
            if (date != null) return null
            date = try {
                LocalDate.parse(cube.getAttribute("time"))
            } catch (_: java.time.format.DateTimeParseException) {
                return null
            }
        } else if (cube.hasAttribute("currency") || cube.hasAttribute("rate")) {
            val symbol = cube.getAttribute("currency")
            val rate = cube.getAttribute("rate").toDoubleOrNull() ?: return null
            if (!currencyCode.matches(symbol) || !rate.isFinite() || rate <= 0 || symbol in values) return null
            values[symbol] = rate
        }
    }
    if (values.size <= 1 || date == null) return null
    val timestamp = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    return values.map { (symbol, rate) -> Currency(symbol, rate, timestamp) }
}
