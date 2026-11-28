package com.passion.knownow.data.db

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class RecentDocRow(
    val id: Long,
    val title: String,
    val localPath: String?,
    val publicationId: Long,
    val progressPercent: Float,
    val lastReadAt: Long,
    val canonicalUrl: String?,
    /** Null when the page came from a topic that is no longer in the catalogue. */
    val topicTitle: String?,
    val releaseName: String?,
    val readingTimeMinutes: Int?,
)

data class BookmarkRow(
    val documentId: Long,
    val createdAt: Long,
    val title: String,
    val topicTitle: String,
    val progressPercent: Float,
)

data class OfflineDocRow(
    val id: Long,
    val title: String,
    val topicTitle: String,
    val topicId: Long,
    val readingTimeMinutes: Int?,
    val progressPercent: Float?,
    val lastReadAt: Long?,
    val description: String? = null,
)

data class SearchRow(
    val id: Long,
    val title: String,
    val topicTitle: String,
    val readingTimeMinutes: Int?,
    val description: String?,
    /** FTS snippet with `[` `]` around matching terms; null for a plain title/description hit. */
    val snippet: String? = null,
)

/** Ranking pass: only the row id and the statistics BM25 needs, no snippets or joins. */
data class FtsRankRow(
    val rowid: Long,
    val matchInfo: ByteArray,
)

@Dao
interface LibraryDao {
    @Query(
        """
        SELECT d.id AS id, d.title AS title, d.localPath AS localPath, d.publicationId AS publicationId,
               p.progressPercent AS progressPercent, p.lastReadAt AS lastReadAt, d.canonicalUrl AS canonicalUrl,
               pub.title AS topicTitle, pub.releaseName AS releaseName,
               d.readingTimeMinutes AS readingTimeMinutes
        FROM reading_progress p
        INNER JOIN documents d ON d.id = p.documentId
        LEFT JOIN publications pub ON pub.id = d.publicationId
        ORDER BY p.lastReadAt DESC
        LIMIT 12
        """
    )
    fun observeRecent(): Flow<List<RecentDocRow>>

    @Query("SELECT COUNT(*) FROM documents")
    fun observeDocumentCount(): Flow<Int>

    @Query("SELECT progressPercent FROM reading_progress WHERE documentId = :documentId")
    fun observeProgress(documentId: Long): Flow<Float?>

    @Query("SELECT COUNT(*) FROM publications WHERE status = 'READY'")
    fun observePublicationCount(): Flow<Int>

    @Query("SELECT documentId FROM bookmarks")
    fun observeBookmarkIds(): Flow<List<Long>>

    @Query("SELECT DISTINCT documentId FROM notes WHERE isOrphaned = 0")
    fun observeNoteDocumentIds(): Flow<List<Long>>

    @Query("SELECT COUNT(*) FROM notes WHERE isOrphaned = 0")
    fun observeNoteCount(): Flow<Int>

    /** Bookmarks joined with their document so the list can show real titles. */
    @Query(
        """
        SELECT b.documentId AS documentId, b.createdAt AS createdAt, d.title AS title,
               pub.title AS topicTitle, COALESCE(r.progressPercent, 0.0) AS progressPercent
        FROM bookmarks b
        INNER JOIN documents d ON d.id = b.documentId
        INNER JOIN publications pub ON pub.id = d.publicationId
        LEFT JOIN reading_progress r ON r.documentId = b.documentId
        ORDER BY b.createdAt DESC
        """
    )
    fun observeBookmarkRows(): Flow<List<BookmarkRow>>

    /** Every document that belongs to a topic that finished downloading. */
    @Query(
        """
        SELECT d.id AS id, d.title AS title, pub.title AS topicTitle, pub.id AS topicId,
               d.readingTimeMinutes AS readingTimeMinutes, d.description AS description,
               r.progressPercent AS progressPercent, r.lastReadAt AS lastReadAt
        FROM documents d
        INNER JOIN publications pub ON pub.id = d.publicationId
        LEFT JOIN reading_progress r ON r.documentId = d.id
        WHERE pub.status = 'READY'
          AND (:topicId IS NULL OR pub.id = :topicId)
          AND (
              :q = '' OR
              d.title LIKE '%' || :q || '%' ESCAPE '\' OR
              IFNULL(d.description, '') LIKE '%' || :q || '%' ESCAPE '\'
          )
        ORDER BY pub.title ASC, d.sortOrder ASC
        """
    )
    fun observeOfflineDocs(q: String = "", topicId: Long? = null): Flow<List<OfflineDocRow>>

    @Query("SELECT COUNT(*) FROM documents d INNER JOIN publications pub ON pub.id = d.publicationId WHERE pub.status = 'READY'")
    fun observeOfflineDocCount(): Flow<Int>

    /** Title/description search that carries the owning topic for context in results. */
    @Query(
        """
        SELECT d.id AS id, d.title AS title, pub.title AS topicTitle,
               d.readingTimeMinutes AS readingTimeMinutes, d.description AS description,
               NULL AS snippet
        FROM documents d
        INNER JOIN publications pub ON pub.id = d.publicationId
        WHERE d.title LIKE '%' || :q || '%' ESCAPE '\'
           OR IFNULL(d.description, '') LIKE '%' || :q || '%' ESCAPE '\'
           OR d.relativePath LIKE '%' || :q || '%' ESCAPE '\'
        ORDER BY CASE WHEN d.title LIKE :q || '%' ESCAPE '\' THEN 0 ELSE 1 END, d.title ASC
        LIMIT 100
        """
    )
    fun searchDocs(q: String): Flow<List<SearchRow>>

    /**
     * First pass of full-text search: row ids plus FTS4 match statistics. No joins and no
     * `snippet()` here - those are only paid for the handful of rows that survive ranking.
     */
    @Query(
        """
        SELECT document_fts.rowid AS rowid,
               matchinfo(document_fts, 'pcnalx') AS matchInfo
        FROM document_fts
        WHERE document_fts MATCH :q
        LIMIT :limit
        """
    )
    suspend fun rankFts(q: String, limit: Int): List<FtsRankRow>

    /**
     * Second pass: materialise the winning rows with a highlighted passage. Keeping the
     * MATCH clause in this query is what makes `snippet()` work; restricting by rowid keeps
     * the work proportional to the results shown, not to the whole matching set.
     */
    @Query(
        """
        SELECT d.id AS id, d.title AS title, pub.title AS topicTitle,
               d.readingTimeMinutes AS readingTimeMinutes, d.description AS description,
               snippet(document_fts, '[', ']', '…', -1, 18) AS snippet
        FROM document_fts
        INNER JOIN documents d ON d.id = document_fts.rowid
        INNER JOIN publications pub ON pub.id = d.publicationId
        WHERE document_fts MATCH :q AND document_fts.rowid IN (:ids)
        LIMIT 100
        """
    )
    suspend fun fetchFtsRows(q: String, ids: List<Long>): List<SearchRow>

    /** Small, cheap signals that make a page the user already cares about float upwards. */
    @Query("SELECT documentId FROM bookmarks LIMIT 500")
    suspend fun bookmarkedIds(): List<Long>

    @Query("SELECT documentId FROM reading_progress WHERE lastReadAt > :since ORDER BY lastReadAt DESC LIMIT 500")
    suspend fun recentlyReadIds(since: Long): List<Long>
}
