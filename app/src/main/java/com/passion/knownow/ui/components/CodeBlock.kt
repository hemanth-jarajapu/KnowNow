package com.passion.knownow.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mikepenz.markdown.compose.components.MarkdownComponentModel
import com.passion.knownow.ui.theme.JetBrainsMono
import kotlinx.coroutines.delay

/**
 * Extracts the code and language from a markdown renderer component model. The model's node
 * covers the fence (or the indented block), so the raw slice is the most faithful source.
 */
@Composable
fun ReaderCodeBlock(model: MarkdownComponentModel) {
    val raw = model.content
        .substring(
            model.node.startOffset.coerceIn(0, model.content.length),
            model.node.endOffset.coerceIn(0, model.content.length),
        )
        .trim()
    var code = raw
    var language: String? = null
    val fence = when {
        code.startsWith("```") -> "```"
        code.startsWith("~~~") -> "~~~"
        else -> null
    }
    if (fence != null) {
        code = code.removePrefix(fence)
        val newline = code.indexOf('\n')
        if (newline >= 0) {
            language = code.substring(0, newline).trim().takeIf { it.isNotEmpty() }
            code = code.substring(newline + 1)
        }
        if (code.endsWith(fence)) code = code.removeSuffix(fence)
    }
    ReaderCodeBlock(code = code.trimEnd(), language = language)
}

/**
 * A fenced code block that keeps its indentation, scrolls sideways instead of wrapping a
 * 120-character command into an unreadable stack, and offers a one-tap copy.
 */
@Composable
fun ReaderCodeBlock(
    code: String,
    language: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var copied by remember(code) { mutableStateOf(false) }
    if (copied) {
        LaunchedEffect(code) {
            delay(1_600)
            copied = false
        }
    }
    Surface(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    language?.takeIf { it.isNotBlank() }?.lowercase() ?: "code",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(onClick = {
                    copyToClipboard(context, code)
                    copied = true
                }, modifier = Modifier.size(48.dp)) {
                    AnimatedContent(targetState = copied, label = "copy") { done ->
                        Icon(
                            if (done) Icons.Filled.Check else Icons.Filled.ContentCopy,
                            contentDescription = if (done) "Copied" else "Copy code",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            ) {
                Text(
                    code,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.onSurface,
                    softWrap = false,
                )
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Code", text))
        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
    }
}
