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
 * pen without making the text harder to read. The markdown renderer breaks a document into
 * blocks, so each block looks for every distinctive line of the saved passage and tints the
 * match it contains. The tint always comes from the colour the user chose.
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
    fun needle(text: String): String = needles(text).firstOrNull() ?: text.trim()

    /**
     * Every distinctive line of a saved passage. A selection can cross several markdown blocks;
     * trying each line lets every affected block paint the part it contains instead of only the
     * block with the longest line.
     */
    private fun needles(text: String): List<String> =
        text.lineSequence()
            .map { it.trim() }
            .filter { it.length >= MIN_NEEDLE_LENGTH }
            .distinct()
            .sortedByDescending { it.length }
            .toList()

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
            val tint = SpanStyle(background = Color(highlight.color).copy(alpha = BACKGROUND_ALPHA))
            needles(highlight.text).forEach { target ->
                val start = content.indexOf(target, ignoreCase = true)
                if (start >= 0) {
                    addStyle(tint, start, start + target.length)
                }
            }
        }
    }
}
