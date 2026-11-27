package com.passion.knownow.core.rendering

/**
 * Produces the words that should live in the search index.
 *
 * This is deliberately different from [MarkdownTextExtractor]: speech should skip a table,
 * but search must find the field name inside one. So HTML tags and entities are flattened,
 * markdown markers are removed, and every row of a table contributes its cell text.
 */
object SearchTextExtractor {

    private val htmlTag = Regex("<[^>]+>")
    private val heading = Regex("(?m)^\\s{0,3}#{1,6}\\s+")
    private val listMarker = Regex("(?m)^\\s*(?:[-*+]\\s+|\\d+[.)]\\s+)")
    private val fence = Regex("(?m)^\\s*(?:```|~~~).*$")
    private val tablePipe = Regex("\\|")
    private val markdownMarkers = Regex("""[`*_~]+""")
    private val whitespace = Regex("""\s+""")

    fun extract(markdown: String): String {
        var text = markdown
            .replace("\r\n", "\n")
            .replace(fence, " ")
            .replace(htmlTag, " ")
            .replace(heading, " ")
            .replace(listMarker, " ")
            .replace(tablePipe, " ")
            .replace(markdownMarkers, " ")
            .replace("&nbsp;", " ")
        text = decodeEntities(text)
        text = InlineMarkdownParser.plainText(text)
        return text
            .replace(Regex("""\\([\[\]()<>])"""), "$1")
            .replace(whitespace, " ")
            .trim()
    }

    private fun decodeEntities(text: String): String = com.passion.knownow.core.parsing.HtmlEntities.decode(text)
}
