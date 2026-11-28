package com.passion.knownow.data.work

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.room.withTransaction
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.passion.knownow.core.common.Logger
import com.passion.knownow.core.parsing.FrontmatterParser
import com.passion.knownow.core.parsing.TocParser
import com.passion.knownow.core.rendering.SearchTextExtractor
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.DocsSourceConfig
import com.passion.knownow.data.db.DocumentEntity
import com.passion.knownow.data.db.DocumentFtsEntity
import com.passion.knownow.data.db.DownloadState
import com.passion.knownow.data.db.DownloadTaskDao
import com.passion.knownow.data.db.DownloadTaskEntity
import com.passion.knownow.data.db.KnowNowDatabase
import com.passion.knownow.data.db.PublicationStatus
import com.passion.knownow.data.db.deleteDocumentRows
import com.passion.knownow.data.network.HttpStatusException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.IOException
import java.util.Collections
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
        // A WorkManager retry still owns its concurrency slot; otherwise pump() can start a
        // fourth download while the retry is pending.
        var keepSlot = false
        try {
            if (taskId <= 0L) return Result.failure(workDataOf(KEY_ERROR to "Missing task id"))

            val task = taskDao.getById(taskId) ?: return Result.success()
            if (task.state == DownloadState.PAUSED || task.state == DownloadState.CANCELLED) {
                return Result.success()
            }
            taskDao.setState(taskId, DownloadState.RUNNING)
            taskDao.updateSkipped(taskId, 0, null)

            return try {
                download(task)
            } catch (e: CancellationException) {
                // Cancelled by pause()/cancel(): the persisted state already reflects intent.
                throw e
            } catch (e: PauseSignal) {
                Result.success(workDataOf(KEY_PROGRESS to e.completed, KEY_TOTAL to e.total))
            } catch (e: Exception) {
                val message = e.message ?: "Download failed"
                Logger.error("Download for ${task.slug} failed: $message", e)
                taskDao.markFailed(taskId, message)
                val attempts = taskDao.getById(taskId)?.attempts ?: 1
                if (attempts < MAX_ATTEMPTS) {
                    // Leave the row FAILED while WorkManager applies its own backoff. Setting
                    // it to QUEUED here would let pump() enqueue a replacement immediately and
                    // throw away that backoff.
                    keepSlot = true
                    Result.retry()
                } else {
                    Result.failure(workDataOf(KEY_ERROR to message))
                }
            }
        } finally {
            runCatching { ServiceLocator.downloadRepository.onTaskSettled(taskId, keepSlot) }
        }
    }

    private suspend fun download(task: DownloadTaskEntity): Result {
        // Become a foreground service before the first byte: the index can be a few hundred
        // kilobytes, and a worker that is still not foreground after ten minutes is killed.
        enterForeground(task, 0, 0, 0)
        val indexPath = "${DocsSourceConfig.RAW_BASE}/${DocsSourceConfig.OWNER}/${DocsSourceConfig.REPO}/${task.releaseName}/markdown/${task.slug}/index.md"
        val indexText = fetcher.get(indexPath, forceRefresh = task.forceRefresh)

        val toc = TocParser.parse(indexText)
            .map { it.copy(url = it.url.substringBefore('#').substringBefore('?')) }
            .filter { it.url.contains("/markdown/${task.slug}/") }
            .distinctBy { it.url }
        if (toc.isEmpty()) throw IllegalStateException("Empty table of contents for ${task.slug}")

        val existingDocs = runCatching {
            db.documentDao().getAllForPublication(task.publicationId)
        }.getOrDefault(emptyList())
        val existingByPath = existingDocs.associateBy { it.relativePath }
        val publication = runCatching {
            db.publicationDao().getById(task.publicationId)
        }.getOrNull()

        // A refresh must not replace a healthy offline topic with a truncated upstream
        // table of contents. The old copy stays on disk until the user explicitly retries.
        if (publication?.status == PublicationStatus.READY &&
            existingDocs.size >= MIN_GUARD_PAGES &&
            toc.size < existingDocs.size * SHRINK_GUARD_RATIO
        ) {
            throw IllegalStateException(
                "Upstream contents shrank from ${existingDocs.size} to ${toc.size} pages; " +
                    "keeping the local copy"
            )
        }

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
        val skippedPaths = Collections.synchronizedList(mutableListOf<String>())
        // Pages whose refresh failed but whose previous copy is still readable. They stay in
        // the topic instead of being deleted because of a transient network failure.
        val retained = Collections.synchronizedSet(mutableSetOf<String>())
        val writer = DocumentBatchWriter(db)

        fun noteSkip(path: String) {
            skipped.incrementAndGet()
            if (skippedPaths.size < MAX_SKIPPED_RECORDS) skippedPaths.add(path)
        }

        coroutineScope {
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
                        if (relative.isBlank() || escapesTopic(relative) || canonicalTarget == null ||
                            canonicalBase == null ||
                            !canonicalTarget.startsWith(canonicalBase + File.separator)
                        ) {
                            // The index points somewhere that can never be written safely.
                            // That is a broken entry, not a page the user failed to download.
                            completed.incrementAndGet()
                            return@withPermit
                        }

                        val exists = target.exists() && target.length() > 0L
                        val fetched = if (!exists || task.forceRefresh) {
                            fetchDocument(entry.url, target, task.forceRefresh)
                        } else {
                            PageFetch(0L)
                        }

                        if (fetched.failure != null) {
                            val keepsOldCopy = exists && existingByPath[relative] != null &&
                                target.length() > 0L
                            if (keepsOldCopy) {
                                retained.add(relative)
                            } else if (fetched.permanent) {
                                // The index still lists this page but upstream returns 404/410.
                                // It is retired, not a page the user failed to download.
                                runCatching { if (target.exists()) target.delete() }
                            } else {
                                noteSkip(relative)
                                runCatching { if (target.exists()) target.delete() }
                            }
                        } else {
                            if (fetched.bytes > 0L) bytes.addAndGet(fetched.bytes)
                            val content = runCatching { target.readText() }.getOrNull()
                            if (content.isNullOrBlank()) {
                                noteSkip(relative)
                                runCatching { if (target.exists()) target.delete() }
                            } else {
                                val (fm, body) = FrontmatterParser.parse(content)
                                val existing = existingByPath[relative]
                                val entity = DocumentEntity(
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
                                )
                                writer.submit(entity, SearchTextExtractor.extract(body))
                            }
                        }

                        val done = completed.incrementAndGet()
                        // Progress writes are throttled: with eight pages in flight these
                        // used to hammer Room and re-emit the download tray on every page.
                        if (done == total || done % PROGRESS_EVERY == 0) {
                            taskDao.updateProgress(task.id, total, done, bytes.get())
                            enterForeground(task, done, total, skipped.get())
                            setProgress(
                                workDataOf(
                                    KEY_PROGRESS to done,
                                    KEY_TOTAL to total,
                                    KEY_SKIPPED to skipped.get(),
                                )
                            )
                        }
                    }
                }
            }.awaitAll()
            writer.finish()
        }

        val uniqueDocs = writer.documents.distinctBy { it.relativePath }
        val keep = buildSet {
            uniqueDocs.mapTo(this) { it.relativePath }
            addAll(retained)
        }
        if (keep.isEmpty()) throw IllegalStateException("No documents could be downloaded for ${task.slug}")

        val stored = db.documentDao().getAllForPublication(task.publicationId)
        val stale = stored.filter { it.relativePath !in keep }
        val keptDocs = stored.filter { it.relativePath in keep }

        // A cancel that landed while the pages were downloading has to win: the files are
        // already gone, so the topic must not be marked ready.
        val taskState = taskDao.getById(task.id)?.state
        if (taskState != DownloadState.RUNNING) {
            throw CancellationException("Download ${task.id} was $taskState before it finished")
        }

        val totalBytes = keptDocs.sumOf { doc ->
            doc.localPath?.let { runCatching { File(it).length() }.getOrDefault(0L) } ?: 0L
        }
        val missing = skipped.get()
        val pathSummary = skippedPaths.joinToString("\n").takeIf { it.isNotBlank() }
        val now = System.currentTimeMillis()

        db.withTransaction {
            // Re-read the task inside the transaction: cancelling a download is allowed to
            // land while the pages were still arriving, and a cancelled topic must not be
            // published as offline-ready.
            val current = taskDao.getById(task.id)?.state
            if (current != DownloadState.RUNNING) {
                throw CancellationException("Download ${task.id} is $current")
            }
            // Stale rows must commit with markReady; deleting them outside the transaction
            // could leave a READY topic whose count and files disagree after a late cancel.
            db.deleteDocumentRows(stale.map { it.id })
            db.publicationDao().markReady(
                id = task.publicationId,
                at = now,
                count = keptDocs.size,
                bytes = totalBytes,
                missingPages = missing,
            )
            // Finish on the real page count, not the TOC count (which includes retired pages).
            taskDao.updateProgress(task.id, keptDocs.size, keptDocs.size, totalBytes)
            taskDao.updateSkipped(task.id, missing, pathSummary)
            taskDao.clearForceRefresh(task.id)
            taskDao.setState(task.id, DownloadState.COMPLETED)
        }
        // Files are removed only after the database commit: a failed transaction can leave an
        // orphaned file for the next refresh, but never a READY topic with missing pages.
        stale.forEach { doc ->
            doc.localPath?.let { path -> runCatching { File(path).delete() } }
        }
        return Result.success(
            workDataOf(
                KEY_PROGRESS to keptDocs.size,
                KEY_TOTAL to total,
                KEY_SKIPPED to missing,
            )
        )
    }

    /**
     * Downloads one page. A failure is described instead of collapsed into -1 so the task can
     * distinguish a retired page from rate limiting and from a transient network error.
     */
    private suspend fun fetchDocument(url: String, target: File, forceRefresh: Boolean): PageFetch {
        var attempt = 0
        while (true) {
            try {
                return PageFetch(fetcher.downloadToFile(url, target, forceRefresh))
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpStatusException) {
                // 404/410 and most 4xx are permanent; auth and rate-limit responses deserve
                // retries so a token blip does not silently hollow out the topic.
                if (e.code in 400..499 && e.code != 401 && e.code != 403 && e.code != 408 && e.code != 429) {
                    return PageFetch(-1L, "HTTP ${e.code}", permanent = true)
                }
                if (++attempt >= DOC_ATTEMPTS) return PageFetch(-1L, "HTTP ${e.code}")
            } catch (e: IOException) {
                if (++attempt >= DOC_ATTEMPTS) return PageFetch(-1L, e.message ?: "network error")
            }
            // Jitter stops eight workers from retrying in lockstep after a network blip.
            delay(350L * attempt + Random.nextLong(0L, 250L))
        }
    }

    /**
     * True when a relative path tries to climb out of the topic directory. Only a path
     * *segment* named `..` escapes; a file called `api..md` is perfectly ordinary.
     */
    private fun escapesTopic(relative: String): Boolean =
        relative.split('/').any { it == ".." }

    private suspend fun enterForeground(
        task: DownloadTaskEntity,
        completed: Int,
        total: Int,
        skipped: Int,
    ) {
        val notification = DownloadNotifications.build(
            context = applicationContext,
            taskId = task.id,
            title = task.title,
            completed = completed,
            total = total,
            skipped = skipped,
        )
        // A denied POST_NOTIFICATIONS permission must not abort the download itself.
        runCatching {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            setForeground(
                ForegroundInfo(
                    DownloadNotifications.notificationId(task.id),
                    notification,
                    type,
                )
            )
        }
    }

    private suspend fun checkState(taskId: Long, completed: Int, total: Int) {
        val state = taskDao.getById(taskId)?.state
        // A missing row means the task was cancelled and removed while it was running.
        if (state == null || state == DownloadState.PAUSED || state == DownloadState.CANCELLED) {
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

    private data class PageFetch(
        val bytes: Long,
        val failure: String? = null,
        val permanent: Boolean = false,
    )

    private class PauseSignal(val completed: Int, val total: Int) : Exception("Paused")

    /**
     * Upserts pages and their search rows in bounded batches. Keeping only a batch in memory
     * is what makes a 2,000-page topic feasible: the previous shape retained every page body
     * until the whole download finished.
     */
    private class DocumentBatchWriter(
        private val db: KnowNowDatabase,
    ) {
        private val mutex = Mutex()
        private val pending = mutableListOf<DocumentEntity>()
        private val pendingText = mutableListOf<String>()
        private val saved = mutableListOf<DocumentEntity>()

        val documents: List<DocumentEntity> get() = saved

        suspend fun submit(entity: DocumentEntity, body: String) {
            mutex.withLock {
                pending += entity
                pendingText += body
                if (pending.size >= FTS_BATCH) flushLocked()
            }
        }

        suspend fun finish() {
            mutex.withLock { flushLocked() }
        }

        private suspend fun flushLocked() {
            if (pending.isEmpty()) return
            val entities = pending.toList()
            val texts = pendingText.toList()
            pending.clear()
            pendingText.clear()

            db.withTransaction {
                val ids = db.documentDao().upsertAll(entities)
                val fts = entities.mapIndexedNotNull { index, entity ->
                    val insertedId = ids.getOrNull(index)?.takeIf { it > 0L }
                        ?: entity.id.takeIf { it > 0L }
                        ?: return@mapIndexedNotNull null
                    DocumentFtsEntity(
                        documentId = insertedId,
                        title = entity.title,
                        description = entity.description.orEmpty(),
                        body = texts[index],
                    )
                }
                if (fts.isNotEmpty()) db.documentFtsDao().upsertAll(fts)
            }
            saved += entities
        }
    }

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

        private const val PARALLELISM = 8
        private const val DOC_ATTEMPTS = 3
        private const val MAX_ATTEMPTS = 3
        private const val STATE_CHECK_EVERY = 8
        private const val PROGRESS_EVERY = 4
        private const val FTS_BATCH = 100
        private const val MAX_SKIPPED_RECORDS = 100
        private const val MIN_GUARD_PAGES = 50
        private const val SHRINK_GUARD_RATIO = 0.7f
    }
}
