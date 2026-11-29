package com.passion.knownow.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.passion.knownow.core.parsing.DocNormalizer
import com.passion.knownow.core.parsing.DocSection
import com.passion.knownow.core.parsing.FrontmatterParser
import com.passion.knownow.core.parsing.MarkdownToc
import com.passion.knownow.core.rendering.HtmlTableParser
import com.passion.knownow.core.rendering.MarkdownAstParser
import com.passion.knownow.core.rendering.MarkdownBlock
import com.passion.knownow.core.rendering.MarkdownTextExtractor
import com.passion.knownow.core.rendering.Segment
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.db.DocumentEntity
import com.passion.knownow.data.db.NoteEntity
import com.passion.knownow.data.repository.DocLinkResolver
import com.passion.knownow.data.repository.DocLinkTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ReaderUiState(
    val document: DocumentEntity? = null,
    val sections: List<DocSection> = emptyList(),
    /** Parsed once off the main thread, in the same order as [sections]. */
    val blocks: List<List<MarkdownBlock>> = emptyList(),
    val slug: String? = null,
    val publicationTitle: String? = null,
    val releaseName: String = "",
    val publicationDocuments: List<DocumentEntity> = emptyList(),
    val previousId: Long? = null,
    val nextId: Long? = null,
    val missing: Boolean = false,
    val loading: Boolean = true,
)

class ReaderViewModel : ViewModel() {
    private val _state = MutableStateFlow(ReaderUiState())
    val state: StateFlow<ReaderUiState> = _state.asStateFlow()
    private var loadJob: Job? = null
    private val study = ServiceLocator.studyRepository
    private val resolver = DocLinkResolver(ServiceLocator.database)

    fun observeBookmarked(documentId: Long): Flow<Boolean> = study.isBookmarked(documentId)

    fun observeNotes(documentId: Long): Flow<List<NoteEntity>> = study.observeNotes(documentId)

    fun observeHighlights(documentId: Long): Flow<List<com.passion.knownow.data.db.HighlightEntity>> =
        study.observeHighlights(documentId)

    suspend fun savedProgress(documentId: Long): Float = study.progress(documentId)

    suspend fun resolveLink(uri: String): DocLinkTarget =
        resolver.resolve(uri, state.value.slug, state.value.document?.relativePath)

    fun setBookmarked(documentId: Long, bookmarked: Boolean) {
        // Written on the application scope: the reader can be closed while the write is still
        // queued, and a bookmark the user just set must not be lost.
        ServiceLocator.appScope.launch { runCatching { study.setBookmarked(documentId, bookmarked) } }
    }

    fun saveProgress(documentId: Long, percent: Float) {
        // The final position is written when the reader leaves the screen, which is exactly
        // when the ViewModel scope is about to be cancelled. The application scope outlives it.
        ServiceLocator.appScope.launch { runCatching { study.saveProgress(documentId, percent) } }
    }

    fun saveNote(
        existing: NoteEntity?,
        document: DocumentEntity,
        publicationTitle: String,
        releaseName: String,
        title: String,
        content: String,
        tags: String,
        onSaved: () -> Unit = {},
        onFailed: () -> Unit = {},
    ) {
        ServiceLocator.appScope.launch {
            val ok = runCatching {
                study.upsertNote(
                    NoteEntity(
                        id = existing?.id ?: 0L,
                        documentId = document.id,
                        title = title,
                        publicationId = document.publicationId,
                        releaseName = existing?.releaseName?.takeIf { it.isNotBlank() }
                            ?: releaseName,
                        documentTitleSnapshot = document.title,
                        publicationTitleSnapshot = publicationTitle,
                        canonicalUrl = document.canonicalUrl,
                        content = content,
                        tags = tags,
                        createdAt = existing?.createdAt ?: 0L,
                    )
                )
            }.isSuccess
            // The draft is only cleared once the note is really stored.
            withContext(Dispatchers.Main) {
                if (ok) onSaved() else onFailed()
            }
        }
    }

    private val _pendingUndoNote = MutableStateFlow<NoteEntity?>(null)
    val pendingUndoNote: StateFlow<NoteEntity?> = _pendingUndoNote.asStateFlow()

    fun deleteNote(note: NoteEntity) {
        ServiceLocator.appScope.launch {
            if (runCatching { study.deleteNote(note.id) }.isSuccess) {
                _pendingUndoNote.value = note
            }
        }
    }

    fun undoNoteDelete() {
        val note = _pendingUndoNote.value ?: return
        _pendingUndoNote.value = null
        ServiceLocator.appScope.launch { runCatching { study.restoreNote(note) } }
    }

    fun consumeNoteUndo() {
        _pendingUndoNote.value = null
    }

    fun saveHighlight(documentId: Long, text: String, sectionIndex: Int?) {
        ServiceLocator.appScope.launch {
            runCatching { study.saveHighlight(documentId, text, sectionIndex) }
        }
    }

    private val _pendingUndoHighlight =
        MutableStateFlow<com.passion.knownow.data.db.HighlightEntity?>(null)
    val pendingUndoHighlight: StateFlow<com.passion.knownow.data.db.HighlightEntity?> =
        _pendingUndoHighlight.asStateFlow()

    fun deleteHighlight(highlight: com.passion.knownow.data.db.HighlightEntity) {
        ServiceLocator.appScope.launch {
            if (runCatching { study.deleteHighlight(highlight.id) }.isSuccess) {
                _pendingUndoHighlight.value = highlight
            }
        }
    }

    fun undoHighlightDelete() {
        val highlight = _pendingUndoHighlight.value ?: return
        _pendingUndoHighlight.value = null
        ServiceLocator.appScope.launch { runCatching { study.restoreHighlight(highlight) } }
    }

    fun consumeHighlightUndo() {
        _pendingUndoHighlight.value = null
    }

    /** TTS text is produced only when the reader asks for it, not on every page open. */
    suspend fun speechText(): String = withContext(Dispatchers.Default) {
        MarkdownTextExtractor.extract(
            state.value.sections.joinToString("\n\n") { it.markdown }
        )
    }

    fun load(id: Long) {
        // Tapping a cross-link while a long page is still parsing must not let the old page
        // win the race and replace the new document on screen.
        loadJob?.cancel()
        _state.value = ReaderUiState(loading = true)
        loadJob = viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { buildState(id) }
            if (isActive) _state.value = loaded
        }
    }

    private suspend fun buildState(id: Long): ReaderUiState {
        val db = ServiceLocator.database
        val stored = runCatching { db.documentDao().getById(id) }.getOrNull()
            ?: return ReaderUiState(missing = true, loading = false)
        // Rows written by older builds may still carry HTML entities or markdown escapes.
        val doc = stored.copy(
            title = com.passion.knownow.core.parsing.HtmlEntities.plain(stored.title),
            description = stored.description?.let(com.passion.knownow.core.parsing.HtmlEntities::plain),
        )
        val publication = runCatching { db.publicationDao().getById(doc.publicationId) }.getOrNull()
        val slug = publication?.slug
        val siblings = runCatching {
            db.documentDao().getAllForPublication(doc.publicationId)
        }.getOrDefault(emptyList())
        val siblingIndex = siblings.indexOfFirst { it.id == doc.id }
        val previousId = if (siblingIndex > 0) siblings[siblingIndex - 1].id else null
        val nextId = if (siblingIndex >= 0 && siblingIndex < siblings.lastIndex) {
            siblings[siblingIndex + 1].id
        } else {
            null
        }

        val raw = doc.localPath?.let { path ->
            runCatching { File(path).readText() }.getOrDefault("")
        } ?: ""

        if (raw.isBlank()) {
            return ReaderUiState(
                document = doc,
                slug = slug,
                publicationTitle = publication?.title,
                releaseName = publication?.releaseName.orEmpty(),
                publicationDocuments = siblings,
                previousId = previousId,
                nextId = nextId,
                missing = true,
                loading = false,
            )
        }

        // Parsing is the expensive part of opening a page: keep it off the main thread so a
        // long document can never freeze the UI or trip an ANR.
        val body = runCatching {
            val withoutFrontmatter = FrontmatterParser.parse(raw).second
            DocNormalizer.normalize(
                withoutFrontmatter,
                doc.title,
                slug = slug,
                currentPath = doc.relativePath,
            )
        }.getOrDefault("")

        val sections = runCatching { MarkdownToc.sections(body) }.getOrDefault(emptyList())
        // Build the render trees here, on IO, rather than inside LazyColumn composition. A long
        // page must not parse on the main thread while the user is scrolling into a new section.
        val blocks = sections.map { section ->
            runCatching {
                HtmlTableParser.splitSegments(section.markdown).flatMap { segment ->
                    when (segment) {
                        is Segment.Text -> MarkdownAstParser.parseBlocks(segment.content)
                        is Segment.Table -> listOf(MarkdownBlock.Table(segment.model))
                    }
                }
            }.getOrDefault(emptyList())
        }
        return ReaderUiState(
            document = doc,
            sections = sections,
            blocks = blocks,
            slug = slug,
            publicationTitle = publication?.title,
            releaseName = publication?.releaseName.orEmpty(),
            publicationDocuments = siblings,
            previousId = previousId,
            nextId = nextId,
            loading = false,
        )
    }
}
