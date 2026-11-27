package com.passion.knownow.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseCatalogueTest {

    private val catalogue = """
        # ServiceNow Product Documentation

        Important notes:

        - Repository organized by ServiceNow AI Platform release version ("family").
        - Each release is a separate git branch named for the family.
        - "australia" is the latest release.
        - Family-to-branch mapping is:
            - "australia" : "australia" -- Australia family
            - "zurich" : "zurich" -- Zurich family
            - "yokohama" : "yokohama" -- Yokohama family
            - "xanadu" : "xanadu" -- Xanadu family
            - "store" : "store" -- Store release notes
            - "mobile" : "mobile" -- Mobile release notes
            - "other" : "other" -- Other release notes
    """.trimIndent()

    @Test
    fun keepsOnlyProductFamiliesInCatalogueOrder() {
        val parsed = parseReleaseCatalogue(catalogue)!!

        assertEquals(
            listOf("australia", "zurich", "yokohama", "xanadu"),
            parsed.families.map { it.branch },
        )
        assertEquals("australia", parsed.latestBranch)
    }

    @Test
    fun fallsBackToNewestFamilyWhenLatestMarkerIsMissing() {
        val withoutMarker = catalogue.replace("- \"australia\" is the latest release.\n", "")

        val parsed = parseReleaseCatalogue(withoutMarker)!!

        assertEquals("australia", parsed.latestBranch)
    }

    @Test
    fun handlesSpacingAroundTheMappingColon() {
        val loose = """
            - Family-to-branch mapping is:
                - "washington":"washington"  --  Washington family
        """.trimIndent()

        val parsed = parseReleaseCatalogue(loose)!!

        assertEquals(listOf("washington"), parsed.families.map { it.branch })
        assertEquals("washington", parsed.latestBranch)
    }

    @Test
    fun rejectsTextWithoutAFamilyMapping() {
        assertNull(parseReleaseCatalogue("# Docs\n\nNo mapping here."))
    }
}
