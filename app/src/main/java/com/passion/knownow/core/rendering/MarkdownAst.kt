package com.passion.knownow.core.rendering

import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser
import com.passion.knownow.core.parsing.HtmlEntities

/**
 * A block of a markdown document, ready for the Compose renderer.
 *
 * Blocks are deliberately semantic rather than visual: a heading knows its level, a list knows
 * whether it is ordered and where it starts, and a code block knows its language. The UI layer
 * owns all spacing and colour decisions, so the same tree can be rendered in the reader, in a
 * note preview or in a test without carrying styling around.
 */
sealed interface MarkdownBlock {
    data class Heading(val level: Int, val inlines: List<InlineNode>) : MarkdownBlock
    data class Paragraph(val inlines: List<InlineNode>) : MarkdownBlock

    data class ListBlock(
        val ordered: Boolean,
        val start: Int,
        val items: List<ListItem>,
    ) : MarkdownBlock

    data class ListItem(
        val blocks: List<MarkdownBlock>,
        val checked: Boolean? = null,
    )

    data class BlockQuote(val blocks: List<MarkdownBlock>) : MarkdownBlock
    data class Code(val code: String, val language: String?) : MarkdownBlock
    data object ThematicBreak : MarkdownBlock
    data class Table(val model: TableModel) : MarkdownBlock

    /** A raw HTML block that could not be turned into a table. */
    data class Html(val text: String) : MarkdownBlock
}

/**
 * Parses CommonMark/GFM into [MarkdownBlock]s with the same JetBrains parser the rest of the
 * app already depends on.
 *
 * The important difference from the old rendering layer is that emphasis is decided by the
 * CommonMark delimiter rules, not by a regular expression over the source. A run of `**` that
 * cannot open emphasis (because it is followed by a space) is therefore never rendered as a
 * stray pair of asterisks; it is either a valid span or ordinary text.
 */
object MarkdownAstParser {

    private val whitespaceRun = Regex("[ \\t]+")
    private val htmlTag = Regex("<[^>]+>")
    private val escapable = setOf(
        '!', '"', '#', '$', '%', '&', '\'', '(', ')', '*', '+', ',', '-', '.', '/', ':', ';',
        '<', '=', '>', '?', '@', '[', '\\', ']', '^', '_', '`', '{', '|', '}', '~',
    )

    /** Parses a complete markdown fragment into renderable blocks. */
    fun parseBlocks(markdown: String): List<MarkdownBlock> {
        if (markdown.isBlank()) return emptyList()
        val tree = parseTree(markdown)
        val definitions = linkDefinitions(tree, markdown)
        return blocksOf(tree, markdown, definitions)
    }

    /**
     * Parses a short inline fragment — a table cell, a label, a search snippet — into the same
     * [InlineNode] tree the block renderer uses.
     *
     * Line breaks are preserved as [InlineNode.LineBreak] because table cells use `<br>` to
     * mean a real break, while a wrapped paragraph line is just a space.
     */
    fun parseInline(markdown: String): List<InlineNode> {
        if (markdown.isEmpty()) return emptyList()
        val tree = parseTree(markdown)
        val definitions = linkDefinitions(tree, markdown)
        val out = mutableListOf<InlineNode>()
        for (block in tree.children) {
            if (block.type == MarkdownElementTypes.LINK_DEFINITION) continue
            val inlines = inlineOfBlock(block, markdown, definitions)
            if (inlines.isEmpty()) continue
            if (out.isNotEmpty() && out.lastOrNull() != InlineNode.LineBreak) {
                out += InlineNode.LineBreak
            }
            out += inlines
        }
        return normalizeInline(out)
    }

    // ------------------------------------------------------------------ blocks

    private fun parseTree(markdown: String) =
        MarkdownParser(GFMFlavourDescriptor(), false, CancellationToken.NonCancellable)
            .buildMarkdownTreeFromString(markdown as CharSequence)

    private fun blocksOf(
        container: ASTNode,
        source: String,
        definitions: Map<String, String>,
        inQuote: Boolean = false,
    ): List<MarkdownBlock> {
        val out = mutableListOf<MarkdownBlock>()
        for (child in container.children) {
            when (child.type) {
                MarkdownElementTypes.PARAGRAPH -> {
                    val inlines = inlineOf(child, source, definitions, skipQuoteMarkers = inQuote)
                    if (inlines.isNotEmpty()) out += MarkdownBlock.Paragraph(inlines)
                }

                MarkdownElementTypes.UNORDERED_LIST ->
                    out += listBlock(child, source, definitions, ordered = false, inQuote = inQuote)

                MarkdownElementTypes.ORDERED_LIST ->
                    out += listBlock(child, source, definitions, ordered = true, inQuote = inQuote)

                MarkdownElementTypes.BLOCK_QUOTE ->
                    out += MarkdownBlock.BlockQuote(blocksOf(child, source, definitions, inQuote = true))

                MarkdownElementTypes.CODE_FENCE ->
                    out += codeFence(child, source)

                MarkdownElementTypes.CODE_BLOCK ->
                    out += indentedCode(child, source)

                MarkdownTokenTypes.HORIZONTAL_RULE -> out += MarkdownBlock.ThematicBreak

                MarkdownElementTypes.HTML_BLOCK -> {
                    val raw = child.getTextInNode(source).toString()
                    if (raw.contains("<table", ignoreCase = true)) {
                        val model = HtmlTableParser.parse(raw)
                        if (!model.isEmpty) out += MarkdownBlock.Table(model)
                    } else {
                        val text = plainHtml(raw)
                        if (text.isNotEmpty()) out += MarkdownBlock.Html(text)
                    }
                }

                GFMElementTypes.TABLE -> {
                    val model = gfmTable(child, source)
                    if (model != null) out += MarkdownBlock.Table(model)
                }

                MarkdownElementTypes.LINK_DEFINITION -> Unit

                else -> {
                    val level = headingLevel(child.type)
                    if (level != null) {
                        val content = headingContent(child) ?: child
                        val inlines = inlineOf(content, source, definitions, skipQuoteMarkers = inQuote)
                        if (inlines.isNotEmpty()) out += MarkdownBlock.Heading(level, inlines)
                    } else if (child.children.isNotEmpty()) {
                        // An unfamiliar wrapper (an extension block, a list item reached
                        // directly) still contains ordinary blocks worth showing.
                        out += blocksOf(child, source, definitions, inQuote)
                    }
                }
            }
        }
        return out
    }

    private fun headingLevel(type: IElementType): Int? = when (type) {
        MarkdownElementTypes.ATX_1 -> 1
        MarkdownElementTypes.ATX_2 -> 2
        MarkdownElementTypes.ATX_3 -> 3
        MarkdownElementTypes.ATX_4 -> 4
        MarkdownElementTypes.ATX_5 -> 5
        MarkdownElementTypes.ATX_6 -> 6
        MarkdownElementTypes.SETEXT_1 -> 1
        MarkdownElementTypes.SETEXT_2 -> 2
        else -> null
    }

    private fun headingContent(node: ASTNode): ASTNode? = node.children.firstOrNull {
        it.type == MarkdownTokenTypes.ATX_CONTENT || it.type == MarkdownTokenTypes.SETEXT_CONTENT
    }

    private fun listBlock(
        node: ASTNode,
        source: String,
        definitions: Map<String, String>,
        ordered: Boolean,
        inQuote: Boolean = false,
    ): MarkdownBlock.ListBlock {
        val items = node.children
            .filter { it.type == MarkdownElementTypes.LIST_ITEM }
            .map { item ->
                val checked = item.children
                    .firstOrNull { it.type == GFMTokenTypes.CHECK_BOX }
                    ?.getTextInNode(source)
                    ?.toString()
                    ?.contains('x', ignoreCase = true)
                MarkdownBlock.ListItem(blocksOf(item, source, definitions, inQuote), checked)
            }
        val start = if (ordered) {
            node.children
                .firstOrNull { it.type == MarkdownElementTypes.LIST_ITEM }
                ?.children
                ?.firstOrNull { it.type == MarkdownTokenTypes.LIST_NUMBER }
                ?.getTextInNode(source)
                ?.toString()
                ?.trim()
                ?.trimEnd('.', ')')
                ?.toIntOrNull()
                ?: 1
        } else {
            1
        }
        return MarkdownBlock.ListBlock(ordered = ordered, start = start, items = items)
    }

    private fun codeFence(node: ASTNode, source: String): MarkdownBlock.Code {
        val start = node.children.firstOrNull { it.type == MarkdownTokenTypes.CODE_FENCE_START }
        val end = node.children.firstOrNull { it.type == MarkdownTokenTypes.CODE_FENCE_END }
        val firstEol = node.children.firstOrNull { it.type == MarkdownTokenTypes.EOL }
        val contentStart = firstEol?.endOffset ?: start?.endOffset ?: node.startOffset
        val contentEnd = end?.startOffset ?: node.endOffset
        val code = if (contentEnd >= contentStart) {
            source.substring(contentStart, contentEnd).trimEnd('\n')
        } else {
            ""
        }
        val language = node.children
            .firstOrNull { it.type == MarkdownTokenTypes.FENCE_LANG }
            ?.getTextInNode(source)
            ?.toString()
            ?.trim()
            // CommonMark uses only the first word of the info string as the language.
            ?.substringBefore(' ')
            ?.substringBefore('\t')
            ?.takeIf { it.isNotEmpty() }
        return MarkdownBlock.Code(code = code, language = language)
    }

    private fun indentedCode(node: ASTNode, source: String): MarkdownBlock.Code {
        val code = node.children
            .filter { it.type == MarkdownTokenTypes.CODE_LINE }
            .joinToString("\n") { line ->
                line.getTextInNode(source)
                    .toString()
                    .replaceFirst(Regex("^(?: {1,4}|\\t)"), "")
            }
            .trimEnd()
        return MarkdownBlock.Code(code = code, language = null)
    }

    private fun gfmTable(node: ASTNode, source: String): TableModel? {
        fun cells(container: ASTNode): List<String> = container.children
            .filter { it.type == GFMTokenTypes.CELL }
            .map { it.getTextInNode(source).toString().trim() }

        val headerNode = node.children.firstOrNull { it.type == GFMElementTypes.HEADER }
        val header = headerNode?.let(::cells).orEmpty()
        val rows = node.children
            .filter { it.type == GFMElementTypes.ROW }
            .map(::cells)
            .filter { row -> row.any { it.isNotBlank() } }
        if (header.isEmpty() && rows.isEmpty()) return null
        val width = maxOf(header.size, rows.maxOfOrNull { it.size } ?: 0)
        if (width == 0) return null

        fun List<String>.pad(): List<String> =
            if (size >= width) take(width) else this + List(width - size) { "" }

        return TableModel(
            header = if (header.isEmpty()) emptyList() else header.pad(),
            rows = rows.map { it.pad() },
            kind = TableKind.GENERIC,
        )
    }

    // ------------------------------------------------------------------ inline

    private fun inlineOfBlock(
        node: ASTNode,
        source: String,
        definitions: Map<String, String>,
    ): List<InlineNode> {
        val level = headingLevel(node.type)
        if (level != null) {
            val content = headingContent(node) ?: node
            return inlineOf(content, source, definitions, softBreakNewline = true)
        }
        return when (node.type) {
            MarkdownElementTypes.CODE_FENCE -> listOf(InlineNode.Code(codeFence(node, source).code))
            MarkdownElementTypes.CODE_BLOCK -> listOf(InlineNode.Code(indentedCode(node, source).code))
            MarkdownTokenTypes.HORIZONTAL_RULE -> emptyList()
            else -> inlineOf(node, source, definitions, softBreakNewline = true)
        }
    }

    /** True when an emphasis node contains nothing but its delimiter runs and whitespace. */
    private fun markerOnly(node: ASTNode, source: String): Boolean =
        node.children.none { child ->
            val text = child.getTextInNode(source).toString()
            when {
                child.children.isEmpty() && text.isNotBlank() &&
                    text.all { it == '*' || it == '_' || it == '~' } -> false
                text.isBlank() -> false
                else -> true
            }
        }

    private fun inlineOf(
        node: ASTNode,
        source: String,
        definitions: Map<String, String>,
        softBreakNewline: Boolean = false,
        skipQuoteMarkers: Boolean = false,
        emitDelimiterMarkers: Boolean = true,
    ): List<InlineNode> {
        val out = mutableListOf<InlineNode>()
        val children = node.children

        for (index in children.indices) {
            val child = children[index]
            when (child.type) {
                MarkdownTokenTypes.TEXT -> out += textNode(child, source)
                // `>` in prose is its own token type, distinct from the block-quote marker.
                // Breadcrumb text such as `Change > Administration` must keep the separator.
                MarkdownTokenTypes.GT ->
                    if (children.getOrNull(index - 1)?.type != MarkdownTokenTypes.EMAIL_AUTOLINK) {
                        out += InlineNode.Text(">")
                    }
                MarkdownTokenTypes.LT ->
                    if (children.getOrNull(index + 1)?.type != MarkdownTokenTypes.EMAIL_AUTOLINK) {
                        out += InlineNode.Text("<")
                    }
                MarkdownTokenTypes.WHITE_SPACE ->
                    out += InlineNode.Text(child.getTextInNode(source).toString())

                MarkdownTokenTypes.EOL -> {
                    // A hard break already emitted its own newline; the following EOL is part
                    // of the same break and must not turn into a space.
                    if (out.lastOrNull() != InlineNode.LineBreak) {
                        out += if (softBreakNewline) InlineNode.LineBreak else InlineNode.Text(" ")
                    }
                }

                MarkdownTokenTypes.HARD_LINE_BREAK -> out += InlineNode.LineBreak

                // A delimiter with no matching closer is emitted by the parser as a bare token.
                // Inside a real emphasis span the delimiters are not text; outside one they are
                // literal characters (`\*`, `** **`, `~~ ~~`).
                MarkdownTokenTypes.EMPH, GFMTokenTypes.TILDE ->
                    if (emitDelimiterMarkers) {
                        out += InlineNode.Text(child.getTextInNode(source).toString())
                    }

                // The parser labels every `>` as BLOCK_QUOTE, even one in the middle of a
                // sentence. Only skip it when we really are inside a quoted block.
                MarkdownTokenTypes.BLOCK_QUOTE ->
                    if (!skipQuoteMarkers) out += InlineNode.Text(">")

                MarkdownElementTypes.STRONG,
                MarkdownElementTypes.EMPH,
                GFMElementTypes.STRIKETHROUGH -> {
                    if (markerOnly(child, source)) {
                        // `** **` and `* *` cannot open emphasis in CommonMark; the parser
                        // still emits a wrapper, so keep the source markers verbatim.
                        out += InlineNode.Text(child.getTextInNode(source).toString())
                    } else if (child.children.isNotEmpty()) {
                        val inner = inlineOf(
                            child, source, definitions,
                            skipQuoteMarkers = skipQuoteMarkers,
                            emitDelimiterMarkers = false,
                        )
                        out += when (child.type) {
                            MarkdownElementTypes.STRONG -> InlineNode.Strong(inner)
                            MarkdownElementTypes.EMPH -> InlineNode.Emphasis(inner)
                            else -> InlineNode.Strikethrough(inner)
                        }
                    }
                }

                MarkdownElementTypes.CODE_SPAN ->
                    out += InlineNode.Code(codeSpan(child, source))

                MarkdownElementTypes.INLINE_LINK -> {
                    val link = inlineLink(child, source, definitions)
                    if (link != null) out += link
                }

                MarkdownElementTypes.FULL_REFERENCE_LINK,
                MarkdownElementTypes.SHORT_REFERENCE_LINK -> {
                    val link = referenceLink(child, source, definitions)
                    if (link != null) out += link
                }

                MarkdownElementTypes.IMAGE -> {
                    val image = image(child, source, definitions)
                    if (image != null) out += image
                }

                MarkdownElementTypes.AUTOLINK,
                MarkdownTokenTypes.AUTOLINK -> out += autolink(child, source)

                MarkdownTokenTypes.EMAIL_AUTOLINK -> out += autolink(child, source)

                GFMTokenTypes.GFM_AUTOLINK -> {
                    val url = HtmlEntities.decode(child.getTextInNode(source).toString().trim())
                    if (url.isNotEmpty()) out += InlineNode.Link(listOf(InlineNode.Text(url)), url)
                }

                MarkdownTokenTypes.HTML_TAG -> {
                    val tag = child.getTextInNode(source).toString()
                    if (tag.startsWith("<br", ignoreCase = true)) out += InlineNode.LineBreak
                }

                MarkdownElementTypes.LINK_DEFINITION,
                MarkdownElementTypes.LINK_LABEL,
                MarkdownElementTypes.LINK_DESTINATION,
                MarkdownElementTypes.LINK_TITLE,
                MarkdownElementTypes.LINK_TEXT -> Unit

                else -> {
                    if (child.children.isNotEmpty()) {
                        out += inlineOf(child, source, definitions, softBreakNewline, skipQuoteMarkers)
                    }
                }
            }
        }
        return out
    }

    /**
     * CommonMark processes backslash escapes and character references in a single left-to-right
     * pass. Doing them as two independent regex replacements breaks `\\*` (`\*` is an escaped
     * backslash followed by a literal star, not an escaped star) and `\&amp;` (the escaped
     * ampersand must not introduce an entity).
     */
    private fun textNode(node: ASTNode, source: String): InlineNode =
        InlineNode.Text(decodeInlineText(node.getTextInNode(source).toString()))

    private fun decodeInlineText(raw: String): String = buildString(raw.length) {
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length && raw[i + 1] in escapable) {
                append(raw[i + 1])
                i += 2
                continue
            }
            if (c == '&') {
                val semi = raw.indexOf(';', i + 1)
                if (semi in (i + 1)..(i + 12)) {
                    val reference = raw.substring(i, semi + 1)
                    val decoded = HtmlEntities.decode(reference)
                    if (decoded != reference) {
                        append(decoded)
                        i = semi + 1
                        continue
                    }
                }
            }
            append(c)
            i++
        }
    }

    private fun codeSpan(node: ASTNode, source: String): String {
        val raw = node.getTextInNode(source).toString()
        val ticks = raw.takeWhile { it == '`' }.length
        if (ticks == 0) return raw
        var body = raw.substring(ticks, (raw.length - ticks).coerceAtLeast(ticks))
        body = body.replace('\n', ' ')
        // CommonMark strips one leading and one trailing space when both are present and the
        // span is not made only of spaces.
        if (body.length >= 2 && body.startsWith(" ") && body.endsWith(" ") && body.any { !it.isWhitespace() }) {
            body = body.substring(1, body.length - 1)
        }
        return body
    }

    private fun inlineLink(
        node: ASTNode,
        source: String,
        definitions: Map<String, String>,
    ): InlineNode? {
        val labelNode = node.children.firstOrNull { it.type == MarkdownElementTypes.LINK_TEXT }
            ?: return null
        val destination = node.children
            .firstOrNull { it.type == MarkdownElementTypes.LINK_DESTINATION }
            ?.getTextInNode(source)
            ?.toString()
            ?.trim()
            ?.removeSurrounding("<", ">")
        if (destination.isNullOrBlank()) return null
        return InlineNode.Link(
            inlineOf(labelNode, source, definitions),
            HtmlEntities.decode(destination),
        )
    }

    private fun referenceLink(
        node: ASTNode,
        source: String,
        definitions: Map<String, String>,
    ): InlineNode? {
        val labelNode = node.children.firstOrNull { it.type == MarkdownElementTypes.LINK_TEXT }
        val reference = node.children
            .firstOrNull { it.type == MarkdownElementTypes.LINK_LABEL }
            ?.getTextInNode(source)
            ?.toString()
            ?.trim()
            ?.removeSurrounding("[", "]")
            ?: node.getTextInNode(source).toString().trim().removeSurrounding("[", "]")
        val destination = definitions[normalizeLabel(reference)] ?: return null
        val children = labelNode?.let { inlineOf(it, source, definitions) }
            ?: listOf(InlineNode.Text(reference))
        return InlineNode.Link(children, destination)
    }

    private fun image(
        node: ASTNode,
        source: String,
        definitions: Map<String, String>,
    ): InlineNode? {
        // A reference image wraps a reference link inside the IMAGE node; an inline image puts
        // the destination directly under IMAGE. Support both instead of silently dropping the
        // alt text of `![label][ref]`.
        val reference = node.children.firstOrNull {
            it.type == MarkdownElementTypes.FULL_REFERENCE_LINK ||
                it.type == MarkdownElementTypes.SHORT_REFERENCE_LINK
        }
        val container = reference ?: node
        val labelNode = container.children.firstOrNull { it.type == MarkdownElementTypes.LINK_TEXT }
            ?: node.children.firstOrNull { it.type == MarkdownElementTypes.LINK_TEXT }
        val alt = labelNode?.let { plainText(inlineOf(it, source, definitions)) }.orEmpty()

        val inlineDestination = container.children
            .firstOrNull { it.type == MarkdownElementTypes.LINK_DESTINATION }
            ?: node.children.firstOrNull { it.type == MarkdownElementTypes.LINK_DESTINATION }
        val referenceKey = reference?.children
            ?.firstOrNull { it.type == MarkdownElementTypes.LINK_LABEL }
            ?.getTextInNode(source)
            ?.toString()
            ?.trim()
            ?.removeSurrounding("[", "]")
        val destination = inlineDestination
            ?.getTextInNode(source)
            ?.toString()
            ?.trim()
            ?.removeSurrounding("<", ">")
            ?: referenceKey?.let { definitions[normalizeLabel(it)] }
            ?.let(HtmlEntities::decode)

        return when {
            !destination.isNullOrBlank() -> InlineNode.Image(alt, destination)
            alt.isNotBlank() -> InlineNode.Text(alt)
            else -> null
        }
    }

    private fun autolink(node: ASTNode, source: String): InlineNode {
        val raw = HtmlEntities.decode(
            node.getTextInNode(source).toString().trim().removeSurrounding("<", ">"),
        )
        val destination = when {
            raw.contains("://") || raw.startsWith("mailto:") -> raw
            raw.contains('@') -> "mailto:$raw"
            else -> raw
        }
        return InlineNode.Link(listOf(InlineNode.Text(raw)), destination)
    }

    // ------------------------------------------------------------------ helpers

    private fun linkDefinitions(root: ASTNode, source: String): Map<String, String> {
        val out = mutableMapOf<String, String>()

        fun walk(node: ASTNode) {
            if (node.type == MarkdownElementTypes.LINK_DEFINITION) {
                val label = node.children
                    .firstOrNull { it.type == MarkdownElementTypes.LINK_LABEL }
                    ?.getTextInNode(source)
                    ?.toString()
                    ?.trim()
                    ?.removeSurrounding("[", "]")
                val destination = node.children
                    .firstOrNull { it.type == MarkdownElementTypes.LINK_DESTINATION }
                    ?.getTextInNode(source)
                    ?.toString()
                    ?.trim()
                    ?.removeSurrounding("<", ">")
                if (label != null && destination != null) {
                    out[normalizeLabel(label)] = HtmlEntities.decode(destination)
                }
            }
            node.children.forEach(::walk)
        }

        walk(root)
        return out
    }

    private fun normalizeLabel(label: String): String =
        label.trim().replace(Regex("\\s+"), " ").lowercase()

    /**
     * Collapses runs of spaces, drops spaces at line edges and merges adjacent text nodes.
     * Inline code, links and emphasis keep their own children so a style is never flattened.
     */
    private fun normalizeInline(nodes: List<InlineNode>): List<InlineNode> {
        val out = mutableListOf<InlineNode>()

        fun append(node: InlineNode) {
            when (node) {
                is InlineNode.Text -> {
                    var value = whitespaceRun.replace(node.value, " ")
                    // A soft break after a hard break is part of the same newline. Trim it so
                    // `one  \ntwo` reads as `one\ntwo`, not `one\n two`.
                    if (out.lastOrNull() == InlineNode.LineBreak) value = value.trimStart(' ')
                    if (value.isEmpty()) return
                    val last = out.lastOrNull()
                    if (last is InlineNode.Text) {
                        out[out.lastIndex] = InlineNode.Text(last.value + value)
                    } else {
                        out += InlineNode.Text(value)
                    }
                }

                is InlineNode.LineBreak -> {
                    val last = out.lastOrNull()
                    if (last is InlineNode.Text) {
                        val trimmed = last.value.trimEnd(' ')
                        if (trimmed.isEmpty()) out.removeAt(out.lastIndex)
                        else out[out.lastIndex] = InlineNode.Text(trimmed)
                    }
                    if (out.lastOrNull() != InlineNode.LineBreak) out += InlineNode.LineBreak
                }

                is InlineNode.Strong -> out += InlineNode.Strong(normalizeInline(node.children))
                is InlineNode.Emphasis -> out += InlineNode.Emphasis(normalizeInline(node.children))
                is InlineNode.Strikethrough -> out += InlineNode.Strikethrough(normalizeInline(node.children))
                is InlineNode.Link -> out += InlineNode.Link(normalizeInline(node.children), node.destination)
                else -> out += node
            }
        }

        nodes.forEach(::append)

        val first = out.firstOrNull()
        if (first is InlineNode.Text) {
            val trimmed = first.value.trimStart(' ')
            if (trimmed.isEmpty()) out.removeAt(0) else out[0] = InlineNode.Text(trimmed)
        }
        val last = out.lastOrNull()
        if (last is InlineNode.Text) {
            val trimmed = last.value.trimEnd(' ')
            if (trimmed.isEmpty()) out.removeAt(out.lastIndex) else out[out.lastIndex] = InlineNode.Text(trimmed)
        }
        return out
    }

    private fun plainText(nodes: List<InlineNode>): String = buildString {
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
                    InlineNode.LineBreak -> append(' ')
                }
            }
        }
        append(nodes)
    }

    private fun plainHtml(raw: String): String =
        com.passion.knownow.core.parsing.HtmlEntities.decode(htmlTag.replace(raw, " "))
            .replace(Regex("\\s+"), " ")
            .trim()
}
