package com.passion.knownow.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlossaryIndexTest {

    private val sample = """
        ---
        title: ServiceNow AI Platform glossary
        release: brazil
        ---

        # ServiceNow AI Platform glossary

        ## A

        Glossary terms are grouped alphabetically.

        ### Access Control List \(ACL\)

        A group of Access Control rules applied to a resource.

        ### configuration item \(CI\)

        A physical or logical entity tracked in the CMDB.

        **Related topics**

        [configuration management]()

        ### BAPI

    """.trimIndent()

    @Test
    fun `acronyms expand to the full canonical term`() {
        val index = GlossaryIndex.parse(sample)
        val expansions = index.expand(listOf("acl"))
        assertEquals(1, expansions.size)
        assertTrue(expansions.first().containsAll(listOf("access", "control", "list")))
        assertTrue(expansions.first().contains("acl"))
    }

    @Test
    fun `full terms expand to their acronym`() {
        val index = GlossaryIndex.parse(sample)
        val expansions = index.expand(listOf("configuration", "item"))
        assertTrue(expansions.any { it.contains("ci") })
    }

    @Test
    fun `empty definitions are not indexed`() {
        val index = GlossaryIndex.parse(sample)
        assertTrue(index.expand(listOf("bapi")).isEmpty())
        assertTrue(index.size == 2)
    }

    @Test
    fun `short words do not cause expansions`() {
        val index = GlossaryIndex.parse(sample)
        assertTrue(index.expand(listOf("a", "ci")).isEmpty())
    }
}
