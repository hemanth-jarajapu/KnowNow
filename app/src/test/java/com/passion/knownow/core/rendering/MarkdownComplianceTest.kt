package com.passion.knownow.core.rendering

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Standard CommonMark/GFM behaviour that the reader relies on. These are deliberately narrow
 * assertions: one construct in, one exact expectation out. Broad "contains" checks hide the
 * small formatting mistakes that make a reader feel broken.
 */
class MarkdownComplianceTest {

    private fun paragraph(markdown: String): MarkdownBlock.Paragraph =
        MarkdownAstParser.parseBlocks(markdown)
            .filterIsInstance<MarkdownBlock.Paragraph>()
            .single()

    private fun text(markdown: String): String = InlineMarkdownParser.plainText(paragraph(markdown).inlines)

    private fun inlineText(markdown: String): String =
        InlineMarkdownParser.plainText(MarkdownAstParser.parseInline(markdown))

    private fun links(blocks: List<MarkdownBlock>): List<InlineNode.Link> {
        val out = mutableListOf<InlineNode.Link>()
        fun walk(nodes: List<InlineNode>) {
            nodes.forEach { node ->
                if (node is InlineNode.Link) out += node
                val children = when (node) {
                    is InlineNode.Link -> node.children
                    is InlineNode.Strong -> node.children
                    is InlineNode.Emphasis -> node.children
                    is InlineNode.Strikethrough -> node.children
                    else -> emptyList()
                }
                walk(children)
            }
        }
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Paragraph -> walk(block.inlines)
                is MarkdownBlock.Heading -> walk(block.inlines)
                is MarkdownBlock.ListBlock -> block.items.forEach { walk(it.blocks.flatMap { b ->
                    when (b) { is MarkdownBlock.Paragraph -> b.inlines; else -> emptyList() }
                }) }
                is MarkdownBlock.BlockQuote -> links(block.blocks).forEach { out += it }
                else -> Unit
            }
        }
        return out
    }

    @Test
    fun `escaped punctuation is literal`() {
        assertEquals("*not emphasis*", text("""\*not emphasis\*"""))
        assertEquals("[not a link]", text("""\[not a link\]"""))
        assertEquals("a_b_c", text("a\\_b\\_c"))
    }

    @Test
    fun `escaped backslash does not swallow the following delimiter`() {
        assertEquals("\\* weird *", text("""\\* weird \*"""))
    }

    @Test
    fun `code spans keep inner backticks and apply CommonMark space trimming`() {
        val codes = paragraph("`` a ` b `` and `   ` and `  c  `")
            .inlines.filterIsInstance<InlineNode.Code>()
        assertEquals(listOf("a ` b", "   ", " c "), codes.map { it.value })
    }

    @Test
    fun `character references are decoded in prose and labels but not in code`() {
        val value = text("&amp; &copy; &#8212; `&amp;` [Tom &amp; Jerry](https://example.com)")
        assertTrue(value.contains("& © —"))
        assertTrue(value.contains("Tom & Jerry"))
        assertTrue(value.contains("&amp;"))
    }

    @Test
    fun `link destinations decode character references`() {
        val link = links(MarkdownAstParser.parseBlocks("[x](https://e.com/?a=1&amp;b=2)")).single()
        assertEquals("https://e.com/?a=1&b=2", link.destination)
    }

    @Test
    fun `reference links resolve and keep their label`() {
        val blocks = MarkdownAstParser.parseBlocks("[the form][ref]\n\n[ref]: https://example.com/form.md")
        val link = links(blocks).single()
        assertEquals("https://example.com/form.md", link.destination)
        assertEquals("the form", InlineMarkdownParser.plainText(link.children))
    }

    @Test
    fun `reference images keep their alt text`() {
        val blocks = MarkdownAstParser.parseBlocks("![alt text][img]\n\n[img]: https://example.com/x.png")
        val node = blocks.filterIsInstance<MarkdownBlock.Paragraph>().single().inlines.single()
        assertTrue(node is InlineNode.Image)
        assertEquals("alt text", (node as InlineNode.Image).alt)
        assertEquals("https://example.com/x.png", node.destination)
    }

    @Test
    fun `email autolinks become mailto links without printing their brackets`() {
        val blocks = MarkdownAstParser.parseBlocks("<a@b.com>")
        assertEquals("a@b.com", text("<a@b.com>"))
        val link = links(blocks).single()
        assertEquals("mailto:a@b.com", link.destination)
    }

    @Test
    fun `url autolinks and GFM bare urls are both links`() {
        val angle = MarkdownAstParser.parseBlocks("<https://example.com/a_(b)>")
        assertEquals("https://example.com/a_(b)", links(angle).single().destination)
        val bare = MarkdownAstParser.parseBlocks("see https://example.com/x today")
        assertEquals("https://example.com/x", links(bare).single().destination)
        assertEquals("see https://example.com/x today", text("see https://example.com/x today"))
    }

    @Test
    fun `both hard break syntaxes produce a newline with no following space`() {
        assertEquals("one\ntwo", text("one  \ntwo"))
        assertEquals("one\ntwo", text("one\\\ntwo"))
        assertEquals("one\ntwo", text("one<br>two"))
    }

    @Test
    fun `a soft break is a space, not a newline`() {
        assertEquals("one two", text("one\ntwo"))
    }

    @Test
    fun `setext headings are recognised`() {
        val blocks = MarkdownAstParser.parseBlocks("Title\n=====\n\nSub\n---")
        val headings = blocks.filterIsInstance<MarkdownBlock.Heading>()
        assertEquals(listOf(1, 2), headings.map { it.level })
    }

    @Test
    fun `bare delimiter runs stay literal`() {
        assertEquals("** ** and * *", text("** ** and * *"))
        assertEquals("~~ ~~", text("~~ ~~"))
    }

    @Test
    fun `nested emphasis keeps every style level`() {
        val strong = paragraph("**bold *and* italic**").inlines.filterIsInstance<InlineNode.Strong>().single()
        val emphasis = strong.children.filterIsInstance<InlineNode.Emphasis>().single()
        assertTrue(emphasis.children.any { it is InlineNode.Text })
    }

    @Test
    fun `block quote markers never leak into the rendered text`() {
        val quote = MarkdownAstParser.parseBlocks("> quoted **text**")
            .filterIsInstance<MarkdownBlock.BlockQuote>().single()
        val p = quote.blocks.filterIsInstance<MarkdownBlock.Paragraph>().single()
        assertEquals("quoted text", InlineMarkdownParser.plainText(p.inlines))
    }

    @Test
    fun `inline fragments preserve breaks for table cells`() {
        assertEquals("first\nsecond", inlineText("first<br>second"))
        assertEquals("first\nsecond", inlineText("first  \nsecond"))
    }

    @Test
    fun `only the first word of a fence info string is the language`() {
        val code = MarkdownAstParser.parseBlocks("```js extra words\nx = 1\n```")
            .filterIsInstance<MarkdownBlock.Code>().single()
        assertEquals("js", code.language)
        assertEquals("x = 1", code.code)
    }

    @Test
    fun `fuzz a wide vocabulary of markdown without throwing`() {
        val tokens = listOf(
            "# h", "## h", "- a", "1. b", "> q", "```", "~~~", "| a | b |", "--- | ---",
            "**bold**", "*em*", "~~gone~~", "`code`", "[x](u)", "![alt](u)", "[r][d]",
            "[d]: u", "<https://e.com>", "<a@b.com>", "&amp;", "\\*", "plain", "", "  ",
            "\t", "<br>", "<span>", "</span>", "a  \n", "é", "👀",
        )
        val random = Random(20261129)
        repeat(400) {
            val source = buildString {
                repeat(random.nextInt(2, 12)) { append(tokens[random.nextInt(tokens.size)]).append('\n') }
            }
            MarkdownAstParser.parseBlocks(source)
            MarkdownAstParser.parseInline(source)
        }
    }
}
