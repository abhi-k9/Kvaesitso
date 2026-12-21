package io.github.abhik9.kvaesitso.plugin.slobdictionary

import android.icu.text.Collator
import android.icu.text.RuleBasedCollator
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.jsoup.Jsoup
import org.tukaani.xz.LZMA2InputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.util.Locale
import java.util.UUID
import java.util.zip.InflaterInputStream

/** Random access to the two SLOB offset tables. Each reader belongs to one open file/query. */
internal class SlobReader(private val file: RandomAccessFile, private val shared: BinCache? = null) {
    private val size = file.length()
    val uuid: UUID
    val label: String
    private val encoding: Charset
    private val compression: String
    private val types: List<String>
    private val refs: Table
    private val bins: Table
    private var cachedBin = -1
    private var cachedBytes = byteArrayOf()

    init {
        file.seek(0)
        checkFormat(file.readLong() == 0x212d31534c4f421fL, "Invalid SLOB signature")
        uuid = UUID(file.readLong(), file.readLong())
        encoding = Charset.forName(text(file.readUnsignedByte(), Charsets.UTF_8))
        compression = tinyText()
        checkFormat(compression in setOf("", "zlib", "bz2", "lzma2"), "Unsupported SLOB compression")
        val tags = buildMap {
            repeat(file.readUnsignedByte()) { put(tinyText(), tinyText()) }
        }
        label = tags["label"].orEmpty()
        types = List(file.readUnsignedByte()) { text(file.readUnsignedShort(), encoding) }
        file.readInt() // Number of distinct blobs (aliases can share a blob).
        val store = file.readLong()
        checkFormat(file.readLong() == size, "Incomplete SLOB file")
        refs = table(file.filePointer, store)
        bins = table(store, size)
    }

    data class Entry(val index: Int, val title: String, val body: String)
    private data class Table(val count: Int, val offsets: Long, val data: Long, val end: Long)
    private data class Ref(val title: String, val bin: Int, val item: Int, val fragment: String)

    private fun table(start: Long, end: Long): Table {
        checkFormat(end <= size && start >= 0 && start <= end - 4, "Invalid table")
        file.seek(start)
        val count = file.readInt()
        val offsets = file.filePointer
        checkFormat(count >= 0 && count <= (end - offsets) / 8, "Invalid table size")
        return Table(count, offsets, offsets + 8L * count, end)
    }

    private fun seek(table: Table, index: Int) {
        checkFormat(index in 0 until table.count, "Invalid table index")
        file.seek(table.offsets + 8L * index)
        val relative = file.readLong()
        checkFormat(relative >= 0 && relative < table.end - table.data, "Invalid item offset")
        file.seek(table.data + relative)
    }

    private fun tinyText() = text(file.readUnsignedByte(), encoding)

    private fun text(length: Int, charset: Charset): String {
        val bytes = ByteArray(length)
        file.readFully(bytes)
        // Editable SLOB tags pad their fixed-size field with NUL bytes.
        return String(bytes, charset).trimEnd('\u0000')
    }

    private fun reference(index: Int): Ref {
        seek(refs, index)
        val ref = Ref(text(file.readUnsignedShort(), encoding), file.readInt(), file.readUnsignedShort(), tinyText())
        checkFormat(file.filePointer <= refs.end, "Invalid reference")
        return ref
    }

    fun search(query: String, checkCancelled: () -> Unit): List<Entry> {
        val collator = Collator.getInstance(Locale.ROOT) as RuleBasedCollator
        collator.strength = Collator.PRIMARY
        collator.isAlternateHandlingShifted = true
        val key = collator.getCollationKey(query.trim()).toByteArray().dropLast(1).toByteArray()
        if (key.isEmpty()) return emptyList()

        // Reference keys are in ICU root collation order. Compare primary-weight prefixes
        // so case and accents match, including characters that expand to multiple weights.
        fun compare(title: String): Int {
            val bytes = collator.getCollationKey(title).toByteArray()
            for (i in key.indices) {
                val cmp = (bytes.getOrElse(i) { 0 }.toInt() and 255) - (key[i].toInt() and 255)
                if (cmp != 0) return cmp
            }
            return 0
        }
        var low = 0
        var high = refs.count
        while (low < high) {
            checkCancelled()
            val mid = low + (high - low) / 2
            if (compare(reference(mid).title) < 0) low = mid + 1 else high = mid
        }
        val results = mutableListOf<Entry>()
        for (index in low until refs.count) {
            checkCancelled()
            val ref = reference(index)
            if (compare(ref.title) != 0) break
            entry(index, ref, preview = true, checkCancelled)?.let(results::add)
            if (results.size == 12) break
        }
        return results
    }

    fun get(index: Int, preview: Boolean = false, checkCancelled: () -> Unit = {}): Entry? =
        if (index in 0 until refs.count) entry(index, reference(index), preview, checkCancelled) else null

    private fun entry(index: Int, ref: Ref, preview: Boolean, checkCancelled: () -> Unit): Entry? {
        checkCancelled()
        seek(bins, ref.bin)
        val count = file.readInt()
        checkFormat(count in 1..65536 && ref.item < count, "Invalid bin")
        val typeStart = file.filePointer
        file.seek(typeStart + ref.item)
        val type = types.getOrNull(file.readUnsignedByte()) ?: throw IOException("Invalid content type")
        val mime = type.substringBefore(';').trim().lowercase(Locale.ROOT)
        if (mime !in TextTypes) return null
        if (cachedBin != ref.bin) {
            file.seek(typeStart + count)
            cachedBytes = shared?.get(ref.bin) ?: readBin(checkCancelled).also { shared?.put(ref.bin, it) }
            cachedBin = ref.bin
        }
        val data = ByteBuffer.wrap(cachedBytes)
        checkFormat(count * 4 <= data.limit(), "Invalid blob table")
        val relative = data.getInt(ref.item * 4)
        checkFormat(relative >= 0 && relative <= data.limit() - count * 4 - 4, "Invalid blob offset")
        val offset = count * 4 + relative
        val length = data.getInt(offset)
        checkFormat(length >= 0 && length <= data.limit() - offset - 4, "Invalid blob length")
        if (length > MaxArticleBytes) return null
        val charset = CharsetParam.find(type)?.groupValues?.get(1)?.let(Charset::forName) ?: Charsets.UTF_8
        checkCancelled()
        val body = articleText(cachedBytes, offset + 4, length, charset, mime, ref.fragment, preview)
        return Entry(index, ref.title, body)
    }

    private fun readBin(checkCancelled: () -> Unit): ByteArray {
        val length = file.readInt()
        checkFormat(length in 0..MaxBinBytes && length <= size - file.filePointer, "Invalid compressed bin size")
        val bytes = ByteArray(length)
        file.readFully(bytes)
        if (compression.isEmpty()) return bytes
        val input = bytes.inputStream()
        val decoder = when (compression) {
            "zlib" -> InflaterInputStream(input)
            "bz2" -> {
                // Before itkach/slob@994727f2a the reference writer used zlib level 9
                // for bz2 bins. Only accept that specific header for legacy files.
                if (bytes.size >= 2 && bytes[0] == 0x78.toByte() && bytes[1] == 0xda.toByte()) {
                    InflaterInputStream(input)
                } else {
                    BZip2CompressorInputStream(input)
                }
            }
            "lzma2" -> LZMA2InputStream(input, 8 * 1024 * 1024)
            else -> throw IOException("Unsupported compression")
        }
        return decoder.use {
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                checkCancelled()
                val n = it.read(buffer)
                if (n < 0) break
                checkFormat(n > 0 && n <= MaxBinBytes - output.size(), "Invalid decompressed bin size")
                output.write(buffer, 0, n)
            }
            output.toByteArray()
        }
    }

    private fun checkFormat(valid: Boolean, message: String) {
        if (!valid) throw IOException(message)
    }

    companion object {
        private const val MaxBinBytes = 16 * 1024 * 1024
        private const val MaxArticleBytes = 2 * 1024 * 1024
        private val TextTypes = setOf("text/plain", "text/html", "application/xhtml+xml")
        private val CharsetParam = Regex("""charset\s*=\s*["']?([^;"'\s]+)""", RegexOption.IGNORE_CASE)
    }
}

/** One uncompressed bin per installed file, shared across successive keystrokes. Readers
 * only create private ByteBuffer views and never mutate the shared payload. */
internal class BinCache {
    @Volatile private var last: Pair<Int, ByteArray>? = null

    fun get(index: Int): ByteArray? = last?.takeIf { it.first == index }?.second

    fun put(index: Int, bytes: ByteArray) {
        if (bytes.size <= 4 * 1024 * 1024) last = index to bytes
    }
}

internal fun articleText(
    bytes: ByteArray,
    offset: Int,
    length: Int,
    charset: Charset,
    mime: String,
    fragment: String,
    preview: Boolean,
): String {
    fun extract(size: Int): String {
        val source = String(bytes, offset, size, charset)
        if (mime == "text/plain") return source
        val doc = Jsoup.parse(source)
        val section = fragment.takeIf { it.isNotBlank() }?.let(doc::getElementById)
        return (section ?: doc.body()).text()
    }

    fun String.previewText(): String {
        if (this.length <= 360) return this
        // Keep the UTF-16 limit without leaving half a supplementary character.
        return take(if (this[359].isHighSurrogate()) 359 else 360)
    }

    // Most definitions start near the beginning. A section anchor can occur anywhere, and a
    // long document header can hide the first paragraph, so retain the full parse as fallback.
    if (!preview) return extract(length)
    if (fragment.isBlank() && length > 8192) {
        val prefix = extract(8192)
        if (prefix.length > 360) return prefix.previewText()
    }
    return extract(length).previewText()
}
