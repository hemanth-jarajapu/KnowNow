package com.passion.knownow.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQueryTest {

    @Test
    fun `question words are removed but content words stay in order`() {
        val q = SearchQuery.build("How do I create an incident?")
        assertEquals(listOf("create", "incident"), q.terms)
        assertEquals("\"create\" \"incident*\"", q.andQuery)
        assertEquals("\"create\" OR \"incident\"", q.orQuery)
        assertEquals("\"create incident\"", q.phraseQuery)
    }

    @Test
    fun `punctuation never turns into an FTS operator`() {
        val q = SearchQuery.build("sys_user OR NOT (ACL)")
        assertTrue(q.andQuery.none { it == '(' || it == ')' })
        assertTrue(q.terms.none { it == "or" || it == "not" })
        assertTrue(q.andQuery.contains("\"sys\" \"user\" \"acl*\""))
    }

    @Test
    fun `empty and stopword only queries produce no FTS leg`() {
        assertTrue(SearchQuery.build("   ").isEmpty)
        assertTrue(SearchQuery.build("how do i what is the").isEmpty)
    }

    @Test
    fun `glossary expansions become separate bounded queries`() {
        val q = SearchQuery.build(
            "ACL",
            listOf(listOf("access", "control", "list"), listOf("access", "control", "list")),
        )
        assertEquals(listOf("\"access\" \"control\" \"list*\""), q.glossaryQueries)
        assertNull(q.phraseQuery)
    }

    @Test
    fun `term count is bounded`() {
        val q = SearchQuery.build("one two three four five six seven eight nine ten")
        assertEquals(SearchQuery.MAX_TERMS, q.terms.size)
    }
}
