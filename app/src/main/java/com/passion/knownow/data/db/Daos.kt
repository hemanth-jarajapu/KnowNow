package com.passion.knownow.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReleaseDao {
    @Query("SELECT * FROM releases ORDER BY isLatest DESC, name ASC")
    fun observeAll(): Flow<List<ReleaseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ReleaseEntity>)

    @Query("DELETE FROM releases")
    suspend fun deleteAll()
}

@Dao
interface PublicationDao {
    @Query("SELECT * FROM publications WHERE releaseName = :release ORDER BY title ASC")
    fun observeForRelease(release: String): Flow<List<PublicationEntity>>

    @Query("SELECT * FROM publications WHERE status = 'READY' ORDER BY downloadedAt DESC")
    fun observeDownloaded(): Flow<List<PublicationEntity>>

    /** The library lists a release alphabetically; the download order is only history. */
    @Query("SELECT * FROM publications WHERE status = 'READY' ORDER BY title ASC")
    fun observeDownloadedByTitle(): Flow<List<PublicationEntity>>

    @Query("SELECT * FROM publications ORDER BY downloadedAt DESC")
    fun observeAll(): Flow<List<PublicationEntity>>

    @Query("SELECT * FROM publications WHERE releaseName = :release ORDER BY title ASC")
    suspend fun getForRelease(release: String): List<PublicationEntity>

    @Query("SELECT * FROM publications WHERE id = :id")
    suspend fun getById(id: Long): PublicationEntity?

    @Query("SELECT * FROM publications WHERE id = :id")
    fun observeById(id: Long): Flow<PublicationEntity?>

    @Query("SELECT * FROM publications WHERE releaseName = :releaseName AND slug = :slug LIMIT 1")
    suspend fun getByReleaseAndSlug(releaseName: String, slug: String): PublicationEntity?

    /** Cross-topic link support: a link names a topicslug, not a release. */
    @Query("SELECT * FROM publications WHERE slug = :slug ORDER BY downloadedAt DESC LIMIT 1")
    suspend fun getBySlug(slug: String): PublicationEntity?

    @Query("UPDATE publications SET status = :status, downloadedAt = :at, docCount = :count, totalBytes = :bytes, missingPages = :missingPages WHERE id = :id")
    suspend fun markReady(
        id: Long,
        at: Long,
        count: Int,
        bytes: Long,
        missingPages: Int = 0,
        status: String = PublicationStatus.READY,
    )

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<PublicationEntity>): List<Long>

    @Query("UPDATE publications SET title = :title WHERE releaseName = :releaseName AND slug = :slug")
    suspend fun updateTitle(releaseName: String, slug: String, title: String)

    @Query("UPDATE publications SET removedUpstream = :removed WHERE id = :id")
    suspend fun setRemovedUpstream(id: Long, removed: Boolean)

    /**
     * Puts a topic back to "not downloaded". Used when a download is cancelled: the pages are
     * gone, so the publication must not keep claiming to be offline-ready.
     */
    @Query(
        """
        UPDATE publications
        SET status = 'NOT_DOWNLOADED', downloadedAt = 0, docCount = 0, totalBytes = 0, missingPages = 0
        WHERE id = :id
        """
    )
    suspend fun markNotDownloaded(id: Long)

    @Query("DELETE FROM publications WHERE id = :id")
    suspend fun delete(id: Long)

    /** Repairs counts left behind by older builds that counted skipped TOC entries. */
    @Query(
        """
        UPDATE publications
        SET docCount = (
            SELECT COUNT(*) FROM documents WHERE documents.publicationId = publications.id
        )
        WHERE status = 'READY'
        """
    )
    suspend fun recountReady()
}

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents WHERE publicationId = :publicationId ORDER BY sortOrder ASC")
    fun observeForPublication(publicationId: Long): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun getById(id: Long): DocumentEntity?

    @Query("SELECT * FROM documents WHERE publicationId = :publicationId AND relativePath = :relativePath LIMIT 1")
    suspend fun getByPath(publicationId: Long, relativePath: String): DocumentEntity?

    @Query(
        """
        SELECT * FROM documents
        WHERE title LIKE '%' || :q || '%'
           OR IFNULL(description, '') LIKE '%' || :q || '%'
           OR relativePath LIKE '%' || :q || '%'
        ORDER BY CASE WHEN title LIKE :q || '%' THEN 0 ELSE 1 END, title ASC
        LIMIT 100
        """
    )
    fun search(q: String): Flow<List<DocumentEntity>>

    /** Cross-topic link support: resolve a topic slug + page path to a local document. */
    @Query(
        """
        SELECT d.* FROM documents d
        INNER JOIN publications p ON p.id = d.publicationId
        WHERE p.slug = :slug AND d.relativePath = :relativePath
        ORDER BY d.id ASC LIMIT 1
        """
    )
    suspend fun findBySlugAndPath(slug: String, relativePath: String): DocumentEntity?

    /** Fallback used when a link points at a page we know by file name only. */
    @Query("SELECT * FROM documents WHERE relativePath LIKE '%' || :suffix ORDER BY id ASC LIMIT 1")
    suspend fun findByPathSuffix(suffix: String): DocumentEntity?

    /**
     * Same fallback, scoped to one topic. Link resolution must never silently jump to a
     * same-named page in a different topic.
     */
    @Query(
        """
        SELECT * FROM documents
        WHERE publicationId = :publicationId AND relativePath LIKE '%' || :suffix
        ORDER BY id ASC LIMIT 1
        """
    )
    suspend fun findByPublicationAndPathSuffix(publicationId: Long, suffix: String): DocumentEntity?

    // Prev/Next and the reader's topic list derive their order from this query. Downloads finish
    // concurrently, so rowid order is not TOC order; `sortOrder` is written from the TOC index.
    @Query("SELECT * FROM documents WHERE publicationId = :publicationId ORDER BY sortOrder ASC, relativePath ASC")
    suspend fun getAllForPublication(publicationId: Long): List<DocumentEntity>

    @Query("SELECT * FROM documents ORDER BY title ASC")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<DocumentEntity>): List<Long>

    @Query("DELETE FROM documents WHERE publicationId = :publicationId")
    suspend fun deleteForPublication(publicationId: Long)

    @Query("DELETE FROM documents WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    /**
     * A LEFT JOIN instead of `NOT IN (SELECT ...)`: the subquery form is re-evaluated for every
     * candidate row, which turns a library of a few thousand pages into millions of
     * comparisons each time the indexer asks for work.
     */
    @Query(
        """
        SELECT d.* FROM documents d
        LEFT JOIN document_fts f ON f.rowid = d.id
        WHERE f.rowid IS NULL
        LIMIT :limit
        """
    )
    suspend fun getUnindexed(limit: Int): List<DocumentEntity>
}

@Dao
interface DocumentFtsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<DocumentFtsEntity>)

    @Query("DELETE FROM document_fts WHERE rowid IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    /** Removes the search rows of a whole topic without binding one parameter per page. */
    @Query("DELETE FROM document_fts WHERE rowid IN (SELECT id FROM documents WHERE publicationId = :publicationId)")
    suspend fun deleteByPublication(publicationId: Long)

    @Query("DELETE FROM document_fts")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM document_fts")
    suspend fun count(): Int
}