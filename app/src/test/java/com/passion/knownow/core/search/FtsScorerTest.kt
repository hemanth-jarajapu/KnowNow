package com.passion.knownow.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class FtsScorerTest {

    /** Builds a matchinfo blob in the exact order of FtsScorer's 'pcnalx' format string. */
    private fun matchInfo(
        phrases: Int,
        cols: Int,
        rows: Int,
        avg: IntArray,
        lengths: IntArray,
        x: IntArray,
    ): ByteArray {
        val words = mutableListOf<Int>(phrases, cols, rows)
        words.addAll(avg.asList())
        words.addAll(lengths.asList())
        words.addAll(x.asList())
        return ByteBuffer.allocate(words.size * 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .also { buffer -> words.forEach { word -> buffer.putInt(word) } }
            .array()
    }

    @Test
    fun `rare terms outrank common terms at the same frequency`() {
        // Both phrases hit the title column so only document frequency differs.
        val x = intArrayOf(
            // phrase 0: 2 hits, 200 total, 100 rows (common)
            2, 200, 100,
            0, 0, 0,
            0, 0, 0,
            // phrase 1: 2 hits, 4 total, 4 rows (rare)
            2, 4, 4,
            0, 0, 0,
            0, 0, 0,
        )
        val blob = matchInfo(2, 3, 1000, intArrayOf(5, 8, 500), intArrayOf(5, 8, 500), x)
        val score = FtsScorer.score(blob)
        val commonOnly = FtsScorer.score(
            matchInfo(1, 3, 1000, intArrayOf(5, 8, 500), intArrayOf(5, 8, 500),
                intArrayOf(2, 200, 100, 0, 0, 0, 0, 0, 0)),
        )
        val rareOnly = FtsScorer.score(
            matchInfo(1, 3, 1000, intArrayOf(5, 8, 500), intArrayOf(5, 8, 500),
                intArrayOf(2, 4, 4, 0, 0, 0, 0, 0, 0)),
        )
        assertTrue(score > 0f)
        assertTrue("rare term should contribute more", rareOnly > commonOnly)
        assertEquals(commonOnly + rareOnly, score, 0.0001f)
    }

    @Test
    fun `title hits are worth more than body hits`() {
        val blob = matchInfo(
            1, 3, 100, intArrayOf(5, 8, 500), intArrayOf(5, 8, 500),
            intArrayOf(1, 10, 10, 0, 0, 0, 0, 0, 0),
        )
        val titleHit = FtsScorer.score(blob)
        val bodyHit = FtsScorer.score(
            matchInfo(1, 3, 100, intArrayOf(5, 8, 500), intArrayOf(5, 8, 500),
                intArrayOf(0, 0, 0, 0, 0, 0, 1, 10, 10)),
        )
        assertTrue("title weight must dominate", titleHit > bodyHit * 5)
    }

    @Test
    fun `long documents are penalised relative to average length`() {
        val base = intArrayOf(1, 10, 10, 0, 0, 0, 0, 0, 0)
        val short = FtsScorer.score(
            matchInfo(1, 3, 100, intArrayOf(5, 8, 500), intArrayOf(4, 8, 500), base),
        )
        val long = FtsScorer.score(
            matchInfo(1, 3, 100, intArrayOf(5, 8, 500), intArrayOf(500, 8, 500), base),
        )
        assertTrue("length normalisation must apply", short > long)
    }

    @Test
    fun `malformed or empty blobs score zero rather than throwing`() {
        assertEquals(0f, FtsScorer.score(null), 0f)
        assertEquals(0f, FtsScorer.score(byteArrayOf()), 0f)
        assertEquals(0f, FtsScorer.score(ByteArray(7)), 0f)
    }
}
