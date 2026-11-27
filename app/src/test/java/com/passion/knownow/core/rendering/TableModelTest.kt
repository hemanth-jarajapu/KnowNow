package com.passion.knownow.core.rendering

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TableModelTest {

    @Test
    fun parsesPipeTableWithAlignment() {
        val markdown = """
            | Field | Type | Description |
            |:------|:----:|------------:|
            | Name | string | The name |
            | Count | int | How many |
        """.trimIndent()
        val segments = HtmlTableParser.splitSegments(markdown)
        val table = segments.filterIsInstance<Segment.Table>().single().model
        assertEquals(listOf("Field", "Type", "Description"), table.header)
        assertEquals(2, table.rows.size)
        assertEquals(ColumnAlignment.START, table.alignments[0])
        assertEquals(ColumnAlignment.CENTER, table.alignments[1])
        assertEquals(ColumnAlignment.END, table.alignments[2])
        assertEquals(TableKind.PARAMETERS, table.kind)
    }

    @Test
    fun turnsListMarkersInsideCellsIntoBullets() {
        val html = """
            <table>
              <tr><th>Name</th><th>Description</th></tr>
              <tr><td>Mode</td><td>Valid values:<br>- One<br>- Two</td></tr>
            </table>
        """.trimIndent()
        val table = HtmlTableParser.parse(html)
        assertTrue(table.rows[0][1].contains("• One"))
        assertTrue(table.rows[0][1].contains("• Two"))
    }

    @Test
    fun recognisesHeaderRowWithoutSeparator() {
        val markdown = """
            | Name | Type | Description |
            | cryptoModuleName | String | Module to use. |
        """.trimIndent()
        val table = HtmlTableParser.splitSegments(markdown)
            .filterIsInstance<Segment.Table>().single().model
        assertEquals(listOf("Name", "Type", "Description"), table.header)
        assertEquals(1, table.rows.size)
    }

    @Test
    fun keepsEscapedPipesInsideCells() {
        val markdown = """
            | Expression | Meaning |
            |---|---|
            | a \| b | either a or b |
        """.trimIndent()
        val table = HtmlTableParser.splitSegments(markdown)
            .filterIsInstance<Segment.Table>().single().model
        assertEquals("a | b", table.rows[0][0])
        assertEquals("either a or b", table.rows[0][1])
    }

    @Test
    fun ignoresPipesInsideCodeFence() {
        val markdown = """
            ```sh
            cat a | grep b
            ```
            | A | B |
            |---|---|
            | 1 | 2 |
        """.trimIndent()
        val segments = HtmlTableParser.splitSegments(markdown)
        assertEquals(1, segments.filterIsInstance<Segment.Table>().size)
        val prose = segments.filterIsInstance<Segment.Text>().joinToString("\n\n") { it.content }
        assertTrue(prose.contains("cat a | grep b"))
    }

    @Test
    fun parsesHtmlTableAndConvertsLinks() {
        val html = """
            <table>
              <tr><th>Field</th><th>Description</th></tr>
              <tr><td><b>Name</b></td><td>See <a href="https://example.com/x.md">the guide</a>.</td></tr>
            </table>
        """.trimIndent()
        val table = HtmlTableParser.parse(html)
        assertEquals("**Name**", table.rows[0][0])
        assertTrue(table.rows[0][1].contains("[the guide](https://example.com/x.md)"))
    }

    @Test
    fun parsesTableWithBlankLinesBetweenTags() {
        val markdown = """
            Before.

            <table id="table_mth_p3t_tnb" class="parameters"><thead><tr><th>

            Name

            </th><th>

            Type

            </th><th>

            Description

            </th></tr></thead><tbody><tr><td>

            cryptoModuleName

            </td><td>

            String

            </td><td>

            Module to use.

            </td></tr></tbody></table>

            After.
        """.trimIndent()
        val segments = HtmlTableParser.splitSegments(markdown)
        val tables = segments.filterIsInstance<Segment.Table>()
        assertEquals(1, tables.size)
        assertEquals(3, tables[0].model.header.size)
        assertEquals("Name", tables[0].model.header[0])
        assertEquals(1, tables[0].model.rows.size)
        assertEquals("cryptoModuleName", tables[0].model.rows[0][0])
    }

    @Test
    fun recognisesTheadMadeOfTdCells() {
        val html = """
            <table>
              <thead><tr><td>Name</td><td>Type</td><td>Description</td></tr></thead>
              <tbody><tr><td>cryptoModuleName</td><td>String</td><td>Module to use.</td></tr></tbody>
            </table>
        """.trimIndent()
        val table = HtmlTableParser.parse(html)
        assertEquals(listOf("Name", "Type", "Description"), table.header)
        assertEquals(1, table.rows.size)
        assertEquals("cryptoModuleName", table.rows[0][0])
    }

    @Test
    fun padsColspanCells() {
        val html = """
            <table>
              <tr><th colspan="2">Details</th><th>Value</th></tr>
              <tr><td>A</td><td>B</td><td>C</td></tr>
            </table>
        """.trimIndent()
        val table = HtmlTableParser.parse(html)
        assertEquals(3, table.header.size)
        assertEquals("Details", table.header[0])
        assertEquals("", table.header[1])
        assertEquals("Value", table.header[2])
    }

    @Test
    fun mergesAdjacentTablesWithSameHeader() {
        val markdown = """
            |Field|Description|
            |---|---|
            |A|First|

            |Field|Description|
            |---|---|
            |B|Second|
        """.trimIndent()
        val tables = HtmlTableParser.splitSegments(markdown).filterIsInstance<Segment.Table>()
        assertEquals(1, tables.size)
        assertEquals(2, tables[0].model.rows.size)
    }
}
