package com.passion.knownow.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.passion.knownow.core.rendering.InlineNode
import com.passion.knownow.core.rendering.MarkdownBlock
import com.passion.knownow.data.db.HighlightEntity
import com.passion.knownow.ui.screens.HighlightSpans
import com.passion.knownow.ui.theme.JetBrainsMono

/**
 * The reader's markdown renderer.
 *
 * Every block owns its own vertical space through [blockSpacing], so a heading, a paragraph, a
 * list and a table always sit at the same distance apart no matter which combination appears.
 * Inline formatting comes from the CommonMark parser, which is why a bold span that starts with
 * a space is either repaired by the normalizer or shown as ordinary text instead of a pair of
 * stray asterisks.
 */
@Composable
fun MarkdownContent(
    blocks: List<MarkdownBlock>,
    modifier: Modifier = Modifier,
    highlights: List<HighlightEntity> = emptyList(),
) {
    val colors = MarkdownColors(
        text = MaterialTheme.colorScheme.onSurface,
        muted = MaterialTheme.colorScheme.onSurfaceVariant,
        accent = MaterialTheme.colorScheme.primary,
        inlineCodeBackground = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f),
        divider = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
    )
    Column(modifier.fillMaxWidth()) {
        blocks.forEachIndexed { index, block ->
            if (index > 0) Spacer(Modifier.height(blockSpacing(blocks[index - 1], block)))
            BlockView(block, colors, highlights)
        }
    }
}

internal data class MarkdownColors(
    val text: Color,
    val muted: Color,
    val accent: Color,
    val inlineCodeBackground: Color,
    val divider: Color,
)

@Composable
private fun BlockView(
    block: MarkdownBlock,
    colors: MarkdownColors,
    highlights: List<HighlightEntity>,
) {
    when (block) {
        is MarkdownBlock.Heading -> InlineText(
            inlines = block.inlines,
            style = headingStyle(block.level, MaterialTheme.typography.bodyLarge),
            color = colors.text,
            highlights = highlights,
            colors = colors,
        )

        is MarkdownBlock.Paragraph -> InlineText(
            inlines = block.inlines,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.text,
            highlights = highlights,
            colors = colors,
        )

        is MarkdownBlock.ListBlock -> ListView(block, colors, highlights)

        is MarkdownBlock.BlockQuote -> QuoteView(block, colors, highlights)

        is MarkdownBlock.Code -> ReaderCodeBlock(code = block.code, language = block.language)

        MarkdownBlock.ThematicBreak -> HorizontalDivider(color = colors.divider)

        is MarkdownBlock.Table -> AdaptiveTable(block.model)

        is MarkdownBlock.Html -> Text(
            text = block.text,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.text,
        )
    }
}

@Composable
private fun InlineText(
    inlines: List<InlineNode>,
    style: TextStyle,
    color: Color,
    highlights: List<HighlightEntity>,
    colors: MarkdownColors,
    modifier: Modifier = Modifier,
    italic: Boolean = false,
) {
    val annotated = remember(inlines, color, italic, highlights, colors) {
        buildInlineAnnotatedString(
            inlines = inlines,
            color = color,
            colors = colors,
            italic = italic,
            highlights = highlights,
        )
    }
    Text(text = annotated, modifier = modifier, style = style, color = color)
}

@Composable
private fun ListView(
    block: MarkdownBlock.ListBlock,
    colors: MarkdownColors,
    highlights: List<HighlightEntity>,
) {
    val body = MaterialTheme.typography.bodyLarge
    Column(Modifier.fillMaxWidth()) {
        block.items.forEachIndexed { index, item ->
            if (index > 0) Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                // The marker column has a fixed width. Letting it grow with its text would
                // let a `fillMaxWidth` marker steal the row and squeeze the item to one
                // character per line.
                Box(Modifier.width(if (block.ordered) 32.dp else 22.dp).padding(end = 8.dp)) {
                    when {
                        item.checked != null -> TaskBox(item.checked, colors)
                        block.ordered -> Text(
                            text = "${block.start + index}.",
                            style = body,
                            color = colors.muted,
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        else -> Text(
                            text = "•",
                            style = body,
                            color = colors.muted,
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    item.blocks.forEachIndexed { childIndex, child ->
                        if (childIndex > 0) {
                            Spacer(Modifier.height(if (child is MarkdownBlock.ListBlock) 4.dp else 8.dp))
                        }
                        BlockView(child, colors, highlights)
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskBox(checked: Boolean, colors: MarkdownColors) {
    Box(
        Modifier
            .padding(top = 5.dp)
            .size(15.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (checked) colors.accent else Color.Transparent)
            .border(
                width = 1.2.dp,
                color = if (checked) colors.accent else colors.muted,
                shape = RoundedCornerShape(4.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(11.dp),
            )
        }
    }
}

@Composable
private fun QuoteView(
    block: MarkdownBlock.BlockQuote,
    colors: MarkdownColors,
    highlights: List<HighlightEntity>,
) {
    val quoteColors = colors.copy(text = colors.muted)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(
            Modifier
                .width(3.dp)
                .fillMaxHeight()
                .heightIn(min = 24.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(colors.accent.copy(alpha = 0.45f))
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            block.blocks.forEachIndexed { index, child ->
                if (index > 0) Spacer(Modifier.height(blockSpacing(block.blocks[index - 1], child)))
                if (child is MarkdownBlock.Paragraph) {
                    InlineText(
                        inlines = child.inlines,
                        style = MaterialTheme.typography.bodyLarge,
                        color = quoteColors.text,
                        highlights = highlights,
                        colors = quoteColors,
                        italic = true,
                    )
                } else {
                    BlockView(child, quoteColors, highlights)
                }
            }
        }
    }
}

/**
 * A heading is defined relative to the body text, never as a fixed Material slot. This keeps
 * the hierarchy monotonic (h1 > h2 > … > body) at every reader font scale, and stops a deep
 * heading from becoming smaller than the prose it introduces. Headings use a tighter leading
 * than body copy, which is the typographic norm for display text.
 */
internal fun headingStyle(level: Int, body: TextStyle): TextStyle {
    val sizeScale = when (level) {
        1 -> 1.5f
        2 -> 1.35f
        3 -> 1.2f
        4 -> 1.1f
        5 -> 1.05f
        else -> 1f
    }
    val fontSize = body.fontSize * sizeScale
    return body.copy(
        fontSize = fontSize,
        lineHeight = fontSize * 1.3f,
        fontWeight = when {
            level <= 2 -> FontWeight.Bold
            level <= 4 -> FontWeight.SemiBold
            else -> FontWeight.Medium
        },
    )
}

/**
 * The vertical rhythm of the reading column.
 *
 * A heading gets more air above it than below, so it visually belongs to the text that follows.
 * Consecutive headings stay compact; code, quotes and tables are fenced off a little more than
 * ordinary paragraphs because they are visually heavier.
 */
private fun blockSpacing(previous: MarkdownBlock, current: MarkdownBlock): Dp = when {
    // A heading belongs to the text that follows it: generous air above, little below.
    previous is MarkdownBlock.Heading && current is MarkdownBlock.Heading -> 18.dp
    current is MarkdownBlock.Heading -> 28.dp
    previous is MarkdownBlock.Heading -> 10.dp
    current is MarkdownBlock.ThematicBreak || previous is MarkdownBlock.ThematicBreak -> 20.dp
    current is MarkdownBlock.Code || previous is MarkdownBlock.Code -> 16.dp
    current is MarkdownBlock.BlockQuote || previous is MarkdownBlock.BlockQuote -> 16.dp
    current is MarkdownBlock.Table || previous is MarkdownBlock.Table -> 16.dp
    current is MarkdownBlock.ListBlock || previous is MarkdownBlock.ListBlock -> 12.dp
    // Roughly three quarters of an em at the reader's 17.5sp body size.
    else -> 14.dp
}

internal fun buildInlineAnnotatedString(
    inlines: List<InlineNode>,
    color: Color,
    colors: MarkdownColors,
    italic: Boolean,
    highlights: List<HighlightEntity>,
): AnnotatedString {
    val base = buildAnnotatedString {
        fun append(nodes: List<InlineNode>, bold: Boolean, italics: Boolean, strike: Boolean) {
            nodes.forEach { node ->
                when (node) {
                    is InlineNode.Text -> withStyle(
                        SpanStyle(
                            color = color,
                            fontWeight = if (bold) FontWeight.Bold else null,
                            fontStyle = if (italics) FontStyle.Italic else null,
                            textDecoration = if (strike) TextDecoration.LineThrough else null,
                        )
                    ) { append(node.value) }

                    is InlineNode.Strong -> append(node.children, true, italics, strike)
                    is InlineNode.Emphasis -> append(node.children, bold, true, strike)
                    is InlineNode.Strikethrough -> append(node.children, bold, italics, true)

                    is InlineNode.Code -> withStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMono,
                            color = color,
                            background = colors.inlineCodeBackground,
                            fontWeight = if (bold) FontWeight.Medium else null,
                        )
                    ) { append(node.value) }

                    is InlineNode.Link -> {
                        val start = length
                        append(node.children, bold, italics, strike)
                        val end = length
                        if (end > start) {
                            addLink(
                                LinkAnnotation.Url(
                                    url = node.destination,
                                    styles = TextLinkStyles(
                                        style = SpanStyle(
                                            color = colors.accent,
                                            textDecoration = TextDecoration.Underline,
                                        )
                                    ),
                                ),
                                start,
                                end,
                            )
                        }
                    }

                    is InlineNode.Image -> withStyle(
                        SpanStyle(color = colors.muted, fontStyle = FontStyle.Italic)
                    ) {
                        append("[Image: ${node.alt.ifBlank { "Image" }}]")
                    }

                    InlineNode.LineBreak -> append('\n')
                }
            }
        }
        append(inlines, bold = false, italics = italic, strike = false)
    }

    if (highlights.isEmpty()) return base
    return buildAnnotatedString {
        append(base)
        with(HighlightSpans) { addHighlights(base.text, highlights) }
    }
}
