package com.passion.knownow.core.search

import com.passion.knownow.core.parsing.FrontmatterParser

/**
 * A compact, in-memory index of the upstream platform glossary page.
 *
 * The glossary is a single ~135 KB markdown file with one `### Term` heading and a short
 * definition per entry. It gives us the canonical vocabulary (including `Term (ACRONYM)`
 * pairs) without shipping an LLM or a hand-maintained synonym list. Parsing it once costs a
 * few milliseconds; the resulting map answers query expansion in constant time.
 */
class GlossaryIndex private constructor(
    private val byWord: Map<String, List<List<String>>>,
    val size: Int,
) {
    /** Extra AND queries to run alongside the literal query. */
    fun expand(words: Collection<String>): List<List<String>> {
        val expansions = LinkedHashMap<String, List<String>>()
        for (word in words) {
            if (word.length < 3) continue
            byWord[word.lowercase()]?.forEach { tokens ->
                val key = tokens.joinToString(" ")
                if (expansions.size < MAX_EXPANSIONS && key !in expansions) {
                    expansions[key] = tokens
                }
            }
        }
        return expansions.values.take(MAX_EXPANSIONS).toList()
    }

    companion object {
        private const val MAX_EXPANSIONS = 3
        private const val MAX_TERM_WORDS = 6
        private val boilerplate = setOf(
            "glossary terms are grouped alphabetically.",
            "related topics",
        )

        fun parse(markdown: String): GlossaryIndex {
            val body = FrontmatterParser.parse(markdown).second
            val terms = LinkedHashMap<String, String>()
            var current: String? = null
            val definition = StringBuilder()

            fun flush() {
                val term = current ?: return
                val text = definition.toString()
                    .lines()
                    .map { it.trim() }
                    .filter { it.isNotBlank() && it.lowercase() !in boilerplate && !it.startsWith("**Related topics**") }
                    .joinToString(" ")
                    .trim()
                if (text.isNotEmpty()) terms[term] = text
            }

            for (line in body.lines()) {
                when {
                    line.startsWith("### ") -> {
                        flush()
                        current = unescape(line.removePrefix("### ").trim())
                        definition.setLength(0)
                    }
                    line.startsWith("#") -> {
                        flush()
                        current = null
                        definition.setLength(0)
                    }
                    current != null -> definition.appendLine(line)
                }
            }
            flush()

            val index = HashMap<String, MutableList<List<String>>>()
            for ((term, _) in terms) {
                val clean = term.replace(Regex("""\s*\([^)]+\)\s*"""), " ").trim()
                val tokens = (tokenize(clean) + tokenize(term)).distinct().take(MAX_TERM_WORDS)
                if (tokens.isEmpty()) continue
                for (token in tokens) {
                    index.getOrPut(token) { mutableListOf() }.add(tokens)
                }
            }
            return GlossaryIndex(index.mapValues { it.value.distinct() }, terms.size)
        }

        private fun tokenize(text: String): List<String> = text.lowercase()
            .split(Regex("""[^a-z0-9]+"""))
            .filter { it.isNotBlank() }

        private fun unescape(text: String): String = text
            .replace(Regex("""\\([\\`*_{}\[\]()#+\-.!_>])"""), "$1")
            .replace("&amp;", "&")
            .trim()
    }
}
