package com.passion.knownow.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class HighlightRow(
    val id: Long,
    val documentId: Long,
    val text: String,
    val note: String?,
    val createdAt: Long,
    val documentTitle: String?,
    val topicTitle: String?,
    val color: Int,
    val sectionIndex: Int?,
)

@Dao
interface HighlightDao {
    @Query("SELECT * FROM highlights WHERE documentId = :documentId ORDER BY createdAt DESC")
    fun observeForDocument(documentId: Long): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<HighlightEntity>>

    @Query(
        """
        SELECT h.id AS id, h.documentId AS documentId, h.text AS text, h.note AS note,
               h.createdAt AS createdAt, d.title AS documentTitle, p.title AS topicTitle,
               h.color AS color, h.sectionIndex AS sectionIndex
        FROM highlights h
        LEFT JOIN documents d ON d.id = h.documentId
        LEFT JOIN publications p ON p.id = d.publicationId
        ORDER BY h.createdAt DESC
        """
    )
    fun observeAllWithDocument(): Flow<List<HighlightRow>>

    @Query("SELECT COUNT(*) FROM highlights")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM highlights WHERE id = :id")
    suspend fun getById(id: Long): HighlightEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: HighlightEntity): Long

    @Delete
    suspend fun delete(item: HighlightEntity)

    @Query("DELETE FROM highlights WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM highlights WHERE documentId IN (SELECT id FROM documents WHERE publicationId = :publicationId)")
    suspend fun deleteByPublication(publicationId: Long)

    @Query("DELETE FROM highlights WHERE documentId IN (:ids)")
    suspend fun deleteByDocumentIds(ids: List<Long>)
}