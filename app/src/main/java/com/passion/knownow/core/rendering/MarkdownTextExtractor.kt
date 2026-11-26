package com.passion.knownow.core.rendering

/**
 * Turns a markdown page into the words a person would read aloud.
 *
 * Screen readers and TTS should not announce `**`, `|`, `<!-- -->` or a URL after every link
 * label, so block markers are removed first and the remaining inline text is flattened by
 * [InlineMarkdownParser]. Code fences are dropped: reading a shell transcript character by
 * character is worse than saying nothing.
 */
object MarkdownTextExtractor {

    fun extract(markdown: String): String {
        val out = StringBuilder(markdown.length)
        var fence: String? = null
        for (line in markdown.lineSequence()) {
            val trimmed = line.trimStart()
            val marker = when {
                trimmed.startsWith("```") -> "```"
                trimmed.startsWith("~~~") -> "~~~"
                else -> null
            }
            if (marker != null) {
                if (fence == null) fence = marker else if (marker == fence) fence = null
                continue
            }
            if (fence != null) continue
            if (trimmed.startsWith("|")) continue
            if (trimmed.matches(Regex("""^[-*_]{3,}$"""))) continue
            if (trimmed.startsWith("<") && trimmed.endsWith(">")) {
                // A bare HTML table row or tag: skip the markup, keep any text inside.
                val text = trimmed.replace(Regex("<[^>]+>"), " ").trim()
                if (text.isNotEmpty()) out.append(text).append('\n')
                continue
            }
            var value = line
            value = value.replace(Regex("""^\s{0,3}#{1,6}\s+"""), "")
            value = value.replace(Regex("""^\s{0,3}>\s?"""), "")
            value = value.replace(Regex("""^\s*[-*+]\s+\[[ xX]]\s+"""), "")
            value = value.replace(Regex("""^\s*[-*+]\s+"""), "")
            value = value.replace(Regex("""^\s*\d+[.)]\s+"""), "")
            value = value.replace(Regex("<[^>]+>"), " ")
            if (value.isNotBlank()) out.append(value).append('\n')
        }
        val inline = InlineMarkdownParser.plainText(out.toString())
        return inline
            .replace(Regex("""\s+"""), " ")
            .replace(Regex("""\s+([.,;:!?])"""), "$1")
            .trim()
    }

    /**
     * Splits plain text into utterance-sized pieces at sentence boundaries. Android's TTS
     * engine accepts a bounded amount of text per call; queueing several small utterances is
     * both safer and more responsive to a stop request than one giant string.
     */
    fun chunks(text: String, maxChars: Int = 2_800): List<String> {
        if (text.length <= maxChars) return listOf(text).filter { it.isNotBlank() }
        val chunks = mutableListOf<String>()
        val buffer = StringBuilder()
        var start = 0
        while (start < text.length) {
            var end = (start + maxChars).coerceAtMost(text.length)
            if (end < text.length) {
                val window = text.substring(start, end)
                val boundary = window.lastIndexOfAny(charArrayOf('.', '!', '?', '\n'))
                if (boundary > maxChars / 3) end = start + boundary + 1
            }
            val piece = text.substring(start, end).trim()
            if (piece.isNotEmpty()) chunks += piece
            start = end
        }
        return chunks
    }
}
