package com.passion.knownow.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.passion.knownow.ui.components.FieldKeyboard
import com.passion.knownow.ui.components.rememberFieldKeyboardActions
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.passion.knownow.core.parsing.PreviewEntry
import com.passion.knownow.core.parsing.TopicPreview
import com.passion.knownow.data.db.DocumentEntity
import com.passion.knownow.data.db.DownloadState
import com.passion.knownow.data.db.PublicationEntity
import com.passion.knownow.data.db.PublicationStatus
import com.passion.knownow.data.db.ReleaseEntity
import com.passion.knownow.ui.components.BottomDock
import com.passion.knownow.ui.components.BottomDockActiveFilter
import com.passion.knownow.ui.components.BottomDockSelector
import com.passion.knownow.ui.components.ContentMaxWidth
import com.passion.knownow.ui.components.TopicCard
import com.passion.knownow.ui.components.formatBytes

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    padding: PaddingValues = PaddingValues(),
    onOpenDocument: (Long) -> Unit,
    onOpenTopic: (Long) -> Unit,
    onOpenDownloads: () -> Unit,
) {
    val vm: DiscoverViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    var showDownloadAll by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
        Box(
            Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
        Column(
            Modifier
                .fillMaxHeight()
                .widthIn(max = ContentMaxWidth)
                .fillMaxWidth(),
        ) {
        DiscoverHeader()

        when {
            state.syncing && state.publications.isEmpty() -> DiscoverSkeleton(Modifier.weight(1f))
            state.publications.isEmpty() && state.loading -> DiscoverSkeleton(Modifier.weight(1f))
            else -> {
                PullToRefreshBox(
                    isRefreshing = state.syncing,
                    onRefresh = vm::refreshEverything,
                    modifier = Modifier.weight(1f),
                ) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 420.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.error?.let { error ->
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        error,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = vm::syncReleases) { Text("Retry") }
                                }
                            }
                        }
                    }
                    // The error and the empty state say different things, so only one of them
                    // is shown: a failed load is not an empty catalogue.
                    if (state.error == null && state.visiblePublications.isEmpty() && !state.loading) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                if (state.query.isBlank()) {
                                    "No topics in this release yet."
                                } else {
                                    "No topics match “${state.query}”"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        }
                    }
                    gridItems(state.visiblePublications, key = { it.id }) { pub ->
                        val selected = pub.id in state.selection
                        val ready = pub.status == PublicationStatus.READY
                        // A completed task is history, not live progress; showing it here made
                        // an offline topic read "1,257 docs" while the library had 1,254 pages.
                        val activeTask = state.tasks[pub.id]
                            ?.takeIf { it.state != DownloadState.COMPLETED }
                        Column {
                            TopicCard(
                                publication = pub,
                                task = activeTask,
                                summary = state.hints[pub.id]?.summary,
                                pageCount = state.hints[pub.id]?.pageCount?.takeIf { it > 0 },
                                onClick = {
                                    when {
                                        state.selectionMode -> vm.toggleSelection(pub.id)
                                        ready -> onOpenTopic(pub.id)
                                        else -> vm.openDetail(pub)
                                    }
                                },
                                onLongClick = { vm.startSelection(pub.id) },
                                onDownload = { vm.download(pub) },
                                highlighted = selected,
                                trailing = {
                                    if (state.selectionMode) {
                                        SelectionMark(selected)
                                    } else {
                                        TopicActions(
                                            pub = pub,
                                            ready = ready,
                                            taskState = activeTask?.state,
                                            onDownload = { vm.download(pub) },
                                            onRefresh = { vm.refresh(pub) },
                                            onPause = { vm.pause(pub) },
                                            onResume = { vm.resume(pub) },
                                            onCancel = { vm.cancel(pub) },
                                        )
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

        if (state.selectionMode) {
            SelectionBar(
                count = state.selection.size,
                total = state.visiblePublications.size,
                onClose = vm::clearSelection,
                onDownload = vm::downloadSelected,
                onToggleAll = vm::toggleSelectAll,
            )
        } else {
            DiscoverBottomBar(
                releases = state.releases,
                selectedRelease = state.selectedRelease,
                query = state.query,
                onQueryChange = vm::setQuery,
                onSelectRelease = vm::selectRelease,
                onOpenDownloads = onOpenDownloads,
                onSelectTopics = vm::enableSelection,
                onDownloadAll = { showDownloadAll = true },
                onRefresh = vm::syncReleases,
            )
        }
    }

    if (showDownloadAll) {
        val pending = state.publications.filter { it.status != PublicationStatus.READY }
        val knownPages = pending.sumOf { state.hints[it.id]?.pageCount ?: 0 }
        AlertDialog(
            onDismissRequest = { showDownloadAll = false },
            title = { Text("Download the entire release?") },
            text = {
                Text(
                    buildString {
                        append("This queues ${pending.size} topics")
                        if (knownPages > 0) append(" ($knownPages pages known so far)")
                        append(". Large releases can take a long time and a lot of storage. ")
                        append("You can pause or cancel the queue at any time.")
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDownloadAll = false
                    vm.downloadAllInRelease()
                }) { Text("Download all") }
            },
            dismissButton = {
                TextButton(onClick = { showDownloadAll = false }) { Text("Cancel") }
            },
        )
    }

    state.detailPublication?.let { pub ->
        TopicDetailSheet(
            publication = pub,
            documents = state.detailDocuments,
            taskState = state.tasks[pub.id]?.state?.takeIf { it != DownloadState.COMPLETED },
            ready = pub.status == PublicationStatus.READY,
            preview = state.preview,
            previewLoading = state.previewLoading,
            previewError = state.previewError,
            onDismiss = vm::closeDetail,
            onDownload = { vm.download(pub) },
            onRefresh = { vm.refresh(pub) },
            onRetryPreview = vm::retryPreview,
            onOpenTopic = {
                vm.closeDetail()
                onOpenTopic(pub.id)
            },
            onOpenDocument = onOpenDocument,
        )
    }
}

@Composable
private fun DiscoverHeader() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
    ) {
        Text(
            "Discover",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            "ServiceNow docs, offline-first",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Bottom action dock: release picker, filter and the less-used actions all sit within thumb
 * reach instead of in a top toolbar. The filter field expands from the dock so it can be
 * summoned and dismissed without reaching for the top of the screen.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun DiscoverBottomBar(
    releases: List<ReleaseEntity>,
    selectedRelease: String?,
    query: String,
    onQueryChange: (String) -> Unit,
    onSelectRelease: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    onSelectTopics: () -> Unit,
    onDownloadAll: () -> Unit,
    onRefresh: () -> Unit,
) {
    var releaseMenu by remember { mutableStateOf(false) }
    var actionsMenu by remember { mutableStateOf(false) }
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
                placeholder = { Text("Filter topics") },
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
                        value = selected?.displayName ?: "Choose release",
                        contentDescription = "Choose release",
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                    )
                    ExposedDropdownMenu(
                        expanded = releaseMenu,
                        onDismissRequest = { releaseMenu = false },
                    ) {
                        releases.forEach { release ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (release.isLatest) {
                                            "${release.displayName} · latest"
                                        } else {
                                            release.displayName
                                        }
                                    )
                                },
                                onClick = {
                                    releaseMenu = false
                                    onSelectRelease(release.name)
                                },
                            )
                        }
                    }
                }

                FilledTonalIconButton(onClick = { filterOpen = !filterOpen }) {
                    Icon(
                        if (filterOpen) Icons.Filled.Close else Icons.Filled.Search,
                        contentDescription = if (filterOpen) "Hide filter" else "Filter topics",
                        tint = if (query.isNotBlank() && !filterOpen) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                Box {
                    FilledTonalIconButton(onClick = { actionsMenu = true }) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = "More actions",
                        )
                    }
                    DropdownMenu(
                        expanded = actionsMenu,
                        onDismissRequest = { actionsMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Select topics") },
                            onClick = { actionsMenu = false; onSelectTopics() },
                        )
                        DropdownMenuItem(
                            text = { Text("Download entire release") },
                            onClick = { actionsMenu = false; onDownloadAll() },
                        )
                        DropdownMenuItem(
                            text = { Text("Downloads") },
                            onClick = { actionsMenu = false; onOpenDownloads() },
                        )
                        DropdownMenuItem(
                            text = { Text("Refresh releases") },
                            onClick = { actionsMenu = false; onRefresh() },
                        )
                    }
                }
            }
        }
    }

@Composable
private fun SelectionBar(
    count: Int,
    total: Int,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    onToggleAll: () -> Unit,
) {
    val allSelected = total > 0 && count == total
    Surface(
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "Cancel selection")
            }
            Text(
                "$count selected",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onToggleAll,
                // A text button defaults to the primary colour, which is the colour of the
                // bar behind it: the label was there but invisible.
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(if (allSelected) "Clear" else "Select all")
            }
            Button(onClick = onDownload, enabled = count > 0) {
                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Download")
            }
        }
    }
}

@Composable
private fun SelectionMark(selected: Boolean) {
    Box(
        Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .semantics { contentDescription = if (selected) "Selected" else "Not selected" },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun TopicActions(
    pub: PublicationEntity,
    ready: Boolean,
    taskState: String?,
    onDownload: () -> Unit,
    onRefresh: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        when (taskState) {
            DownloadState.RUNNING, DownloadState.QUEUED -> {
                IconButton(onClick = onPause) { Icon(Icons.Filled.Pause, contentDescription = "Pause") }
                IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, contentDescription = "Cancel") }
            }
            DownloadState.PAUSED -> {
                IconButton(onClick = onResume) { Icon(Icons.Filled.PlayArrow, contentDescription = "Resume") }
                IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, contentDescription = "Cancel") }
            }
            DownloadState.FAILED -> {
                IconButton(onClick = onResume) { Icon(Icons.Filled.Refresh, contentDescription = "Retry") }
                IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, contentDescription = "Remove") }
            }
            DownloadState.COMPLETED -> {
                Icon(
                    Icons.Filled.DownloadDone,
                    contentDescription = "Saved offline",
                    tint = MaterialTheme.colorScheme.tertiary,
                )
            }
            else -> {
                if (ready) {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            Icons.Filled.DownloadDone,
                            contentDescription = "Saved offline — tap to refresh",
                            tint = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                } else {
                    IconButton(onClick = onDownload) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = "Download ${pub.title}")
                    }
                }
            }
        }
    }
}

/**
 * The "what am I downloading?" sheet.
 *
 * A publication cannot be described by its title alone ("Solutions", "Core Business Suite"),
 * so before anything is downloaded this shows the topic's own landing-page summary and its
 * table of contents, searchable, straight from the publication's `index.md`. Once the topic
 * is on the device the same sheet lists the local pages instead.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun TopicDetailSheet(
    publication: PublicationEntity,
    documents: List<DocumentEntity>,
    taskState: String?,
    ready: Boolean,
    preview: TopicPreview?,
    previewLoading: Boolean,
    previewError: String?,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onRefresh: () -> Unit,
    onRetryPreview: () -> Unit,
    onOpenTopic: () -> Unit,
    onOpenDocument: (Long) -> Unit,
) {
    var query by remember(publication.id) { mutableStateOf("") }
    var limit by remember(publication.id) { mutableIntStateOf(PREVIEW_CHUNK) }

    val entries = preview?.entries.orEmpty()
    val filtered = remember(entries, query) {
        if (query.isBlank()) {
            entries
        } else {
            entries.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.description.contains(query, ignoreCase = true) ||
                    it.ancestors.any { parent -> parent.contains(query, ignoreCase = true) }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Text(
                publication.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                buildString {
                    append(publication.releaseName)
                    val pages = if (ready) publication.docCount else preview?.pageCount ?: 0
                    if (pages > 0) {
                        append(" · ${com.passion.knownow.ui.components.formatCount(pages)} ")
                        append(if (pages == 1) "page" else "pages")
                    }
                    if (publication.totalBytes > 0) append(" · ${formatBytes(publication.totalBytes)}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            when {
                taskState == DownloadState.RUNNING -> {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text("Downloading…", style = MaterialTheme.typography.labelSmall)
                }
                taskState == DownloadState.QUEUED -> {
                    // Static label: an indeterminate bar would animate forever while it waits.
                    Spacer(Modifier.height(12.dp))
                    Text("Queued", style = MaterialTheme.typography.labelSmall)
                }
                taskState == DownloadState.PAUSED -> {
                    Spacer(Modifier.height(12.dp))
                    Text("Paused", style = MaterialTheme.typography.labelMedium)
                }
                taskState == DownloadState.FAILED -> {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Download failed — retry from the queue",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                ready -> {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Available offline",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ready && taskState != DownloadState.RUNNING && taskState != DownloadState.QUEUED) {
                    Button(onClick = onOpenTopic) {
                        Icon(Icons.Filled.DownloadDone, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open topic")
                    }
                    OutlinedButton(onClick = onRefresh) { Text("Refresh") }
                } else if (taskState == null || taskState == DownloadState.CANCELLED || taskState == DownloadState.FAILED) {
                    Button(onClick = onDownload) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (preview != null && preview.pageCount > 0) {
                                val count = com.passion.knownow.ui.components.formatCount(preview.pageCount)
                                "Download $count ${if (preview.pageCount == 1) "page" else "pages"}"
                            } else {
                                "Download topic"
                            }
                        )
                    }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 14.dp))

            when {
                ready && documents.isEmpty() -> SheetNote("Loading this topic…")
                ready -> {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(documents, key = { it.id }) { doc ->
                            Surface(
                                onClick = { onOpenDocument(doc.id) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Article,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        doc.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                previewLoading -> Row(
                    Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Reading the topic contents…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                preview == null -> Column {
                    SheetNote(
                        previewError
                            ?: "Previews need a connection the first time. Download the topic to read it offline."
                    )
                    TextButton(onClick = onRetryPreview) { Text("Try again") }
                }
                else -> {
                    preview.summary?.let { summary ->
                        Text(
                            summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(12.dp))
                    }

                    OutlinedTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            limit = PREVIEW_CHUNK
                        },
                        keyboardOptions = FieldKeyboard.Search,
                        keyboardActions = rememberFieldKeyboardActions(),
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            val count = com.passion.knownow.ui.components.formatCount(entries.size)
                            Text("Search ${if (entries.size == 1) "this page" else "these $count pages"}")
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (query.isBlank()) "What's inside" else "${filtered.size} matching pages",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    if (filtered.isEmpty()) {
                        SheetNote("No page title mentions “$query”.")
                    } else {
                        LazyColumn(Modifier.weight(1f)) {
                            items(filtered.take(limit)) { entry -> ContentRow(entry) }
                            if (filtered.size > limit) {
                                item {
                                    TextButton(
                                        onClick = { limit += PREVIEW_CHUNK },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("Show more (${filtered.size - limit} left)")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

@Composable
private fun ContentRow(entry: PreviewEntry) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        if (entry.ancestors.isNotEmpty()) {
            Text(
                entry.ancestors.take(2).reversed().joinToString(" › "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            entry.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (entry.description.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                entry.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val PREVIEW_CHUNK = 25

@Composable
private fun DiscoverSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        repeat(4) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonLine(0.72f, 20.dp)
                SkeletonLine(0.35f, 12.dp)
                SkeletonLine(0.95f, 12.dp)
                SkeletonLine(0.85f, 12.dp)
            }
        }
    }
}

@Composable
private fun SkeletonLine(widthFraction: Float, height: Dp) {
    Box(
        Modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                RoundedCornerShape(6.dp),
            )
    )
}
