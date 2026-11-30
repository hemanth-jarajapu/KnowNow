package com.passion.knownow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.passion.knownow.data.db.PublicationEntity
import com.passion.knownow.data.db.ReleaseEntity
import com.passion.knownow.ui.components.CenteredContent
import com.passion.knownow.ui.components.FormContentMaxWidth
import com.passion.knownow.ui.components.formatBytes
import com.passion.knownow.ui.components.formatCount

private data class StorageReleaseGroup(
    val name: String,
    val displayName: String,
    val topics: List<PublicationEntity>,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageScreen(
    onBackClick: () -> Unit,
    onOpenTopic: (Long) -> Unit,
) {
    val vm: StorageViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<PublicationEntity?>(null) }
    var collapsedReleases by rememberSaveable { mutableStateOf<Set<String>>(emptySet()) }

    val releaseGroups = remember(state.topics, state.releases) {
        val order = (state.releases.map { it.name } + state.topics.map { it.releaseName }).distinct()
        order.mapNotNull { release ->
            val topics = state.topics.filter { it.releaseName == release }
            if (topics.isEmpty()) {
                null
            } else {
                StorageReleaseGroup(
                    name = release,
                    displayName = state.releases.firstOrNull { it.name == release }?.displayName
                        ?: release.replaceFirstChar { it.uppercase() },
                    topics = topics,
                )
            }
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Storage", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        CenteredContent(
            modifier = Modifier.padding(padding),
            maxWidth = FormContentMaxWidth,
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Storage, contentDescription = null, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                formatBytes(state.totalBytes),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "${formatCount(state.totalPages)} pages · " +
                                    "${state.topics.size} ${if (state.topics.size == 1) "topic" else "topics"} offline",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    "Downloaded topics",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            if (state.topics.isEmpty()) {
                item {
                    Text(
                        "Nothing is downloaded yet. Topics you download appear here and can be removed page by page.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            } else {
                releaseGroups.forEach { group ->
                    val collapsed = group.name in collapsedReleases
                    item(key = "release-${group.name}") {
                        Surface(
                            onClick = {
                                collapsedReleases = if (collapsed) {
                                    collapsedReleases - group.name
                                } else {
                                    collapsedReleases + group.name
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        group.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    val bytes = group.topics.sumOf {
                                        state.topicBytes[it.id] ?: it.totalBytes
                                    }
                                    Text(
                                        "${group.topics.size} " +
                                            "${if (group.topics.size == 1) "topic" else "topics"} · ${formatBytes(bytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    Icons.Filled.KeyboardArrowDown,
                                    contentDescription = if (collapsed) "Expand release" else "Collapse release",
                                    modifier = Modifier.rotate(if (collapsed) 0f else 180f),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (!collapsed) {
                        items(group.topics, key = { it.id }) { topic ->
                            TopicStorageRow(
                                topic = topic,
                                bytes = state.topicBytes[topic.id] ?: topic.totalBytes,
                                onOpen = { onOpenTopic(topic.id) },
                                onDelete = { pendingDelete = topic },
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    "Caches",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
            item {
                CacheRow(
                    title = "Topic previews",
                    subtitle = "Outlines fetched for Discover",
                    bytes = state.previewCacheBytes,
                    onClear = vm::clearPreviewCache,
                )
            }
            item {
                CacheRow(
                    title = "Network cache",
                    subtitle = "HTTP responses and page lookups",
                    bytes = state.httpCacheBytes,
                    onClear = vm::clearHttpCache,
                )
            }

            item {
                Text(
                    "Deleting a topic removes its downloaded pages, bookmarks and reading progress. " +
                        "Notes are kept as detached notes.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
        }
    }

    pendingDelete?.let { topic ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete “${topic.title}”?") },
            text = {
                Text(
                    "This removes ${formatCount(topic.docCount)} downloaded pages (${formatBytes(topic.totalBytes)}). " +
                        "Notes are kept as detached notes; bookmarks and reading progress are removed."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    vm.deleteTopic(topic)
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun TopicStorageRow(
    topic: PublicationEntity,
    bytes: Long,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(start = 14.dp, top = 12.dp, end = 4.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    topic.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        append("${formatCount(topic.docCount)} ")
                        append(if (topic.docCount == 1) "page" else "pages")
                        append(" · ${formatBytes(bytes)}")
                        if (topic.removedUpstream) append(" · removed upstream")
                        if (topic.missingPages > 0) append(" · ${topic.missingPages} missing")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = "Delete ${topic.title}",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun CacheRow(
    title: String,
    subtitle: String,
    bytes: Long,
    onClear: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Cached,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "$subtitle · ${formatBytes(bytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onClear, enabled = bytes > 0L) { Text("Clear") }
        }
    }
}
