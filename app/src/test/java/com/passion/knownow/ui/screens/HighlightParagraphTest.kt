package com.passion.knownow.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.passion.knownow.data.db.HighlightEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The renderer's paragraph component builds its own annotated string with inline formatting and
 * does not call the `text` component. This test pins the other half of the fix: adding a tint to
 * such a string keeps both the existing formatting and the new background span.
 */
class HighlightParagraphTest {

    @Test
    fun `a tint is added alongside existing inline formatting`() {
        val content = "Use web services to connect ServiceNow applications."
        val styled = buildAnnotatedString {
            pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
            append("Use web services")
            pop()
            append(" to connect ServiceNow applications.")
            with(HighlightSpans) {
                addHighlights(
                    content,
                    listOf(
                        HighlightEntity(
                            documentId = 1L,
                            text = "web services to connect",
                            color = 0xFFFFEB3B.toInt(),
                        )
                    ),
                )
            }
        }

        assertEquals(content, styled.text)
        assertTrue(
            "bold span lost: ${styled.spanStyles}",
            styled.spanStyles.any { it.item.fontWeight == FontWeight.Bold },
        )
        assertTrue(
            "tint missing: ${styled.spanStyles}",
            styled.spanStyles.any { style ->
                style.item.background != Color.Unspecified &&
                    styled.text.substring(style.start, style.end) == "web services to connect"
            },
        )
    }
}
