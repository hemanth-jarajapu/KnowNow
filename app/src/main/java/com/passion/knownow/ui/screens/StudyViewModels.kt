package com.passion.knownow.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.db.BookmarkRow
import com.passion.knownow.data.db.HighlightEntity
import com.passion.knownow.data.db.HighlightRow
import com.passion.knownow.data.db.NoteEntity
import com.passion.knownow.data.db.OfflineDocRow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class NotesViewModel : ViewModel() {
    private val study = ServiceLocator.studyRepository
    private val query = MutableStateFlow("")
    private val _error = MutableStateFlow<String?>(null)
    private val _pendingUndo = MutableStateFlow<NoteEntity?>(null)

    val error: StateFlow<String?> = _error.asStateFlow()
    val pendingUndo: StateFlow<NoteEntity?> = _pendingUndo.asStateFlow()

    // Typing is not a database query per keystroke; the text field stays instant because it is
    // driven by `searchQuery`, while the result list follows shortly after.
    val notes: StateFlow<List<NoteEntity>> = query
        .debounce(150L)
        .flatMapLatest { study.observeAllNotes(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchQuery: StateFlow<String> = query

    val offlineDocs: StateFlow<List<OfflineDocRow>> =
        ServiceLocator.database.libraryDao().observeOfflineDocs()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun write(failureMessage: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }
                .onSuccess { _error.value = null }
                .onFailure { _error.value = failureMessage }
        }
    }

    fun setQuery(value: String) {
        query.value = value
    }

    fun clearError() {
        _error.value = null
    }

    fun save(note: NoteEntity) = write("Couldn't save the note. Try again.") {
        study.upsertNote(note)
    }

    fun delete(note: NoteEntity) = write("Couldn't delete the note. Try again.") {
        study.deleteNote(note.id)
        _pendingUndo.value = note
    }

    fun undoDelete() {
        val note = _pendingUndo.value ?: return
        _pendingUndo.value = null
        write("Couldn't restore the note. Try again.") { study.restoreNote(note) }
    }

    fun consumeUndo() {
        _pendingUndo.value = null
    }

    fun reattach(noteId: Long, documentId: Long, documentTitle: String, publicationTitle: String) =
        write("Couldn't reattach the note. Try again.") {
            study.reattachNote(noteId, documentId, documentTitle, publicationTitle)
        }
}

class BookmarksViewModel : ViewModel() {
    private val study = ServiceLocator.studyRepository

    val rows: StateFlow<List<BookmarkRow>> = study.observeBookmarkRows()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun delete(documentId: Long) {
        viewModelScope.launch { runCatching { study.deleteBookmark(documentId) } }
    }
}

class HighlightsViewModel : ViewModel() {
    private val study = ServiceLocator.studyRepository
    private val _error = MutableStateFlow<String?>(null)
    private val _pendingUndo = MutableStateFlow<HighlightEntity?>(null)

    val error: StateFlow<String?> = _error.asStateFlow()
    val pendingUndo: StateFlow<HighlightEntity?> = _pendingUndo.asStateFlow()

    val rows: StateFlow<List<HighlightRow>> = study.observeAllHighlights()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun write(failureMessage: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }
                .onSuccess { _error.value = null }
                .onFailure { _error.value = failureMessage }
        }
    }

    fun clearError() {
        _error.value = null
    }

    fun delete(row: HighlightRow) {
        val highlight = HighlightEntity(
            id = row.id,
            documentId = row.documentId,
            text = row.text,
            note = row.note,
            color = row.color,
            createdAt = row.createdAt,
            sectionIndex = row.sectionIndex,
        )
        write("Couldn't delete the highlight. Try again.") {
            study.deleteHighlight(row.id)
            _pendingUndo.value = highlight
        }
    }

    fun undoDelete() {
        val highlight = _pendingUndo.value ?: return
        _pendingUndo.value = null
        write("Couldn't restore the highlight. Try again.") { study.restoreHighlight(highlight) }
    }

    fun consumeUndo() {
        _pendingUndo.value = null
    }

    fun update(highlight: HighlightEntity) = write("Couldn't save the highlight. Try again.") {
        study.updateHighlight(highlight)
    }
}
