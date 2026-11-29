package com.passion.knownow.core.rendering

import com.passion.knownow.core.parsing.DocNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownAstParserTest {

    private fun blocks(markdown: String) = MarkdownAstParser.parseBlocks(markdown)

    @Test
    fun `strong emphasis becomes a strong span`() {
        val paragraph = blocks("A **bold** word.").filterIsInstance<MarkdownBlock.Paragraph>().single()
        assertTrue(paragraph.inlines.any { it is InlineNode.Strong })
    }

    @Test
    fun `bold with padding is repaired before parsing`() {
        val normalized = DocNormalizer.normalize(
            "-   ** [Omitted image \"x\"] Release Notes**",
            title = null,
        )
        assertEquals("-   **Release Notes**", normalized)
        val item = blocks(normalized)
            .filterIsInstance<MarkdownBlock.ListBlock>()
            .single()
            .items
            .single()
        val paragraph = item.blocks.filterIsInstance<MarkdownBlock.Paragraph>().single()
        assertTrue(paragraph.inlines.any { it is InlineNode.Strong })
        assertFalse(
            paragraph.inlines.filterIsInstance<InlineNode.Text>().any { it.value.contains('*') },
        )
    }

    @Test
    fun `bold and italic combine`() {
        val paragraph = blocks("***both***").filterIsInstance<MarkdownBlock.Paragraph>().single()
        val emphasis = paragraph.inlines.filterIsInstance<InlineNode.Emphasis>().single()
        assertTrue(emphasis.children.any { it is InlineNode.Strong })
    }

    @Test
    fun `underscores inside an identifier are not emphasis`() {
        val paragraph = blocks("Use sys_user_role here.").filterIsInstance<MarkdownBlock.Paragraph>().single()
        assertTrue(paragraph.inlines.none { it is InlineNode.Emphasis })
        assertEquals("Use sys_user_role here.", InlineMarkdownParser.plainText(paragraph.inlines))
    }

    @Test
    fun `nested lists keep their structure`() {
        val list = blocks("- one\n  - two\n  - three\n- four")
            .filterIsInstance<MarkdownBlock.ListBlock>()
            .single()
        assertEquals(2, list.items.size)
        assertEquals(false, list.ordered)
        val nested = list.items.first().blocks.filterIsInstance<MarkdownBlock.ListBlock>().single()
        assertEquals(2, nested.items.size)
    }

    @Test
    fun `ordered list keeps its start number`() {
        val list = blocks("3. three\n4. four")
            .filterIsInstance<MarkdownBlock.ListBlock>()
            .single()
        assertTrue(list.ordered)
        assertEquals(3, list.start)
        assertEquals(2, list.items.size)
    }

    @Test
    fun `task list records the checkbox state`() {
        val list = blocks("- [x] done\n- [ ] todo")
            .filterIsInstance<MarkdownBlock.ListBlock>()
            .single()
        assertEquals(true, list.items[0].checked)
        assertEquals(false, list.items[1].checked)
    }

    @Test
    fun `fenced code keeps its language and body`() {
        val code = blocks("```js\nconst x = 1;\n```")
            .filterIsInstance<MarkdownBlock.Code>()
            .single()
        assertEquals("js", code.language)
        assertEquals("const x = 1;", code.code)
    }

    @Test
    fun `block quote contains its paragraph`() {
        val quote = blocks("> quoted **text**")
            .filterIsInstance<MarkdownBlock.BlockQuote>()
            .single()
        assertTrue(quote.blocks.any { it is MarkdownBlock.Paragraph })
    }

    @Test
    fun `link label and destination are kept`() {
        val paragraph = blocks("See [the form](https://example.com/a_(b).md).")
            .filterIsInstance<MarkdownBlock.Paragraph>()
            .single()
        val link = paragraph.inlines.filterIsInstance<InlineNode.Link>().single()
        assertEquals("https://example.com/a_(b).md", link.destination)
        assertEquals("the form", InlineMarkdownParser.plainText(link.children))
    }

    @Test
    fun `reference links resolve against their definition`() {
        val paragraph = blocks("[the form][ref]\n\n[ref]: https://example.com/form")
            .filterIsInstance<MarkdownBlock.Paragraph>()
            .single()
        val link = paragraph.inlines.filterIsInstance<InlineNode.Link>().single()
        assertEquals("https://example.com/form", link.destination)
    }

    @Test
    fun `inline code drops its backticks`() {
        val paragraph = blocks("Use `g_form` here.").filterIsInstance<MarkdownBlock.Paragraph>().single()
        val code = paragraph.inlines.filterIsInstance<InlineNode.Code>().single()
        assertEquals("g_form", code.value)
    }

    @Test
    fun `a hard break becomes a line break`() {
        val paragraph = blocks("first  \nsecond")
            .filterIsInstance<MarkdownBlock.Paragraph>()
            .single()
        assertTrue(paragraph.inlines.any { it is InlineNode.LineBreak })
    }

    @Test
    fun `inline fragments keep line breaks for table cells`() {
        val nodes = MarkdownAstParser.parseInline("first\nsecond")
        assertTrue(nodes.any { it is InlineNode.LineBreak })
        assertEquals("first\nsecond", InlineMarkdownParser.plainText(nodes))
    }

    @Test
    fun `strikethrough is a GFM span`() {
        val paragraph = blocks("~~old~~ new").filterIsInstance<MarkdownBlock.Paragraph>().single()
        assertTrue(paragraph.inlines.any { it is InlineNode.Strikethrough })
    }

    @Test
    fun `thematic break is its own block`() {
        assertTrue(blocks("before\n\n---\n\nafter").any { it is MarkdownBlock.ThematicBreak })
    }

    @Test
    fun `an inline greater-than sign is kept in prose`() {
        val paragraph = blocks("In **Change** > **Administration** > **Risk Properties**.")
            .filterIsInstance<MarkdownBlock.Paragraph>()
            .single()
        assertEquals(
            "In Change > Administration > Risk Properties.",
            InlineMarkdownParser.plainText(paragraph.inlines),
        )
        assertEquals(3, paragraph.inlines.count { it is InlineNode.Strong })
    }

    @Test
    fun `a block quote marker is not shown as text`() {
        val quote = blocks("> quoted text")
            .filterIsInstance<MarkdownBlock.BlockQuote>()
            .single()
        val text = InlineMarkdownParser.plainText(collectBlockInlines(quote.blocks))
        assertEquals("quoted text", text.trim())
    }

    private fun collectBlockInlines(blocks: List<MarkdownBlock>): List<InlineNode> = buildList {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> addAll(block.inlines)
                is MarkdownBlock.Paragraph -> addAll(block.inlines)
                is MarkdownBlock.ListBlock -> block.items.forEach { addAll(collectBlockInlines(it.blocks)) }
                is MarkdownBlock.BlockQuote -> addAll(collectBlockInlines(block.blocks))
                else -> Unit
            }
        }
    }

    @Test
    fun `a table without a leading pipe still becomes a table`() {
        val table = blocks("A | B\n--- | ---\n1 | 2")
            .filterIsInstance<MarkdownBlock.Table>()
            .single()
        assertEquals(listOf("A", "B"), table.model.header)
        assertEquals(listOf("1", "2"), table.model.rows.single())
    }
}
