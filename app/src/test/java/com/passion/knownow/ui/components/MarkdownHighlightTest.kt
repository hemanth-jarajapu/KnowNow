package com.passion.knownow.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.passion.knownow.core.rendering.InlineNode
import com.passion.knownow.core.rendering.MarkdownAstParser
import com.passion.knownow.data.db.HighlightEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownHighlightTest {

    private val colors = MarkdownColors(
        text = Color.Black,
        muted = Color(0xFF777777),
        accent = Color(0xFF3F51B5),
        inlineCodeBackground = Color(0xFFEEEEEE),
        divider = Color(0xFFCCCCCC),
    )

    private fun highlight(text: String, color: Int) = HighlightEntity(
        documentId = 1L,
        text = text,
        color = color,
    )

    private fun annotated(markdown: String, highlights: List<HighlightEntity>) =
        buildInlineAnnotatedString(
            inlines = MarkdownAstParser.parseInline(markdown),
            color = Color.Black,
            colors = colors,
            italic = false,
            highlights = highlights,
        )

    @Test
    fun `the saved colour is used for the highlight background`() {
        val custom = 0xFF8E24AA.toInt()
        val result = annotated(
            "please highlight me now",
            listOf(highlight("highlight me", custom)),
        )
        val expected = Color(custom).copy(alpha = 0.45f)
        val span = result.spanStyles.single { it.item.background == expected }
        assertEquals(7, span.start)
        assertEquals(19, span.end)
    }

    @Test
    fun `two highlights keep their own colours in one paragraph`() {
        val first = 0xFFFFEB3B.toInt()
        val second = 0xFF64B5F6.toInt()
        val result = annotated(
            "alpha and beta here",
            listOf(highlight("alpha", first), highlight("beta", second)),
        )
        assertEquals(
            listOf(Color(first).copy(alpha = 0.45f), Color(second).copy(alpha = 0.45f)),
            result.spanStyles.mapNotNull { it.item.background.takeIf { c -> c != Color.Unspecified } },
        )
    }

    @Test
    fun `a highlight spanning a bold word keeps the bold style`() {
        val result = annotated(
            "**bold** text",
            listOf(highlight("bold text", 0xFFFFEB3B.toInt())),
        )
        assertTrue(result.spanStyles.any { it.item.fontWeight == FontWeight.Bold })
        assertTrue(result.spanStyles.any { it.item.background != Color.Unspecified })
    }

    @Test
    fun `a highlight does not tint an unrelated paragraph`() {
        val result = annotated("beta gamma", listOf(highlight("alpha", 0xFFFFEB3B.toInt())))
        assertTrue(result.spanStyles.none { it.item.background != Color.Unspecified })
    }

    @Test
    fun `headings stay larger than body text at every level`() {
        val body = TextStyle(fontSize = 17.5.sp, lineHeight = 28.sp)
        val sizes = (1..6).map { headingStyle(it, body).fontSize.value }
        assertTrue("sizes=$sizes", sizes.zipWithNext().all { (a, b) -> a > b })
        assertEquals(body.fontSize.value, sizes.last(), 0.001f)
        assertTrue(headingStyle(1, body).fontWeight == FontWeight.Bold)
    }

    @Test
    fun `internal link destinations are preserved for the reader URI handler`() {
        val result = annotated(
            "See the [client API](knn://doc/api-reference/api-client.md) page.",
            emptyList(),
        )
        val links = result.getLinkAnnotations(0, result.length)
        assertEquals(1, links.size)
        val link = links.single().item as androidx.compose.ui.text.LinkAnnotation.Url
        assertEquals("knn://doc/api-reference/api-client.md", link.url)
    }

    @Test
    fun `link annotations survive highlight processing`() {
        val result = annotated(
            "read the [guide](https://example.com) now",
            listOf(highlight("read the guide", 0xFFFFEB3B.toInt())),
        )
        assertEquals(1, result.getLinkAnnotations(0, result.length).size)
        assertTrue(result.spanStyles.any { it.item.background != Color.Unspecified })
    }

    @Test
    fun `inline code keeps its own background under a highlight`() {
        val result = annotated(
            "use `g_form` here",
            listOf(highlight("use g_form", 0xFFFFEB3B.toInt())),
        )
        assertTrue(
            result.spanStyles.any { it.item.background == colors.inlineCodeBackground },
        )
        assertTrue(result.spanStyles.any { it.item.background != colors.inlineCodeBackground })
    }
}
