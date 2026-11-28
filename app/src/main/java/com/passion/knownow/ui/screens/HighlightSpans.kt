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
    private const val BACKGROUND_ALPHA = 0.45f

    /** Two-letter fragments are too common to identify a saved passage. */
    private const val MIN_NEEDLE_LENGTH = 3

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
            addHighlights(content, highlights)
        }
    }

    /**
     * Adds the highlight backgrounds to an annotated string that has already been filled with
     * the paragraph text, so the renderer's own inline formatting is preserved.
     */
    fun AnnotatedString.Builder.addHighlights(content: String, highlights: List<HighlightEntity>) {
        if (content.isBlank() || highlights.isEmpty()) return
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
