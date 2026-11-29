package com.passion.knownow.core.rendering

import com.passion.knownow.core.parsing.DocNormalizer
import com.passion.knownow.core.parsing.FrontmatterParser
import com.passion.knownow.core.parsing.MarkdownToc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * End-to-end checks against the real ServiceNow pages the reader is meant to display.
 *
 * These use the exact pipeline the reader uses — frontmatter, normalizer, section splitting,
 * table lifting and the AST parser — so a regression in any one of those stages shows up here.
 * The samples live next to the Android project; CI that does not ship them skips these tests.
 */
class SampleRenderingTest {

    private fun sample(name: String): String {
        // Gradle's unit-test working directory varies by version, so look through the
        // handful of parents between the module and the workspace root.
        val file = listOf(".", "..", "../..", "../../..")
            .asSequence()
            .map { File(it, name) }
            .firstOrNull { it.isFile }
            ?: File(name)
        assumeTrue("missing sample $name (looked from ${File(".").absolutePath})", file.isFile)
        val (meta, body) = FrontmatterParser.parse(file.readText())
        val slug = meta["slug"] ?: name.removePrefix("sample_").substringBefore('_')
        return DocNormalizer.normalize(body, meta["title"], slug, name)
    }

    private fun blocksOf(body: String): List<MarkdownBlock> =
        MarkdownToc.sections(body).flatMap { section ->
            HtmlTableParser.splitSegments(section.markdown).flatMap { segment ->
                when (segment) {
                    is Segment.Text -> MarkdownAstParser.parseBlocks(segment.content)
                    is Segment.Table -> listOf(MarkdownBlock.Table(segment.model))
                }
            }
        }

    private fun InlineNode.plain(): String = InlineMarkdownParser.plainText(listOf(this))

    private fun collect(blocks: List<MarkdownBlock>): List<InlineNode> {
        val out = mutableListOf<InlineNode>()
        fun addAll(nodes: List<InlineNode>) {
            nodes.forEach { node ->
                out += node
                val children = when (node) {
                    is InlineNode.Strong -> node.children
                    is InlineNode.Emphasis -> node.children
                    is InlineNode.Strikethrough -> node.children
                    is InlineNode.Link -> node.children
                    else -> emptyList()
                }
                addAll(children)
            }
        }
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> addAll(block.inlines)
                is MarkdownBlock.Paragraph -> addAll(block.inlines)
                is MarkdownBlock.BlockQuote -> addAll(collect(block.blocks))
                is MarkdownBlock.ListBlock -> block.items.forEach { addAll(collect(it.blocks)) }
                else -> Unit
            }
        }
        return out
    }

    private fun visibleText(blocks: List<MarkdownBlock>): String =
        collect(blocks).joinToString(" ") { it.plain() }

    @Test
    fun `glideform sample renders bold and headings without stray asterisks`() {
        val blocks = blocksOf(sample("sample_glideform.md"))
        assertTrue(blocks.any { it is MarkdownBlock.Heading })
        val text = visibleText(blocks)
        assertTrue(text.contains("Note"))
        assertFalse("literal asterisks leaked: $text", text.contains("**"))
        assertTrue(
            blocks.filterIsInstance<MarkdownBlock.Paragraph>()
                .any { p -> p.inlines.any { it is InlineNode.Strong } },
        )
        assertTrue(
            "internal links must stay resolvable by the reader",
            collect(blocks).filterIsInstance<InlineNode.Link>()
                .any { it.destination == "knn://doc/api-reference/api-client.md" },
        )
    }

    @Test
    fun `incident sample renders its navigation lists and nested bullets`() {
        val blocks = blocksOf(sample("sample_incident.md"))
        val lists = blocks.filterIsInstance<MarkdownBlock.ListBlock>()
        assertTrue(lists.isNotEmpty())
        assertTrue(
            "no nested list found",
            lists.any { outer -> outer.items.any { item -> item.blocks.any { it is MarkdownBlock.ListBlock } } },
        )
        assertFalse("literal asterisks leaked", visibleText(blocks).contains("**"))
    }

    @Test
    fun `risk calculator sample keeps bold inside HTML table cells`() {
        val blocks = blocksOf(sample("sample_riskcalc.md"))
        val table = blocks.filterIsInstance<MarkdownBlock.Table>().firstOrNull()
            ?: blocks.filterIsInstance<MarkdownBlock.Paragraph>().first().let {
                error("risk calculator table was not lifted out of the document")
            }
        assertTrue(table.model.rows.isNotEmpty())
        val cells = table.model.header + table.model.rows.flatten()
        assertTrue(
            "bold lost in table: $cells",
            cells.any { MarkdownAstParser.parseInline(it).any { node -> node is InlineNode.Strong } },
        )
        val renderedCells = cells.map { InlineMarkdownParser.plainText(MarkdownAstParser.parseInline(it)) }
        assertFalse(
            "literal asterisks leaked in a rendered cell: ${renderedCells.filter { it.contains("**") }}",
            renderedCells.any { it.contains("**") },
        )
    }

    @Test
    fun `change management properties sample parses every block kind it contains`() {
        val blocks = blocksOf(
            sample("sample_it-service-management_change-management_r_ChangeManagementProperties.md"),
        )
        assertTrue(blocks.isNotEmpty())
        assertTrue(blocks.any { it is MarkdownBlock.Heading })
        assertTrue(blocks.any { it is MarkdownBlock.Paragraph })
        assertTrue(blocks.any { it is MarkdownBlock.Table })
        assertFalse("literal asterisks leaked", visibleText(blocks).contains("**"))
    }

    @Test
    fun `all samples produce blocks with consistent table widths`() {
        listOf(
            "sample_glideform.md",
            "sample_incident.md",
            "sample_riskcalc.md",
            "sample_it-service-management_change-management_r_ChangeManagementProperties.md",
            "sample_api-reference_index.md",
            "sample_glossary_index.md",
        ).forEach { name ->
            val blocks = blocksOf(sample(name))
            blocks.filterIsInstance<MarkdownBlock.Table>().forEach { table ->
                assertEquals(
                    "$name has ragged table rows",
                    table.model.columnCount,
                    table.model.rows.maxOfOrNull { it.size } ?: 0,
                )
            }
        }
    }
}
