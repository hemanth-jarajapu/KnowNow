package com.passion.knownow.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.passion.knownow.data.db.NoteEntity
import com.passion.knownow.data.db.OfflineDocRow
import com.passion.knownow.ui.components.CenteredContent
import com.passion.knownow.ui.components.EmptyState
import com.passion.knownow.ui.components.FormContentMaxWidth
import com.passion.knownow.ui.components.relativeTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    onBackClick: () -> Unit,
    onHomeClick: () -> Unit,
    onOpenDocument: (Long) -> Unit,
) {
    val vm: NotesViewModel = viewModel()
    val context = LocalContext.current
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val docs by vm.offlineDocs.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val pendingUndo by vm.pendingUndo.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<NoteEntity?>(null) }
    var reattaching by remember { mutableStateOf<NoteEntity?>(null) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(error) {
        if (error != null) {
            snackbar.showSnackbar(error!!)
            vm.clearError()
        }
    }
    LaunchedEffect(pendingUndo) {
        if (pendingUndo != null) {
            val result = snackbar.showSnackbar("Note deleted", "Undo")
            if (result == SnackbarResult.ActionPerformed) vm.undoDelete() else vm.consumeUndo()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Notes", fontWeight = FontWeight.Bold)
                        if (notes.isNotEmpty()) {
                            Text(
                                "${notes.size} note${if (notes.size == 1) "" else "s"}",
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
                    if (notes.isNotEmpty()) {
                        IconButton(onClick = {
                            val md = notes.joinToString("\n\n") {
                                buildString {
                                    if (it.title.isNotBlank()) append("## ${it.title}\n")
                                    append(it.content)
                                    append("\n— ${it.documentTitleSnapshot}")
                                }
                            }
                            runCatching {
                                context.startActivity(
                                    Intent.createChooser(
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, md)
                                        },
                                        "Export notes",
                                    )
                                )
                            }
                        }) { Icon(Icons.Filled.Share, contentDescription = "Export notes") }
                    }
                },
            )
        },
    ) { padding ->
        CenteredContent(
            modifier = Modifier.padding(padding),
            maxWidth = FormContentMaxWidth,
        ) {
        Column(Modifier.fillMaxSize().imePadding()) {
            if (notes.isNotEmpty()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = vm::setQuery,
                    keyboardOptions = FieldKeyboard.Search,
                    keyboardActions = rememberFieldKeyboardActions(),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    placeholder = { Text("Search your notes") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { vm.setQuery("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                )
            }

            if (notes.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    EmptyState(
                        title = if (query.isBlank()) "No notes yet" else "Nothing matches “$query”",
                        body = if (query.isBlank()) {
                            "Open a page, tap Note in the reader bar, and your thoughts stay attached to the doc."
                        } else {
                            "Try a different word, or clear the search to see everything."
                        },
                        icon = Icons.AutoMirrored.Filled.StickyNote2,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(notes, key = { it.id }) { note ->
                        NoteCard(
                            note = note,
                            onOpen = { onOpenDocument(note.documentId) },
                            onEdit = { editing = note },
                            onReattach = { reattaching = note },
                            onDelete = { vm.delete(note) },
                        )
                    }
                }
            }
        }
        }
    }

    editing?.let { note ->
        NoteEditSheet(
            note = note,
            onDismiss = { editing = null },
            onSave = { title, content, tags ->
                vm.save(
                    note.copy(
                        title = title,
                        content = content,
                        tags = tags,
                    )
                )
                editing = null
            },
        )
    }

    reattaching?.let { note ->
        ReattachNoteSheet(
            note = note,
            documents = docs,
            onDismiss = { reattaching = null },
            onPick = { doc ->
                vm.reattach(
                    noteId = note.id,
                    documentId = doc.id,
                    documentTitle = doc.title,
                    publicationTitle = doc.topicTitle,
                )
                reattaching = null
            },
        )
    }
}

@Composable
private fun NoteCard(
    note: NoteEntity,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onReattach: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 14.dp, top = 14.dp, end = 6.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    if (note.title.isNotBlank()) {
                        Text(
                            note.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        note.content,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (note.tags.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            note.tags.split(',')
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                                .forEach { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                                    ) {
                                        Text(
                                            "#$tag",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        note.documentTitleSnapshot.ifBlank { "Document #${note.documentId}" },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (note.isOrphaned) "Source removed · ${relativeTime(note.updatedAt)}"
                        else "Updated ${relativeTime(note.updatedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (note.isOrphaned) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onOpen, enabled = !note.isOrphaned) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open page",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (note.isOrphaned) {
                    TextButton(onClick = onReattach) { Text("Reattach") }
                }
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = "Edit note",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = "Delete note",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditSheet(
    note: NoteEntity,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
) {
    var title by remember(note.id) { mutableStateOf(note.title) }
    var content by remember(note.id) { mutableStateOf(note.content) }
    var tags by remember(note.id) { mutableStateOf(note.tags) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Edit note",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { onSave(title.trim(), content.trim(), tags.trim()) },
                    enabled = content.isNotBlank(),
                ) { Text("Save") }
            }
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                keyboardOptions = FieldKeyboard.Title,
                keyboardActions = rememberFieldKeyboardActions(),
                label = { Text("Title") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                keyboardOptions = FieldKeyboard.Prose,
                label = { Text("Note") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                minLines = 3,
                shape = RoundedCornerShape(14.dp),
            )
            OutlinedTextField(
                value = tags,
                onValueChange = { tags = it },
                keyboardOptions = FieldKeyboard.Tags,
                keyboardActions = rememberFieldKeyboardActions(),
                label = { Text("Tags (comma separated)") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReattachNoteSheet(
    note: NoteEntity,
    documents: List<OfflineDocRow>,
    onDismiss: () -> Unit,
    onPick: (OfflineDocRow) -> Unit,
) {
    var query by remember(note.id) { mutableStateOf("") }
    val filtered = remember(documents, query) {
        if (query.isBlank()) documents else documents.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.topicTitle.contains(query, ignoreCase = true)
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Reattach note",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
            Text(
                "Choose a downloaded page for “${note.content.take(60)}”.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                keyboardOptions = FieldKeyboard.Search,
                keyboardActions = rememberFieldKeyboardActions(),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                placeholder = { Text("Find a page") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
            if (filtered.isEmpty()) {
                Text(
                    "No downloaded page matches.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            } else {
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(filtered, key = { it.id }) { doc ->
                        Surface(
                            onClick = { onPick(doc) },
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Transparent,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(vertical = 8.dp)) {
                                Text(
                                    doc.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    doc.topicTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
