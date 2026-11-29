package com.passion.knownow.core.rendering

import com.passion.knownow.core.parsing.DocNormalizer
import com.passion.knownow.core.parsing.FrontmatterParser
import com.passion.knownow.core.parsing.MarkdownToc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * End-to-end validation with 40 real ServiceNow documentation pages plus the six local samples.
 *
 * The flow mirrors the app: the download worker writes each raw page (frontmatter included) to a
 * local file and stores its title in the database; the reader reads that file, strips the
 * frontmatter, normalizes it with the stored title/slug/path, splits it into sections, lifts HTML
 * tables, and only then parses blocks. Every page below goes through those same steps.
 */
class LargeCorpusTest {

    private data class StoredPage(
        val name: String,
        val relativePath: String,
        val localPath: String,
        val title: String,
    )

    /** Simulates `docs/<release>/<slug>/<path>` on disk, written by the download worker. */
    private fun corpus(): List<StoredPage> {
        val fixtures = File("src/test/resources/servicenow-pages")
        assertTrue("missing corpus directory ${fixtures.absolutePath}", fixtures.isDirectory)
        val storage = File(System.getProperty("java.io.tmpdir"), "knownow-corpus-docs")
        storage.mkdirs()

        val sources = fixtures.listFiles { f -> f.extension == "md" }
            ?.sortedBy { it.name }
            .orEmpty()
            .toMutableList()
        listOf(
            "../../sample_glideform.md",
            "../../sample_incident.md",
            "../../sample_riskcalc.md",
            "../../sample_it-service-management_change-management_r_ChangeManagementProperties.md",
            "../../sample_api-reference_index.md",
            "../../sample_glossary_index.md",
        ).forEach { path ->
            val file = File(path)
            if (file.isFile) sources += file
        }

        return sources.map { source ->
            val relativePath = "corpus/${source.name}"
            val target = File(storage, relativePath)
            target.parentFile.mkdirs()
            source.copyTo(target, overwrite = true)
            val (frontmatter, _) = FrontmatterParser.parse(target.readText())
            StoredPage(
                name = source.name,
                relativePath = relativePath,
                localPath = target.absolutePath,
                title = frontmatter["title"] ?: source.name,
            )
        }
    }

    private fun open(page: StoredPage): Triple<String, String, List<MarkdownBlock>> {
        // ReaderViewModel.buildState reads the local file and normalizes with the DB title.
        val raw = File(page.localPath).readText()
        val (frontmatter, body) = FrontmatterParser.parse(raw)
        val normalized = DocNormalizer.normalize(
            body,
            frontmatter["title"] ?: page.title,
            slug = "corpus",
            currentPath = page.relativePath,
        )
        // DownloadWorker indexes the unmodified body for search.
        assertTrue("${page.name}: search text is empty", SearchTextExtractor.extract(body).isNotBlank())

        val blocks = MarkdownToc.sections(normalized).flatMap { section ->
            HtmlTableParser.splitSegments(section.markdown).flatMap { segment ->
                when (segment) {
                    is Segment.Text -> MarkdownAstParser.parseBlocks(segment.content)
                    is Segment.Table -> listOf(MarkdownBlock.Table(segment.model))
                }
            }
        }
        return Triple(normalized, body, blocks)
    }

    private fun collect(nodes: List<InlineNode>): List<InlineNode> = buildList {
        fun addAll(list: List<InlineNode>) {
            list.forEach { node ->
                add(node)
                val children = when (node) {
                    is InlineNode.Strong -> node.children
                    is InlineNode.Emphasis -> node.children
                    is InlineNode.Strikethrough -> node.children
                    is InlineNode.Link -> node.children
                    else -> emptyList()
                }
                addAll(children)
            }
        }
        addAll(nodes)
    }

    @Test
    fun `at least 46 pages are present`() {
        assertTrue("only ${corpus().size} pages", corpus().size >= 46)
    }

    @Test
    fun `every page renders without formatting artefacts`() {
        val problems = mutableListOf<String>()
        corpus().forEach { page ->
            val (normalized, _, blocks) = open(page)

            if (blocks.isEmpty()) problems += "${page.name}: no renderable blocks"
            if (normalized.contains("[Omitted image", ignoreCase = true)) {
                problems += "${page.name}: image placeholder survived normalization"
            }

            val inlines = mutableListOf<InlineNode>()
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        if (block.level !in 1..6) problems += "${page.name}: heading level ${block.level}"
                        inlines += collect(block.inlines)
                    }
                    is MarkdownBlock.Paragraph -> inlines += collect(block.inlines)
                    is MarkdownBlock.ListBlock -> block.items.forEach { item ->
                        inlines += collect(item.blocks.flatMap { b ->
                            when (b) {
                                is MarkdownBlock.Paragraph -> b.inlines
                                is MarkdownBlock.Heading -> b.inlines
                                else -> emptyList()
                            }
                        })
                    }
                    is MarkdownBlock.BlockQuote -> inlines += collect(
                        block.blocks.flatMap { b ->
                            when (b) {
                                is MarkdownBlock.Paragraph -> b.inlines
                                else -> emptyList()
                            }
                        },
                    )
                    is MarkdownBlock.Table -> {
                        val width = block.model.columnCount
                        if (block.model.rows.any { it.size != width }) {
                            problems += "${page.name}: ragged table row"
                        }
                    }
                    else -> Unit
                }
            }

            inlines.filterIsInstance<InlineNode.Text>().forEach { node ->
                if (node.value.contains("**") || node.value.contains("__")) {
                    problems += "${page.name}: literal emphasis marker in [${node.value.take(80)}]"
                }
                if (node.value.contains("&amp;") || node.value.contains("&#")) {
                    problems += "${page.name}: encoded entity in [${node.value.take(80)}]"
                }
            }
            inlines.filterIsInstance<InlineNode.Link>().forEach { link ->
                if (link.destination.isBlank()) problems += "${page.name}: blank link destination"
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `the whole corpus parses in a reasonable time`() {
        val start = System.currentTimeMillis()
        var blocks = 0
        corpus().forEach { blocks += open(it).third.size }
        val millis = System.currentTimeMillis() - start
        assertTrue("parsed $blocks blocks in ${millis}ms", millis < 30_000L)
        assertTrue("only $blocks blocks", blocks > 500)
    }
}
