package com.passion.knownow.data.repository

import com.passion.knownow.core.search.FtsScorer
import com.passion.knownow.core.search.SearchQuery
import com.passion.knownow.data.db.KnowNowDatabase
import com.passion.knownow.data.db.RecentDocRow
import com.passion.knownow.data.db.SearchRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * Hybrid search over downloaded documentation.
 *
 * Every leg is a cheap SQLite FTS4 query. The first pass fetches only row ids and FTS4 match
 * statistics; a real BM25 score is computed in Kotlin, and snippets are materialised only for
 * the results the UI will actually show. Legs are combined with reciprocal rank fusion so a
 * glossary expansion can add recall without letting a loose match outrank a literal one.
 */
class SearchRepository(
    private val db: KnowNowDatabase,
    private val glossary: GlossaryRepository,
) {

    fun observeRecent(): Flow<List<RecentDocRow>> = db.libraryDao().observeRecent()

    suspend fun rebuildIndex() = SearchIndexer.rebuild()

    fun search(query: String): Flow<List<SearchRow>> = flow {
        emit(searchOnce(query))
    }.flowOn(Dispatchers.IO)

    private suspend fun searchOnce(query: String): List<SearchRow> {
        if (query.isBlank()) return emptyList()
        val dao = db.libraryDao()
        val terms = queryTerms(query)
        val expansions = runCatching { glossary.expansionsFor(terms) }.getOrDefault(emptyList())
        val plan = SearchQuery.build(query, expansions)
        if (plan.isEmpty) return emptyList()

        val fused = LinkedHashMap<Long, Float>()
        val owners = LinkedHashMap<Long, String>()

        suspend fun addLeg(match: String, weight: Float, limit: Int) {
            if (match.isBlank()) return
            val ranked = runCatching { dao.rankFts(match, limit) }.getOrDefault(emptyList())
                .map { it.rowid to FtsScorer.score(it.matchInfo) }
                .sortedByDescending { it.second }
            ranked.forEachIndexed { index, (id, _) ->
                fused[id] = (fused[id] ?: 0f) + weight / (60f + index)
                owners.putIfAbsent(id, match)
            }
        }

        addLeg(plan.andQuery, PRIMARY_WEIGHT, PRIMARY_CANDIDATES)

        // Recall legs are only worth their cost when the literal query was thin. On a normal
        // query this keeps a keystroke to one ranked FTS pass plus one snippets pass.
        if (fused.size < MIN_RESULTS_FOR_EXTRA) {
            plan.glossaryQueries.take(MAX_EXTRA_LEGS).forEach {
                addLeg(it, GLOSSARY_WEIGHT, EXTRA_CANDIDATES)
            }
        }
        // A phrase is a precision tool, not a recall tool. The same goes for the OR fallback.
        if (fused.size < MIN_RESULTS_FOR_EXTRA && plan.phraseQuery != null) {
            addLeg(plan.phraseQuery, PHRASE_WEIGHT, EXTRA_CANDIDATES)
        }
        if (fused.size < MIN_RESULTS_FOR_EXTRA) {
            addLeg(plan.orQuery, BROAD_WEIGHT, EXTRA_CANDIDATES)
        }

        val escaped = query.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val plainRows = runCatching { dao.searchDocs(escaped).first() }.getOrDefault(emptyList())
        plainRows.forEachIndexed { index, row ->
            fused[row.id] = (fused[row.id] ?: 0f) + PLAIN_WEIGHT / (60f + index)
            owners.putIfAbsent(row.id, PLAIN_OWNER)
        }

        val bookmarked = runCatching { dao.bookmarkedIds() }.getOrDefault(emptyList()).toHashSet()
        val recentlyRead = runCatching {
            dao.recentlyReadIds(System.currentTimeMillis() - RECENT_WINDOW_MS)
        }.getOrDefault(emptyList()).toHashSet()

        // A nudge, never a takeover: these signals only settle close calls between equally
        // relevant pages. RRF scores around rank 0 are ~0.016, so 0.0004 is a few percent.
        fused.keys.toList().forEach { id ->
            val nudge = when {
                bookmarked.contains(id) -> BOOKMARK_NUDGE
                recentlyRead.contains(id) -> RECENT_NUDGE
                else -> 0f
            }
            if (nudge != 0f) fused[id] = (fused[id] ?: 0f) + nudge
        }

        val topIds = fused.entries
            .sortedByDescending { it.value }
            .take(RESULT_LIMIT)
            .map { it.key }

        // One MATCH query per contributing leg, restricted to the ids we will actually show.
        val ftsRows = LinkedHashMap<Long, SearchRow>()
        owners.values.distinct().forEach { match ->
            if (match == PLAIN_OWNER) return@forEach
            val ids = topIds.filter { owners[it] == match }
            if (ids.isEmpty()) return@forEach
            runCatching { dao.fetchFtsRows(match, ids) }.getOrDefault(emptyList())
                .forEach { row -> ftsRows.putIfAbsent(row.id, row) }
        }

        val plainById = plainRows.associateBy { it.id }
        return topIds.mapNotNull { id -> ftsRows[id] ?: plainById[id] }
    }

    private fun queryTerms(query: String): List<String> = query.trim().lowercase()
        .split(Regex("""[^A-Za-z0-9]+"""))
        .filter { it.isNotBlank() }
        .distinct()
        .take(SearchQuery.MAX_TERMS)

    private companion object {
        const val PRIMARY_WEIGHT = 1f
        const val GLOSSARY_WEIGHT = 0.8f
        const val PHRASE_WEIGHT = 1.1f
        const val BROAD_WEIGHT = 0.45f
        const val PLAIN_WEIGHT = 0.5f

        const val PRIMARY_CANDIDATES = 200
        const val EXTRA_CANDIDATES = 100
        const val MIN_RESULTS_FOR_EXTRA = 8
        const val MAX_EXTRA_LEGS = 2
        const val RESULT_LIMIT = 100
        const val RECENT_WINDOW_MS = 30L * 24 * 60 * 60 * 1000
        const val BOOKMARK_NUDGE = 0.0004f
        const val RECENT_NUDGE = 0.0002f
        const val PLAIN_OWNER = ""
    }
}
