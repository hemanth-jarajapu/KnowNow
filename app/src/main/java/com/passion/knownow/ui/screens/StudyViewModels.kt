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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class NotesViewModel : ViewModel() {
    private val study = ServiceLocator.studyRepository
    private val query = MutableStateFlow("")

    val notes: StateFlow<List<NoteEntity>> = query
        .flatMapLatest { study.observeAllNotes(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchQuery: StateFlow<String> = query

    val offlineDocs: StateFlow<List<OfflineDocRow>> =
        ServiceLocator.database.libraryDao().observeOfflineDocs()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setQuery(value: String) {
        query.value = value
    }

    fun save(note: NoteEntity) {
        viewModelScope.launch { runCatching { study.upsertNote(note) } }
    }

    fun delete(noteId: Long) {
        viewModelScope.launch { runCatching { study.deleteNote(noteId) } }
    }

    fun reattach(noteId: Long, documentId: Long, documentTitle: String, publicationTitle: String) {
        viewModelScope.launch {
            runCatching { study.reattachNote(noteId, documentId, documentTitle, publicationTitle) }
        }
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

    val rows: StateFlow<List<HighlightRow>> = study.observeAllHighlights()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun delete(id: Long) {
        viewModelScope.launch { runCatching { study.deleteHighlight(id) } }
    }

    fun update(highlight: HighlightEntity) {
        viewModelScope.launch { runCatching { study.updateHighlight(highlight) } }
    }
}
