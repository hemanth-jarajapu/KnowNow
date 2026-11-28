package com.passion.knownow.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.passion.knownow.core.search.FtsScorer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Verifies the FTS4 statistics and query syntax against the SQLite build on the device. */
@RunWith(AndroidJUnit4::class)
class SearchFtsInstrumentedTest {

    @Test
    fun matchinfoSupportsBm25AndHighlightedSnippets() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            KnowNowDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            db.publicationDao().insertAll(
                listOf(PublicationEntity(id = 1, releaseName = "brazil", slug = "itsm", title = "ITSM"))
            )
            db.documentDao().upsertAll(
                listOf(
                    DocumentEntity(id = 1, publicationId = 1, title = "Incident management",
                        description = "Working with incidents", relativePath = "incident.md"),
                    DocumentEntity(id = 2, publicationId = 1, title = "Change management",
                        description = "Change requests", relativePath = "change.md"),
                )
            )
            db.documentFtsDao().upsertAll(
                listOf(
                    DocumentFtsEntity(1, "Incident management", "Working with incidents",
                        "incident incident create an incident"),
                    DocumentFtsEntity(2, "Change management", "Change requests", "create an incident"),
                )
            )

            // The prefix marker must be inside the quotes; `"incident"*` silently matches nothing.
            val query = "\"incident*\""
            val ranked = db.libraryDao().rankFts(query, 20)
            assertTrue("prefix query must match both pages", ranked.size == 2)
            assertTrue("matchinfo blob must be present", ranked.all { it.matchInfo.isNotEmpty() })
            val scores = ranked.associate { it.rowid to FtsScorer.score(it.matchInfo) }
            assertTrue("all scores must be positive", scores.values.all { it > 0f })
            assertTrue("title hit must outrank body-only hit", (scores[1] ?: 0f) > (scores[2] ?: 0f))

            val rows = db.libraryDao().fetchFtsRows(query, listOf(1, 2))
            assertTrue(rows.size == 2)
            assertTrue("snippet must contain highlight markers", rows.any { it.snippet?.contains('[') == true })
        } finally {
            db.close()
        }
    }
}
