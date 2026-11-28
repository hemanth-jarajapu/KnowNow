package com.passion.knownow.data.repository

import androidx.room.withTransaction
import com.passion.knownow.core.parsing.TopicIndexParser
import com.passion.knownow.core.parsing.TopicPreview
import com.passion.knownow.data.db.KnowNowDatabase
import com.passion.knownow.data.db.PublicationEntity
import com.passion.knownow.data.db.PublicationStatus
import com.passion.knownow.data.db.ReleaseEntity
import com.passion.knownow.data.db.deleteTopicRows
import com.passion.knownow.data.network.GitHubApi
import com.passion.knownow.data.network.RawApi
import com.passion.knownow.data.network.parseBranches
import com.passion.knownow.data.network.parseDefaultBranch
import com.passion.knownow.data.network.parseReleaseCatalogue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

class DocRepository(
    private val api: GitHubApi,
    private val rawApi: RawApi,
    private val db: KnowNowDatabase,
    private val previewDir: File,
    private val filesDir: File,
) {
    suspend fun syncReleases(owner: String, repo: String) {
        val defaultBranch = runCatching {
            parseDefaultBranch(api.repoRaw(owner, repo))
        }.getOrNull()

        val branches = mutableListOf<com.passion.knownow.data.network.BranchDto>()
        var page = 1
        while (page <= MAX_BRANCH_PAGES) {
            // A malformed page must not abort the whole sync, and a server that ignores the
            // page parameter must not keep the loop running forever.
            val batch = runCatching {
                parseBranches(api.branchesRaw(owner, repo, perPage = 100, page = page))
            }.getOrDefault(emptyList())
            branches += batch
            if (batch.size < 100) break
            page++
        }

        // Not every branch is a documentation release: the repository also keeps release-note
        // branches (mobile, store, other) and working branches. Its llms.txt lists the real
        // product families newest first, so use that as the allowlist rather than guessing
        // from branch names.
        val catalogue = defaultBranch?.let { branch ->
            runCatching { parseReleaseCatalogue(rawApi.getText("$owner/$repo/$branch/llms.txt")) }
                .getOrNull()
        }
        val familyBranches = catalogue?.families?.mapTo(mutableSetOf()) { it.branch }
        val visible = if (!familyBranches.isNullOrEmpty()) {
            branches.filter { it.name in familyBranches }
        } else {
            // The catalogue could not be read. Listing every branch would put release-note and
            // working branches in front of the user, so keep the releases that are already
            // known rather than replacing a good list with a polluted one.
            val known = db.releaseDao().observeAll().first().map { it.name }.toSet()
            branches.filter { it.name in known }
        }
        val latestBranch = catalogue?.latestBranch ?: defaultBranch

        val entities = visible.map { b ->
            ReleaseEntity(
                name = b.name,
                displayName = b.name.replaceFirstChar { it.uppercase() },
                commitSha = b.sha,
                isLatest = b.name == latestBranch,
                syncedAt = System.currentTimeMillis(),
            )
        }
        if (entities.isNotEmpty()) {
            // Replace the catalogue atomically so branches that are no longer documented
            // disappear from Discover. Downloaded topics are untouched; Library derives them
            // from the publications table, not from this list.
            db.withTransaction {
                db.releaseDao().deleteAll()
                db.releaseDao().upsertAll(entities)
            }
        }
    }

    suspend fun deletePublication(pub: PublicationEntity) {
        // Notes survive as detached study material; bookmarks and progress belong to a page
        // that no longer exists. One transaction keeps the database consistent if anything
        // fails midway.
        db.withTransaction {
            db.downloadTaskDao().getForPublication(pub.id)?.let { db.downloadTaskDao().delete(it.id) }
        }
        db.deleteTopicRows(pub.id)
        db.publicationDao().delete(pub.id)
        // The pages live under one topic directory; deleting it after the rows are gone avoids
        // leaving documents that point at files deleted by a failed transaction.
        runCatching { File(filesDir, "docs/${pub.releaseName}/${pub.slug}").deleteRecursively() }
    }

    suspend fun fetchPublications(owner: String, repo: String, release: String): List<PublicationEntity> {
        val text = rawApi.getText("$owner/$repo/$release/llms.txt")
        val regex = Regex("""- \[(.+?)]\((https://raw\.githubusercontent\.com/[^)]+/markdown/([^/]+)/index\.md)\)""")
        val parsed = linkedMapOf<String, String>()
        for (m in regex.findAll(text)) {
            parsed[m.groupValues[3]] = com.passion.knownow.core.parsing.HtmlEntities.plain(m.groupValues[1])
        }

        val dao = db.publicationDao()
        dao.insertAll(parsed.map { (slug, title) ->
            PublicationEntity(releaseName = release, slug = slug, title = title)
        })
        parsed.forEach { (slug, title) -> dao.updateTitle(release, slug, title) }

        // Prune catalogue entries that no longer exist upstream, but never auto-delete a
        // downloaded topic or one that still has an active task: a partial upstream index
        // must not wipe the user's offline library.
        if (parsed.isNotEmpty()) {
            val activeIds = runCatching {
                db.downloadTaskDao().getActive().mapTo(mutableSetOf()) { it.publicationId }
            }.getOrDefault(emptySet())
            val existing = dao.getForRelease(release)
            existing.filter {
                it.slug !in parsed.keys && it.status != PublicationStatus.READY && it.id !in activeIds
            }.forEach { deletePublication(it) }
            // Downloaded topics survive an upstream removal, but the catalogue marks them so
            // Discover/Storage can explain why they are no longer refreshed.
            dao.getForRelease(release).forEach { pub ->
                val removed = pub.slug !in parsed.keys
                if (pub.removedUpstream != removed) dao.setRemovedUpstream(pub.id, removed)
            }
        }

        return dao.getForRelease(release)
    }

    /**
     * Reads a publication's table of contents without downloading it.
     *
     * `markdown/<slug>/index.md` is a nested list of every page with a one-line description,
     * a few hundred kilobytes at most. Fetching it once and keeping a copy in the cache means
     * Discover can describe a topic and list its contents instantly after the first look,
     * instead of the user having to commit to a multi-megabyte download to find out what is in
     * it.
     */
    suspend fun previewIndex(
        owner: String,
        repo: String,
        release: String,
        slug: String,
        maxAgeMs: Long = PREVIEW_TTL_MS,
    ): TopicPreview? = withContext(Dispatchers.IO) {
        val cacheFile = File(previewDir, "${release}__$slug.md")
        val cached = runCatching { if (cacheFile.exists()) cacheFile.readText() else null }.getOrNull()
        val fresh = cached != null && System.currentTimeMillis() - cacheFile.lastModified() < maxAgeMs
        if (cached != null && fresh) return@withContext TopicIndexParser.parse(slug, cached)

        val text = runCatching { rawApi.getText("$owner/$repo/$release/markdown/$slug/index.md") }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
        if (text == null) {
            return@withContext cached?.let { TopicIndexParser.parse(slug, it) }
        }
        runCatching {
            previewDir.mkdirs()
            // A kill mid-write must not leave a truncated index that looks fresh for 24 h.
            val part = File(previewDir, "${cacheFile.name}.part")
            part.writeText(text)
            if (cacheFile.exists()) cacheFile.delete()
            if (!part.renameTo(cacheFile)) {
                part.copyTo(cacheFile, overwrite = true)
                part.delete()
            }
        }
        TopicIndexParser.parse(slug, text)
    }

    private companion object {
        /** A publication's outline changes at most with a release, so a day is plenty. */
        const val PREVIEW_TTL_MS = 24 * 60 * 60 * 1000L

        /** The upstream repository has a handful of branches; this is a safety net. */
        const val MAX_BRANCH_PAGES = 20
    }
}
