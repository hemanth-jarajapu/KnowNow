package com.passion.knownow.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.TableRows
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.passion.knownow.core.rendering.ColumnAlignment
import com.passion.knownow.core.rendering.TableKind
import com.passion.knownow.core.rendering.TableModel
import com.passion.knownow.ui.theme.JetBrainsMono
import kotlin.math.max

/**
 * A table that keeps its structure instead of flattening every row into "label / everything
 * else".
 *
 * Two-column reference tables read best as a definition list. Three or more columns are a
 * different problem: a phone cannot show four columns without either shrinking text to nothing
 * or hiding the relationship between cells. The default there is a stacked card per row, with
 * the header repeated beside each value, and a single tap switches to a horizontally scrollable
 * grid for readers who want to compare rows side by side. The choice is remembered per table.
 */
@Composable
fun AdaptiveTable(model: TableModel, modifier: Modifier = Modifier) {
    if (model.isEmpty) return
    val scheme = MaterialTheme.colorScheme
    val columns = model.columnCount
    var gridMode by rememberSaveable(model.header, model.rows.size) { mutableStateOf(false) }
    var showAllRows by rememberSaveable(model.header, model.rows.size) { mutableStateOf(false) }
    // A row can hold several hundred words. Reading it in a narrow card column is tiring, so
    // a tap opens the same content in a focused sheet at full reading width.
    var detailRow by rememberSaveable(model.header, model.rows.size) { mutableStateOf<Int?>(null) }
    val rows = if (showAllRows) model.rows else model.rows.take(MAX_TABLE_ROWS)

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val available = maxWidth
        val compact = available < 620.dp
        val useGrid = columns > 2 && (gridMode || !compact)

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = scheme.surfaceContainerLow,
            border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.6f)),
        ) {
            Column(Modifier.padding(vertical = 8.dp)) {
                if (model.caption != null || columns > 2) {
                    TableBar(
                        model = model,
                        columns = columns,
                        gridMode = useGrid,
                        canToggle = compact,
                        onToggle = { gridMode = !gridMode },
                    )
                }
                when {
                    columns <= 1 -> ListBody(rows)
                    columns == 2 -> PropertiesBody(model, rows)
                    useGrid -> GridBody(model, available, rows)
                    else -> StackedBody(model, rows, onDetails = { detailRow = it })
                }
                if (model.rows.size > MAX_TABLE_ROWS) {
                    TextButton(
                        onClick = { showAllRows = !showAllRows },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (showAllRows) {
                                "Show fewer rows"
                            } else {
                                "Show all ${model.rows.size} rows"
                            }
                        )
                    }
                }
            }
        }
    }
    detailRow?.let { index ->
        RowDetailSheet(model = model, rowIndex = index, onDismiss = { detailRow = null })
    }
}

@Composable
private fun TableBar(
    model: TableModel,
    columns: Int,
    gridMode: Boolean,
    canToggle: Boolean,
    onToggle: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            model.caption?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                when {
                    columns <= 1 -> "${model.rows.size} entries"
                    model.header.isNotEmpty() -> model.header.joinToString(" · ")
                    else -> "$columns columns · ${model.rows.size} rows"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = { copyTable(context, model) }, modifier = Modifier.width(48.dp)) {
            Icon(
                Icons.Filled.ContentCopy,
                contentDescription = "Copy table",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (canToggle) {
            IconButton(onClick = onToggle, modifier = Modifier.width(48.dp)) {
                Icon(
                    if (gridMode) Icons.Filled.ViewAgenda else Icons.Filled.TableRows,
                    contentDescription = if (gridMode) "Card view" else "Table view",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun PropertiesBody(model: TableModel, rows: List<List<String>>) {
    val scheme = MaterialTheme.colorScheme
    val header = model.header
    if (header.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
            Text(
                header.firstOrNull().orEmpty().ifBlank { "Field" },
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(LABEL_WEIGHT),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                header.getOrNull(1).orEmpty().ifBlank { "Description" },
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(VALUE_WEIGHT),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
    }
    rows.forEachIndexed { index, row ->
        val label = row.firstOrNull().orEmpty()
        val value = row.getOrNull(1).orEmpty()
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (index % 2 == 1) scheme.surfaceVariant.copy(alpha = 0.35f) else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            InlineMarkdownText(
                markdown = label.ifBlank { "—" },
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                color = if (label.isBlank()) scheme.onSurfaceVariant else scheme.onSurface,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(LABEL_WEIGHT),
            )
            Spacer(Modifier.width(10.dp))
            ExpandableCell(
                markdown = value.ifBlank { "—" },
                style = MaterialTheme.typography.bodyMedium,
                color = if (value.isBlank()) scheme.onSurfaceVariant else scheme.onSurface,
                modifier = Modifier.weight(VALUE_WEIGHT),
            )
        }
        if (index != rows.lastIndex) {
            HorizontalDivider(
                color = scheme.outlineVariant.copy(alpha = 0.35f),
                modifier = Modifier.padding(horizontal = 14.dp),
            )
        }
    }
}

@Composable
private fun ListBody(rows: List<List<String>>) {
    val scheme = MaterialTheme.colorScheme
    rows.forEachIndexed { index, row ->
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (index % 2 == 1) scheme.surfaceVariant.copy(alpha = 0.35f) else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                "•",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.primary,
                modifier = Modifier.padding(end = 8.dp),
            )
            InlineMarkdownText(
                markdown = row.firstOrNull().orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StackedBody(
    model: TableModel,
    rows: List<List<String>>,
    onDetails: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEachIndexed { index, row ->
            val title = row.firstOrNull().orEmpty().ifBlank { "Row ${index + 1}" }
            val descriptionIndex = descriptionColumn(model)
            val typeIndex = typeColumn(model)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = scheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InlineMarkdownText(
                            markdown = title,
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                            color = scheme.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        typeIndex?.let { column ->
                            val value = row.getOrNull(column).orEmpty()
                            if (value.isNotBlank() && value.lowercase() !in setOf("—", "-")) {
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = scheme.primary.copy(alpha = 0.10f),
                                    contentColor = scheme.primary,
                                ) {
                                    Text(
                                        value,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        TextButton(
                            onClick = { onDetails(index) },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        ) {
                            Text("Details", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    row.forEachIndexed { column, value ->
                        if (column == 0 || column == typeIndex || value.isBlank()) return@forEachIndexed
                        if (column == descriptionIndex) {
                            Spacer(Modifier.height(4.dp))
                            ExpandableCell(
                                markdown = value,
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurface,
                            )
                        } else {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                model.headerCell(column).ifBlank { "Value" },
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                            InlineMarkdownText(
                                markdown = value,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GridBody(model: TableModel, available: Dp, rows: List<List<String>>) {
    val scheme = MaterialTheme.colorScheme
    val weights = remember(model) { columnWeights(model) }
    val total = maxOf(available - 28.dp, 520.dp)
    val scroll = rememberScrollState()
    Column(Modifier.horizontalScroll(scroll)) {
        Row(Modifier.width(total).background(scheme.surfaceVariant.copy(alpha = 0.35f))) {
            for (column in 0 until model.columnCount) {
                val align = model.alignments.getOrNull(column)?.toTextAlign() ?: TextAlign.Start
                Text(
                    model.headerCell(column).ifBlank { if (column == 0) "Field" else "Value" },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant,
                    textAlign = align,
                    modifier = Modifier
                        .width(total * weights[column])
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
        rows.forEachIndexed { index, row ->
            Row(
                Modifier
                    .width(total)
                    .background(if (index % 2 == 1) scheme.surfaceVariant.copy(alpha = 0.20f) else Color.Transparent)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.Top,
            ) {
                for (column in 0 until model.columnCount) {
                    val value = row.getOrNull(column).orEmpty()
                    val align = model.alignments.getOrNull(column)?.toTextAlign() ?: TextAlign.Start
                    InlineMarkdownText(
                        markdown = value.ifBlank { "—" },
                        style = if (column == 0) MaterialTheme.typography.titleSmall
                        else MaterialTheme.typography.bodySmall,
                        color = if (value.isBlank()) scheme.onSurfaceVariant else scheme.onSurface,
                        modifier = Modifier
                            .width(total * weights[column])
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                    )
                }
            }
            if (index != rows.lastIndex) {
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.32f))
            }
        }
    }
}

private fun ColumnAlignment.toTextAlign(): TextAlign = when (this) {
    ColumnAlignment.START -> TextAlign.Start
    ColumnAlignment.CENTER -> TextAlign.Center
    ColumnAlignment.END -> TextAlign.End
}

/**
 * Column widths are proportional to how much content each column actually holds, clamped so a
 * one-word field name does not become a sliver and a long description does not push everything
 * else off-screen.
 */
private fun columnWeights(model: TableModel): List<Float> {
    val columns = model.columnCount
    if (columns == 0) return emptyList()
    val raw = (0 until columns).map { column ->
        val header = model.headerCell(column).length
        val longest = model.rows.maxOfOrNull { it.getOrNull(column)?.length ?: 0 } ?: 0
        val average = if (model.rows.isEmpty()) header else {
            model.rows.sumOf { it.getOrNull(column)?.length ?: 0 } / model.rows.size
        }
        max(header, (longest + average) / 2).coerceAtLeast(3)
    }
    val maxRaw = raw.max().coerceAtLeast(1)
    val unclamped = raw.map { (it.toFloat() / maxRaw).coerceIn(0.14f, 0.62f) }
    val sum = unclamped.sum()
    return unclamped.map { it / sum }
}

private fun copyTable(context: Context, model: TableModel) {
    val rows = buildList {
        if (model.header.isNotEmpty()) add(model.header)
        addAll(model.rows)
    }
    val text = rows.joinToString("\n") { row ->
        (0 until model.columnCount).joinToString("\t") { column ->
            row.getOrNull(column).orEmpty().replace("\n", " ")
        }
    }
    runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Table", text))
        Toast.makeText(context, "Table copied", Toast.LENGTH_SHORT).show()
    }
}

/**
 * A focused reading surface for one dense table row. Tables on these pages regularly hold 200+
 * words in a single cell; a sheet gives that content the full column width and the reader's
 * normal body style, instead of squeezing it beside a label.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RowDetailSheet(model: TableModel, rowIndex: Int, onDismiss: () -> Unit) {
    val row = model.rows.getOrNull(rowIndex) ?: return
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp)
                .padding(bottom = 24.dp),
        ) {
            InlineMarkdownText(
                markdown = row.firstOrNull().orEmpty().ifBlank { "Row ${rowIndex + 1}" },
                style = MaterialTheme.typography.titleLarge,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(16.dp))
            (1 until model.columnCount).forEach { column ->
                val value = row.getOrNull(column).orEmpty()
                if (value.isBlank()) return@forEach
                Text(
                    model.headerCell(column).ifBlank { "Value $column" },
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                InlineMarkdownText(
                    markdown = value,
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

private const val LABEL_WEIGHT = 0.42f
private const val VALUE_WEIGHT = 0.58f
private const val MAX_TABLE_ROWS = 120

@Composable
private fun ExpandableCell(
    markdown: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val collapsible = markdown.length > 500
    var expanded by rememberSaveable(markdown) { mutableStateOf(false) }
    Column(modifier) {
        InlineMarkdownText(
            markdown = markdown,
            style = style,
            color = color,
            maxLines = if (expanded || !collapsible) Int.MAX_VALUE else 10,
            overflow = TextOverflow.Ellipsis,
        )
        if (collapsible) {
            TextButton(
                onClick = { expanded = !expanded },
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
            ) {
                Text(if (expanded) "Show less" else "Show all")
            }
        }
    }
}

private fun descriptionColumn(model: TableModel): Int? =
    model.header.indexOfFirst { header ->
        val h = header.lowercase()
        h.contains("description") || h.contains("details") || h.contains("meaning")
    }.takeIf { it >= 0 }

private fun typeColumn(model: TableModel): Int? =
    model.header.indexOfFirst { header ->
        val h = header.lowercase()
        h == "type" || h.contains("data type") || h.contains("required")
    }.takeIf { it >= 0 }
