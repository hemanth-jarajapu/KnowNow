package com.passion.knownow.data.repository

import com.passion.knownow.data.db.KnowNowDatabase
import com.passion.knownow.data.db.RecentDocRow
import com.passion.knownow.data.db.SearchRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine

/** Search reads Room; this keeps the FTS/plain fallback rules out of the ViewModel. */
class SearchRepository(private val db: KnowNowDatabase) {

    fun observeRecent(): Flow<List<RecentDocRow>> = db.libraryDao().observeRecent()

    fun search(query: String, ftsQuery: String): Flow<List<SearchRow>> {
        if (query.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        val term = query.trim()
            .split(Regex("[^A-Za-z0-9]+"))
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val escaped = query.trim()
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        return combine(
            db.libraryDao().searchFts(ftsQuery, term).catch { emit(emptyList()) },
            db.libraryDao().searchDocs(escaped),
        ) { fts, plain ->
            val seen = fts.mapTo(HashSet()) { it.id }
            fts + plain.filter { it.id !in seen }
        }
    }

    suspend fun rebuildIndex() = SearchIndexer.rebuild()
}
