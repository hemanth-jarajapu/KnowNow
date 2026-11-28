package com.passion.knownow.core.search

/**
 * Turns free-form documentation questions into the small set of FTS queries we actually run.
 *
 * FTS4's `simple` tokenizer splits on punctuation, so identifiers such as `sys_user` become
 * `sys` and `user`. Quoting every term keeps arbitrary input from being read as an FTS operator,
 * and lowercasing stops an uppercase `OR` in a question from becoming a set operation.
 */
data class SearchQuery(
    val terms: List<String>,
    /** All terms required; the last one is a prefix so typing still finds partial words. */
    val andQuery: String,
    /** Same terms as alternatives; used when the strict query finds too little. */
    val orQuery: String,
    /** The original word sequence as a phrase, when it is long enough to be meaningful. */
    val phraseQuery: String?,
    /** Extra AND queries derived from glossary entries (full form <-> acronym). */
    val glossaryQueries: List<String>,
) {
    val isEmpty: Boolean get() = terms.isEmpty()

    companion object {
        private val token = Regex("""[^A-Za-z0-9]+""")

        // Questions add very little to a full-text query and are the main reason a natural
        // sentence used to match nothing: every word had to appear in the same page.
        private val stopwords = setOf(
            "a", "an", "and", "are", "can", "do", "does", "for", "how", "i", "in", "is",
            "me", "my", "of", "on", "or", "not", "please", "step", "steps", "the", "to", "use",
            "using", "what", "when", "where", "which", "who", "with", "would",
        )

        fun build(raw: String, glossaryExpansions: List<List<String>> = emptyList()): SearchQuery {
            val words = raw.trim().lowercase()
                .split(token)
                .filter { it.isNotBlank() && it !in stopwords }
                .distinct()
                .take(MAX_TERMS)
            if (words.isEmpty()) return SearchQuery(emptyList(), "", "", null, emptyList())

            return SearchQuery(
                terms = words,
                andQuery = words.toAndQuery(),
                orQuery = words.joinToString(" OR ") { quote(it) },
                phraseQuery = if (words.size >= 2) "\"${words.joinToString(" ")}\"" else null,
                glossaryQueries = glossaryExpansions
                    .map { it.filter { word -> word.isNotBlank() && word !in stopwords }.distinct().take(4) }
                    .filter { it.isNotEmpty() && it != words }
                    .map { it.toAndQuery() }
                    .distinct()
                    .take(MAX_GLOSSARY_QUERIES),
            )
        }

        private fun List<String>.toAndQuery(): String =
            mapIndexed { index, word ->
                // The prefix marker belongs INSIDE the quotes. SQLite treats `"term"*` as a
                // quoted phrase followed by a stray `*`, which silently matches nothing.
                if (index == lastIndex) "\"$word*\"" else quote(word)
            }
                .joinToString(" ")

        private fun quote(word: String): String = "\"$word\""

        const val MAX_TERMS = 7
        private const val MAX_GLOSSARY_QUERIES = 3
    }
}
