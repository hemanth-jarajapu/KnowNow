package com.passion.knownow.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.passion.knownow.ui.components.FieldKeyboard
import com.passion.knownow.ui.components.rememberFieldKeyboardActions
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.passion.knownow.data.db.HighlightRow
import com.passion.knownow.data.db.HighlightEntity
import com.passion.knownow.ui.components.CenteredContent
import com.passion.knownow.ui.components.EmptyState
import com.passion.knownow.ui.components.FormContentMaxWidth
import com.passion.knownow.ui.components.relativeTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HighlightsScreen(
    onBackClick: () -> Unit,
    onHomeClick: () -> Unit,
    onOpenDocument: (Long) -> Unit,
) {
    val vm: HighlightsViewModel = viewModel()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val pendingUndo by vm.pendingUndo.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<HighlightRow?>(null) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(error) {
        if (error != null) {
            snackbar.showSnackbar(error!!)
            vm.clearError()
        }
    }
    LaunchedEffect(pendingUndo) {
        if (pendingUndo != null) {
            val result = snackbar.showSnackbar("Highlight deleted", "Undo")
            if (result == SnackbarResult.ActionPerformed) vm.undoDelete() else vm.consumeUndo()
        }
    }
    val filtered = remember(rows, query) {
        if (query.isBlank()) {
            rows
        } else {
            rows.filter {
                it.text.contains(query, ignoreCase = true) ||
                    it.note?.contains(query, ignoreCase = true) == true ||
                    it.documentTitle?.contains(query, ignoreCase = true) == true
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Highlights", fontWeight = FontWeight.Bold)
                        if (rows.isNotEmpty()) {
                            Text(
                                "${rows.size} saved passage${if (rows.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onHomeClick) {
                        Icon(Icons.Filled.Home, contentDescription = "Home")
                    }
                },
            )
        },
    ) { padding ->
        CenteredContent(
            modifier = Modifier.padding(padding),
            maxWidth = FormContentMaxWidth,
        ) {
        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                EmptyState(
                    title = "No highlights yet",
                    body = "Select text while reading and tap Highlight. Your passages are collected here with a link back to the page.",
                    icon = Icons.Filled.Highlight,
                )
            }
        } else {
            Column(Modifier.fillMaxSize().imePadding()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    keyboardOptions = FieldKeyboard.Search,
                    keyboardActions = rememberFieldKeyboardActions(),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    placeholder = { Text("Find a highlight") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                )
                if (filtered.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        EmptyState(
                            title = "Nothing matches “$query”",
                            body = "Try a word from the passage, your note, or the page title.",
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filtered, key = { it.id }) { row ->
                            HighlightCard(
                                row = row,
                                onOpen = { onOpenDocument(row.documentId) },
                                onEdit = { editing = row },
                                onDelete = { vm.delete(row) },
                            )
                        }
                    }
                }
            }
        }
        }
    }

    editing?.let { row ->
        HighlightEditSheet(
            row = row,
            onDismiss = { editing = null },
            onSave = { note, color ->
                vm.update(
                    HighlightEntity(
                        id = row.id,
                        documentId = row.documentId,
                        text = row.text,
                        color = color,
                        note = note,
                        createdAt = row.createdAt,
                        sectionIndex = row.sectionIndex,
                    )
                )
                editing = null
            },
        )
    }
}

@Composable
private fun HighlightCard(row: HighlightRow, onOpen: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = scheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 14.dp, top = 14.dp, end = 4.dp, bottom = 14.dp)) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(width = 4.dp, height = 18.dp)
                            .clip(CircleShape)
                            .background(Color(row.color)),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Highlighted ${relativeTime(row.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    row.text,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
                row.note?.takeIf { it.isNotBlank() }?.let { note ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        note,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    buildString {
                        row.documentTitle?.takeIf { it.isNotBlank() }?.let { append(it) }
                        row.topicTitle?.takeIf { it.isNotBlank() }?.let {
                            if (isNotEmpty()) append(" · ")
                            append(it)
                        }
                    }.ifBlank { "Source page removed" },
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onOpen, enabled = row.documentTitle != null) {
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open page",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = "Edit highlight",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = "Delete highlight",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HighlightEditSheet(
    row: HighlightRow,
    onDismiss: () -> Unit,
    onSave: (String?, Int) -> Unit,
) {
    var note by remember(row.id) { mutableStateOf(row.note.orEmpty()) }
    var color by remember(row.id) { mutableIntStateOf(row.color) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Edit highlight",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onSave(note.trim().ifBlank { null }, color) }) { Text("Save") }
            }
            Text(
                row.text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HIGHLIGHT_COLORS.forEach { candidate ->
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(candidate))
                            .clickable { color = candidate },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (color == candidate) {
                            Text("✓", color = Color.Black, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                keyboardOptions = FieldKeyboard.Prose,
                label = { Text("Note (optional)") },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                minLines = 2,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

private val HIGHLIGHT_COLORS = listOf(
    0xFFFFEB3B.toInt(),
    0xFFB2F2BB.toInt(),
    0xFFA5D8FF.toInt(),
    0xFFFFC9DE.toInt(),
)
