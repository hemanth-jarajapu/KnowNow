package com.passion.knownow.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.passion.knownow.data.db.KnowNowDatabase
import com.passion.knownow.data.db.NoteEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Notes rules that depend on real SQLite LIKE and Room queries. */
@RunWith(AndroidJUnit4::class)
class NotesRepositoryInstrumentedTest {

    @Test
    fun searchTreatsPercentAndUnderscoreAsLiteralCharacters() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            KnowNowDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            val repo = StudyRepository(db)
            db.noteDao().upsert(
                NoteEntity(
                    id = 1, documentId = 10, publicationId = 1,
                    title = "100% complete", content = "alpha",
                ),
            )
            db.noteDao().upsert(
                NoteEntity(
                    id = 2, documentId = 10, publicationId = 1,
                    title = "plain title", content = "beta",
                ),
            )

            assertEquals(listOf(1L), repo.observeAllNotes("%").first().map { it.id })
            assertTrue(repo.observeAllNotes("_").first().isEmpty())
            assertEquals(listOf(2L), repo.observeAllNotes("plain").first().map { it.id })
        } finally {
            db.close()
        }
    }

    @Test
    fun repositoryOwnsTimestampsAndReattachIsAtomic() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            KnowNowDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            val repo = StudyRepository(db)
            val id = repo.upsertNote(
                NoteEntity(
                    documentId = 10, publicationId = 1,
                    title = "Draft", content = "first",
                    createdAt = 0L, updatedAt = 0L,
                ),
            )
            val created = db.noteDao().getById(id)!!
            assertTrue(created.createdAt > 0L)
            assertEquals(created.createdAt, created.updatedAt)

            repo.upsertNote(created.copy(content = "second"))
            val edited = db.noteDao().getById(id)!!
            assertEquals(created.createdAt, edited.createdAt)
            assertTrue(edited.updatedAt >= created.updatedAt)

            db.noteDao().upsert(edited.copy(isOrphaned = true))
            repo.reattachNote(id, 20L, "New page", "New topic")
            val reattached = db.noteDao().getById(id)!!
            assertFalse(reattached.isOrphaned)
            assertEquals(20L, reattached.documentId)
            assertEquals("New page", reattached.documentTitleSnapshot)
            assertEquals("New topic", reattached.publicationTitleSnapshot)
        } finally {
            db.close()
        }
    }
}
