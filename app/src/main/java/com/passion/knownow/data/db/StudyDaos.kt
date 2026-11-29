package com.passion.knownow.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE documentId = :id")
    suspend fun get(id: Long): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE documentId = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM bookmarks WHERE documentId IN (:ids)")
    suspend fun deleteByDocumentIds(ids: List<Long>)

    /** Removes the bookmarks of a whole topic without binding one parameter per page. */
    @Query("DELETE FROM bookmarks WHERE documentId IN (SELECT id FROM documents WHERE publicationId = :publicationId)")
    suspend fun deleteByPublication(publicationId: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE documentId = :id)")
    fun isBookmarked(id: Long): Flow<Boolean>
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE isOrphaned = 0 ORDER BY updatedAt DESC")
    fun observeActive(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE isOrphaned = 1 ORDER BY updatedAt DESC")
    fun observeOrphaned(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE documentId = :documentId ORDER BY updatedAt DESC")
    fun observeForDocument(documentId: Long): Flow<List<NoteEntity>>

    // The caller escapes `%`, `_` and `\` in the query so typed wildcards stay literal.
    @Query(
        """
        SELECT * FROM notes
        WHERE title LIKE '%' || :q || '%' ESCAPE '\'
           OR content LIKE '%' || :q || '%' ESCAPE '\'
           OR tags LIKE '%' || :q || '%' ESCAPE '\'
           OR documentTitleSnapshot LIKE '%' || :q || '%' ESCAPE '\'
        ORDER BY updatedAt DESC
        """
    )
    fun search(q: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getById(id: Long): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: NoteEntity): Long

    @Delete
    suspend fun delete(item: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE notes SET isOrphaned = 1 WHERE documentId = :documentId")
    suspend fun markOrphaned(documentId: Long)

    /** One statement for a whole topic instead of one update per page. */
    @Query(
        """
        UPDATE notes SET isOrphaned = 1
        WHERE documentId IN (SELECT id FROM documents WHERE publicationId = :publicationId)
        """
    )
    suspend fun markOrphanedByPublication(publicationId: Long)

    /** Same, for a specific set of pages. The ids are passed in batches. */
    @Query("UPDATE notes SET isOrphaned = 1 WHERE documentId IN (:documentIds)")
    suspend fun markOrphanedByDocumentIds(documentIds: List<Long>)

    @Query("UPDATE notes SET isOrphaned = 0, documentId = :newDocumentId WHERE id = :noteId")
    suspend fun reattach(noteId: Long, newDocumentId: Long)

    /** One statement so attachment and its snapshots can never disagree. */
    @Query(
        """
        UPDATE notes
        SET documentId = :documentId,
            documentTitleSnapshot = :documentTitle,
            publicationTitleSnapshot = :publicationTitle,
            isOrphaned = 0,
            updatedAt = :updatedAt
        WHERE id = :noteId
        """
    )
    suspend fun reattachWithSnapshots(
        noteId: Long,
        documentId: Long,
        documentTitle: String,
        publicationTitle: String,
        updatedAt: Long,
    )
}

@Dao
interface ReadingProgressDao {
    @Query("SELECT * FROM reading_progress WHERE documentId = :id")
    suspend fun get(id: Long): ReadingProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ReadingProgressEntity)

    @Query("DELETE FROM reading_progress WHERE documentId IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    /** Removes the reading positions of a whole topic without binding one parameter per page. */
    @Query("DELETE FROM reading_progress WHERE documentId IN (SELECT id FROM documents WHERE publicationId = :publicationId)")
    suspend fun deleteByPublication(publicationId: Long)

    @Query("DELETE FROM reading_progress")
    suspend fun clear()
}