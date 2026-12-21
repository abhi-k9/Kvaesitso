package io.github.abhik9.kvaesitso.plugin.markdownnotes

internal data class Markdown(val title: String, val headings: List<String>, val tags: Set<String>) {
    /** Lower ranks appear first. Every word must match somewhere in the note's metadata. */
    fun rank(words: List<String>, filename: String): Int? {
        if (words.isEmpty()) return null
        val stem = filename.substringBeforeLast('.')
        var rank = 0
        for (word in words) {
            val tag = word.removePrefix("#")
            val part = when {
                word.startsWith('#') && tags.any { it.contains(tag, true) } -> 0
                word.startsWith('#') -> return null
                title.equals(word, true) || stem.equals(word, true) -> 0
                title.contains(word, true) || filename.contains(word, true) -> 1
                headings.any { it.contains(word, true) } -> 2
                tags.any { it.contains(word, true) } -> 3
                else -> return null
            }
            rank += part
        }
        return rank
    }
}

internal fun queryWords(query: String) = query.trim().split(Whitespace).filter(String::isNotEmpty)

private val Whitespace = Regex("""\s+""")
private val Heading = Regex("""^ {0,3}(#{1,6})\s+""")
private val Tag = Regex("""(?<![\p{L}\p{N}_/])#([\p{L}\p{N}_][\p{L}\p{N}_/-]*)""")
private val Fence = Regex("""^ {0,3}(\x60{3,}|~{3,})(.*)$""")

internal fun readMarkdown(lines: Sequence<String>, filename: String): Markdown {
    var title: String? = null
    var firstHeading: String? = null
    val headings = mutableListOf<String>()
    val tags = mutableSetOf<String>()
    var inFrontMatter = false
    var tagList = false
    var fence = ""
    var previousText = ""
    fun addTag(value: String) {
        value.trim().trim('"', '\'').removePrefix("#").takeIf(String::isNotBlank)?.let(tags::add)
    }
    for ((index, line) in lines.withIndex()) {
        val trimmed = line.trim().removePrefix("\uFEFF")
        if (index == 0 && trimmed == "---") {
            inFrontMatter = true
            continue
        }
        if (inFrontMatter) {
            when {
                trimmed == "---" || trimmed == "..." -> inFrontMatter = false
                trimmed.startsWith("tags:") -> {
                    tagList = true
                    trimmed.substringAfter(':').trim().removeSurrounding("[", "]").split(',').forEach(::addTag)
                }
                tagList && trimmed.startsWith("- ") -> addTag(trimmed.drop(2))
                else -> {
                    tagList = false
                    if (trimmed.startsWith("title:")) title = trimmed.substringAfter(':').trim().trim('"', '\'')
                }
            }
            continue
        }
        val marker = Fence.matchEntire(line)
        if (marker != null) {
            previousText = ""
            val run = marker.groupValues[1]
            if (fence.isEmpty()) fence = run
            else if (run.first() == fence.first() && run.length >= fence.length && marker.groupValues[2].isBlank()) fence = ""
            continue
        }
        if (fence.isNotEmpty()) continue
        val setext = previousText.isNotEmpty() && (trimmed.all { it == '=' } || trimmed.all { it == '-' }) && trimmed.isNotEmpty()
        if (setext) {
            headings += previousText
            if (firstHeading == null && trimmed.startsWith('=')) firstHeading = previousText
            previousText = ""
            continue
        }
        previousText = trimmed
        Heading.find(line)?.let {
            previousText = ""
            val content = line.substring(it.range.last + 1).trimEnd()
            // Only whitespace-separated trailing hashes close a Markdown heading.
            val prefix = content.trimEnd('#')
            val heading = if (prefix.lastOrNull()?.isWhitespace() == true) prefix.trimEnd() else content
            if (heading.isEmpty()) return@let
            headings += heading
            if (firstHeading == null && it.groupValues[1] == "#") firstHeading = heading
        }
        Tag.findAll(line).forEach { tags += it.groupValues[1] }
    }
    return Markdown(title?.takeIf { it.isNotBlank() } ?: firstHeading ?: filename.substringBeforeLast('.'), headings, tags)
}
