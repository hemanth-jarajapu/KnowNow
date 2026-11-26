package com.passion.knownow.core.rendering

/**
 * Inline markdown, parsed into a small tree so table cells, list labels and other compact
 * surfaces can render real emphasis, code and links instead of a flattened string.
 *
 * The parser is deliberately small and allocation-conscious: it never builds a regex for the
 * document it is reading and it bails out to literal text whenever a construct is not closed,
 * which is the behaviour readers expect from a half-typed or malformed cell.
 */
sealed interface InlineNode {
    data class Text(val value: String) : InlineNode
    data class Strong(val children: List<InlineNode>) : InlineNode
    data class Emphasis(val children: List<InlineNode>) : InlineNode
    data class Strikethrough(val children: List<InlineNode>) : InlineNode
    data class Code(val value: String) : InlineNode
    data class Link(val children: List<InlineNode>, val destination: String) : InlineNode
    data class Image(val alt: String, val destination: String?) : InlineNode
    data object LineBreak : InlineNode
}

object InlineMarkdownParser {

    fun parse(text: String): List<InlineNode> {
        if (text.isEmpty()) return emptyList()
        val out = ArrayList<InlineNode>(8)
        val literal = StringBuilder()
        var i = 0

        fun flush() {
            if (literal.isNotEmpty()) {
                out += InlineNode.Text(literal.toString())
                literal.clear()
            }
        }

        while (i < text.length) {
            val c = text[i]
            when {
                c == '\\' && i + 1 < text.length -> {
                    literal.append(text[i + 1])
                    i += 2
                }
                c == '\n' -> {
                    flush()
                    out += InlineNode.LineBreak
                    i++
                }
                c == '`' -> {
                    val run = runLength(text, i, '`')
                    val close = indexOfRun(text, i + run, '`', run)
                    if (close > i + run) {
                        flush()
                        out += InlineNode.Code(text.substring(i + run, close))
                        i = close + run
                    } else {
                        literal.append(c)
                        i++
                    }
                }
                c == '!' && i + 1 < text.length && text[i + 1] == '[' -> {
                    val link = parseLink(text, i + 1)
                    if (link != null) {
                        flush()
                        out += InlineNode.Image(link.label, link.destination)
                        i = link.end
                    } else {
                        literal.append(c)
                        i++
                    }
                }
                c == '[' -> {
                    val link = parseLink(text, i)
                    if (link != null) {
                        flush()
                        out += InlineNode.Link(parse(link.label), link.destination)
                        i = link.end
                    } else {
                        literal.append(c)
                        i++
                    }
                }
                c == '<' -> {
                    val end = text.indexOf('>', i + 1)
                    val inside = if (end > i) text.substring(i + 1, end) else ""
                    if (inside.startsWith("http://") || inside.startsWith("https://") || inside.startsWith("mailto:")) {
                        flush()
                        out += InlineNode.Link(listOf(InlineNode.Text(inside)), inside)
                        i = end + 1
                    } else {
                        literal.append(c)
                        i++
                    }
                }
                c == '*' || c == '_' -> {
                    val run = runLength(text, i, c)
                    val marker = if (run >= 2) 2 else 1
                    // CommonMark does not treat underscores inside an identifier as emphasis;
                    // without this, `sys_user_role` renders as `sys` + italic `user` + `role`.
                    val canOpen = c != '_' || (isWordBoundaryBefore(text, i) &&
                        text.getOrNull(i + marker)?.isWhitespace() != true)
                    val close = if (canOpen) findClosing(text, i + marker, c, marker) else -1
                    if (close > i) {
                        flush()
                        val inner = parse(text.substring(i + marker, close))
                        out += if (marker == 2) InlineNode.Strong(inner) else InlineNode.Emphasis(inner)
                        i = close + marker
                    } else {
                        literal.append(c)
                        i++
                    }
                }
                c == '~' && i + 1 < text.length && text[i + 1] == '~' -> {
                    val close = findClosing(text, i + 2, '~', 2)
                    if (close > i + 2) {
                        flush()
                        out += InlineNode.Strikethrough(parse(text.substring(i + 2, close)))
                        i = close + 2
                    } else {
                        literal.append(c)
                        i++
                    }
                }
                c == '&' -> {
                    val entity = decodeEntity(text, i)
                    if (entity != null) {
                        literal.append(entity.value)
                        i = entity.end
                    } else {
                        literal.append(c)
                        i++
                    }
                }
                else -> {
                    literal.append(c)
                    i++
                }
            }
        }
        flush()
        return out
    }

    /** Plain text for search, clipboard and speech after inline formatting is removed. */
    fun plainText(nodes: List<InlineNode>): String = buildString {
        fun append(nodes: List<InlineNode>) {
            nodes.forEach { node ->
                when (node) {
                    is InlineNode.Text -> append(node.value)
                    is InlineNode.Code -> append(node.value)
                    is InlineNode.Strong -> append(node.children)
                    is InlineNode.Emphasis -> append(node.children)
                    is InlineNode.Strikethrough -> append(node.children)
                    is InlineNode.Link -> append(node.children)
                    is InlineNode.Image -> append(node.alt)
                    InlineNode.LineBreak -> append('\n')
                }
            }
        }
        append(nodes)
    }

    fun plainText(markdown: String): String = plainText(parse(markdown))

    private data class ParsedLink(val label: String, val destination: String, val end: Int)

    private fun parseLink(text: String, start: Int): ParsedLink? {
        if (text.getOrNull(start) != '[') return null
        var depth = 0
        var i = start
        while (i < text.length) {
            when (text[i]) {
                '\\' -> i += 2
                '`' -> {
                    val run = runLength(text, i, '`')
                    val close = indexOfRun(text, i + run, '`', run)
                    i = if (close < 0) i + run else close + run
                }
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
            val c = text[j]
            when {
                quote != null -> if (c == quote) quote = null
                c == '\\' -> j++
                c == '<' -> inAngle = true
                c == '>' -> inAngle = false
                !inAngle && (c == '"' || c == '\'') -> quote = c
                !inAngle && c == '(' -> parens++
                !inAngle && c == ')' -> {
                    parens--
                    if (parens == 0) break
                }
            }
            j++
        }
        if (j >= text.length || parens != 0) return null
        val rawDestination = text.substring(destinationStart, j).trim()
        val destination = rawDestination
            .substringBefore(" \"")
            .substringBefore(" '")
            .removePrefix("<")
            .removeSuffix(">")
            .trim()
        if (destination.isEmpty()) return null
        return ParsedLink(label, destination, j + 1)
    }

    private fun findClosing(text: String, from: Int, marker: Char, length: Int): Int {
        var i = from
        while (i < text.length) {
            when (text[i]) {
                '\\' -> i += 2
                '`' -> {
                    val run = runLength(text, i, '`')
                    val close = indexOfRun(text, i + run, '`', run)
                    i = if (close < 0) i + run else close + run
                }
                marker -> {
                    val run = runLength(text, i, marker)
                    if (run == length && (marker != '_' || isWordBoundaryAfter(text, i + length))) return i
                    i += run
                }
                else -> i++
            }
        }
        return -1
    }

    private fun isWordBoundaryBefore(text: String, index: Int): Boolean =
        index == 0 || !text[index - 1].isLetterOrDigit()

    private fun isWordBoundaryAfter(text: String, index: Int): Boolean =
        index >= text.length || !text[index].isLetterOrDigit()

    private fun runLength(text: String, start: Int, c: Char): Int {
        var i = start
        while (i < text.length && text[i] == c) i++
        return i - start
    }

    private fun indexOfRun(text: String, from: Int, c: Char, length: Int): Int {
        var i = from
        while (i < text.length) {
            if (text[i] == '\\') {
                i += 2
                continue
            }
            if (text[i] == c) {
                val run = runLength(text, i, c)
                if (run == length) return i
                i += run
            } else {
                i++
            }
        }
        return -1
    }

    private data class Entity(val value: String, val end: Int)

    private fun decodeEntity(text: String, start: Int): Entity? {
        val semi = text.indexOf(';', start + 1)
        if (semi < 0 || semi - start > 12) return null
        val body = text.substring(start + 1, semi)
        val value = when {
            body == "amp" -> "&"
            body == "lt" -> "<"
            body == "gt" -> ">"
            body == "quot" -> "\""
            body == "apos" -> "'"
            body == "nbsp" -> " "
            body == "ndash" -> "–"
            body == "mdash" -> "—"
            body == "hellip" -> "…"
            body == "copy" -> "©"
            body == "reg" -> "®"
            body == "trade" -> "™"
            body.startsWith("#x") || body.startsWith("#X") ->
                body.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
            body.startsWith("#") ->
                body.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) }
            else -> null
        } ?: return null
        return Entity(value, semi + 1)
    }
}
