package com.passion.knownow.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * The status a publication row can carry. `READY` means the topic is on the device and
 * readable; anything else means it is only a catalogue entry.
 */
object PublicationStatus {
    const val NOT_DOWNLOADED = "NOT_DOWNLOADED"
    const val READY = "READY"
}

@Entity(tableName = "releases")
data class ReleaseEntity(
    @PrimaryKey val name: String,
    val displayName: String,
    val commitSha: String? = null,
    val isLatest: Boolean = false,
    val syncedAt: Long = 0L,
)

@Entity(
    tableName = "publications",
    indices = [Index(value = ["releaseName", "slug"], unique = true)]
)
data class PublicationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val releaseName: String,
    val slug: String,
    val title: String,
    val docCount: Int = 0,
    val totalBytes: Long = 0L,
    val downloadedAt: Long? = null,
    val status: String = PublicationStatus.NOT_DOWNLOADED,
    /**
     * Pages the last completed download could not fetch because of a temporary problem
     * (rate limiting, a dropped connection, an empty file). Pages that upstream has retired
     * with a 404 are not counted: they are gone, not missing.
     */
    val missingPages: Int = 0,
    /** The topic disappeared from the upstream release index; the local copy is kept. */
    val removedUpstream: Boolean = false,
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val documentId: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val scrollOffset: Int = 0,
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    // Soft reference: the document may be deleted later. We keep the note and
    // fall back to the snapshot fields below so it stays useful.
    val documentId: Long,
    val title: String = "",
    val publicationId: Long,
    val releaseName: String = "",
    val documentTitleSnapshot: String = "",
    val publicationTitleSnapshot: String = "",
    val canonicalUrl: String? = null,
    val content: String,
    val tags: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isOrphaned: Boolean = false,
)

@Entity(tableName = "highlights")
data class HighlightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val text: String,
    val color: Int = 0xFFFFEB3B.toInt(),
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** Reader section the passage came from, when known. */
    val sectionIndex: Int? = null,
)

@Entity(tableName = "reading_progress")
data class ReadingProgressEntity(
    @PrimaryKey val documentId: Long,
    val progressPercent: Float = 0f,
    val lastReadAt: Long = System.currentTimeMillis(),
)

/**
 * Full-text index for downloaded pages.
 *
 * Kept as a standalone FTS4 table rather than an external-content table: the body is not stored
 * in `documents`, and a standalone index lets the downloader write the text it has already read
 * without a second trip through the file system.
 */
@Fts4
@Entity(tableName = "document_fts")
data class DocumentFtsEntity(
    @PrimaryKey
    @ColumnInfo(name = "rowid")
    val documentId: Long,
    val title: String,
    val description: String = "",
    val body: String = "",
)

@Entity(
    tableName = "download_tasks",
    indices = [Index(value = ["publicationId"], unique = true)]
)
data class DownloadTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val publicationId: Long,
    val releaseName: String,
    val slug: String,
    val title: String,
    val state: String = DownloadState.QUEUED,
    val total: Int = 0,
    val completed: Int = 0,
    val bytes: Long = 0L,
    val error: String? = null,
    val attempts: Int = 0,
    val forceRefresh: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val skipped: Int = 0,
    /** Newline-delimited page paths, capped so a bad run cannot bloat the row. */
    val skippedPaths: String? = null,
)

object DownloadState {
    const val QUEUED = "QUEUED"
    const val RUNNING = "RUNNING"
    const val PAUSED = "PAUSED"
    const val FAILED = "FAILED"
    const val COMPLETED = "COMPLETED"
    const val CANCELLED = "CANCELLED"

    /** Tasks that still hold a slot in the queue. A failed task does not. */
    val busy = setOf(QUEUED, RUNNING, PAUSED)

    val active = setOf(QUEUED, RUNNING, PAUSED, FAILED)
}

@Entity(
    tableName = "documents",
    indices = [Index(value = ["publicationId", "relativePath"], unique = true)]
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val publicationId: Long,
    val title: String,
    val description: String? = null,
    val relativePath: String,
    val localPath: String? = null,
    val canonicalUrl: String? = null,
    val lastUpdated: String? = null,
    val readingTimeMinutes: Int? = null,
    val topicType: String? = null,
    val sortOrder: Int = 0,
    val parentPath: String? = null,
    val contentHash: String? = null,
)