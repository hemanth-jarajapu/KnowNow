package com.passion.knownow.data.repository

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.passion.knownow.core.parsing.FrontmatterParser
import com.passion.knownow.core.rendering.SearchTextExtractor
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.db.DocumentFtsEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Keeps the full-text index in step with the page files.
 *
 * New downloads are indexed by [com.passion.knownow.data.work.DownloadWorker] from the text it
 * already read. This object handles the two cases the worker cannot: pages downloaded before
 * the index existed, and a change to how text is extracted (which needs a one-time reindex).
 */
object SearchIndexer {
    private const val BATCH = 150

    /** Bump when the extraction rules change so old rows are rebuilt once. */
    private const val CURRENT_VERSION = 2
    private val versionKey = intPreferencesKey("search_index_version")

    suspend fun ensureIndex() = withContext(Dispatchers.IO) {
        runCatching { ServiceLocator.database.publicationDao().recountReady() }
        val store = ServiceLocator.dataStore
        val version = runCatching { store.data.first()[versionKey] ?: 0 }.getOrDefault(0)
        if (version != CURRENT_VERSION) {
            // The first version of the index stored raw markdown; clear it and rebuild from
            // the cleaned text. The table is small and this runs in the background.
            runCatching { ServiceLocator.database.documentFtsDao().clear() }
            // Only mark the new version current when the whole rebuild finished. Otherwise a
            // failed batch would freeze a partial index forever.
            if (backfill()) runCatching { store.edit { it[versionKey] = CURRENT_VERSION } }
        } else {
            backfill()
        }
    }

    /** Manual repair from Settings; safe to call while the app is running. */
    suspend fun rebuild() = withContext(Dispatchers.IO) {
        runCatching { ServiceLocator.database.documentFtsDao().clear() }
        backfill()
    }

    /** False means a batch failed; the caller must not record the index as current. */
    private suspend fun backfill(): Boolean {
        val db = ServiceLocator.database
        while (true) {
            val docs = runCatching { db.documentDao().getUnindexed(BATCH) }.getOrElse { return false }
            if (docs.isEmpty()) return true
            val rows = docs.mapNotNull { doc ->
                // An unreadable file must stay unindexed so the next pass can try again. Writing
                // an empty body would mark the page as done forever, even if the file returns.
                val raw = doc.localPath?.let { path -> runCatching { File(path).readText() }.getOrNull() }
                    ?: return@mapNotNull null
                val parsed = runCatching { FrontmatterParser.parse(raw) }.getOrNull()
                DocumentFtsEntity(
                    documentId = doc.id,
                    title = parsed?.first?.get("title") ?: doc.title,
                    description = parsed?.first?.get("description") ?: doc.description.orEmpty(),
                    body = parsed?.second?.let { SearchTextExtractor.extract(it) }.orEmpty(),
                )
            }
            if (rows.isEmpty()) return false
            runCatching { db.documentFtsDao().upsertAll(rows) }.getOrElse { return false }
        }
    }
}
