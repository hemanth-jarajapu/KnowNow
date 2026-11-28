package com.passion.knownow.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.db.RecentDocRow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class LibraryUiState(
    val recent: List<RecentDocRow> = emptyList(),
    val documentCount: Int = 0,
    val topicCount: Int = 0,
    val noteCount: Int = 0,
    val bookmarkCount: Int = 0,
    val highlightCount: Int = 0,
)

class LibraryViewModel : ViewModel() {
    private val dao = ServiceLocator.database.libraryDao()

    private data class Counts(
        val docs: Int,
        val topics: Int,
        val bookmarks: Int,
        val notes: Int,
        val highlights: Int,
    )

    private val counts = combine(
        dao.observeOfflineDocCount(),
        dao.observePublicationCount(),
        dao.observeBookmarkIds(),
        dao.observeNoteCount(),
        ServiceLocator.database.highlightDao().observeCount(),
    ) { docs, topics, bookmarks, notes, highlights ->
        Counts(docs, topics, bookmarks.size, notes, highlights)
    }

    val state: StateFlow<LibraryUiState> = combine(
        dao.observeRecent(),
        counts,
    ) { recentRows, totals ->
        LibraryUiState(
            recent = recentRows,
            documentCount = totals.docs,
            topicCount = totals.topics,
            noteCount = totals.notes,
            bookmarkCount = totals.bookmarks,
            highlightCount = totals.highlights,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())
}
