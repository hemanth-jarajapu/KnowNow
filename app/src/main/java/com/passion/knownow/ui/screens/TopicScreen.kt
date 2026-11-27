package com.passion.knownow.ui.screens

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.passion.knownow.data.db.DocumentEntity
import com.passion.knownow.ui.components.AppBackground
import com.passion.knownow.ui.components.EmptyState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicScreen(
    publicationId: Long,
    onBack: () -> Unit,
    onOpenDocument: (Long) -> Unit,
) {
    val vm: TopicViewModel = viewModel(factory = TopicViewModel.factory(publicationId))
    val publication by vm.publication.collectAsStateWithLifecycle()
    val documents by vm.documents.collectAsStateWithLifecycle()
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeTask = tasks.firstOrNull {
        it.publicationId == publicationId &&
            it.state in com.passion.knownow.data.db.DownloadState.active
    }
    var showMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var collapsedGroups by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(documents.size) {
        if (documents.size > 300 && collapsedGroups.isEmpty()) {
            collapsedGroups = documents.map { it.parentPath.orEmpty() }.toSet()
        }
    }

    Box(Modifier.fillMaxSize()) {
    AppBackground(Modifier.fillMaxSize()) {}
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = publication?.title ?: "Topic",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    publication?.takeIf { it.status == "READY" }?.let { pub ->
                        IconButton(
                            enabled = activeTask == null,
                            onClick = {
                                vm.refresh(pub)
                            },
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh topic")
                        }
                    }
                    if (publication != null) {
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "More actions")
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Delete downloaded topic") },
                                    onClick = {
                                        showMenu = false
                                        confirmDelete = true
                                    },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Column(Modifier.padding(bottom = 8.dp)) {
                    Text(
                        text = buildString {
                            publication?.releaseName?.let { append(it) }
                            val count = publication?.docCount?.takeIf { it > 0 } ?: documents.size
                            if (count > 0) {
                                if (isNotEmpty()) append(" · ")
                                append("${com.passion.knownow.ui.components.formatCount(count)} ")
                                append(if (count == 1) "page" else "pages")
                            }
                            if (publication != null) {
                                if (isNotEmpty()) append(" · ")
                                append(if (publication?.status == "READY") "offline" else "not downloaded")
                                val missing = publication?.missingPages ?: 0
                                if (missing > 0) append(" · $missing missing")
                                if (publication?.removedUpstream == true) append(" · removed upstream")
                                val bytes = publication?.totalBytes ?: 0L
                                if (bytes > 0) append(" · ${com.passion.knownow.ui.components.formatBytes(bytes)}")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    activeTask?.takeIf {
                        it.state == com.passion.knownow.data.db.DownloadState.RUNNING ||
                            it.state == com.passion.knownow.data.db.DownloadState.QUEUED
                    }?.let { task ->
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = {
                                if (task.total > 0) task.completed.toFloat() / task.total else 0f
                            },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            if (task.total > 0) "Refreshing ${task.completed}/${task.total}" else "Preparing refresh…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = vm::setQuery,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Find a document") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = null)
                        },
                    )
                }
            }

            publication?.takeIf { it.missingPages > 0 && activeTask == null }?.let { pub ->
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${pub.missingPages} pages aren't on this device",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "Retry downloads only the missing pages.",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                            TextButton(
                                onClick = {
                                    vm.retryMissing(pub)
                                },
                            ) { Text("Retry") }
                        }
                    }
                }
            }

            if (documents.isEmpty()) {
                item {
                    EmptyState(
                        title = if (query.isBlank()) "No documents yet" else "Nothing matches",
                        body = if (query.isBlank()) {
                            "This topic has no downloaded pages."
                        } else {
                            "Try a different word from the document title."
                        },
                    )
                }
            } else {
                val titlesByPath = documents.associateBy { it.relativePath }
                val groupCounts = documents.groupingBy { it.parentPath.orEmpty() }.eachCount()
                itemsIndexed(documents, key = { _, doc -> doc.id }) { index, doc ->
                    val groupKey = doc.parentPath.orEmpty()
                    val previous = documents.getOrNull(index - 1)
                    if (index == 0 || previous?.parentPath != doc.parentPath) {
                        val parent = doc.parentPath
                            ?.takeIf { it.isNotBlank() }
                            ?.let { path ->
                                titlesByPath[path]?.title
                                    ?: path.substringBeforeLast('.').replace('-', ' ')
                            }
                        if (parent != null) {
                            val collapsed = groupKey in collapsedGroups
                            val rotation by animateFloatAsState(if (collapsed) 0f else 180f, label = "group-chevron")
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        collapsedGroups = if (collapsed) {
                                            collapsedGroups - groupKey
                                        } else {
                                            collapsedGroups + groupKey
                                        }
                                    }
                                    .padding(start = 4.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    parent,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${groupCounts[groupKey] ?: 0} pages",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Icon(
                                    Icons.Filled.KeyboardArrowDown,
                                    contentDescription = if (collapsed) "Expand section" else "Collapse section",
                                    modifier = Modifier.rotate(rotation),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (groupKey.isBlank() || groupKey !in collapsedGroups) {
                        DocumentRow(doc = doc, onClick = { onOpenDocument(doc.id) })
                    }
                }
            }

            item { Spacer(Modifier.navigationBarsPadding()) }
        }
    }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this topic?") },
            text = {
                Text(
                    "The downloaded pages for “${publication?.title ?: "this topic"}” will be removed " +
                        "from this device. Notes are kept as detached notes; bookmarks and reading " +
                        "progress for its pages are removed."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete(onDeleted = onBack)
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun DocumentRow(doc: DocumentEntity, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = doc.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                doc.description?.takeIf { it.isNotBlank() }?.let { description ->
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                val meta = listOfNotNull(
                    doc.readingTimeMinutes?.let { "$it min read" },
                    doc.topicType?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
