package com.passion.knownow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.db.OfflineDocRow
import com.passion.knownow.data.db.PublicationEntity
import com.passion.knownow.ui.components.EmptyState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

data class OfflineUiState(
    val topics: List<PublicationEntity> = emptyList(),
    val docs: List<OfflineDocRow> = emptyList(),
    val loading: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class OfflineViewModel : ViewModel() {
    private val db = ServiceLocator.database
    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow<Long?>(null)

    val searchQuery: StateFlow<String> = query.asStateFlow()
    val topicFilter: StateFlow<Long?> = filter.asStateFlow()

    private val docs = combine(query.debounce(150), filter) { q, topicId -> q to topicId }
        .flatMapLatest { (q, topicId) ->
            db.libraryDao().observeOfflineDocs(escapeLike(q), topicId)
        }

    val state: StateFlow<OfflineUiState> = combine(
        db.publicationDao().observeDownloaded(),
        docs,
    ) { topics, docs ->
        OfflineUiState(topics = topics, docs = docs, loading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OfflineUiState())

    fun setQuery(value: String) {
        query.value = value
    }

    fun setTopicFilter(id: Long?) {
        filter.value = id
    }

    private fun escapeLike(value: String): String = value
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")
}

/**
 * Everything that actually lives on the device, grouped by topic. This is the "go read
 * something" screen: no catalog, no network, no download state to reason about.
 */
@Composable
fun OfflineScreen(
    onOpenDocument: (Long) -> Unit,
    onOpenTopic: (Long) -> Unit,
    onDiscover: () -> Unit,
) {
    val vm = androidx.lifecycle.viewmodel.compose.viewModel<OfflineViewModel>()
    val state by vm.state.collectAsStateWithLifecycle()
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    val topicFilter by vm.topicFilter.collectAsStateWithLifecycle()

    val effectiveFilter = topicFilter?.takeIf { id -> state.topics.any { it.id == id } }
    var expandedTopics by remember { mutableStateOf<Set<Long>>(emptySet()) }
    LaunchedEffect(state.topics) {
        if (expandedTopics.isEmpty() && state.topics.isNotEmpty()) {
            val first = state.topics.first()
            if (first.docCount <= 100) expandedTopics = setOf(first.id)
        }
    }
    LaunchedEffect(state.topics, topicFilter) {
        if (topicFilter != null && state.topics.none { it.id == topicFilter }) {
            vm.setTopicFilter(null)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Column {
                Text("Library", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text(
                    if (state.docs.isEmpty()) {
                        "Nothing downloaded yet"
                    } else {
                        "${com.passion.knownow.ui.components.formatCount(state.topics.sumOf { it.docCount })} pages · ${state.topics.size} " +
                            (if (state.topics.size == 1) "topic" else "topics") +
                            " available without a connection"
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
        } else if (state.docs.isEmpty()) {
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
                OutlinedTextField(
                    value = query,
                    onValueChange = vm::setQuery,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    placeholder = { Text("Find a page you've downloaded") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { vm.setQuery("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    shape = RoundedCornerShape(18.dp),
                    singleLine = true,
                )
            }

            if (state.topics.size > 1) {
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        item {
                            FilterChip(
                                selected = effectiveFilter == null,
                                onClick = { vm.setTopicFilter(null) },
                                label = { Text("All topics") },
                            )
                        }
                        items(state.topics, key = { it.id }) { topic ->
                            FilterChip(
                                selected = effectiveFilter == topic.id,
                                onClick = {
                                    vm.setTopicFilter(if (topicFilter == topic.id) null else topic.id)
                                },
                                label = {
                                    Text(
                                        topic.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            if (state.docs.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "No downloaded page matches “$query”",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                val grouped = state.docs.groupBy { it.topicId }
                grouped.forEach { (topicId, docs) ->
                    val topic = state.topics.firstOrNull { it.id == topicId }
                    val expanded = topicId in expandedTopics
                    item(key = "header-$topicId") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) {
                            Row(
                                Modifier.padding(start = 16.dp, top = 12.dp, end = 4.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .clickable { onOpenTopic(topicId) }
                                ) {
                                    Text(
                                        topic?.title ?: docs.first().topicTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        buildString {
                                            append(com.passion.knownow.ui.components.formatCount(topic?.docCount ?: docs.size))
                                            append(if ((topic?.docCount ?: docs.size) == 1) " page" else " pages")
                                            val bytes = topic?.totalBytes ?: 0L
                                            if (bytes > 0) append(" · ${com.passion.knownow.ui.components.formatBytes(bytes)}")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = {
                                    expandedTopics = if (expanded) {
                                        expandedTopics - topicId
                                    } else {
                                        expandedTopics + topicId
                                    }
                                }) {
                                    Icon(
                                        Icons.Filled.KeyboardArrowDown,
                                        contentDescription = if (expanded) "Collapse topic" else "Expand topic",
                                        modifier = Modifier.rotate(if (expanded) 180f else 0f),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    if (expanded) {
                        items(docs, key = { it.id }) { doc ->
                            OfflineDocCard(doc = doc, onClick = { onOpenDocument(doc.id) })
                        }
                    }
                }
            }

            if (effectiveFilter != null) {
                val topic = state.topics.firstOrNull { it.id == effectiveFilter }
                if (topic != null) {
                    item {
                        Surface(
                            onClick = { onOpenTopic(topic.id) },
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "Browse ${topic.title}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        "Document list with search",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                Icon(Icons.Filled.ChevronRight, contentDescription = null)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineDocCard(doc: OfflineDocRow, onClick: () -> Unit) {
    val progress = (doc.progressPercent ?: 0f).coerceIn(0f, 1f)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    doc.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        if (progress > 0.02f) append("${(progress * 100).toInt()}% read")
                        doc.readingTimeMinutes?.let {
                            if (isNotEmpty()) append(" · ")
                            append("$it min")
                        }
                        if (isEmpty()) append("Saved offline")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (progress > 0.02f) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    )
                }
            }
        }
    }
}
