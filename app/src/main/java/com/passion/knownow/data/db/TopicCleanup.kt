package com.passion.knownow.data.db

import androidx.room.withTransaction

/**
 * SQLite shipped with Android 12 and older accepts only 999 bound parameters per statement.
 * Room expands `IN (:ids)` into one placeholder per element, so deleting a topic with more
 * than a thousand pages has to be done in batches instead of a single statement.
 */
object DbBatches {
    const val SIZE = 900

    fun <T> chunks(items: List<T>): List<List<T>> =
        if (items.isEmpty()) emptyList() else items.chunked(SIZE)
}

/**
 * Removes every trace of a topic's pages: the documents themselves, their search rows, the
 * bookmarks that pointed at them and the reading positions.
 *
 * Notes are kept, but detached: they become "orphaned" so the user can reattach them to
 * another copy of the page. The order matters, because the publication-scoped deletes find
 * their rows through the `documents` table.
 */
suspend fun KnowNowDatabase.deleteTopicRows(publicationId: Long) {
    withTransaction {
        noteDao().markOrphanedByPublication(publicationId)
        bookmarkDao().deleteByPublication(publicationId)
        highlightDao().deleteByPublication(publicationId)
        readingProgressDao().deleteByPublication(publicationId)
        documentFtsDao().deleteByPublication(publicationId)
        documentDao().deleteForPublication(publicationId)
    }
}

/**
 * Removes a specific set of pages. Used by a refresh when upstream retired a page: the rows
 * have to go, but the rest of the topic stays untouched.
 */
suspend fun KnowNowDatabase.deleteDocumentRows(ids: List<Long>) {
    if (ids.isEmpty()) return
    withTransaction {
        DbBatches.chunks(ids).forEach { batch ->
            noteDao().markOrphanedByDocumentIds(batch)
            bookmarkDao().deleteByDocumentIds(batch)
            highlightDao().deleteByDocumentIds(batch)
            readingProgressDao().deleteByIds(batch)
            documentFtsDao().deleteByIds(batch)
            documentDao().deleteByIds(batch)
        }
    }
}
