package com.passion.knownow.ui.screens

import com.passion.knownow.core.parsing.DocSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The reader stores a progress fraction and restores a scroll position from it later. These
 * tests pin the two halves together: a fraction computed from a position has to find its way
 * back to the same place.
 */
class SectionWeightsTest {

    private fun section(length: Int) = DocSection(title = null, level = 1, markdown = "x".repeat(length))

    private fun weights(vararg lengths: Int) = SectionWeights.of(lengths.map { section(it) })

    @Test
    fun `empty document has no progress`() {
        val empty = SectionWeights.of(emptyList())
        assertEquals(0f, empty.fraction(0, 0f), 0.0001f)
        assertEquals(0 to 0f, empty.locate(0.5f))
    }

    @Test
    fun `a section is weighted by its length`() {
        // Three sections of 100, 900 and 300 characters: 1300 in total.
        val w = weights(100, 900, 300)
        assertEquals(0f, w.fraction(0, 0f), 0.0001f)
        assertEquals(50f / 1300f, w.fraction(0, 0.5f), 0.0001f)
        assertEquals(100f / 1300f, w.fraction(1, 0f), 0.0001f)
        assertEquals(550f / 1300f, w.fraction(1, 0.5f), 0.0001f)
        assertEquals(1000f / 1300f, w.fraction(2, 0f), 0.0001f)
        assertEquals(1f, w.fraction(2, 1f), 0.0001f)
    }

    @Test
    fun `locate is the inverse of fraction`() {
        val w = weights(100, 900, 300)
        for (index in 0 until 3) {
            // The last tenth of a section and the first tenth of the next one are different
            // places, so the inverse is checked away from the boundary.
            for (step in 0..8) {
                val within = step / 10f
                val stored = w.fraction(index, within)
                val (foundIndex, foundWithin) = w.locate(stored)
                assertEquals("section for $index/$within", index, foundIndex)
                assertEquals("offset for $index/$within", within, foundWithin, 0.001f)
            }
        }
    }

    @Test
    fun `the boundary between two sections is the same place`() {
        val w = weights(100, 900, 300)
        // The end of one section and the start of the next are the same point in the document.
        assertEquals(w.fraction(0, 1f), w.fraction(1, 0f), 0.0001f)
        val (index, within) = w.locate(w.fraction(0, 1f))
        assertEquals(1, index)
        assertEquals(0f, within, 0.0001f)
    }

    @Test
    fun `a saved fraction restores to the same section`() {
        val w = weights(10, 10, 980)
        // A third of the way through the document is deep inside the long last section.
        val (index, within) = w.locate(0.33f)
        assertEquals(2, index)
        assertTrue(within > 0.3f && within < 0.35f)
    }

    @Test
    fun `the ends of the document are exact`() {
        val w = weights(100, 900, 300)
        assertEquals(0 to 0f, w.locate(0f))
        val (lastIndex, lastWithin) = w.locate(1f)
        assertEquals(2, lastIndex)
        assertEquals(1f, lastWithin, 0.0001f)
    }

    @Test
    fun `empty sections still count as one unit`() {
        val w = SectionWeights.of(
            listOf(
                DocSection(title = null, level = 1, markdown = ""),
                DocSection(title = null, level = 1, markdown = "y".repeat(99)),
            )
        )
        assertEquals(0.01f, w.fraction(0, 1f), 0.0001f)
        assertEquals(0, w.locate(0.005f).first)
    }
}
