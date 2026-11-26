package com.passion.knownow.core.rendering

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextExtractorTest {

    @Test
    fun searchTextKeepsTableValuesAndDropsMarkup() {
        val markdown = """
            ## Fields
            |Field|Description|
            |---|---|
            |**Name**|See [the guide](https://example.com/x).|
        """.trimIndent()
        val text = SearchTextExtractor.extract(markdown)
        assertTrue(text.contains("Name"))
        assertTrue(text.contains("the guide"))
        assertTrue(text.contains("Fields"))
        assertFalse(text.contains("|"))
        assertFalse(text.contains("**"))
        assertFalse(text.contains("https://"))
    }

    @Test
    fun speechTextSkipsCodeAndTables() {
        val markdown = """
            # Heading
            A sentence with [a link](https://example.com).
            ```
            rm -rf /
            ```
            | A | B |
            |---|---|
            | 1 | 2 |
        """.trimIndent()
        val text = MarkdownTextExtractor.extract(markdown)
        assertEquals("Heading A sentence with a link.", text)
    }

    @Test
    fun speechChunksAtSentenceBoundary() {
        val text = "One sentence. ".repeat(300)
        val chunks = MarkdownTextExtractor.chunks(text, maxChars = 400)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 450 })
        assertEquals(text.trim(), chunks.joinToString(" ").trim())
    }
}
