package com.passion.knownow.ui.screens

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import com.passion.knownow.ui.components.FieldKeyboard
import com.passion.knownow.ui.components.rememberFieldKeyboardActions
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.passion.knownow.core.parsing.DocNormalizer
import com.passion.knownow.core.parsing.DocSection
import com.passion.knownow.core.rendering.MarkdownTextExtractor
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.db.NoteEntity
import com.passion.knownow.data.repository.DocLinkTarget
import com.passion.knownow.ui.components.MarkdownContent
import com.passion.knownow.ui.components.ReaderRailBreakpoint
import com.passion.knownow.ui.components.readerTextMaxWidth
import com.passion.knownow.ui.theme.ReaderPalette
import com.passion.knownow.ui.theme.ReaderTheme
import com.passion.knownow.ui.theme.ReaderThemeMode
import com.passion.knownow.ui.theme.ThemeMode
import com.passion.knownow.ui.theme.readerPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    documentId: Long,
    onBackClick: () -> Unit,
    onHomeClick: () -> Unit = {},
    onOpenDocument: (Long) -> Unit = {},
    onOpenTopic: (Long) -> Unit = {},
) {
    val vm: ReaderViewModel = viewModel()
    val settings: SettingsViewModel = viewModel()
    LaunchedEffect(documentId) { vm.load(documentId) }

    val state by vm.state.collectAsStateWithLifecycle()
    val doc = state.document
    val sections = state.sections
    val globalReaderTheme by settings.readerTheme.collectAsStateWithLifecycle()
    val docOverride by settings.readerThemeOverrideFlow(documentId).collectAsStateWithLifecycle(initialValue = null)
    val readerTheme = docOverride ?: globalReaderTheme
    val fontScale by settings.fontScale.collectAsStateWithLifecycle()
    val appThemeMode by settings.themeMode.collectAsStateWithLifecycle()

    // Keyed by the document: opening a different page inside the same composition has to
    // start at the top instead of inheriting the previous page's scroll position.
    val listState = remember(documentId) { LazyListState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val view = LocalView.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topInset = statusBarTop
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val palette = readerPalette(readerTheme, false)
    val appDark = when (appThemeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    // Keep the status bar visible and transparent, but flip its icon brightness to match the
    // reader palette. A reader can be Night while the app around it is Light.
    val window = (view.context as? android.app.Activity)?.window
    val barsController = window?.let { WindowInsetsControllerCompat(it, view) }
    SideEffect {
        barsController?.isAppearanceLightStatusBars = !palette.isDark
        barsController?.isAppearanceLightNavigationBars = !palette.isDark
    }
    DisposableEffect(view, palette.isDark) {
        barsController?.show(WindowInsetsCompat.Type.statusBars())
        onDispose {
            barsController?.isAppearanceLightStatusBars = !appDark
            barsController?.isAppearanceLightNavigationBars = !appDark
        }
    }

    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var speaking by remember { mutableStateOf(false) }
    val remainingUtterances = remember { java.util.concurrent.atomic.AtomicInteger(0) }
    DisposableEffect(context) {
        val engine = runCatching {
            TextToSpeech(context) { status ->
                if (status != TextToSpeech.SUCCESS) speaking = false
            }
        }.getOrNull()
        runCatching {
            engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    if (remainingUtterances.decrementAndGet() <= 0) {
                        scope.launch { speaking = false }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    remainingUtterances.set(0)
                    scope.launch { speaking = false }
                }
            })
        }
        tts = engine
        onDispose {
            runCatching {
                remainingUtterances.set(0)
                engine?.stop()
                engine?.shutdown()
            }
        }
    }

    var bookmarked by remember(documentId) { mutableStateOf(false) }
    val onlineUrl = doc?.canonicalUrl
        ?: doc?.let { d -> state.slug?.let { DocNormalizer.webUrl(it, d.relativePath) } }

    fun toggleTts() {
        val engine = tts ?: return
        if (speaking) {
            remainingUtterances.set(0)
            runCatching { engine.stop() }
            speaking = false
        } else {
            scope.launch {
                val chunks = runCatching {
                    MarkdownTextExtractor.chunks(vm.speechText())
                }.getOrDefault(emptyList())
                if (chunks.isEmpty()) return@launch
                // Each run gets its own utterance ids: a late callback from a previous batch
                // must not decrement the counter of the run that is happening now.
                val runId = System.nanoTime()
                var queued = 0
                chunks.forEachIndexed { index, chunk ->
                    val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                    val spoken = runCatching {
                        engine.speak(chunk, mode, Bundle(), "knownow-$documentId-$runId-$index")
                    }.isSuccess
                    if (spoken) queued++
                }
                if (queued == 0) return@launch
                remainingUtterances.set(queued)
                speaking = true
            }
        }
    }
    LaunchedEffect(documentId) {
        vm.observeBookmarked(documentId).collect { bookmarked = it }
    }

    var hideChrome by remember { mutableStateOf(false) }

    // A deleted note can be brought back without hunting for it again.
    val undoSnackbar = remember { SnackbarHostState() }
    val pendingUndoNote by vm.pendingUndoNote.collectAsStateWithLifecycle()
    LaunchedEffect(pendingUndoNote) {
        val note = pendingUndoNote ?: return@LaunchedEffect
        val result = undoSnackbar.showSnackbar("Note deleted", "Undo")
        if (result == SnackbarResult.ActionPerformed) vm.undoNoteDelete() else vm.consumeNoteUndo()
    }
    val pendingUndoHighlight by vm.pendingUndoHighlight.collectAsStateWithLifecycle()
    LaunchedEffect(pendingUndoHighlight) {
        val highlight = pendingUndoHighlight ?: return@LaunchedEffect
        val result = undoSnackbar.showSnackbar("Highlight deleted", "Undo")
        if (result == SnackbarResult.ActionPerformed) {
            vm.undoHighlightDelete()
        } else {
            vm.consumeHighlightUndo()
        }
    }
    val loadingState = rememberUpdatedState(state.loading)

    var restored by remember(documentId) { mutableStateOf(false) }
    // Progress tracking only starts once the restore scroll has landed. Otherwise the reader
    // would immediately persist item 0 and wipe the very position it just restored.
    var trackProgress by remember(documentId) { mutableStateOf(false) }
    var lastKnownProgress by remember(documentId) { mutableFloatStateOf(0f) }

    // Section length decides how much of the document each section counts for. The stored
    // percentage and the scrollbar both use these weights, so they can never disagree.
    val weights = remember(sections) { SectionWeights.of(sections) }

    fun currentProgress(): Float = computeReaderProgress(listState, weights)

    // Scroll-derived state is read only by the small UI pieces that display it. Reading it in
    // this composable would recompose the whole reader - theme, markdown, LazyColumn - on every
    // frame of a fling. See ReaderProgressRail / BackToTopFab below.
    LaunchedEffect(documentId, sections) {
        if (!restored && sections.isNotEmpty()) {
            val saved = runCatching { vm.savedProgress(documentId) }.getOrDefault(0f)
            lastKnownProgress = saved
            if (saved > 0.0001f) {
                // The stored fraction is weighted by section length, so the position is found by
                // walking the same weights instead of multiplying by the number of sections.
                val (target, within) = weights.locate(saved)
                // Schedule the jump for the next layout. This is what survives a cold open:
                // scrollToItem can complete before the LazyColumn has measured anything.
                listState.requestScrollToItem(target + 1)
                var item = listState.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.index == target + 1 }
                var guard = 0
                while ((item == null || item.size <= 0) && guard < 60) {
                    withFrameNanos { }
                    item = listState.layoutInfo.visibleItemsInfo
                        .firstOrNull { it.index == target + 1 }
                    guard++
                }
                // Scroll with an offset in one call: a separate scroll afterwards would be
                // overwritten by the pending request and lose the position inside the section.
                val offset = if (item == null || item.size <= 0) {
                    0
                } else {
                    (item.size * within).toInt()
                }
                runCatching { listState.scrollToItem(target + 1, offset) }
            }
            // Start tracking as soon as the restore jump is complete. The old 600 ms grace
            // period lost the position if the reader was left immediately after opening.
            restored = true
            trackProgress = true
        }
    }

    // Progress writes are debounced and guarded: a busy download transaction must never be
    // able to take the reader down with it.
    LaunchedEffect(documentId, trackProgress, sections.size) {
        if (!trackProgress || sections.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }.collectLatest {
            // Only the position the reader settled on is persisted; a fast fling cancels
            // the previous write instead of queueing one Room transaction per item.
            lastKnownProgress = currentProgress()
            delay(250)
            vm.saveProgress(documentId, lastKnownProgress)
        }
    }
    // Leaving the reader immediately (back, predictive back, or navigating to a link) should
    // still keep the position the user was looking at, not the last debounced sample.
    DisposableEffect(documentId, restored) {
        onDispose {
            // A reader that was already at the top must not write 0 over a newer position
            // saved by the next reader opened immediately afterwards.
            if (restored && lastKnownProgress > 0.001f) {
                vm.saveProgress(documentId, lastKnownProgress)
            }
        }
    }

    var showToc by remember { mutableStateOf(false) }
    // Wide screens get a standing contents rail; phones keep the existing sheet.
    var showContentsRail by rememberSaveable { mutableStateOf(true) }
    var tocTopicMode by rememberSaveable { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var readerMenu by remember { mutableStateOf(false) }
    var showType by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    var showHighlights by remember { mutableStateOf(false) }
    var overrideEnabled by remember(docOverride) { mutableStateOf(docOverride != null) }

    // A jump requested from the contents or search sheet. The sheet leaves the composition in
    // the same frame as the tap, so the scroll is requested rather than performed: the list
    // applies it on its next layout pass and the jump cannot be thrown away.
    var pendingJump by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(pendingJump) {
        val target = pendingJump ?: return@LaunchedEffect
        pendingJump = null
        listState.requestScrollToItem(target)
        // requestScrollToItem only applies on the next remeasure. A far-forward section may
        // need several frames before it has a measured size; waiting one frame is not enough.
        var item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
        var guard = 0
        while ((item == null || item.size <= 0) && guard < 60) {
            withFrameNanos { }
            item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
            guard++
        }
        runCatching { listState.scrollToItem(target) }
    }

    val notes by remember(documentId) {
        vm.observeNotes(documentId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val highlights by remember(documentId) {
        vm.observeHighlights(documentId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val noteState = remember(documentId) { NoteSheetState() }
    val selectionState = remember { SelectionState() }
    var selectedText by remember { mutableStateOf("") }
    LaunchedEffect(selectionState) {
        snapshotFlow {
            selectionState.selectedTexts.joinToString("\n") { it.text }.trim()
        }.collect { selectedText = it }
    }

    var topicOffer by remember { mutableStateOf<DocLinkTarget.NeedsTopic?>(null) }
    var unavailable by remember { mutableStateOf<DocLinkTarget.Unavailable?>(null) }
    val uriHandler = remember(onOpenDocument) {
        object : UriHandler {
            override fun openUri(uri: String) {
                scope.launch {
                    when (val target = vm.resolveLink(uri)) {
                        is DocLinkTarget.Local -> onOpenDocument(target.documentId)
                        is DocLinkTarget.NeedsTopic -> topicOffer = target
                        is DocLinkTarget.Unavailable -> unavailable = target
                        is DocLinkTarget.Anchor -> {
                            val wanted = target.fragment.toAnchorSlug()
                            val index = sections.indexOfFirst { section ->
                                section.title?.toAnchorSlug() == wanted
                            }
                            if (index >= 0) {
                                listState.requestScrollToItem(index + 1)
                            }
                        }
                        is DocLinkTarget.External -> openExternally(context, target.url)
                    }
                }
            }
        }
    }

    ReaderTheme(mode = readerTheme, fontScale = fontScale) {
        val typography = MaterialTheme.typography
        androidx.compose.runtime.CompositionLocalProvider(LocalUriHandler provides uriHandler) {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .pointerInput(Unit) {
                        // A tap on the loading spinner must not hide the bars before the
                        // content has even arrived.
                        detectTapGestures { if (!loadingState.value) hideChrome = !hideChrome }
                    },
            ) {
                val wideReader = maxWidth >= ReaderRailBreakpoint
                val readingWidth = readerTextMaxWidth(maxWidth)
                // The rail occupies a 260dp slot (the 16dp start inset lives inside it).
                // Used to keep the floating action bar centred under the reading pane.
                val railInset = if (wideReader && showContentsRail && !hideChrome) 260.dp else 0.dp
                // The scroll container spans the whole pane so a swipe in the side margins
                // also scrolls. Equal padding keeps the text at the readable measure.
                val paneWidth = maxWidth - railInset
                val horizontalPadding = 22.dp + (
                    (paneWidth - readingWidth).value / 2f
                ).coerceAtLeast(0f).dp
                // A link to a topic that isn't on the device: offer the download instead of
                // silently throwing the reader into a browser.
                topicOffer?.let { offer ->
                    AlertDialog(
                        onDismissRequest = { topicOffer = null },
                        title = { Text("“${offer.publication.title}” isn't downloaded") },
                        text = {
                            Text(
                                "This page is part of that topic. Download it once and this link, " +
                                    "and every other link into that topic, will open here offline."
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    val publication = offer.publication
                                    topicOffer = null
                                    scope.launch {
                                        runCatching {
                                            ServiceLocator.downloadRepository.enqueue(listOf(publication))
                                        }
                                    }
                                },
                            ) { Text("Download") }
                        },
                        dismissButton = {
                            Row {
                                TextButton(onClick = {
                                    topicOffer = null
                                    openExternally(context, offer.webUrl)
                                }) { Text("Open online") }
                                TextButton(onClick = { topicOffer = null }) { Text("Cancel") }
                            }
                        },
                    )
                }
                unavailable?.let { missing ->
                    AlertDialog(
                        onDismissRequest = { unavailable = null },
                        title = { Text("Not in the offline copy") },
                        text = {
                            Text(
                                "This page isn't part of the downloaded copy of " +
                                    "“${missing.topicTitle}”. Refreshing the topic may add it."
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                unavailable = null
                                openExternally(context, missing.webUrl)
                            }) { Text("Open online") }
                        },
                        dismissButton = {
                            TextButton(onClick = { unavailable = null }) { Text("Close") }
                        },
                    )
                }

                when {
                    state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accent)
                    }
                    state.missing || sections.isEmpty() -> Box(
                        Modifier.fillMaxSize().padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "This page isn't saved on the device",
                                style = typography.titleMedium,
                                color = palette.text,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Refresh the topic from Discover to download it again.",
                                style = typography.bodyMedium,
                                color = palette.muted,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = onBackClick) { Text("Go back") }
                                doc?.let { missingDoc ->
                                    TextButton(onClick = { onOpenTopic(missingDoc.publicationId) }) {
                                        Text("Open topic")
                                    }
                                }
                            }
                        }
                    }
                    else -> Row(Modifier.fillMaxSize()) {
                    if (wideReader && showContentsRail && !hideChrome) {
                        ReaderContentsRail(
                            sections = sections,
                            listState = listState,
                            palette = palette,
                            topPadding = topInset + 72.dp,
                            bottomPadding = navBarBottom + 96.dp,
                            onJump = { index -> pendingJump = index + 1 },
                            onOpenAllPages = {
                                tocTopicMode = true
                                showToc = true
                            },
                        )
                    }
                    SelectionContainer(
                        state = selectionState,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = horizontalPadding,
                            end = horizontalPadding,
                            top = topInset + 72.dp,
                            bottom = navBarBottom + 96.dp,
                        ),
                    ) {
                        item {
                            Column {
                                Text(
                                    doc?.topicType?.replace('-', ' ')?.uppercase() ?: "SERVICENOW DOCS",
                                    style = typography.labelSmall,
                                    color = palette.accent,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    doc?.title.orEmpty(),
                                    style = typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = typography.headlineLarge.lineHeight,
                                    color = palette.text,
                                )
                                val meta = buildString {
                                    doc?.readingTimeMinutes?.let { append("$it min read") }
                                    doc?.lastUpdated?.let {
                                        if (isNotEmpty()) append(" · ")
                                        append("updated $it")
                                    }
                                }
                                if (meta.isNotEmpty()) {
                                    Text(meta, style = typography.bodySmall, color = palette.muted)
                                }
                                // The first markdown block is usually a section heading; give it
                                // the same air above it that it would get mid-page.
                                Spacer(Modifier.height(28.dp))
                            }
                        }

                        itemsIndexed(
                            sections,
                            key = { index, section -> "$index:${section.title.orEmpty()}" },
                            contentType = { _, _ -> "section" },
                        ) { index, _ ->
                            // Parsed on IO by the ViewModel; composition only reads the tree.
                            val blocks = state.blocks.getOrNull(index).orEmpty()
                            Column(Modifier.fillMaxWidth()) {
                                if (index > 0) Spacer(Modifier.height(28.dp))
                                MarkdownContent(blocks = blocks, highlights = highlights)
                            }
                        }
                    }
                    }
                    }
                }

                // Solid behind the status bar plus a short fade. The previous single gradient
                // left prose legible and the clock illegible at the same time.
                Column(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(topInset)
                            .background(palette.background)
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(palette.background, palette.background.copy(alpha = 0f))
                                )
                            )
                    )
                }

                // Completion scrollbar -------------------------------------------
                AnimatedVisibility(
                    visible = !state.loading && sections.isNotEmpty(),
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    ReaderProgressRail(
                        listState = listState,
                        weights = weights,
                        accent = palette.accent,
                        muted = palette.muted,
                        topPadding = topInset + if (hideChrome) 12.dp else 72.dp,
                        // The reading bar floats over the right edge, so the track has to stop
                        // above it or two thirds of it is invisible.
                        bottomPadding = navBarBottom + if (hideChrome) 20.dp else 92.dp,
                    )
                }

                // Floating chrome ------------------------------------------------
                AnimatedVisibility(
                    visible = !hideChrome && !state.loading,
                    enter = fadeIn() + slideInVertically { -it },
                    exit = fadeOut() + slideOutVertically { -it },
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    Surface(
                        modifier = Modifier.pointerInput(Unit) { detectTapGestures { } },
                        color = palette.background,
                        contentColor = palette.text,
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(
                                    WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                                )
                                .padding(start = 6.dp, end = 6.dp, top = topInset + 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onBackClick) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                            Text(
                                doc?.title.orEmpty(),
                                style = typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onHomeClick) {
                                Icon(Icons.Filled.Home, contentDescription = "Home")
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = !hideChrome && !state.loading,
                    enter = fadeIn() + slideInVertically { it },
                    exit = fadeOut() + slideOutVertically { it },
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    Surface(
                        modifier = Modifier.pointerInput(Unit) { detectTapGestures { } },
                        color = palette.background,
                        contentColor = palette.text,
                        shadowElevation = 8.dp,
                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    ) {
                        Box(
                            Modifier.fillMaxWidth().padding(start = railInset),
                            contentAlignment = Alignment.Center,
                        ) {
                        Row(
                            Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxWidth()
                                .windowInsetsPadding(
                                    WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                                )
                                .navigationBarsPadding()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ReaderAction(
                                Icons.AutoMirrored.Filled.NavigateBefore,
                                "Prev",
                                enabled = state.previousId != null,
                            ) { state.previousId?.let(onOpenDocument) }
                            ReaderAction(
                                Icons.AutoMirrored.Filled.NavigateNext,
                                "Next",
                                enabled = state.nextId != null,
                            ) { state.nextId?.let(onOpenDocument) }
                            ReaderAction(Icons.AutoMirrored.Filled.List, "Contents") {
                                if (wideReader) {
                                    showContentsRail = !showContentsRail
                                } else {
                                    tocTopicMode = false
                                    showToc = true
                                }
                            }
                            ReaderAction(Icons.Filled.FormatSize, "Theme") { showType = true }
                            Box {
                                ReaderAction(Icons.Filled.MoreVert, "More") { readerMenu = true }
                                DropdownMenu(
                                    expanded = readerMenu,
                                    onDismissRequest = { readerMenu = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(if (bookmarked) "Remove bookmark" else "Bookmark") },
                                        leadingIcon = {
                                            Icon(
                                                if (bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            readerMenu = false
                                            vm.setBookmarked(documentId, !bookmarked)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Search this page") },
                                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                        onClick = {
                                            readerMenu = false
                                            showSearch = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (speaking) "Stop reading" else "Read aloud") },
                                        leadingIcon = {
                                            Icon(
                                                if (speaking) Icons.Filled.PauseCircle
                                                else Icons.AutoMirrored.Filled.VolumeUp,
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            readerMenu = false
                                            toggleTts()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (notes.isEmpty()) "Notes" else "Notes (${notes.size})"
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = null)
                                        },
                                        onClick = {
                                            readerMenu = false
                                            showNotes = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (highlights.isEmpty()) {
                                                    "Highlights"
                                                } else {
                                                    "Highlights (${highlights.size})"
                                                }
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Highlight, contentDescription = null)
                                        },
                                        onClick = {
                                            readerMenu = false
                                            showHighlights = true
                                        },
                                    )
                                    onlineUrl?.let { url ->
                                        DropdownMenuItem(
                                            text = { Text("Open online") },
                                            leadingIcon = {
                                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                                            },
                                            onClick = {
                                                readerMenu = false
                                                openExternally(context, url)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    }
                }

                // Selection actions. The system copy toolbar still appears; these add the two
                // things a reader actually wants to do with a passage: keep it or write on it.
                AnimatedVisibility(
                    visible = selectedText.isNotBlank() && !state.loading,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            start = 16.dp + railInset,
                            end = 16.dp,
                            // The toolbar rests on top of the reading bar, so it has to move up
                            // with it instead of floating over the page.
                            bottom = navBarBottom + if (hideChrome) 18.dp else 92.dp,
                        ),
                ) {
                    Surface(
                        modifier = Modifier.pointerInput(Unit) { detectTapGestures { } },
                        shape = RoundedCornerShape(22.dp),
                        color = palette.surface,
                        contentColor = palette.text,
                        shadowElevation = 12.dp,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = {
                                val passage = selectedText.trim()
                                if (passage.isNotEmpty()) {
                                    val section = (listState.firstVisibleItemIndex - 1).coerceAtLeast(0)
                                    vm.saveHighlight(documentId, passage, section)
                                    android.widget.Toast.makeText(
                                        context,
                                        "Highlight saved",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                                selectionState.clear()
                                selectedText = ""
                            }) {
                                Icon(
                                    Icons.Filled.Highlight,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Highlight")
                            }
                            TextButton(onClick = {
                                noteState.reset()
                                noteState.text = selectedText
                                showNotes = true
                                selectionState.clear()
                                selectedText = ""
                            }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.NoteAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Note")
                            }
                            TextButton(onClick = {
                                selectionState.clear()
                                selectedText = ""
                            }) { Text("Done") }
                        }
                    }
                }

                SnackbarHost(
                    hostState = undoSnackbar,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            start = railInset,
                            bottom = navBarBottom + if (hideChrome) 18.dp else 100.dp,
                        ),
                )

                BackToTopFab(
                    listState = listState,
                    enabled = selectedText.isBlank() && !state.loading,
                    containerColor = palette.surface,
                    contentColor = palette.text,
                    bottomPadding = if (hideChrome) navBarBottom + 18.dp else navBarBottom + 92.dp,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
        }
    }

    // ---------------------------------------------------------------- sheets

    if (showToc) {
        var tocQuery by remember { mutableStateOf("") }
        var topicMode by remember { mutableStateOf(tocTopicMode) }
        val tocItems = remember(sections, tocQuery) {
            sections.mapIndexedNotNull { index, section ->
                val title = section.title ?: return@mapIndexedNotNull null
                if (tocQuery.isBlank() || title.contains(tocQuery, ignoreCase = true)) {
                    Triple(index, section, title)
                } else {
                    null
                }
            }
        }
        val topicItems = remember(state.publicationDocuments, tocQuery) {
            state.publicationDocuments.filter {
                tocQuery.isBlank() || it.title.contains(tocQuery, ignoreCase = true)
            }
        }
        ReaderTheme(mode = readerTheme, fontScale = fontScale) {
        ModalBottomSheet(
            onDismissRequest = { showToc = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
                Text("Contents", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !topicMode,
                        onClick = { topicMode = false },
                        label = { Text("This page") },
                    )
                    FilterChip(
                        selected = topicMode,
                        onClick = { topicMode = true },
                        label = { Text("Topic (${state.publicationDocuments.size})") },
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = tocQuery,
                    onValueChange = { tocQuery = it },
                    keyboardOptions = FieldKeyboard.Search,
                    keyboardActions = rememberFieldKeyboardActions(),
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(if (topicMode) "Find a page" else "Find a section") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                )
                Spacer(Modifier.height(8.dp))
                if (topicMode) {
                    if (topicItems.isEmpty()) {
                        Text(
                            "No page title matches “$tocQuery”.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    } else {
                        LazyColumn(Modifier.heightIn(max = 460.dp)) {
                            items(topicItems, key = { it.id }) { item ->
                                Surface(
                                    onClick = {
                                        showToc = false
                                        if (item.id != documentId) onOpenDocument(item.id)
                                    },
                                    color = if (item.id == documentId) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                    } else {
                                        Color.Transparent
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (item.id == documentId) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                                    )
                                }
                            }
                        }
                    }
                } else if (tocItems.isEmpty()) {
                    Text(
                        "No section title matches “$tocQuery”.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                } else {
                    // Read scroll state here, not in ReaderScreen: the TOC is a sheet and only it
                    // needs the active section highlight.
                    val currentSectionIndex by remember(listState) {
                        derivedStateOf { (listState.firstVisibleItemIndex - 1).coerceAtLeast(0) }
                    }
                    LazyColumn(Modifier.heightIn(max = 460.dp)) {
                        items(tocItems, key = { it.first }) { (index, section, title) ->
                            Surface(
                                onClick = {
                                    showToc = false
                                    pendingJump = index + 1
                                },
                                color = if (index == currentSectionIndex) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                } else {
                                    Color.Transparent
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    title,
                                    style = if (section.level <= 2) MaterialTheme.typography.bodyLarge
                                    else MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (section.level <= 2) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (section.level <= 2) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(
                                        start = ((section.level - 1).coerceAtLeast(0) * 12).dp + 8.dp,
                                        top = 10.dp,
                                        bottom = 10.dp,
                                        end = 8.dp,
                                    ),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        }
    }

    if (showSearch) {
        var searchQuery by remember { mutableStateOf("") }
        val matches = remember(sections, searchQuery) {
            if (searchQuery.isBlank()) {
                emptyList()
            } else {
                sections.withIndex().filter { (_, section) ->
                    section.markdown.contains(searchQuery, ignoreCase = true)
                }
            }
        }
        ReaderTheme(mode = readerTheme, fontScale = fontScale) {
            ModalBottomSheet(
                onDismissRequest = { showSearch = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
                    Text("Search this page", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        keyboardOptions = FieldKeyboard.Search,
                        keyboardActions = rememberFieldKeyboardActions(),
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Word or phrase") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    )
                    Spacer(Modifier.height(8.dp))
                    when {
                        searchQuery.isBlank() -> Text(
                            "Search the text of this page, including tables and code.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                        matches.isEmpty() -> Text(
                            "Nothing on this page matches “$searchQuery”.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                        else -> LazyColumn(Modifier.heightIn(max = 460.dp)) {
                            items(matches, key = { it.index }) { (index, section) ->
                                Surface(
                                    onClick = {
                                        showSearch = false
                                        pendingJump = index + 1
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                ) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text(
                                            section.title ?: "Untitled section",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            section.markdown.matchSnippet(searchQuery),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }

    if (showType) {
        ReaderTheme(mode = readerTheme, fontScale = fontScale) {
        ModalBottomSheet(
            onDismissRequest = { showType = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
                Text("Reading style", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReaderThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = readerTheme == mode,
                            onClick = {
                                if (overrideEnabled) settings.setReaderThemeOverride(documentId, mode)
                                else settings.setReaderTheme(mode)
                            },
                            label = {
                                Text(
                                    when (mode) {
                                        ReaderThemeMode.PAPER -> "Paper"
                                        ReaderThemeMode.SEPIA -> "Sepia"
                                        ReaderThemeMode.NIGHT -> "Night"
                                    }
                                )
                            },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Remember for this document", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (overrideEnabled) "This page keeps its own palette."
                            else "Follows your global reading theme.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = overrideEnabled,
                        onCheckedChange = { enabled ->
                            overrideEnabled = enabled
                            settings.setReaderThemeOverride(
                                documentId,
                                if (enabled) readerTheme else null,
                            )
                        },
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    "Text size  ·  ${(fontScale * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                )
                val sliderState = remember { SliderState(fontScale, 0, 0.85f..1.35f) }
                LaunchedEffect(fontScale) {
                    if (sliderState.value != fontScale) sliderState.value = fontScale
                }
                Slider(
                    state = sliderState,
                    onValueChange = { settings.setFontScale(it) },
                )
                Spacer(Modifier.height(16.dp))
            }
        }
        }
    }

    if (showNotes) {
        ReaderTheme(mode = readerTheme, fontScale = fontScale) {
        ModalBottomSheet(
            onDismissRequest = { showNotes = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            NoteSheet(
                notes = notes,
                state = noteState,
                documentTitle = doc?.title.orEmpty(),
                publicationTitle = state.publicationTitle.orEmpty(),
                onSave = { title, content, tags ->
                    doc?.let { document ->
                        val existing = notes.firstOrNull { it.id == noteState.editingId }
                        vm.saveNote(
                            existing = existing,
                            document = document,
                            publicationTitle = state.publicationTitle.orEmpty(),
                            releaseName = state.releaseName,
                            title = title,
                            content = content,
                            tags = tags,
                            onSaved = { noteState.reset() },
                            onFailed = {
                                android.widget.Toast.makeText(
                                    context,
                                    "Couldn't save the note. Try again.",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            },
                        )
                    }
                },
                onEdit = { note ->
                    noteState.editingId = note.id
                    noteState.title = note.title
                    noteState.text = note.content
                    noteState.tags = note.tags
                },
                onDelete = { note -> vm.deleteNote(note) },
            )
        }
        }
    }

    if (showHighlights) {
        ReaderTheme(mode = readerTheme, fontScale = fontScale) {
        ModalBottomSheet(
            onDismissRequest = { showHighlights = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Highlights",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { showHighlights = false }) { Text("Done") }
                }
                Text(
                    "Select text while reading and tap Highlight to save a passage.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                if (highlights.isEmpty()) {
                    Text(
                        "No highlights on this page yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp),
                    )
                } else {
                    LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(highlights, key = { it.id }) { item ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Box(
                                    Modifier
                                        .size(width = 4.dp, height = 20.dp)
                                        .clip(CircleShape)
                                        .background(palette.accent),
                                )
                                Spacer(Modifier.size(10.dp))
                                Text(
                                    item.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = {
                                    vm.deleteHighlight(item)
                                }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove highlight")
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        }
    }
}

private data class ReaderSectionEntry(
    val index: Int,
    val level: Int,
    val title: String,
)

/**
 * The tablet/landscape replacement for the Contents sheet: a standing outline that keeps the
 * current section visible while the document scrolls. It deliberately shows only headings;
 * the sheet remains the place for search and jumping between pages in the topic.
 */
@Composable
private fun ReaderContentsRail(
    sections: List<DocSection>,
    listState: LazyListState,
    palette: ReaderPalette,
    topPadding: Dp,
    bottomPadding: Dp,
    onJump: (Int) -> Unit,
    onOpenAllPages: () -> Unit,
) {
    val entries = remember(sections) {
        sections.mapIndexedNotNull { index, section ->
            section.title?.let { ReaderSectionEntry(index, section.level, it) }
        }
    }
    val currentSectionIndex by remember(listState) {
        derivedStateOf { (listState.firstVisibleItemIndex - 1).coerceAtLeast(0) }
    }
    Surface(
        modifier = Modifier
            .width(260.dp)
            .fillMaxHeight()
            .padding(start = 16.dp, top = topPadding, bottom = bottomPadding)
            // Taps in the rail must not bubble up and toggle the reader chrome.
            .pointerInput(Unit) { detectTapGestures { } },
        shape = RoundedCornerShape(20.dp),
        color = palette.surface.copy(alpha = 0.55f),
        contentColor = palette.text,
        border = BorderStroke(1.dp, palette.muted.copy(alpha = 0.12f)),
    ) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(
                    "ON THIS PAGE",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accent,
                )
                Text(
                    if (entries.isEmpty()) "No headings" else "${entries.size} sections",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = palette.muted.copy(alpha = 0.15f))
            if (entries.isEmpty()) {
                Text(
                    "This page has no section headings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    items(entries, key = { it.index }) { entry ->
                        val selected = entry.index == currentSectionIndex
                        Surface(
                            onClick = { onJump(entry.index) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                palette.accent.copy(alpha = 0.14f)
                            } else {
                                Color.Transparent
                            },
                            contentColor = if (selected) palette.accent else palette.text,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                entry.title,
                                style = if (entry.level <= 2) {
                                    MaterialTheme.typography.bodyMedium
                                } else {
                                    MaterialTheme.typography.bodySmall
                                },
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(
                                    start = ((entry.level - 1).coerceAtLeast(0) * 10 + 10).dp,
                                    end = 10.dp,
                                    top = 8.dp,
                                    bottom = 8.dp,
                                ),
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = palette.muted.copy(alpha = 0.15f))
            TextButton(
                onClick = onOpenAllPages,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            ) {
                Text("All topic pages", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Small holder so the note sheet keeps its draft while the list refreshes. */
class NoteSheetState {
    var editingId by mutableStateOf<Long?>(null)
    var title by mutableStateOf("")
    var text by mutableStateOf("")
    var tags by mutableStateOf("")

    fun reset() {
        editingId = null
        title = ""
        text = ""
        tags = ""
    }
}

@Composable
private fun NoteSheet(
    notes: List<NoteEntity>,
    state: NoteSheetState,
    documentTitle: String,
    publicationTitle: String,
    onSave: (String, String, String) -> Unit,
    onEdit: (NoteEntity) -> Unit,
    onDelete: (NoteEntity) -> Unit,
) {
    Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
        Text(
            if (state.editingId == null) "Notes" else "Edit note",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        if (documentTitle.isNotBlank()) {
            Text(
                listOf(documentTitle, publicationTitle).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = state.title,
            onValueChange = { state.title = it },
            keyboardOptions = FieldKeyboard.Title,
            keyboardActions = rememberFieldKeyboardActions(),
            label = { Text("Title") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
        )
        OutlinedTextField(
            value = state.text,
            onValueChange = { state.text = it },
            keyboardOptions = FieldKeyboard.Prose,
            label = { Text("Your note") },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            minLines = 3,
            shape = RoundedCornerShape(16.dp),
        )
        OutlinedTextField(
            value = state.tags,
            onValueChange = { state.tags = it },
            keyboardOptions = FieldKeyboard.Tags,
            keyboardActions = rememberFieldKeyboardActions(),
            label = { Text("Tags (comma separated)") },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                enabled = state.text.isNotBlank(),
                onClick = { onSave(state.title.trim(), state.text.trim(), state.tags.trim()) },
            ) {
                Text(if (state.editingId == null) "Save note" else "Update note")
            }
            if (state.editingId != null) {
                TextButton(onClick = { state.reset() }) { Text("Cancel edit") }
            }
        }
        if (notes.isNotEmpty()) {
            Text(
                if (notes.size == 1) "1 note on this page" else "${notes.size} notes on this page",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                items(notes, key = { it.id }) { note ->
                    Surface(
                        onClick = { onEdit(note) },
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                if (note.title.isNotBlank()) {
                                    Text(
                                        note.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Text(note.content, style = MaterialTheme.typography.bodyMedium)
                                if (note.tags.isNotBlank()) {
                                    Text(
                                        note.tags.split(',').joinToString("  ") { "#${it.trim()}" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            IconButton(onClick = { onDelete(note) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete note")
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ReaderAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        IconButton(onClick = onClick, enabled = enabled) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
        }
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/**
 * GitHub-flavoured heading anchors: lowercase, drop punctuation, join words with hyphens.
 * ServiceNow's generated pages use the same convention, so an in-page `#field-reference` link
 * can be matched to its heading without a separate anchor table.
 */
private fun String.toAnchorSlug(): String = lowercase()
    .trim()
    .replace(Regex("""[^a-z0-9\s-]"""), "")
    .replace(Regex("""\s+"""), "-")
    .trim('-')

/** A short, single-line window around the first match for the in-page search sheet. */
private fun String.matchSnippet(query: String, radius: Int = 100): String {
    val link = Regex("""\[([^\]]+)]\([^)]*\)""")
    val index = indexOf(query, ignoreCase = true)
    if (index < 0) {
        return replace(link, "$1").replace(Regex("\\s+"), " ").trim().take(radius * 2)
    }
    val start = (index - radius).coerceAtLeast(0)
    val end = (index + query.length + radius).coerceAtMost(length)
    val body = substring(start, end)
        .replace(link, "$1")
        .replace(Regex("(?m)^\\s{0,3}#{1,6}\\s+"), "")
        .replace(Regex("(?m)^\\s*[-*+]\\s+"), "• ")
        .replace(Regex("[`*_~]+"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
    return buildString {
        if (start > 0) append("… ")
        append(body)
        if (end < length) append(" …")
    }
}

private fun openExternally(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, url.toUri())
        )
    }
}

/**
 * How far through the document the reader is, as a fraction from 0 to 1.
 *
 * The scrollbar and the stored percentage both come from here, so the number on the home
 * screen always matches the bar in the reader. A document that cannot scroll any further is
 * at 100%, not at "the last section minus one".
 */
private fun computeReaderProgress(listState: LazyListState, weights: SectionWeights): Float {
    if (weights.size == 0) return 0f
    val info = listState.layoutInfo
    // Nothing has been measured yet: an unlaid-out list cannot scroll, and reporting that as
    // "finished" would flash a full progress bar the moment the page opens.
    if (info.totalItemsCount == 0) return 0f
    val last = info.visibleItemsInfo.lastOrNull()
    val atEnd = last != null &&
        last.index == info.totalItemsCount - 1 &&
        last.offset + last.size <= info.viewportEndOffset + 2
    if (!listState.canScrollForward || atEnd) return 1f
    val index = listState.firstVisibleItemIndex
    // Still on the header item.
    if (index <= 0) return 0f
    val item = info.visibleItemsInfo.firstOrNull { it.index == index }
    val within = if (item == null || item.size <= 0) {
        0f
    } else {
        (listState.firstVisibleItemScrollOffset.toFloat() / item.size).coerceIn(0f, 1f)
    }
    return weights.fraction(index - 1, within)
}

/**
 * The completion rail is the only consumer of the scroll fraction. Keeping the derived state
 * and its animation here stops a fling from recomposing the whole reader (theme, markdown and
 * every visible LazyColumn item).
 */
@Composable
private fun ReaderProgressRail(
    listState: LazyListState,
    weights: SectionWeights,
    accent: Color,
    muted: Color,
    topPadding: Dp,
    bottomPadding: Dp,
) {
    val progress by remember(listState, weights) {
        derivedStateOf { computeReaderProgress(listState, weights) }
    }
    val animated by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 120, easing = LinearEasing),
        label = "reader-scroll",
    )
    Canvas(
        Modifier
            .fillMaxHeight()
            .padding(top = topPadding, bottom = bottomPadding, end = 5.dp)
            .width(4.dp),
    ) {
        val radius = CornerRadius(size.width / 2f, size.width / 2f)
        drawRoundRect(
            color = muted.copy(alpha = 0.16f),
            size = Size(size.width, size.height),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = accent.copy(alpha = 0.85f),
            size = Size(size.width, size.height * animated),
            cornerRadius = radius,
        )
    }
}

/** Same idea as [ReaderProgressRail], but for the "back to top" visibility threshold. */
@Composable
private fun BackToTopFab(
    listState: LazyListState,
    enabled: Boolean,
    containerColor: Color,
    contentColor: Color,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val show by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 3 }
    }
    val scope = rememberCoroutineScope()
    AnimatedVisibility(
        visible = show && enabled,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.padding(end = 18.dp, bottom = bottomPadding),
    ) {
        SmallFloatingActionButton(
            onClick = { scope.launch { runCatching { listState.animateScrollToItem(0) } } },
            containerColor = containerColor,
            contentColor = contentColor,
        ) {
            Icon(Icons.Filled.ArrowUpward, contentDescription = "Back to top")
        }
    }
}
