package com.passion.knownow.core.parsing

/**
 * ServiceNow's published markdown is generated from a DITA pipeline and carries artefacts that
 * only look right in their own site renderer: HTML "nav card" tables, `[Omitted image "..."]`
 * placeholders inside link labels, "Alt text:" prefixes and links that either point back at raw
 * GitHub blobs or at sibling `.md` files by relative path. Left alone they dump raw markup into
 * the reading column or push the reader out to a browser.
 *
 * The normalizer tidies all of that and rewrites internal references to `knn://doc/...` URIs
 * that the reader resolves against the local database, so cross-references stay in the app.
 */
object DocNormalizer {

    const val INTERNAL_SCHEME = "knn://doc/"

    private val navCardTable = Regex(
        """<table[^>]*class="[^"]*nav-card[^"]*"[^>]*>(.*?)</table>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val cell = Regex("""<td[^>]*>(.*?)</td>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val omittedPlaceholder = Regex("""\\?\[Omitted [^\]]*\\?]""", RegexOption.IGNORE_CASE)
    // Removing an image placeholder often leaves its surrounding emphasis with the space that
    // used to separate the two: `** [Omitted image "x"] Release Notes**`. CommonMark refuses
    // to open emphasis after a space, so the markers would print literally. Trim the padding
    // inside a bold span before the parser ever sees it.
    private val boldPadding = Regex("""\*\*[ \t]*([^\n]*?)[ \t]*\*\*""")
    private val mediaPrefix = Regex("""(?m)^\s*(?:Description|Alt text)\s*:\s*""", RegexOption.IGNORE_CASE)
    private val altTextLabel = Regex("""\[([^\]]*?)\s*Alt text:[^\]]*]\((.*?)\)""")
    private val escapedBrackets = Regex("""\\([\[\]])""")
    // DITA emits `**Parent Topic:**[Link](...)` with no space, so markdown renders the
    // label and the link as one glued-together run.
    // The content must start and end with a non-space character, otherwise the closing `**` of
    // one span and the opening `**` of the next are mistaken for a single span:
    // `**Change** > **Administration**` would turn into `** Administration**`, which CommonMark
    // refuses to parse as bold.
    private val gluedBold = Regex("""(\*\*(?=\S)[^*\n]{1,80}(?<=\S)\*\*)(?=[^\s*.,;:!?)\]])""")
    // A blockquote marker must be followed by a space for the renderer to recognise emphasis
    // on the same line. `>**Bold**` would otherwise print the asterisks as literal text.
    private val tightBlockQuote = Regex("""(?m)^(\s*)>(?=[*_])""")
    // `\(CI\)` is an escape in the source; CommonMark understands it, but stripping it keeps
    // selection, search and TTS text clean.
    private val escapedParens = Regex("""\\([()])""")
    private val extraBlankLines = Regex("""\n{3,}""")

    // Any URL that carries the upstream layout: .../markdown/<slug>/<path>.md
    private val upstreamDoc = Regex("""/markdown/([^/?#]+)/([^?#)\s]+)""")
    private val absoluteUrl = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*://""")
    private val webDocHost = Regex("""^https?://(?:www\.)?servicenow\.com/docs/""", RegexOption.IGNORE_CASE)
    private val unsafeScheme = Regex("""^(?:javascript|data|vbscript):""", RegexOption.IGNORE_CASE)

    /** Returns the document body with pipeline artefacts removed and internal links rewritten. */
    fun normalize(
        markdown: String,
        title: String?,
        slug: String? = null,
        currentPath: String? = null,
    ): String {
        var text = markdown
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace('\u00A0', ' ')
            .replace("\u200B", "")
            .replace("\u200C", "")
            .replace("\u200D", "")

        text = stripHtmlComments(text)
        // Anchors inside an HTML table must become markdown links before the table is lifted
        // out of the stream, otherwise the table renderer sees an opaque <a> tag and the link
        // can never be resolved against the local database.
        text = rewriteHtmlAnchors(text)
        text = htmlToMarkdown(text)
        text = dropDuplicateTitle(text, title)
        text = navCardTable.replace(text) { match -> navCards(match.groupValues[1]) }
        text = mapProse(text) { omittedPlaceholder.replace(it, "") }
        text = mapProse(text, skipIndented = true) { boldPadding.replace(it, "**$1**") }
        text = mapProse(text) { mediaPrefix.replace(it, "") }
        text = mapProse(text) { line ->
            altTextLabel.replace(line) { m -> "[${m.groupValues[1].trim()}](${m.groupValues[2]})" }
        }
        text = mapProse(text) { escapedBrackets.replace(it, "$1") }
        text = text.replace("</table>", "</table>\n\n")
        if (slug != null) text = rewriteLinks(text, slug, currentPath)
        text = mapProse(text) { gluedBold.replace(it, "$1 ") }
        text = mapProse(text) { tightBlockQuote.replace(it, "$1> ") }
        text = mapProse(text) { escapedParens.replace(it, "$1") }
        text = mapProse(text) { decodeEntities(it) }

        return extraBlankLines.replace(text, "\n\n").trim()
    }

    /** Removes HTML comments from prose, including ones that span several lines. */
    private fun stripHtmlComments(text: String): String {
        val out = StringBuilder(text.length)
        var fence: String? = null
        var inComment = false
        for (line in text.lineSequence()) {
            val trimmed = line.trimStart()
            // A fence-looking line inside a multi-line comment is still part of the comment.
            val marker = if (inComment) null else when {
                trimmed.startsWith("```") -> "```"
                trimmed.startsWith("~~~") -> "~~~"
                else -> null
            }
            if (marker != null) {
                if (fence == null) fence = marker else if (marker == fence) fence = null
                out.appendLine(line)
                continue
            }
            if (fence != null) {
                out.appendLine(line)
                continue
            }
            val kept = StringBuilder(line.length)
            var i = 0
            while (i < line.length) {
                if (inComment) {
                    val end = line.indexOf("-->", i)
                    if (end < 0) break
                    inComment = false
                    i = end + 3
                } else {
                    val start = line.indexOf("<!--", i)
                    if (start < 0) {
                        kept.append(line, i, line.length)
                        break
                    }
                    kept.append(line, i, start)
                    inComment = true
                    i = start + 4
                }
            }
            out.appendLine(kept.toString())
        }
        return out.toString().removeSuffix("\n")
    }

    /**
     * Applies a cleanup rule to prose only. Fenced code is a literal example: replacing an
     * omitted-image placeholder or decoding an entity inside it would silently change what the
     * reader shows. `skipIndented` additionally protects indented code blocks, whose markers are
     * four spaces.
     */
    private fun mapProse(
        text: String,
        skipIndented: Boolean = false,
        transform: (String) -> String,
    ): String {
        val out = StringBuilder(text.length)
        var fence: String? = null
        for (line in text.lineSequence()) {
            val trimmed = line.trimStart()
            val marker = when {
                trimmed.startsWith("```") -> "```"
                trimmed.startsWith("~~~") -> "~~~"
                else -> null
            }
            if (marker != null) {
                if (fence == null) fence = marker else if (marker == fence) fence = null
                out.appendLine(line)
                continue
            }
            val isCode = fence != null || (skipIndented && line.startsWith("    "))
            out.appendLine(if (isCode) line else transform(line))
        }
        return out.toString().removeSuffix("\n")
    }

    /**
     * Converts the small amount of HTML that DITA leaves in otherwise-markdown pages. Tables are
     * deliberately left alone: the table renderer needs their row/column structure, and it does
     * its own inline conversion.
     */
    private fun rewriteHtmlAnchors(text: String): String {
        val out = StringBuilder(text.length)
        var fence: String? = null
        for (line in text.lineSequence()) {
            val trimmed = line.trimStart()
            val marker = when {
                trimmed.startsWith("```") -> "```"
                trimmed.startsWith("~~~") -> "~~~"
                else -> null
            }
            if (marker != null) {
                if (fence == null) fence = marker else if (marker == fence) fence = null
                out.appendLine(line)
                continue
            }
            if (fence != null || !line.contains("<a", ignoreCase = true)) {
                out.appendLine(line)
                continue
            }
            val converted = line.replace(
                Regex("<a\\b[^>]*href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            ) { match ->
                val href = decodeEntities(match.groupValues[1])
                val label = plainInline(decodeEntities(match.groupValues[2]))
                if (href.isBlank()) label else "[$label]($href)"
            }
            out.appendLine(converted)
        }
        return out.toString().removeSuffix("\n")
    }

    private fun htmlToMarkdown(text: String): String {
        val out = StringBuilder(text.length)
        var fence: String? = null
        for (line in text.lineSequence()) {
            val trimmed = line.trimStart()
            val marker = when {
                trimmed.startsWith("```") -> "```"
                trimmed.startsWith("~~~") -> "~~~"
                else -> null
            }
            if (marker != null) {
                if (fence == null) fence = marker else if (marker == fence) fence = null
                out.appendLine(line)
                continue
            }
            if (fence != null || line.contains("<table", ignoreCase = true)) {
                out.appendLine(line)
                continue
            }
            var converted = line
            converted = converted.replace(
                Regex("<a\\b[^>]*href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            ) { match ->
                val href = decodeEntities(match.groupValues[1])
                val label = plainInline(decodeEntities(match.groupValues[2]))
                if (href.isBlank()) label else "[$label]($href)"
            }
            converted = converted.replace(
                Regex("<img\\b[^>]*alt=[\"']([^\"']*)[\"'][^>]*>", RegexOption.IGNORE_CASE)
            ) { match ->
                val alt = decodeEntities(match.groupValues[1]).trim()
                if (alt.isBlank()) "" else "[Image: $alt]"
            }
            converted = converted.replace(Regex("<(strong|b)\\b[^>]*>(.*?)</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "**$2**")
            converted = converted.replace(Regex("<(em|i)\\b[^>]*>(.*?)</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "*$2*")
            converted = converted.replace(Regex("<code\\b[^>]*>(.*?)</code>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "`$1`")
            converted = converted.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "  \n")
            converted = converted.replace(Regex("</?p\\b[^>]*>", RegexOption.IGNORE_CASE), "\n\n")
            converted = converted.replace(Regex("</?li\\b[^>]*>", RegexOption.IGNORE_CASE), "\n- ")
            converted = converted.replace(Regex("<h([1-6])\\b[^>]*>(.*?)</h\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))) { match ->
                "\n${"#".repeat(match.groupValues[1].toIntOrNull() ?: 2)} ${plainInline(match.groupValues[2])}\n"
            }
            converted = converted.replace(Regex("</?(?:div|span|section|details|summary|sup|sub|u|s|small|big)\\b[^>]*>", RegexOption.IGNORE_CASE), "")
            out.appendLine(converted)
        }
        return out.toString().removeSuffix("\n")
    }

    /**
     * Points in-body links at `knn://doc/<slug>/<page>` so the reader can open the local copy.
     * Fenced code blocks, indented code and inline code spans are left untouched, and an
     * unresolvable web link stays external. Parentheses inside a URL are balanced, so a link
     * such as `[x](https://example.com/a_(b).md)` is not truncated at the first `)`.
     */
    private fun rewriteLinks(text: String, slug: String, currentPath: String?): String {
        val out = StringBuilder(text.length)
        var fence: String? = null
        for (line in text.lineSequence()) {
            val trimmed = line.trimStart()
            val marker = when {
                trimmed.startsWith("```") -> "```"
                trimmed.startsWith("~~~") -> "~~~"
                else -> null
            }
            if (marker != null) {
                if (fence == null) fence = marker else if (marker == fence) fence = null
                out.appendLine(line)
                continue
            }
            if (fence != null || line.startsWith("    ")) {
                out.appendLine(line)
                continue
            }
            out.appendLine(rewriteLine(line, slug, currentPath))
        }
        return out.toString().removeSuffix("\n")
    }

    private fun rewriteLine(line: String, slug: String, currentPath: String?): String {
        val out = StringBuilder(line.length)
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '\\' && i + 1 < line.length -> {
                    out.append(c).append(line[i + 1])
                    i += 2
                }
                c == '`' -> {
                    val run = runLength(line, i, '`')
                    val close = line.indexOf("`".repeat(run), i + run)
                    if (close > i) {
                        out.append(line, i, close + run)
                        i = close + run
                    } else {
                        out.append(c)
                        i++
                    }
                }
                c == '[' || (c == '!' && i + 1 < line.length && line[i + 1] == '[') -> {
                    val start = if (c == '!') i + 1 else i
                    val parsed = parseMarkdownLink(line, start)
                    if (parsed != null) {
                        out.append(line, i, start)
                        val isImage = c == '!'
                        if (isImage) {
                            out.append(line, start, parsed.end)
                        } else {
                            val internal = internalTarget(parsed.destination, slug, currentPath)
                            if (internal == null) {
                                out.append(line, start, parsed.end)
                            } else {
                                out.append('[').append(parsed.label).append("](")
                                    .append(INTERNAL_SCHEME).append(internal).append(')')
                            }
                        }
                        i = parsed.end
                    } else {
                        out.append(c)
                        i++
                    }
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    private data class ParsedMarkdownLink(
        val label: String,
        val destination: String,
        val end: Int,
    )

    private fun parseMarkdownLink(text: String, start: Int): ParsedMarkdownLink? {
        if (text.getOrNull(start) != '[') return null
        var depth = 0
        var i = start
        while (i < text.length) {
            when (text[i]) {
                '\\' -> i += 2
                '[' -> { depth++; i++ }
                ']' -> {
                    depth--
                    if (depth == 0) break
                    i++
                }
                else -> i++
            }
        }
        if (i >= text.length || depth != 0) return null
        val label = text.substring(start + 1, i)
        var j = i + 1
        if (text.getOrNull(j) != '(') return null
        j++
        val destinationStart = j
        var parens = 1
        var inAngle = false
        var quote: Char? = null
        while (j < text.length) {
            val ch = text[j]
            when {
                quote != null -> if (ch == quote) quote = null
                ch == '\\' -> j++
                ch == '<' -> inAngle = true
                ch == '>' -> inAngle = false
                !inAngle && (ch == '"' || ch == '\'') -> quote = ch
                !inAngle && ch == '(' -> parens++
                !inAngle && ch == ')' -> {
                    parens--
                    if (parens == 0) break
                }
            }
            j++
        }
        if (j >= text.length || parens != 0) return null
        val raw = text.substring(destinationStart, j).trim()
        val destination = raw
            .substringBefore(" \"")
            .substringBefore(" '")
            .removePrefix("<")
            .removeSuffix(">")
            .trim()
        if (destination.isEmpty()) return null
        return ParsedMarkdownLink(label, destination, j + 1)
    }

    /**
     * Maps a link target to `<slug>/<relativePath>`, or null when it should stay external.
     * Handles the three shapes ServiceNow content uses: raw repository URLs, the published
     * `servicenow.com/docs/r/<topic>/<page>.html` site URLs, and relative `.md` references.
     */
    private fun internalTarget(target: String, slug: String, currentPath: String?): String? {
        if (target.startsWith("#") || target.startsWith("mailto:") || unsafeScheme.containsMatchIn(target)) {
            return null
        }

        if (absoluteUrl.containsMatchIn(target)) {
            val reference = parseReference(target) ?: return null
            return "${reference.first}/${reference.second}"
        }

        // Relative link: another page of the same topic, possibly with ../ segments.
        val clean = target.substringBefore('#').substringBefore('?')
        if (clean.isBlank()) return null
        if (!clean.endsWith(".md") && !clean.contains('/')) return null
        val resolved = resolveRelative(currentPath, clean) ?: return null
        return "$slug/$resolved"
    }

    /**
     * `<slug>` + `<path>` for any absolute reference into the docs corpus, or null when the
     * target is something else entirely. Used both when rewriting links and when resolving
     * them against the database at read time.
     */
    fun parseReference(target: String): Pair<String, String>? {
        if (target.startsWith(INTERNAL_SCHEME)) {
            val body = target.removePrefix(INTERNAL_SCHEME)
            val slug = body.substringBefore('/')
            val path = body.substringAfter('/', "")
            return if (slug.isNotBlank() && path.isNotBlank()) slug to path else null
        }
        if (!absoluteUrl.containsMatchIn(target)) return null
        upstreamDoc.find(target)?.let { match ->
            val slug = match.groupValues[1]
            val path = match.groupValues[2].trimStart('/')
            if (slug.isNotBlank() && path.isNotBlank()) return slug to path
        }
        return webDocReference(target)
    }

    /**
     * `https://www.servicenow.com/docs/r/application-portfolio-management/eaw-app-service-form.html`
     * is the same page as `markdown/application-portfolio-management/eaw-app-service-form.md`,
     * so it can be pointed at the local copy without asking the network.
     */
    fun webDocReference(target: String): Pair<String, String>? {
        if (!webDocHost.containsMatchIn(target)) return null
        val path = target.substringAfter("/docs/", "")
            .substringBefore('#')
            .substringBefore('?')
        val segments = path.split('/').filter { it.isNotBlank() }
        // `/docs/r/<topic>/<page>.html` — the leading marker is not part of the topic slug.
        var index = 0
        while (index < segments.size && segments[index] == "r") {
            index++
        }
        val cleaned = segments.drop(index)
        if (cleaned.size < 2) return null
        // Bundle URLs (`/docs/bundle/<bundle>/page/<page>.html`) do not name the markdown topic,
        // so leave them as ordinary web links rather than guessing.
        if (cleaned.first().equals("bundle", ignoreCase = true)) return null
        val targetSlug = cleaned.first()
        if (targetSlug.isBlank()) return null
        var page = cleaned.drop(1).joinToString("/")
        page = page.removeSuffix(".html").removeSuffix(".htm")
        if (page.isBlank()) return null
        return targetSlug to if (page.endsWith(".md")) page else "$page.md"
    }

    /** Published web address for a page, used when a document has no canonical URL. */
    fun webUrl(slug: String, relativePath: String): String {
        val page = relativePath.removeSuffix(".md").removeSuffix(".html").removeSuffix(".htm")
        return "https://www.servicenow.com/docs/r/$slug/$page.html"
    }

    fun resolveRelative(currentPath: String?, target: String): String? {
        val base = if (target.startsWith("/")) {
            emptyList()
        } else {
            (currentPath?.substringBeforeLast('/', "") ?: "").split('/').filter { it.isNotBlank() }
        }
        val segments = base.toMutableList()
        for (part in target.trimStart('/').split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.size - 1)
                else -> segments += part
            }
        }
        val resolved = segments.joinToString("/")
        return resolved.ifBlank { null }
    }

    private fun navCards(inner: String): String {
        val links = cell.findAll(inner)
            .map { tidy(htmlToMarkdown(it.groupValues[1])) }
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
        return if (links.isBlank()) "" else "\n\n$links\n\n"
    }

    private fun tidy(raw: String): String =
        raw.replace('\n', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun dropDuplicateTitle(text: String, title: String?): String {
        val desired = title?.trim().orEmpty()
        if (desired.isEmpty()) return text
        val lines = text.lines()
        val firstContent = lines.indexOfFirst { it.isNotBlank() }
        if (firstContent < 0) return text
        val match = Regex("""^\s*#\s+(.+?)\s*#*\s*$""").find(lines[firstContent]) ?: return text
        val heading = match.groupValues[1].trim()
        if (!heading.equals(desired, ignoreCase = true)) return text
        return lines.filterIndexed { index, _ -> index != firstContent }.joinToString("\n")
    }

    private fun plainInline(raw: String): String =
        decodeEntities(raw.replace(Regex("<[^>]+>"), " "))
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun decodeEntities(text: String): String = HtmlEntities.decode(text)

    private fun runLength(text: String, start: Int, c: Char): Int {
        var i = start
        while (i < text.length && text[i] == c) i++
        return i - start
    }
}
