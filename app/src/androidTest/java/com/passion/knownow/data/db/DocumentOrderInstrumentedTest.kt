package com.passion.knownow.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

/** Prev/Next must follow TOC order, not insertion order or rowid. */
@RunWith(AndroidJUnit4::class)
class DocumentOrderInstrumentedTest {

    @Test
    fun getAllForPublicationFollowsSortOrderThenPath() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            KnowNowDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            db.publicationDao().insertAll(
                listOf(PublicationEntity(id = 1, releaseName = "brazil", slug = "itsm", title = "ITSM")),
            )
            // Inserted in the reverse of TOC order, with ids that also disagree with sortOrder.
            db.documentDao().upsertAll(
                listOf(
                    DocumentEntity(id = 30, publicationId = 1, title = "Third",
                        relativePath = "c.md", sortOrder = 2),
                    DocumentEntity(id = 10, publicationId = 1, title = "First",
                        relativePath = "a.md", sortOrder = 0),
                    DocumentEntity(id = 20, publicationId = 1, title = "Second",
                        relativePath = "b.md", sortOrder = 1),
                ),
            )
            assertEquals(
                listOf("a.md", "b.md", "c.md"),
                db.documentDao().getAllForPublication(1).map { it.relativePath },
            )

            // Equal sortOrder values fall back to a stable path order.
            db.documentDao().upsertAll(
                listOf(
                    DocumentEntity(id = 40, publicationId = 1, title = "Z",
                        relativePath = "z.md", sortOrder = 0),
                    DocumentEntity(id = 50, publicationId = 1, title = "B",
                        relativePath = "b2.md", sortOrder = 0),
                ),
            )
            assertEquals(
                listOf("a.md", "b2.md", "z.md"),
                db.documentDao().getAllForPublication(1)
                    .filter { it.sortOrder == 0 }
                    .map { it.relativePath },
            )

            // Ten deterministic permutations: the query must never fall back to rowid order.
            repeat(10) { round ->
                val paths = listOf("c.md", "a.md", "b.md").shuffled(Random(round))
                db.documentDao().upsertAll(
                    paths.mapIndexed { index, path ->
                        DocumentEntity(
                            id = (index + 1).toLong(),
                            publicationId = 1,
                            title = path,
                            relativePath = path,
                            sortOrder = index,
                        )
                    },
                )
                assertEquals(
                    "round $round",
                    paths,
                    db.documentDao().getAllForPublication(1)
                        .filter { it.relativePath in paths }
                        .map { it.relativePath },
                )
            }
        } finally {
            db.close()
        }
    }
}
