package com.passion.knownow.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.passion.knownow.data.db.HighlightEntity

/**
 * Paints saved passages inside the reader.
 *
 * `SpanStyle.background` is drawn behind the glyphs, so a translucent tint reads as a marker
 * pen without making the text harder to read. The markdown renderer breaks a paragraph into
 * text nodes, so a passage is matched per node: we use its most distinctive line and tint the
 * first match in each node.
 */
object HighlightSpans {

    /** Alpha low enough to keep body text, including links and inline code, legible. */
    private const val BACKGROUND_ALPHA = 0.32f

    /** Shorter needles would tint almost every occurrence of a common word. */
    private const val MIN_NEEDLE_LENGTH = 4

    /**
     * The longest non-blank line of a saved passage. A selection usually spans several lines,
     * and the longest one is the least likely to occur somewhere else by accident.
     */
    fun needle(text: String): String =
        text.lineSequence()
            .map { it.trim() }
            .filter { it.length >= MIN_NEEDLE_LENGTH }
            .maxByOrNull { it.length }
            ?: text.trim()

    /**
     * Returns [content] with a translucent background behind each saved passage that appears
     * in it. The text itself is untouched.
     */
    fun annotate(content: String, highlights: List<HighlightEntity>): AnnotatedString {
        if (content.isBlank() || highlights.isEmpty()) return AnnotatedString(content)
        return buildAnnotatedString {
            append(content)
            highlights.forEach { highlight ->
                val target = needle(highlight.text)
                if (target.length < MIN_NEEDLE_LENGTH) return@forEach
                val start = content.indexOf(target, ignoreCase = true)
                if (start >= 0) {
                    addStyle(
                        SpanStyle(background = Color(highlight.color).copy(alpha = BACKGROUND_ALPHA)),
                        start,
                        start + target.length,
                    )
                }
            }
        }
    }
}
