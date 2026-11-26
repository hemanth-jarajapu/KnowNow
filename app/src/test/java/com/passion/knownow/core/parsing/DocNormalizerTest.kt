package com.passion.knownow.core.parsing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocNormalizerTest {

    @Test
    fun rewritesHtmlAnchorIntoSiteReference() {
        val body = """See <a href="https://www.servicenow.com/docs/r/ea/workspace.html">the workspace</a>."""
        val out = DocNormalizer.normalize(body, "Title", "ea", "index.md")
        assertTrue(out.contains("knn://doc/ea/workspace.md"))
        assertFalse(out.contains("servicenow.com"))
    }

    @Test
    fun rewritesAnchorsInsideHtmlTables() {
        val body = """
            <table>
              <tr><td>Field</td><td><a href="https://www.servicenow.com/docs/r/ea/workspace.html">Workspace</a></td></tr>
            </table>
        """.trimIndent()
        val out = DocNormalizer.normalize(body, "Title", "ea", "index.md")
        assertTrue(out.contains("knn://doc/ea/workspace.md"))
        assertTrue(out.contains("<table>"))
    }

    @Test
    fun keepsNestedParensInExternalLink() {
        val body = "See [Wikipedia](https://en.wikipedia.org/wiki/Service_(disambiguation))."
        val out = DocNormalizer.normalize(body, "Title", "ea", "index.md")
        assertTrue(out.contains("https://en.wikipedia.org/wiki/Service_(disambiguation)"))
    }

    @Test
    fun resolvesRelativeLinksAtDepth() {
        val body = "[Sibling](../forms/field.md) and [Here](./same.md)"
        val out = DocNormalizer.normalize(body, "Title", "ea", "reference/index.md")
        assertTrue(out.contains("knn://doc/ea/forms/field.md"))
        assertTrue(out.contains("knn://doc/ea/reference/same.md"))
    }

    @Test
    fun decodesEntitiesAndStripsOmittedPlaceholders() {
        val body = "A &amp; B [Omitted image \"x\"] \\(CI\\)"
        val out = DocNormalizer.normalize(body, null)
        assertEquals("A & B (CI)", out.replace(Regex("\\s+"), " ").trim())
    }

    @Test
    fun leavesCodeFencesAlone() {
        val body = """
            ```md
            [x](https://www.servicenow.com/docs/r/ea/workspace.html)
            ```
        """.trimIndent()
        val out = DocNormalizer.normalize(body, null, "ea", "index.md")
        assertTrue(out.contains("servicenow.com"))
        assertFalse(out.contains("knn://doc/"))
    }

    @Test
    fun buildsPublishedUrlFromRelativePath() {
        assertEquals(
            "https://www.servicenow.com/docs/r/ea/workspace.html",
            DocNormalizer.webUrl("ea", "workspace.md"),
        )
    }

    @Test
    fun doesNotConfuseTwoLetterTopicSlug() {
        val reference = DocNormalizer.webDocReference("https://www.servicenow.com/docs/r/ea/workspace.html")
        assertEquals("ea" to "workspace.md", reference)
    }
}
