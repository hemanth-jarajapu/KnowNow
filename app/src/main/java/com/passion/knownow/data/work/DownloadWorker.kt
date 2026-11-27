package com.passion.knownow.data.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.passion.knownow.core.parsing.FrontmatterParser
import com.passion.knownow.core.parsing.TocParser
import com.passion.knownow.core.rendering.SearchTextExtractor
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.db.DocumentEntity
import com.passion.knownow.data.db.DocumentFtsEntity
import com.passion.knownow.data.db.DownloadState
import com.passion.knownow.data.db.DownloadTaskDao
import com.passion.knownow.data.db.DownloadTaskEntity
import com.passion.knownow.data.network.HttpStatusException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext
import kotlin.random.Random

class DownloadWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    private val db get() = ServiceLocator.database
    private val taskDao: DownloadTaskDao get() = db.downloadTaskDao()
    private val fetcher get() = ServiceLocator.fetcher

    override suspend fun doWork(): Result {
        val taskId = inputData.getLong(KEY_TASK_ID, 0L)
        try {
            if (taskId <= 0L) return Result.failure(workDataOf(KEY_ERROR to "Missing task id"))

            val task = taskDao.getById(taskId) ?: return Result.success()
            if (task.state == DownloadState.PAUSED || task.state == DownloadState.CANCELLED) {
                return Result.success()
            }
            taskDao.setState(taskId, DownloadState.RUNNING)

            return try {
                download(task)
            } catch (e: CancellationException) {
                // Cancelled by pause()/cancel(): the persisted state already reflects intent.
                throw e
            } catch (e: PauseSignal) {
                Result.success(workDataOf(KEY_PROGRESS to e.completed, KEY_TOTAL to e.total))
            } catch (e: Exception) {
                val message = e.message ?: "Download failed"
                taskDao.markFailed(taskId, message)
                val attempts = taskDao.getById(taskId)?.attempts ?: 1
                if (attempts < MAX_ATTEMPTS) {
                    // Leave the row FAILED while WorkManager applies its own backoff. Setting
                    // it to QUEUED here would let pump() enqueue a replacement immediately and
                    // throw away that backoff.
                    Result.retry()
                } else {
                    Result.failure(workDataOf(KEY_ERROR to message))
                }
            }
        } finally {
            runCatching { ServiceLocator.downloadRepository.onTaskSettled(taskId) }
        }
    }

    private suspend fun download(task: DownloadTaskEntity): Result {
        val indexPath = "$RAW_BASE/${OWNER}/${REPO}/${task.releaseName}/markdown/${task.slug}/index.md"
        val indexText = fetcher.get(indexPath, forceRefresh = task.forceRefresh)

        val toc = TocParser.parse(indexText)
            .map { it.copy(url = it.url.substringBefore('#').substringBefore('?')) }
            .filter { it.url.contains("/markdown/${task.slug}/") }
            .distinctBy { it.url }
        if (toc.isEmpty()) throw IllegalStateException("Empty table of contents for ${task.slug}")

        val parents = parentPaths(toc, task.slug)
        val total = toc.size
        // A resumed run counts pages again, so showing the previous run's completed count
        // would make the bar jump backwards on the first progress write.
        taskDao.updateProgress(task.id, total, 0, 0L)

        val baseDir = File(applicationContext.filesDir, "docs/${task.releaseName}/${task.slug}")
        val semaphore = Semaphore(PARALLELISM)
        val completed = AtomicInteger(0)
        val bytes = AtomicLong(0L)
        val skipped = AtomicInteger(0)
        // One read of the existing rows instead of a query per page: a 2,000-page topic used
        // to make 2,000 small Room round-trips while downloads were already competing for IO.
        val existingDocs = runCatching {
            db.documentDao().getAllForPublication(task.publicationId).associateBy { it.relativePath }
        }.getOrDefault(emptyMap())
        val bodies = ConcurrentHashMap<String, String>(total)

        val docs = coroutineScope {
            toc.mapIndexed { index, entry ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        coroutineContext.ensureActive()
                        val doneBefore = completed.get()
                        // A pause pressed from the tray should stop promptly, but checking the
                        // database for every page turns a fast LAN download into a Room benchmark.
                        if (doneBefore % STATE_CHECK_EVERY == 0) checkState(task.id, doneBefore, total)

                        val relative = entry.url.substringAfter("/markdown/${task.slug}/")
                        val target = File(baseDir, relative)
                        // A TOC entry is remote input. Never let a `../` segment write outside
                        // the topic directory.
                        val canonicalTarget = runCatching { target.canonicalPath }.getOrNull()
                        val canonicalBase = runCatching { baseDir.canonicalPath }.getOrNull()
                        if (relative.isBlank() || relative.contains("..") || canonicalTarget == null ||
                            canonicalBase == null ||
                            !canonicalTarget.startsWith(canonicalBase + File.separator)
                        ) {
                            skipped.incrementAndGet()
                            completed.incrementAndGet()
                            return@withPermit null
                        }
                        val exists = target.exists() && target.length() > 0L
                        val fetchedBytes = if (!exists || task.forceRefresh) {
                            fetchDocument(entry.url, target, task.forceRefresh)
                        } else {
                            0L
                        }
                        if (fetchedBytes > 0L) bytes.addAndGet(fetchedBytes)

                        val entity = if (fetchedBytes < 0L) {
                            // The catalogue lists pages that are published in the TOC but
                            // missing from the release branch. Drop stale copies and move on
                            // instead of failing the whole topic.
                            skipped.incrementAndGet()
                            if (target.exists()) target.delete()
                            null
                        } else {
                            val content = runCatching { target.readText() }.getOrNull()
                            if (content.isNullOrBlank()) {
                                // Fetch reported success but nothing landed on disk (or the
                                // response was empty). Registering the page would create a
                                // document that cannot be opened, so skip it instead.
                                skipped.incrementAndGet()
                                runCatching { if (target.exists()) target.delete() }
                                null
                            } else {
                                val (fm, body) = FrontmatterParser.parse(content)
                                bodies[relative] = SearchTextExtractor.extract(body)
                                val hash = sha256(body)
                                val existing = existingDocs[relative]

                                DocumentEntity(
                                    id = existing?.id ?: 0L,
                                    publicationId = task.publicationId,
                                    title = fm["title"] ?: entry.title.ifBlank { relative.substringBeforeLast('.') },
                                    description = fm["description"] ?: entry.description,
                                    relativePath = relative,
                                    localPath = target.absolutePath,
                                    canonicalUrl = fm["canonical_url"],
                                    lastUpdated = fm["last_updated"],
                                    readingTimeMinutes = fm["reading_time_minutes"]?.toIntOrNull(),
                                    topicType = fm["topic_type"],
                                    sortOrder = index,
                                    parentPath = parents[relative],
                                    contentHash = hash,
                                )
                            }
                        }

                        val done = completed.incrementAndGet()
                        // Progress writes are throttled: with eight pages in flight these
                        // used to hammer Room and re-emit the download tray on every page.
                        if (done == total || done % PROGRESS_EVERY == 0) {
                            taskDao.updateProgress(task.id, total, done, bytes.get())
                            setProgress(
                                workDataOf(
                                    KEY_PROGRESS to done,
                                    KEY_TOTAL to total,
                                    KEY_SKIPPED to skipped.get(),
                                )
                            )
                        }
                        entity
                    }
                }
            }.awaitAll().filterNotNull()
        }

        if (docs.isEmpty()) throw IllegalStateException("No documents could be downloaded for ${task.slug}")

        val uniqueDocs = docs.distinctBy { it.relativePath }
        db.documentDao().upsertAll(uniqueDocs)

        // Re-read once to learn the generated ids, then prune pages that disappeared upstream
        // and write the search index from the bodies we already have in memory.
        val stored = db.documentDao().getAllForPublication(task.publicationId)
        val byPath = stored.associateBy { it.relativePath }
        val keep = uniqueDocs.mapTo(HashSet()) { it.relativePath }
        val stale = stored.filter { it.relativePath !in keep }
        if (stale.isNotEmpty()) {
            stale.forEach { doc ->
                runCatching { db.noteDao().markOrphaned(doc.id) }
                doc.localPath?.let { path -> runCatching { File(path).delete() } }
            }
            val staleIds = stale.map { it.id }
            db.bookmarkDao().deleteByDocumentIds(staleIds)
            db.readingProgressDao().deleteByIds(staleIds)
            db.documentDao().deleteByIds(staleIds)
            db.documentFtsDao().deleteByIds(staleIds)
        }

        val ftsRows = uniqueDocs.mapNotNull { doc ->
            val id = byPath[doc.relativePath]?.id ?: return@mapNotNull null
            DocumentFtsEntity(
                documentId = id,
                title = doc.title,
                description = doc.description.orEmpty(),
                body = bodies[doc.relativePath].orEmpty(),
            )
        }
        ftsRows.chunked(FTS_CHUNK).forEach { chunk -> db.documentFtsDao().upsertAll(chunk) }

        val totalBytes = uniqueDocs.sumOf { doc ->
            doc.localPath?.let { runCatching { File(it).length() }.getOrDefault(0L) } ?: 0L
        }
        db.publicationDao().markReady(
            id = task.publicationId,
            at = System.currentTimeMillis(),
            count = uniqueDocs.size,
            bytes = totalBytes,
        )
        // Finish on the real page count, not the TOC count (which includes retired pages).
        taskDao.updateProgress(task.id, uniqueDocs.size, uniqueDocs.size, totalBytes)
        taskDao.clearForceRefresh(task.id)
        taskDao.setState(task.id, DownloadState.COMPLETED)
        return Result.success(
            workDataOf(
                KEY_PROGRESS to uniqueDocs.size,
                KEY_TOTAL to total,
                KEY_SKIPPED to skipped.get(),
            )
        )
    }

    /**
     * Downloads one page. Returns bytes written, or -1 when the page is gone (404/410) or
     * keeps failing after [DOC_ATTEMPTS]. Page-level problems must never abort the topic.
     */
    private suspend fun fetchDocument(url: String, target: File, forceRefresh: Boolean): Long {
        var attempt = 0
        while (true) {
            try {
                return fetcher.downloadToFile(url, target, forceRefresh)
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpStatusException) {
                // 404/410: page retired upstream. Other 4xx are almost always permanent too,
                // except auth/rate-limit responses, which deserve a retry rather than silently
                // producing a topic with pages missing.
                if (e.code in 400..499 && e.code != 401 && e.code != 403 && e.code != 429) return -1L
                if (++attempt >= DOC_ATTEMPTS) return -1L
            } catch (e: IOException) {
                if (++attempt >= DOC_ATTEMPTS) return -1L
            }
            // Jitter stops eight workers from retrying in lockstep after a network blip.
            delay(350L * attempt + Random.nextLong(0L, 250L))
        }
    }

    private suspend fun checkState(taskId: Long, completed: Int, total: Int) {
        val state = taskDao.getById(taskId)?.state
        if (state == DownloadState.PAUSED || state == DownloadState.CANCELLED) {
            throw PauseSignal(completed, total)
        }
    }

    /** Maps each page to the nearest earlier heading path, for topic grouping. */
    private fun parentPaths(toc: List<com.passion.knownow.core.parsing.TocEntry>, slug: String): Map<String, String> {
        val parents = HashMap<String, String>(toc.size)
        val stack = ArrayDeque<Pair<Int, String>>()
        toc.forEach { entry ->
            while (stack.isNotEmpty() && stack.last().first >= entry.depth) stack.removeLast()
            val path = entry.url.substringAfter("/markdown/$slug/", "")
            if (path.isNotBlank()) {
                parents[path] = stack.lastOrNull()?.second.orEmpty()
                stack.addLast(entry.depth to path)
            }
        }
        return parents
    }

    private fun sha256(s: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private class PauseSignal(val completed: Int, val total: Int) : Exception("Paused")

    companion object {
        const val KEY_TASK_ID = "taskId"
        const val KEY_OWNER = "owner"
        const val KEY_REPO = "repo"
        const val KEY_RELEASE = "release"
        const val KEY_PUBLICATION_ID = "publicationId"
        const val KEY_SLUG = "slug"
        const val KEY_PROGRESS = "progress"
        const val KEY_TOTAL = "total"
        const val KEY_SKIPPED = "skipped"
        const val KEY_ERROR = "error"

        private const val OWNER = "ServiceNow"
        private const val REPO = "ServiceNowDocs"
        private const val RAW_BASE = "https://raw.githubusercontent.com"
        private const val PARALLELISM = 8
        private const val DOC_ATTEMPTS = 3
        private const val MAX_ATTEMPTS = 3
        private const val STATE_CHECK_EVERY = 8
        private const val PROGRESS_EVERY = 4
        private const val FTS_CHUNK = 200
    }
}
