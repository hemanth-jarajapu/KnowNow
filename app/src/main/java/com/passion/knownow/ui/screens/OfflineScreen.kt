package com.passion.knownow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.db.PublicationEntity
import com.passion.knownow.data.db.ReleaseEntity
import com.passion.knownow.ui.components.EmptyState
import com.passion.knownow.ui.components.formatBytes
import com.passion.knownow.ui.components.formatCount
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class OfflineUiState(
    val topics: List<PublicationEntity> = emptyList(),
    val releases: List<ReleaseEntity> = emptyList(),
    val loading: Boolean = true,
)

class OfflineViewModel : ViewModel() {
    private val db = ServiceLocator.database

    val state: StateFlow<OfflineUiState> = combine(
        db.publicationDao().observeDownloaded(),
        db.releaseDao().observeAll(),
    ) { topics, releases ->
        OfflineUiState(topics = topics, releases = releases, loading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OfflineUiState())
}

private data class ReleaseGroup(
    val name: String,
    val displayName: String,
    val topics: List<PublicationEntity>,
)

/**
 * The user's downloaded library. Topics are grouped by release and shown as cards; page-level
 * navigation lives in the topic screen so this page stays scannable even for a 1,000-page topic.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineScreen(
    onOpenTopic: (Long) -> Unit,
    onDiscover: () -> Unit,
) {
    val vm = androidx.lifecycle.viewmodel.compose.viewModel<OfflineViewModel>()
    val state by vm.state.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var selectedTopicId by remember { mutableStateOf<Long?>(null) }
    var topicMenu by remember { mutableStateOf(false) }

    val selectedTopic = state.topics.firstOrNull { it.id == selectedTopicId }
    LaunchedEffect(state.topics) {
        if (selectedTopicId != null && selectedTopic == null) selectedTopicId = null
    }
    val filtered = state.topics.filter { topic ->
        (selectedTopicId == null || topic.id == selectedTopicId) &&
            (query.isBlank() ||
                topic.title.contains(query, ignoreCase = true) ||
                topic.slug.contains(query, ignoreCase = true))
    }
    val releaseOrder = remember(state.releases, state.topics) {
        (state.releases.map { it.name } + state.topics.map { it.releaseName })
            .distinct()
    }
    val groups = releaseOrder.mapNotNull { release ->
        val topics = filtered.filter { it.releaseName == release }
        if (topics.isEmpty()) {
            null
        } else {
            val display = state.releases.firstOrNull { it.name == release }?.displayName
                ?: release.replaceFirstChar { it.uppercase() }
            ReleaseGroup(release, display, topics)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column {
                Text("Library", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text(
                    if (state.topics.isEmpty()) {
                        "Nothing downloaded yet"
                    } else {
                        "${formatCount(state.topics.sumOf { it.docCount })} pages · " +
                            "${state.topics.size} ${if (state.topics.size == 1) "topic" else "topics"} available offline"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.loading) {
            item {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else if (state.topics.isEmpty()) {
            item {
                EmptyState(
                    title = "Your library is empty",
                    body = "Download a topic in Discover and its pages will be readable here, offline.",
                    actionLabel = "Browse Discover",
                    onAction = onDiscover,
                    icon = Icons.Filled.DownloadDone,
                )
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Find a topic") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear")
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                    )
                    ExposedDropdownMenuBox(
                        expanded = topicMenu,
                        onExpandedChange = { topicMenu = !topicMenu },
                    ) {
                        OutlinedTextField(
                            value = selectedTopic?.title ?: "All topics",
                            onValueChange = {},
                            readOnly = true,
                            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                            label = { Text("Topic") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = topicMenu)
                            },
                            shape = RoundedCornerShape(16.dp),
                            singleLine = true,
                        )
                        ExposedDropdownMenu(
                            expanded = topicMenu,
                            onDismissRequest = { topicMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("All topics") },
                                onClick = {
                                    selectedTopicId = null
                                    topicMenu = false
                                },
                            )
                            state.topics.forEach { topic ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            topic.title,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    onClick = {
                                        selectedTopicId = topic.id
                                        topicMenu = false
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (groups.isEmpty()) {
                item {
                    EmptyState(
                        title = "No topics match",
                        body = "Clear the search or choose a different topic.",
                        actionLabel = "Clear filters",
                        onAction = {
                            query = ""
                            selectedTopicId = null
                        },
                        icon = Icons.Filled.Search,
                    )
                }
            } else {
                groups.forEach { group ->
                    item(key = "release-${group.name}") {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                group.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "${group.topics.size} ${if (group.topics.size == 1) "topic" else "topics"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(group.topics, key = { it.id }) { topic ->
                        LibraryTopicCard(topic = topic, onClick = { onOpenTopic(topic.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryTopicCard(
    topic: PublicationEntity,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(start = 16.dp, top = 14.dp, end = 8.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    topic.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    buildString {
                        append(formatCount(topic.docCount))
                        append(if (topic.docCount == 1) " page" else " pages")
                        if (topic.totalBytes > 0) append(" · ${formatBytes(topic.totalBytes)}")
                        if (topic.missingPages > 0) append(" · ${topic.missingPages} missing")
                        if (topic.removedUpstream) append(" · removed upstream")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = "Open ${topic.title}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
