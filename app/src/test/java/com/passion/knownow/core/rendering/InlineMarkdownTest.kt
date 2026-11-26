package com.passion.knownow.core.rendering

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InlineMarkdownTest {

    @Test
    fun parsesBoldItalicAndCode() {
        val nodes = InlineMarkdownParser.parse("A **bold** and *italic* and `code` word.")
        assertEquals(
            "A bold and italic and code word.",
            InlineMarkdownParser.plainText(nodes),
        )
        assertTrue(nodes.any { it is InlineNode.Strong })
        assertTrue(nodes.any { it is InlineNode.Emphasis })
        assertTrue(nodes.any { it is InlineNode.Code })
    }

    @Test
    fun parsesLinkWithNestedParens() {
        val nodes = InlineMarkdownParser.parse("See [the form](https://example.com/a_(b).md).")
        val link = nodes.filterIsInstance<InlineNode.Link>().single()
        assertEquals("the form", InlineMarkdownParser.plainText(link.children))
        assertEquals("https://example.com/a_(b).md", link.destination)
    }

    @Test
    fun keepsEscapesAndEntities() {
        val nodes = InlineMarkdownParser.parse("A \\(CI\\) &amp; B")
        assertEquals("A (CI) & B", InlineMarkdownParser.plainText(nodes))
    }

    @Test
    fun unterminatedMarkersStayLiteral() {
        val nodes = InlineMarkdownParser.parse("A **bold and `code")
        assertEquals("A **bold and `code", InlineMarkdownParser.plainText(nodes))
    }

    @Test
    fun doesNotEmphasiseUnderscoresInsideIdentifiers() {
        val nodes = InlineMarkdownParser.parse("Use sys_user_role and sn_kmf_ns.")
        assertEquals("Use sys_user_role and sn_kmf_ns.", InlineMarkdownParser.plainText(nodes))
        assertTrue(nodes.none { it is InlineNode.Emphasis })
    }

    @Test
    fun parsesStrikethrough() {
        val nodes = InlineMarkdownParser.parse("~~old~~ new")
        assertTrue(nodes.any { it is InlineNode.Strikethrough })
        assertEquals("old new", InlineMarkdownParser.plainText(nodes))
    }
}
