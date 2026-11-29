package com.passion.knownow.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.passion.knownow.data.db.HighlightEntity
import com.passion.knownow.data.db.KnowNowDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Deleting a highlight must be reversible with the exact saved passage and colour. */
@RunWith(AndroidJUnit4::class)
class HighlightsRepositoryInstrumentedTest {

    @Test
    fun restoreKeepsTextColorAndNote() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            KnowNowDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            val repo = StudyRepository(db)
            val original = HighlightEntity(
                documentId = 10L,
                text = "a saved passage",
                color = 0xFF64B5F6.toInt(),
                note = "remember this",
                sectionIndex = 3,
                createdAt = 1234L,
            )
            val id = repo.saveHighlight(10L, original.text, 3, original.note, original.color)
            val saved = db.highlightDao().getById(id) ?: error("highlight not saved")
            repo.deleteHighlight(id)
            assertTrue(db.highlightDao().getById(id) == null)

            repo.restoreHighlight(saved)
            val restored = db.highlightDao().getById(id) ?: error("highlight not restored")
            assertEquals(original.text, restored.text)
            assertEquals(original.color, restored.color)
            assertEquals(original.note, restored.note)
            assertEquals(original.sectionIndex, restored.sectionIndex)
            assertEquals(saved.createdAt, restored.createdAt)
        } finally {
            db.close()
        }
    }
}
