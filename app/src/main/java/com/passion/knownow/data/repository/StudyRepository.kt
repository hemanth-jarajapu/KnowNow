package com.passion.knownow.data.repository

import com.passion.knownow.data.db.BookmarkEntity
import com.passion.knownow.data.db.BookmarkRow
import com.passion.knownow.data.db.HighlightEntity
import com.passion.knownow.data.db.HighlightRow
import com.passion.knownow.data.db.KnowNowDatabase
import com.passion.knownow.data.db.NoteEntity
import com.passion.knownow.data.db.ReadingProgressEntity
import kotlinx.coroutines.flow.Flow

/**
 * Single owner of the user's study data: bookmarks, notes, highlights and reading progress.
 *
 * Keeping these writes out of composables means a tap is not cancelled when the screen leaves
 * composition, and the rules about what survives a deleted topic live in one place.
 */
class StudyRepository(private val db: KnowNowDatabase) {

    fun isBookmarked(documentId: Long): Flow<Boolean> = db.bookmarkDao().isBookmarked(documentId)

    fun observeNotes(documentId: Long): Flow<List<NoteEntity>> =
        db.noteDao().observeForDocument(documentId)

    fun observeHighlights(documentId: Long): Flow<List<HighlightEntity>> =
        db.highlightDao().observeForDocument(documentId)

    fun observeAllNotes(query: String): Flow<List<NoteEntity>> =
        if (query.isBlank()) db.noteDao().observeAll() else db.noteDao().search(query)

    fun observeBookmarkRows(): Flow<List<BookmarkRow>> = db.libraryDao().observeBookmarkRows()

    fun observeAllHighlights(): Flow<List<HighlightRow>> = db.highlightDao().observeAllWithDocument()

    suspend fun setBookmarked(documentId: Long, bookmarked: Boolean) {
        if (bookmarked) {
            db.bookmarkDao().upsert(BookmarkEntity(documentId))
        } else {
            db.bookmarkDao().delete(documentId)
        }
    }

    suspend fun deleteBookmark(documentId: Long) = db.bookmarkDao().delete(documentId)

    suspend fun upsertNote(note: NoteEntity): Long = db.noteDao().upsert(note)

    suspend fun getNote(id: Long): NoteEntity? = db.noteDao().getById(id)

    suspend fun deleteNote(id: Long) = db.noteDao().deleteById(id)

    suspend fun reattachNote(noteId: Long, documentId: Long, documentTitle: String, publicationTitle: String) {
        val note = db.noteDao().getById(noteId) ?: return
        db.noteDao().upsert(
            note.copy(
                documentId = documentId,
                documentTitleSnapshot = documentTitle,
                publicationTitleSnapshot = publicationTitle,
                isOrphaned = false,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun saveHighlight(
        documentId: Long,
        text: String,
        sectionIndex: Int?,
        note: String? = null,
        color: Int = DEFAULT_HIGHLIGHT_COLOR,
    ): Long = db.highlightDao().upsert(
        HighlightEntity(
            documentId = documentId,
            text = text,
            sectionIndex = sectionIndex,
            note = note,
            color = color,
        )
    )

    suspend fun updateHighlight(highlight: HighlightEntity) = db.highlightDao().upsert(highlight)

    suspend fun deleteHighlight(id: Long) = db.highlightDao().deleteById(id)

    fun observeProgress(documentId: Long): Flow<Float?> =
        db.libraryDao().observeProgress(documentId)

    suspend fun progress(documentId: Long): Float =
        db.readingProgressDao().get(documentId)?.progressPercent ?: 0f

    suspend fun saveProgress(documentId: Long, percent: Float) {
        db.readingProgressDao().upsert(
            ReadingProgressEntity(
                documentId = documentId,
                progressPercent = percent.coerceIn(0f, 1f),
            )
        )
    }

    suspend fun clearReadingHistory() = db.readingProgressDao().clear()

    companion object {
        const val DEFAULT_HIGHLIGHT_COLOR = 0xFFFFEB3B.toInt()
    }
}
