package com.passion.knownow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.passion.knownow.ui.components.FieldKeyboard
import com.passion.knownow.ui.components.rememberFieldKeyboardActions
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.db.PublicationEntity
import com.passion.knownow.data.db.ReleaseEntity
import com.passion.knownow.ui.components.BottomDock
import com.passion.knownow.ui.components.BottomDockActiveFilter
import com.passion.knownow.ui.components.BottomDockSelector
import com.passion.knownow.ui.components.ContentMaxWidth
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
        db.publicationDao().observeDownloadedByTitle(),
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

private data class ReleaseOption(
    val name: String,
    val displayName: String,
    val topicCount: Int,
)

/**
 * The user's downloaded library. Topics are grouped by release and shown as cards; page-level
 * navigation lives in the topic screen so this page stays scannable even for a 1,000-page topic.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineScreen(
    padding: PaddingValues = PaddingValues(),
    onOpenTopic: (Long) -> Unit,
    onDiscover: () -> Unit,
) {
    val vm = androidx.lifecycle.viewmodel.compose.viewModel<OfflineViewModel>()
    val state by vm.state.collectAsStateWithLifecycle()
    // Saved across rotation and across opening a topic: losing the release filter every time
    // the user peeked at a page was maddening.
    var query by rememberSaveable { mutableStateOf("") }
    var selectedRelease by rememberSaveable { mutableStateOf<String?>(null) }
    var collapsedReleases by rememberSaveable { mutableStateOf<Set<String>>(emptySet()) }

    val releaseOptions = remember(state.releases, state.topics) {
        val order = (state.releases.map { it.name } + state.topics.map { it.releaseName }).distinct()
        order.mapNotNull { name ->
            val count = state.topics.count { it.releaseName == name }
            if (count == 0) {
                null
            } else {
                ReleaseOption(
                    name = name,
                    displayName = state.releases.firstOrNull { it.name == name }?.displayName
                        ?: name.replaceFirstChar { it.uppercase() },
                    topicCount = count,
                )
            }
        }
    }
    LaunchedEffect(releaseOptions, selectedRelease) {
        if (selectedRelease != null && releaseOptions.none { it.name == selectedRelease }) {
            selectedRelease = null
        }
    }
    val filtered = state.topics.filter { topic ->
        (selectedRelease == null || topic.releaseName == selectedRelease) &&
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
    val releaseTopicCount = remember(state.topics) {
        { release: String -> state.topics.count { it.releaseName == release } }
    }

    Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
    Box(
        Modifier.weight(1f).fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 420.dp),
        modifier = Modifier
            .fillMaxHeight()
            .widthIn(max = ContentMaxWidth)
            .fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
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
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else if (state.topics.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    title = "Your library is empty",
                    body = "Download a topic in Discover and its pages will be readable here, offline.",
                    actionLabel = "Browse Discover",
                    onAction = onDiscover,
                    icon = Icons.Filled.DownloadDone,
                )
            }
        } else {
            if (groups.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        title = "No topics match",
                        body = "Clear the search or choose a different release.",
                        actionLabel = "Clear filters",
                        onAction = {
                            query = ""
                            selectedRelease = null
                        },
                        icon = Icons.Filled.Search,
                    )
                }
            } else {
                groups.forEach { group ->
                    val collapsed = group.name in collapsedReleases
                    item(
                        key = "release-${group.name}",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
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
                                    Text(
                                        // The release picker counts every topic in the
                                        // release, the header counts the ones left after
                                        // the search. Showing both keeps them from
                                        // contradicting each other.
                                        releaseTopicCount(group.name).let { total ->
                                            if (total == group.topics.size) {
                                                "${group.topics.size} " +
                                                    "${if (group.topics.size == 1) "topic" else "topics"}"
                                            } else {
                                                "${group.topics.size} of $total topics"
                                            }
                                        },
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
                            LibraryTopicCard(topic = topic, onClick = { onOpenTopic(topic.id) })
                        }
                    }
                }
            }
        }
    }
    }

        if (!state.loading && state.topics.isNotEmpty()) {
            LibraryBottomBar(
                releases = releaseOptions,
                selectedRelease = selectedRelease,
                onSelectRelease = { selectedRelease = it },
                query = query,
                onQueryChange = { query = it },
            )
        }
    }
}

@Composable
private fun LibraryBottomBar(
    releases: List<ReleaseOption>,
    selectedRelease: String?,
    onSelectRelease: (String?) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
) {
    var releaseMenu by remember { mutableStateOf(false) }
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val selected = releases.firstOrNull { it.name == selectedRelease }

    LaunchedEffect(filterOpen) {
        if (filterOpen) {
            // The field may not be attached yet when the dock appears, and asking for focus
            // on an unattached requester throws.
            runCatching { focusRequester.requestFocus() }
        } else {
            keyboard?.hide()
        }
    }

    BottomDock {
        AnimatedVisibility(
            visible = filterOpen,
            enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                keyboardOptions = FieldKeyboard.Search,
                keyboardActions = rememberFieldKeyboardActions(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp)
                    .focusRequester(focusRequester),
                placeholder = { Text("Find a topic") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear filter")
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                singleLine = true,
            )
        }
        AnimatedVisibility(visible = !filterOpen && query.isNotBlank()) {
            BottomDockActiveFilter(query = query, onClear = { onQueryChange("") })
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ExposedDropdownMenuBox(
                expanded = releaseMenu,
                onExpandedChange = { releaseMenu = !releaseMenu },
                modifier = Modifier.weight(1f),
            ) {
                BottomDockSelector(
                    label = "Release",
                    value = selected?.displayName ?: "All releases",
                    contentDescription = "Choose release",
                    modifier = Modifier
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                )
                ExposedDropdownMenu(
                    expanded = releaseMenu,
                    onDismissRequest = { releaseMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("All releases") },
                        onClick = {
                            onSelectRelease(null)
                            releaseMenu = false
                        },
                    )
                    releases.forEach { release ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "${release.displayName} · ${release.topicCount} " +
                                        if (release.topicCount == 1) "topic" else "topics",
                                )
                            },
                            onClick = {
                                onSelectRelease(release.name)
                                releaseMenu = false
                            },
                        )
                    }
                }
            }

            FilledTonalIconButton(onClick = { filterOpen = !filterOpen }) {
                Icon(
                    if (filterOpen) Icons.Filled.Close else Icons.Filled.Search,
                    contentDescription = if (filterOpen) "Hide filter" else "Find a topic",
                    tint = if (query.isNotBlank() && !filterOpen) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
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
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
