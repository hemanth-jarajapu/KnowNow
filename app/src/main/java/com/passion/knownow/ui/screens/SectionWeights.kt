package com.passion.knownow.ui.screens

import com.passion.knownow.core.parsing.DocSection

/**
 * Reader progress is weighted by how much text a section holds, so a long reference chapter
 * counts for more than a two-line stub.
 *
 * The same arithmetic has to work in both directions: the reader stores a fraction and later
 * restores a position from it, so [fraction] and [locate] have to be exact inverses of each
 * other. Keeping the maths here — away from the composable — is what makes that testable.
 */
class SectionWeights private constructor(
    /** Cumulative weight after each section. `prefix[0]` is always zero. */
    private val prefix: FloatArray,
    private val total: Float,
) {
    /** How many sections the document has. */
    val size: Int get() = prefix.size - 1

    /**
     * The fraction of the document that sits [within] of the way through [sectionIndex].
     *
     * @param within how far through the section the reader is, from 0 to 1.
     */
    fun fraction(sectionIndex: Int, within: Float): Float {
        if (size == 0) return 0f
        val index = sectionIndex.coerceIn(0, size - 1)
        val before = prefix[index]
        val span = prefix[index + 1] - prefix[index]
        val value = before + span * within.coerceIn(0f, 1f)
        return (value / total).coerceIn(0f, 1f)
    }

    /**
     * The inverse of [fraction]: where a stored fraction points. Returns the section index and
     * how far into that section the position sits.
     */
    fun locate(fraction: Float): Pair<Int, Float> {
        if (size == 0) return 0 to 0f
        val target = (fraction.coerceIn(0f, 1f) * total).coerceIn(0f, total)
        // Binary search the cumulative weights for the section that holds the target.
        var low = 0
        var high = size - 1
        while (low < high) {
            val mid = (low + high) / 2
            if (prefix[mid + 1] <= target) low = mid + 1 else high = mid
        }
        val span = prefix[low + 1] - prefix[low]
        val within = if (span <= 0f) 0f else ((target - prefix[low]) / span).coerceIn(0f, 1f)
        return low to within
    }

    companion object {
        fun of(sections: List<DocSection>): SectionWeights {
            val prefix = FloatArray(sections.size + 1)
            var running = 0f
            for (i in sections.indices) {
                running += sections[i].markdown.length.coerceAtLeast(1).toFloat()
                prefix[i + 1] = running
            }
            return SectionWeights(prefix, running.coerceAtLeast(1f))
        }
    }
}
