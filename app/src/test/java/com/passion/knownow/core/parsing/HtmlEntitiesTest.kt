package com.passion.knownow.core.parsing

import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlEntitiesTest {
    @Test
    fun decodesNamedAndNumericEntities() {
        assertEquals("A & B — C • D", HtmlEntities.plain("A &amp; B &#x2014; C &bull; D"))
    }

    @Test
    fun malformedNumericEntitiesDoNotThrow() {
        // Malformed entities are left literal instead of throwing or becoming a stray '?'.
        assertEquals(
            "&#xD800; &#x110000; &#99999999; ok",
            HtmlEntities.plain("&#xD800; &#x110000; &#99999999; ok"),
        )
        assertEquals("A", HtmlEntities.plain("&#65;"))
    }

    @Test
    fun removesTitleEscapes() {
        assertEquals("Application service (CI)", HtmlEntities.plain("Application service \\(CI\\)"))
    }

    @Test
    fun frontmatterIsClean() {
        val (meta, _) = FrontmatterParser.parse(
            """
            ---
            title: Data &amp; Analytics
            description: A \(CI\) example
            ---
            Body
            """.trimIndent()
        )
        assertEquals("Data & Analytics", meta["title"])
        assertEquals("A (CI) example", meta["description"])
    }

    @Test
    fun tocTitlesAreClean() {
        val entry = TocParser.parse("- [Q&amp;A](https://example.com/q.md) -- Ask &amp; answer")
            .single()
        assertEquals("Q&A", entry.title)
        assertEquals("Ask & answer", entry.description)
    }
}
