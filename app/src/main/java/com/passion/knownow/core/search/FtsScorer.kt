package com.passion.knownow.core.search

import kotlin.math.ln

/**
 * BM25 scoring for the app's FTS4 table.
 *
 * SQLite exposes `bm25()` only for FTS5, which Android's platform SQLite does not provide.
 * FTS4 does expose everything BM25 needs through `matchinfo(..., 'pcnalx')`:
 *
 * - `p` phrases, `c` columns, `n` rows, `a` average tokens per column, `l` tokens in this row;
 * - `x` for each phrase/column: hits in this row, hits in all rows, and - crucially - the
 *   number of *rows* containing the phrase, which is the document frequency BM25 needs.
 *
 * The blob is a sequence of little-endian uint32 values in the order of the format string.
 */
object FtsScorer {
    /** Column order of `document_fts`: title, description, body. */
    val FIELD_WEIGHTS = floatArrayOf(7f, 2.5f, 1f)

    private const val K1 = 1.2f
    private const val B = 0.75f
    private const val FORMAT = "pcnalx"

    /** The format string to pass to `matchinfo()`; keep in sync with [score]. */
    const val MATCHINFO_FORMAT: String = FORMAT

    /**
     * Returns a positive relevance score; larger is better. An empty blob (a query that did
     * not use the FTS index) scores zero, which is also the score of a non-matching row.
     */
    fun score(matchInfo: ByteArray?, weights: FloatArray = FIELD_WEIGHTS): Float {
        if (matchInfo == null || matchInfo.size < 12 || matchInfo.size % 4 != 0) return 0f
        val count = matchInfo.size / 4
        fun u(index: Int): Long = uint32(matchInfo, index)

        val phrases = u(0).coerceIn(0, 64).toInt()
        val cols = u(1).coerceIn(0, 16).toInt()
        val rows = u(2).coerceAtLeast(1)
        val xBase = 3 + 2 * cols
        if (cols == 0 || phrases == 0 || count < xBase + 3 * cols * phrases) return 0f

        var total = 0f
        for (phrase in 0 until phrases) {
            for (col in 0 until cols) {
                val at = xBase + 3 * (col + phrase * cols)
                val hits = u(at)
                if (hits == 0L) continue
                val docs = u(at + 2).coerceAtMost(rows)
                val idf = ln(1.0 + (rows - docs + 0.5) / (docs + 0.5)).toFloat()
                val docLength = u(3 + cols + col).toFloat()
                val average = u(3 + col).coerceAtLeast(1).toFloat()
                val denominator = hits + K1 * (1f - B + B * docLength / average)
                val weight = weights.getOrElse(col) { 1f }
                total += weight * idf * (hits * (K1 + 1f) / denominator)
            }
        }
        return total
    }

    private fun uint32(bytes: ByteArray, index: Int): Long {
        val at = index * 4
        return (bytes[at].toLong() and 0xff) or
            ((bytes[at + 1].toLong() and 0xff) shl 8) or
            ((bytes[at + 2].toLong() and 0xff) shl 16) or
            ((bytes[at + 3].toLong() and 0xff) shl 24)
    }
}
