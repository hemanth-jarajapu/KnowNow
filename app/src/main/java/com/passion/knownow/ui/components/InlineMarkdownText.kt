package com.passion.knownow.ui.components

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.passion.knownow.core.rendering.InlineNode
import com.passion.knownow.core.rendering.MarkdownAstParser
import com.passion.knownow.ui.theme.JetBrainsMono

/**
 * Renders the inline half of markdown — links, emphasis, code and strikethrough — inside a
 * single [Text]. Tables and list labels use this instead of flattening to plain strings, so a
 * link in a table cell still opens the document it points at.
 */
@Composable
fun InlineMarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = MaterialTheme.colorScheme.onSurface,
    linkColor: Color = MaterialTheme.colorScheme.primary,
    codeColor: Color = MaterialTheme.colorScheme.onSurface,
    codeBackground: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    selectable: Boolean = false,
) {
    val annotated = inlineAnnotatedString(
        markdown = markdown,
        style = style,
        color = color,
        linkColor = linkColor,
        codeColor = codeColor,
        codeBackground = codeBackground,
    )
    val content: @Composable () -> Unit = {
        Text(
            text = annotated,
            modifier = modifier,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
        )
    }
    if (selectable) SelectionContainer { content() } else content()
}

@Composable
fun inlineAnnotatedString(
    markdown: String,
    style: TextStyle,
    color: Color,
    linkColor: Color,
    codeColor: Color,
    codeBackground: Color,
): AnnotatedString {
    val mono = JetBrainsMono
    // Table cells and list labels recompose often; keep the parsed tree unless the source
    // actually changes instead of re-parsing it on every scroll or tint update.
    val nodes = remember(markdown) { MarkdownAstParser.parseInline(markdown) }
    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = linkColor,
            textDecoration = TextDecoration.Underline,
        ),
    )
    return buildAnnotatedString {
        fun appendNodes(nodes: List<InlineNode>, bold: Boolean, italic: Boolean, strike: Boolean) {
            nodes.forEach { node ->
                when (node) {
                    is InlineNode.Text -> withStyle(
                        SpanStyle(
                            fontWeight = if (bold) FontWeight.SemiBold else null,
                            fontStyle = if (italic) FontStyle.Italic else null,
                            textDecoration = if (strike) TextDecoration.LineThrough else null,
                        )
                    ) { append(node.value) }
                    is InlineNode.Strong -> appendNodes(node.children, true, italic, strike)
                    is InlineNode.Emphasis -> appendNodes(node.children, bold, true, strike)
                    is InlineNode.Strikethrough -> appendNodes(node.children, bold, italic, true)
                    is InlineNode.Code -> withStyle(
                        SpanStyle(
                            fontFamily = mono,
                            color = codeColor,
                            background = codeBackground,
                        )
                    ) { append(node.value) }
                    is InlineNode.Link -> {
                        val start = length
                        appendNodes(node.children, bold, italic, strike)
                        val end = length
                        if (end > start) {
                            addLink(
                                LinkAnnotation.Url(
                                    url = node.destination,
                                    styles = linkStyles,
                                ),
                                start,
                                end,
                            )
                        }
                    }
                    is InlineNode.Image -> withStyle(SpanStyle(color = linkColor)) {
                        append(node.alt.ifBlank { "Image" })
                    }
                    InlineNode.LineBreak -> append('\n')
                }
            }
        }
        appendNodes(nodes, bold = false, italic = false, strike = false)
    }
}
