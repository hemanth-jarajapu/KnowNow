package com.passion.knownow.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.passion.knownow.ui.components.FieldKeyboard
import com.passion.knownow.ui.components.rememberFieldKeyboardActions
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.passion.knownow.data.db.DocumentEntity
import com.passion.knownow.data.db.PublicationEntity
import com.passion.knownow.data.db.PublicationStatus
import com.passion.knownow.ui.components.BottomDock
import com.passion.knownow.ui.components.BottomDockActiveFilter
import com.passion.knownow.ui.components.CenteredContent
import com.passion.knownow.ui.components.ContentMaxWidth
import com.passion.knownow.ui.components.EmptyState
import com.passion.knownow.ui.components.formatBytes
import com.passion.knownow.ui.components.formatCount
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
    val isDownloaded = publication?.status == PublicationStatus.READY
    val documents by vm.documents.collectAsStateWithLifecycle()
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle(initialValue = emptyList())
    // A failed task must not lock the topic: the user still has to be able to refresh it or
    // retry the pages that are missing.
    val busyTask = tasks.firstOrNull {
        it.publicationId == publicationId &&
            it.state in com.passion.knownow.data.db.DownloadState.busy
    }
    val failedTask = tasks.firstOrNull {
        it.publicationId == publicationId &&
            it.state == com.passion.knownow.data.db.DownloadState.FAILED
    }
    var confirmDelete by remember { mutableStateOf(false) }
    val titlesByPath = remember(documents) { documents.associateBy { it.relativePath } }
    val sections = remember(documents, titlesByPath) {
        buildTopicSections(documents, titlesByPath)
    }
    val tree = remember(sections) { buildTopicTree(sections) }
    val expandablePaths = remember(tree) { tree.expandablePaths() }
    var expandedNodes by rememberSaveable { mutableStateOf<Set<String>>(emptySet()) }
    // The tree opens itself once. Keying it on the document count made it re-open after the
    // user had collapsed everything.
    var expandedOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(tree, documents.size) {
        if (!expandedOnce && tree.roots.isNotEmpty()) {
            expandedNodes = if (documents.size <= 150) {
                expandablePaths
            } else {
                tree.roots.filter { it.children.isNotEmpty() }
                    .mapTo(mutableSetOf()) { it.page.relativePath }
            }
            expandedOnce = true
        }
    }

    // The tree is flattened into the rows that are actually on screen. Composing every
    // descendant of every root at once meant a topic with a thousand pages built a thousand
    // cards in a single frame.
    val visibleNodes = remember(tree, expandedNodes) {
        tree.visibleNodes(expandedNodes)
    }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                ),
            )
        },
        bottomBar = {
            TopicBottomBar(
                query = query,
                onQueryChange = vm::setQuery,
                canRefresh = publication?.status == PublicationStatus.READY && busyTask == null,
                onRefresh = { publication?.let(vm::refresh) },
                canDelete = publication != null,
                onDelete = { confirmDelete = true },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            // A queued or paused task is not refreshing anything; spinning forever is misleading.
            isRefreshing = busyTask?.state == com.passion.knownow.data.db.DownloadState.RUNNING && isDownloaded,
            onRefresh = { publication?.let(vm::refresh) },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
        CenteredContent(maxWidth = ContentMaxWidth) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TopicSummaryCard(
                        publication = publication,
                        documentCount = documents.size,
                        canRetryMissing = busyTask == null,
                        onRetryMissing = { publication?.let(vm::retryMissing) },
                        canDownload = publication != null && !isDownloaded && busyTask == null,
                        onDownload = { publication?.let { vm.download(it) } },
                    )
                    failedTask?.let { task ->
                        Text(
                            "The last refresh failed${task.error?.let { ": $it" } ?: ""}.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = { publication?.let(vm::refresh) }) {
                            Text("Try again")
                        }
                    }
                    error?.let { message ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                message,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = vm::clearError) { Text("Dismiss") }
                        }
                    }
                    busyTask?.takeIf {
                        it.state == com.passion.knownow.data.db.DownloadState.RUNNING ||
                            it.state == com.passion.knownow.data.db.DownloadState.QUEUED
                    }?.let { task ->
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
                items(visibleNodes, key = { "node-${it.page.id}" }) { node ->
                    TopicNodeCard(
                        node = node,
                        expanded = node.page.relativePath in expandedNodes,
                        onOpenDocument = onOpenDocument,
                        onToggle = { path ->
                            expandedNodes = if (path in expandedNodes) {
                                expandedNodes - path
                            } else {
                                expandedNodes + path
                            }
                        },
                    )
                }
                tree.orphanGroups.forEachIndexed { index, nodes ->
                    items(nodes, key = { "orphan-$index-${it.page.id}" }) { node ->
                        TopicNodeCard(
                            node = node,
                            expanded = node.page.relativePath in expandedNodes,
                            onOpenDocument = onOpenDocument,
                            onToggle = { path ->
                                expandedNodes = if (path in expandedNodes) {
                                    expandedNodes - path
                                } else {
                                    expandedNodes + path
                                }
                            },
                        )
                    }
                }
            }
        }
        }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopicBottomBar(
    query: String,
    onQueryChange: (String) -> Unit,
    canRefresh: Boolean,
    onRefresh: () -> Unit,
    canDelete: Boolean,
    onDelete: () -> Unit,
) {
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(filterOpen) {
        if (filterOpen) {
            focusRequester.requestFocus()
        } else {
            keyboard?.hide()
        }
    }

    BottomDock(contentModifier = Modifier.navigationBarsPadding()) {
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
                placeholder = { Text("Find a document") },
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
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(onClick = { filterOpen = !filterOpen }) {
                Icon(
                    if (filterOpen) Icons.Filled.Close else Icons.Filled.Search,
                    contentDescription = if (filterOpen) "Hide filter" else "Find a document",
                    tint = if (query.isNotBlank() && !filterOpen) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (canRefresh) {
                Spacer(Modifier.width(8.dp))
                FilledTonalIconButton(onClick = onRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh topic")
                }
            }
            if (canDelete) {
                Spacer(Modifier.width(8.dp))
                Box {
                    FilledTonalIconButton(onClick = { menu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More actions")
                    }
                    DropdownMenu(
                        expanded = menu,
                        onDismissRequest = { menu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Delete downloaded topic") },
                            onClick = {
                                menu = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicSummaryCard(
    publication: PublicationEntity?,
    documentCount: Int,
    canRetryMissing: Boolean,
    onRetryMissing: () -> Unit,
    canDownload: Boolean,
    onDownload: () -> Unit,
) {
    val release = publication?.releaseName?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }
    val ready = publication?.status == PublicationStatus.READY
    val count = publication?.docCount?.takeIf { it > 0 } ?: documentCount
    val bytes = publication?.totalBytes ?: 0L
    val missing = publication?.missingPages ?: 0

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                release?.let { label ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    ) {
                        Text(
                            label,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = if (ready) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    Text(
                        if (ready) "Offline" else "Not downloaded",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (ready) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "${formatCount(count)} ${if (count == 1) "page" else "pages"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                buildString {
                    if (bytes > 0) append(formatBytes(bytes))
                    if (missing > 0) {
                        if (isNotEmpty()) append(" · ")
                        append("$missing pages missing")
                    }
                    if (publication?.removedUpstream == true) {
                        if (isNotEmpty()) append(" · ")
                        append("removed upstream")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (missing > 0 && canRetryMissing) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Some pages aren't on this device",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRetryMissing) { Text("Retry") }
                    }
                }
            }
            if (canDownload) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "This topic is not on the device yet.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = onDownload) { Text("Download") }
                }
            }
        }
    }
}


private data class TopicNode(
    val page: DocumentEntity,
    val depth: Int,
    val children: List<TopicNode>,
)

private data class TopicTree(
    val roots: List<TopicNode>,
    /**
     * Sections whose parent page is not part of the topic. They are shown as their own group,
     * but their own children are still merged into their card.
     */
    val orphanGroups: List<List<TopicNode>>,
)

private fun TopicTree.expandablePaths(): Set<String> {
    fun walk(nodes: List<TopicNode>): Set<String> = buildSet {
        nodes.forEach { node ->
            if (node.children.isNotEmpty()) {
                add(node.page.relativePath)
                addAll(walk(node.children))
            }
        }
    }
    return walk(roots)
}

/**
 * The rows that are on screen: every root, plus the children of the sections the user has
 * opened. Flattening the tree keeps the list lazy, so a topic with a thousand pages only
 * builds the cards that are visible.
 */
private fun TopicTree.visibleNodes(expanded: Set<String>): List<TopicNode> {
    val out = mutableListOf<TopicNode>()
    fun walk(nodes: List<TopicNode>) {
        nodes.forEach { node ->
            out += node
            if (node.children.isNotEmpty() && node.page.relativePath in expanded) {
                walk(node.children)
            }
        }
    }
    walk(roots)
    return out
}

/**
 * Turns the flat parent-path sections into a tree. A page that owns a section is represented by
 * one node, so its title and its child pages are no longer shown twice.
 */
private fun buildTopicTree(sections: List<TopicSection>): TopicTree {
    val byKey = sections.associateBy { it.key }
    val consumed = mutableSetOf<String>()

    fun nodesFor(key: String, depth: Int): List<TopicNode> {
        val section = byKey[key] ?: return emptyList()
        consumed += key
        return section.pages.map { page ->
            val childSection = byKey[page.relativePath]
                ?.takeIf { it.key != key && it.pages.isNotEmpty() }
            val children = childSection?.let { nodesFor(it.key, depth + 1) }.orEmpty()
            TopicNode(page = page, depth = depth, children = children)
        }
    }

    val roots = nodesFor("", 0)
    // A section whose parent page was never downloaded has no place in the tree, but its own
    // pages still belong in cards: a page and its same-named child section are one card here
    // too, instead of the page and its section being listed twice.
    val orphanSections = sections.filter { it.key.isNotBlank() && it.key !in consumed }
    val orphanGroups = orphanSections.map { section ->
        consumed += section.key
        section.pages.map { page ->
            val childSection = byKey[page.relativePath]
                ?.takeIf { it.key != section.key && it.pages.isNotEmpty() }
            val children = childSection?.let { nodesFor(it.key, 1) }.orEmpty()
            TopicNode(page = page, depth = 1, children = children)
        }
    }
    return TopicTree(roots = roots, orphanGroups = orphanGroups)
}

/** A small visual cue for the kind of page, so a long outline is easier to scan. */
private fun topicTypeIcon(type: String?): ImageVector = when (type?.trim()?.lowercase()) {
    "concept" -> Icons.Filled.Lightbulb
    "reference" -> Icons.Filled.Book
    "task" -> Icons.Filled.Checklist
    "procedure", "instruction" -> Icons.Filled.ListAlt
    "troubleshooting" -> Icons.Filled.Build
    else -> Icons.AutoMirrored.Filled.Article
}

@Composable
private fun TopicNodeCard(
    node: TopicNode,
    expanded: Boolean,
    onOpenDocument: (Long) -> Unit,
    onToggle: (String) -> Unit,
) {
    val hasChildren = node.children.isNotEmpty()
    val nested = node.depth > 0

    Card(
        modifier = Modifier
            .fillMaxWidth()
            // Each level of the hierarchy gets its own step, so depth is visible at a glance.
            .padding(start = (node.depth * 12).dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (nested) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
        border = if (nested) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        } else {
            null
        },
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenDocument(node.page.id) }
                        .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            topicTypeIcon(node.page.topicType),
                            contentDescription = node.page.topicType?.takeIf { it.isNotBlank() },
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            node.page.title,
                            style = if (nested) {
                                MaterialTheme.typography.bodyMedium
                            } else {
                                MaterialTheme.typography.titleSmall
                            },
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = listOfNotNull(
                            node.page.readingTimeMinutes?.takeIf { it > 0 }?.let { "$it min read" },
                            node.page.topicType?.takeIf { it.isNotBlank() },
                            if (hasChildren) {
                                "${node.children.size} ${if (node.children.size == 1) "page" else "pages"}"
                            } else {
                                null
                            },
                        ).joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Text(
                                meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (hasChildren) {
                    IconButton(onClick = { onToggle(node.page.relativePath) }) {
                        Icon(
                            Icons.Filled.KeyboardArrowDown,
                            contentDescription = if (expanded) "Collapse section" else "Expand section",
                            modifier = Modifier.rotate(if (expanded) 180f else 0f),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                }
            }
        }
    }
}

private data class TopicSection(
    val key: String,
    val title: String,
    val depth: Int,
    val pages: List<DocumentEntity>,
)

/**
 * Groups pages by their actual parent page, once. Older builds displayed a new header every
 * time the parent path changed, so a section could claim "11 pages" and show only the first
 * contiguous run. Aggregating by parent path keeps the count and the expanded rows in sync.
 */
private fun buildTopicSections(
    documents: List<DocumentEntity>,
    titlesByPath: Map<String, DocumentEntity>,
): List<TopicSection> {
    val grouped = LinkedHashMap<String, MutableList<DocumentEntity>>()
    documents.forEach { doc ->
        grouped.getOrPut(doc.parentPath.orEmpty()) { mutableListOf() }.add(doc)
    }
    val depthCache = HashMap<String, Int>()
    fun depth(path: String, guard: Int = 0): Int {
        if (path.isBlank() || guard > 8) return 0
        depthCache[path]?.let { return it }
        val parent = titlesByPath[path]?.parentPath.orEmpty()
        val value = (depth(parent, guard + 1) + 1).coerceAtMost(3)
        depthCache[path] = value
        return value
    }
    return grouped.map { (key, pages) ->
        val title = if (key.isBlank()) {
            "Overview"
        } else {
            titlesByPath[key]?.title ?: key.substringBeforeLast('.').replace('-', ' ')
        }
        TopicSection(
            key = key,
            title = title,
            depth = depth(key),
            pages = pages,
        )
    }
}
