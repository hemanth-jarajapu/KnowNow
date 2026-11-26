package com.passion.knownow.core.parsing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownTocTest {

    @Test
    fun neverSplitsAnHtmlTableAcrossChunks() {
        val rows = (1..120).joinToString("\n\n") {
            "<tr><td>\n\nField $it\n\n</td><td>\n\nA value that is long enough to make the section exceed the chunk cap.\n\n</td></tr>"
        }
        val body = """
            # Big page

            <table id="fields"><thead><tr><th>

            Name

            </th><th>

            Description

            </th></tr></thead><tbody>

            $rows

            </tbody></table>

            Trailing prose.
        """.trimIndent()
        val sections = MarkdownToc.sections(body)
        val joined = sections.joinToString("\n\n") { it.markdown }
        assertTrue(joined.contains("<table"))
        assertTrue(joined.contains("</table>"))
        assertEquals(1, joined.split("<table").size - 1)
        assertEquals(1, joined.split("</table").size - 1)
    }

    @Test
    fun splitsAtHeadingsAndKeepsThem() {
        val body = "# One\n\nA\n\n## Two\n\nB"
        val sections = MarkdownToc.sections(body)
        assertEquals(2, sections.size)
        assertEquals("One", sections[0].title)
        assertEquals("Two", sections[1].title)
    }
}
