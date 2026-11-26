package com.passion.knownow.core.rendering

/**
 * One table, with its structure intact.
 *
 * Earlier revisions flattened every table into "first column = label, everything else = value".
 * That is excellent for a two-column field reference and actively misleading for a three- or
 * four-column matrix, so the model now keeps the original columns and their alignment. The
 * renderer decides how much of that structure a phone can show at once.
 */
data class TableModel(
    val header: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val kind: TableKind = TableKind.GENERIC,
    val alignments: List<ColumnAlignment> = emptyList(),
    val caption: String? = null,
) {
    val columnCount: Int get() = maxOf(header.size, rows.maxOfOrNull { it.size } ?: 0)
    val isEmpty: Boolean get() = header.isEmpty() && rows.isEmpty()

    fun cell(row: Int, column: Int): String = rows.getOrNull(row)?.getOrNull(column).orEmpty()
    fun headerCell(column: Int): String = header.getOrNull(column).orEmpty()
}

enum class ColumnAlignment { START, CENTER, END }

enum class TableKind {
    /** 2–3 columns, a field/parameter reference table. */
    PROPERTIES,

    /** A table with a type/required column beside the description. */
    PARAMETERS,

    /** Navigation cards: the content is a list of links, not data. */
    NAV_CARDS,

    /** A single column: a list. */
    LIST,

    /** Anything else. */
    GENERIC,
}

/** Segments of a section, in document order. */
sealed class Segment {
    data class Text(val content: String) : Segment()
    data class Table(val model: TableModel) : Segment()
}

/**
 * Lifts HTML tables and markdown pipe tables out of the prose stream.
 *
 * ServiceNow publishes both: DITA-generated `<table>` blocks for reference pages and hand-written
 * pipe tables for forms. Both are parsed into the same [TableModel], and the split is code-fence
 * aware so a shell example that happens to contain a pipe is never mistaken for a table.
 */
object HtmlTableParser {
    private val htmlTable = Regex("<table\\b[^>]*>(.*?)</table>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val htmlRow = Regex("<tr\\b[^>]*>(.*?)</tr>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val htmlCell = Regex("<t[hd]\\b([^>]*)>(.*?)</t[hd]>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val colspan = Regex("""colspan\s*=\s*["']?(\d+)""", RegexOption.IGNORE_CASE)
    private val htmlCaption = Regex("<caption\\b[^>]*>(.*?)</caption>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val htmlTag = Regex("<[^>]+>")
    private val separatorCell = Regex("^:?-{2,}:?$")
    private val htmlBreak = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
    private val headerHints = setOf(
        "name", "field", "type", "description", "value", "values", "parameter", "parameters",
        "required", "default", "property", "attribute", "method", "returns", "syntax",
        "option", "options", "meaning", "details", "label", "format", "example",
    )

    /** Parses a single HTML `<table>` block. */
    fun parse(html: String): TableModel {
        val tableMatch = htmlTable.find(html)
            ?: return TableModel(emptyList(), emptyList(), TableKind.GENERIC)
        val body = tableMatch.groupValues[1]
        val caption = htmlCaption.find(body)?.groupValues?.get(1)?.let(::plainText)?.takeIf { it.isNotBlank() }

        val parsedRows = htmlRow.findAll(body).map { row ->
            val cells = mutableListOf<String>()
            htmlCell.findAll(row.groupValues[1]).forEach { cell ->
                val text = cellToMarkdown(cell.groupValues[2])
                cells += text
                // A merged cell still occupies its columns; empty placeholders keep the
                // remaining cells aligned with their headers.
                val span = colspan.find(cell.groupValues[1])?.groupValues?.get(1)?.toIntOrNull() ?: 1
                repeat((span - 1).coerceIn(0, 8)) { cells += "" }
            }
            val isHeader = row.groupValues[1].contains(Regex("<th\\b", RegexOption.IGNORE_CASE))
            Triple(cells, isHeader, row.groupValues[1])
        }.filter { it.first.isNotEmpty() }.toList()

        if (parsedRows.isEmpty()) return TableModel(emptyList(), emptyList(), TableKind.GENERIC)
        val explicitHeader = parsedRows.firstOrNull { it.second }
        // Older DITA output uses `<thead>` with `<td>` cells, and a few hand-written tables
        // have no header markup at all. Treat the first row as a header when either signal is
        // present; otherwise it is just data.
        val firstCells = parsedRows.firstOrNull()?.first.orEmpty()
        val looksLikeHeader = firstCells.isNotEmpty() && firstCells.count { cell ->
            cell.trim().lowercase().replace("*", "").replace("`", "") in headerHints
        } >= maxOf(1, firstCells.size / 2)
        val headerRow = explicitHeader
            ?: parsedRows.firstOrNull()?.takeIf {
                looksLikeHeader || body.contains("<thead", ignoreCase = true)
            }
        val header = headerRow?.first.orEmpty()
        val dataRows = parsedRows.filter { it !== headerRow }.map { it.first }
        val width = maxOf(
            header.size,
            dataRows.maxOfOrNull { it.size } ?: 0,
        )
        if (width == 0) return TableModel(emptyList(), emptyList(), TableKind.GENERIC)
        val paddedHeader = if (header.isEmpty()) emptyList() else header.padTo(width)
        val paddedRows = dataRows.map { it.padTo(width) }.filter { row -> row.any { it.isNotBlank() } }
        return TableModel(
            header = paddedHeader,
            rows = paddedRows,
            kind = inferKind(paddedHeader, width, paddedRows),
            caption = caption,
        )
    }

    /** Splits a section into prose and table segments, in document order. */
    fun splitSegments(markdown: String): List<Segment> {
        val out = mutableListOf<Segment>()
        var cursor = 0
        var fence: String? = null
        var lineStart = 0
        while (lineStart <= markdown.length) {
            val lineEnd = markdown.indexOf('\n', lineStart).let { if (it < 0) markdown.length else it }
            val line = markdown.substring(lineStart, lineEnd)
            val trimmed = line.trimStart()
            val marker = fenceMarker(trimmed)
            if (marker != null) {
                if (fence == null) fence = marker else if (marker == fence) fence = null
            } else if (fence == null) {
                // The table may start after leading whitespace on this line, so look for the
                // tag anywhere inside the line rather than requiring it at column zero.
                val match = htmlTable.find(markdown, lineStart)
                if (match != null && match.range.first in lineStart..lineEnd) {
                    out += splitTextSegments(markdown.substring(cursor, match.range.first))
                    out += Segment.Table(parse(match.value))
                    cursor = match.range.last + 1
                    lineStart = cursor
                    continue
                }
            }
            lineStart = lineEnd + 1
        }
        out += splitTextSegments(markdown.substring(cursor))
        return mergeAdjacentTables(out.filterNot { it is Segment.Text && it.content.isBlank() })
    }

    private fun splitTextSegments(text: String): List<Segment> {
        val out = mutableListOf<Segment>()
        val prose = StringBuilder()
        val pipeBlock = mutableListOf<String>()
        var fence: String? = null

        fun flushProse() {
            val value = prose.toString().trim()
            if (value.isNotEmpty()) out += Segment.Text(value)
            prose.clear()
        }

        fun flushTable() {
            if (pipeBlock.isEmpty()) return
            val model = parsePipeTable(pipeBlock)
            pipeBlock.clear()
            if (model != null) {
                flushProse()
                out += Segment.Table(model)
            }
        }

        for (line in text.lineSequence()) {
            val trimmed = line.trimStart()
            val marker = fenceMarker(trimmed)
            if (marker != null) {
                flushTable()
                if (fence == null) fence = marker else if (marker == fence) fence = null
                prose.appendLine(line)
                continue
            }
            if (fence != null) {
                prose.appendLine(line)
                continue
            }
            val isPipeRow = trimmed.startsWith("|") && unescapedPipeCount(trimmed) >= 1
            if (isPipeRow) {
                flushProse()
                pipeBlock += line
            } else {
                flushTable()
                prose.appendLine(line)
            }
        }
        flushTable()
        flushProse()
        return out
    }

    /** Parses a contiguous markdown pipe-table block. */
    private fun parsePipeTable(lines: List<String>): TableModel? {
        if (lines.size < 2) return null
        val cells = lines.map { splitPipeRow(it.trim()) }
        val separatorIndex = cells.indexOfFirst { row ->
            row.isNotEmpty() && row.all { separatorCell.matches(it.trim()) }
        }
        val hasSeparator = separatorIndex == 1
        val firstRow = cells.firstOrNull().orEmpty()
        val pipeHeaderHint = firstRow.isNotEmpty() && firstRow.count { cell ->
            cell.trim().lowercase().replace("*", "").replace("`", "") in headerHints
        } >= maxOf(1, firstRow.size / 2)
        val header = when {
            hasSeparator -> cells.first()
            pipeHeaderHint -> firstRow
            else -> emptyList()
        }
        val data = when {
            hasSeparator -> cells.drop(separatorIndex + 1)
            pipeHeaderHint -> cells.drop(1)
            else -> cells
        }.filterNot { row -> row.all { it.isBlank() } }
            .filter { row -> row.any { it.isNotBlank() } }
        val width = maxOf(header.size, data.maxOfOrNull { it.size } ?: 0)
        if (width < 1 || data.isEmpty()) return null
        val alignments = if (hasSeparator && separatorIndex >= 0) {
            cells[separatorIndex].map { cell ->
                when {
                    cell.trim().startsWith(":") && cell.trim().endsWith(":") -> ColumnAlignment.CENTER
                    cell.trim().endsWith(":") -> ColumnAlignment.END
                    else -> ColumnAlignment.START
                }
            }
        } else {
            emptyList()
        }
        val paddedHeader = if (header.isEmpty()) emptyList() else header.padTo(width)
        val paddedRows = data.map { it.padTo(width) }
        return TableModel(
            header = paddedHeader,
            rows = paddedRows,
            kind = inferKind(paddedHeader, width, paddedRows),
            alignments = alignments.padTo(width, ColumnAlignment.START),
        )
    }

    /**
     * A single reference page can repeat the same header many times (one table parses per
     * section of the form). Reading three identical headers in a row is noise, so adjacent
     * tables that share a header become one table.
     */
    private fun mergeAdjacentTables(segments: List<Segment>): List<Segment> {
        val merged = mutableListOf<Segment>()
        for (segment in segments) {
            val previous = merged.lastOrNull() as? Segment.Table
            if (segment is Segment.Table &&
                previous != null &&
                segment.model.kind != TableKind.NAV_CARDS &&
                previous.model.kind == segment.model.kind &&
                segment.model.header.isNotEmpty() &&
                previous.model.header == segment.model.header
            ) {
                merged[merged.lastIndex] = Segment.Table(
                    previous.model.copy(rows = previous.model.rows + segment.model.rows)
                )
            } else {
                merged += segment
            }
        }
        return merged
    }

    private fun inferKind(header: List<String>, colCount: Int, rows: List<List<String>>): TableKind {
        val h = header.map { it.lowercase() }
        val hasDescription = h.any { it.contains("description") || it.contains("details") || it.contains("meaning") }
        val hasType = h.any { it.contains("type") || it.contains("required") || it.contains("data type") }
        return when {
            colCount == 1 -> TableKind.LIST
            colCount == 2 && hasDescription -> TableKind.PROPERTIES
            colCount == 2 -> TableKind.PROPERTIES
            hasDescription && hasType -> TableKind.PARAMETERS
            hasDescription && colCount >= 3 -> TableKind.PARAMETERS
            rows.isNotEmpty() && rows.all { it.size <= 3 } && colCount == 3 -> TableKind.PARAMETERS
            else -> TableKind.GENERIC
        }
    }

    /** Splits on pipes that are not escaped and not inside an inline code span. */
    private fun splitPipeRow(line: String): List<String> {
        val trimmed = line.trim().removePrefix("|").removeSuffix("|")
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var inCode = false
        var i = 0
        while (i < trimmed.length) {
            val c = trimmed[i]
            when {
                c == '\\' && i + 1 < trimmed.length -> {
                    val next = trimmed[i + 1]
                    if (next == '|') {
                        current.append('|')
                    } else {
                        current.append(c).append(next)
                    }
                    i += 2
                }
                c == '`' -> {
                    inCode = !inCode
                    current.append(c)
                    i++
                }
                c == '|' && !inCode -> {
                    out += current.toString().trim()
                    current.clear()
                    i++
                }
                else -> {
                    current.append(c)
                    i++
                }
            }
        }
        out += current.toString().trim()
        return out
    }

    private fun unescapedPipeCount(line: String): Int {
        var count = 0
        var i = 0
        var inCode = false
        while (i < line.length) {
            when {
                line[i] == '\\' -> i += 2
                line[i] == '`' -> { inCode = !inCode; i++ }
                line[i] == '|' && !inCode -> { count++; i++ }
                else -> i++
            }
        }
        return count
    }

    private fun fenceMarker(trimmed: String): String? = when {
        trimmed.startsWith("```") -> "```"
        trimmed.startsWith("~~~") -> "~~~"
        else -> null
    }

    private fun cellToMarkdown(raw: String): String {
        var text = raw
        // A `<br>` in a reference cell is a deliberate line break (Type / Default / Where),
        // not a space; keeping it lets the reader see the three facts on three lines.
        text = htmlBreak.replace(text, "\n")
        text = text.replace(Regex("<a\\b[^>]*href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))) { match ->
            val href = decodeEntities(match.groupValues[1])
            val label = plainText(match.groupValues[2])
            if (href.isBlank()) label else "[$label]($href)"
        }
        text = text.replace(Regex("<(strong|b)\\b[^>]*>(.*?)</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "**$2**")
        text = text.replace(Regex("<(em|i)\\b[^>]*>(.*?)</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "*$2*")
        text = text.replace(Regex("<code\\b[^>]*>(.*?)</code>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "`$1`")
        text = htmlTag.replace(text, " ")
        text = decodeEntities(text)
        return text
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex(" *\\n *"), "\n")
            .trim()
    }

    private fun plainText(raw: String): String =
        decodeEntities(htmlTag.replace(raw, " ")).replace(Regex("\\s+"), " ").trim()

    private fun decodeEntities(text: String): String = buildString(text.length) {
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '&') {
                val semi = text.indexOf(';', i + 1)
                if (semi in (i + 1)..(i + 12)) {
                    val entity = text.substring(i + 1, semi)
                    val value = when {
                        entity == "amp" -> "&"
                        entity == "lt" -> "<"
                        entity == "gt" -> ">"
                        entity == "quot" -> "\""
                        entity == "apos" -> "'"
                        entity == "nbsp" -> " "
                        entity == "ndash" -> "–"
                        entity == "mdash" -> "—"
                        entity == "hellip" -> "…"
                        entity == "copy" -> "©"
                        entity == "reg" -> "®"
                        entity == "trade" -> "™"
                        entity.startsWith("#x") || entity.startsWith("#X") ->
                            entity.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
                        entity.startsWith("#") ->
                            entity.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) }
                        else -> null
                    }
                    if (value != null) {
                        append(value)
                        i = semi + 1
                        continue
                    }
                }
            }
            append(c)
            i++
        }
    }

    private fun List<String>.padTo(size: Int): List<String> =
        if (this.size >= size) this.take(size) else this + List(size - this.size) { "" }

    private fun <T> List<T>.padTo(size: Int, value: T): List<T> =
        if (this.size >= size) this.take(size) else this + List(size - this.size) { value }
}
