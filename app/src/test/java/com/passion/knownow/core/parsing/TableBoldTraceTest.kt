package com.passion.knownow.core.parsing

import com.passion.knownow.core.rendering.HtmlTableParser
import com.passion.knownow.core.rendering.Segment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TableBoldTraceTest {

    @Test
    fun `bold right after a table tag survives the pipeline`() {
        val source =
            "<table><tr><td>Value</td></tr></table>**Parent Topic:**[Exploring scripting](https://example.com/c_Script.md)"

        val normalized = DocNormalizer.normalize(source, title = null)
        assertTrue("bold lost in [$normalized]", normalized.contains("**Parent Topic:**"))
        val segments = MarkdownToc.sections(normalized)
            .flatMap { HtmlTableParser.splitSegments(it.markdown) }
        assertTrue(
            "bold text lost: $segments",
            segments.any { it is Segment.Text && it.content.contains("**Parent Topic:**") },
        )
    }

    @Test
    fun `a tight blockquote marker gets a space so inline bold is recognised`() {
        assertEquals(
            "> **Bold** note",
            DocNormalizer.normalize(">**Bold** note", title = null),
        )
    }
}
