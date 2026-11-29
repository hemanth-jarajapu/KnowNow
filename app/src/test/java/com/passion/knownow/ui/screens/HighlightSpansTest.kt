package com.passion.knownow.ui.screens

import com.passion.knownow.data.db.HighlightEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class HighlightSpansTest {

    private fun highlight(text: String, color: Int = 0xFFFFEB3B.toInt()) = HighlightEntity(
        documentId = 1L,
        text = text,
        color = color,
    )

    @Test
    fun `needle picks the most distinctive line`() {
        assertEquals(
            "a much longer second line",
            HighlightSpans.needle("short\n\na much longer second line"),
        )
    }

    @Test
    fun `no highlights leaves the text untouched`() {
        val result = HighlightSpans.annotate("Hello world", emptyList())
        assertEquals("Hello world", result.text)
        assertEquals(0, result.spanStyles.size)
    }

    @Test
    fun `a matching passage gets exactly one background span`() {
        val result = HighlightSpans.annotate(
            "Use web services to connect applications.",
            listOf(highlight("web services")),
        )
        assertEquals("Use web services to connect applications.", result.text)
        assertEquals(1, result.spanStyles.size)
        assertEquals(4, result.spanStyles[0].start)
        assertEquals(16, result.spanStyles[0].end)
    }

    @Test
    fun `matching ignores case`() {
        val result = HighlightSpans.annotate(
            "Use Web Services here.",
            listOf(highlight("web services")),
        )
        assertEquals(1, result.spanStyles.size)
        assertEquals(4, result.spanStyles[0].start)
    }

    @Test
    fun `a passage that is not in this node gets no span`() {
        val result = HighlightSpans.annotate(
            "A different paragraph entirely.",
            listOf(highlight("web services")),
        )
        assertEquals(0, result.spanStyles.size)
    }

    @Test
    fun `very short needles are ignored`() {
        val result = HighlightSpans.annotate("an the and or", listOf(highlight("an")))
        assertEquals(0, result.spanStyles.size)
    }

    @Test
    fun `a short but meaningful word is still highlighted`() {
        val result = HighlightSpans.annotate("Use the API here.", listOf(highlight("API")))
        assertEquals(1, result.spanStyles.size)
        assertEquals(8, result.spanStyles[0].start)
    }

    @Test
    fun `a passage spanning lines is found in each block that contains a line of it`() {
        val result = HighlightSpans.annotate(
            "some paragraph text here",
            listOf(highlight("first block line\nsome paragraph text here")),
        )
        assertEquals(1, result.spanStyles.size)
        assertEquals(0, result.spanStyles[0].start)
        assertEquals("some paragraph text here".length, result.spanStyles[0].end)
    }

    @Test
    fun `each saved passage tints at most one occurrence per node`() {
        val result = HighlightSpans.annotate(
            "scripting in scripts and more scripting",
            listOf(highlight("scripting")),
        )
        assertEquals(1, result.spanStyles.size)
    }
}
