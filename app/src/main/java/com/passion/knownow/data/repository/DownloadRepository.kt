package com.passion.knownow.data.repository

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.passion.knownow.data.DocsSourceConfig
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.db.DownloadState
import com.passion.knownow.data.db.DownloadTaskEntity
import com.passion.knownow.data.db.KnowNowDatabase
import com.passion.knownow.data.db.PublicationEntity
import com.passion.knownow.data.db.PublicationStatus
import com.passion.knownow.data.db.deleteTopicRows
import com.passion.knownow.data.network.HttpFetcher
import com.passion.knownow.data.work.DownloadWorker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * Owns the download queue. Tasks are persisted in Room; a small number of downloads are
 * handed to WorkManager at a time so a large batch does not flood the network or the device.
 */
class DownloadRepository(
    private val context: Context,
    private val db: KnowNowDatabase,
    private val workManager: WorkManager,
    private val fetcher: HttpFetcher,
) {
    val tasks: Flow<List<DownloadTaskEntity>> = db.downloadTaskDao().observeAll()
    val activeTasks: Flow<List<DownloadTaskEntity>> = db.downloadTaskDao().observeActive()

    private val mutex = Mutex()
    private val inFlight = mutableSetOf<Long>()

    /**
     * Requeues a task whose row still says RUNNING but whose WorkManager job is gone: a
     * process kill leaves the row behind and the queue would otherwise stall at 0%.
     *
     * Only rows without a live job are touched. The sweep runs from the application start-up,
     * never from the worker itself, so a running download cannot cancel its own job.
     */
    suspend fun recoverStuckTasks() {
        runCatching {
            db.downloadTaskDao().getRunning().forEach { task ->
                val alive = workManager.getWorkInfosForUniqueWorkFlow(tag(task.id))
                    .first()
                    .any { !it.state.isFinished }
                if (!alive) db.downloadTaskDao().requeueRunning(task.id)
            }
        }
        pump()
    }

    suspend fun enqueue(publications: List<PublicationEntity>, refresh: Boolean = false) {
        // The queue is mutated from the UI and from the worker's completion callback at the
        // same time; without the lock two taps could both insert and trip the unique index
        // on publicationId, which used to crash the app mid-download.
        mutex.withLock {
            publications.forEach { pub ->
                val existing = db.downloadTaskDao().getForPublication(pub.id)
                if (existing == null) {
                    db.downloadTaskDao().insert(
                        DownloadTaskEntity(
                            publicationId = pub.id,
                            releaseName = pub.releaseName,
                            slug = pub.slug,
                            title = pub.title,
                            forceRefresh = refresh,
                        )
                    )
                } else {
                    when (existing.state) {
                        DownloadState.QUEUED, DownloadState.RUNNING -> Unit
                        DownloadState.PAUSED -> db.downloadTaskDao().setState(existing.id, DownloadState.QUEUED)
                        DownloadState.COMPLETED -> if (refresh) db.downloadTaskDao().resetForRefresh(existing.id)
                        else -> db.downloadTaskDao().resetForQueue(existing.id)
                    }
                }
            }
        }
        pump()
    }

    suspend fun refresh(pub: PublicationEntity) {
        val existing = db.downloadTaskDao().getForPublication(pub.id)
        if (existing == null) {
            enqueue(listOf(pub), refresh = true)
        } else {
            db.downloadTaskDao().resetForRefresh(existing.id)
            mutex.withLock { inFlight.remove(existing.id) }
            // Let the queue decide how many refreshes run at once instead of bypassing the
            // concurrency cap with a direct enqueue.
            pump()
        }
    }

    suspend fun pause(id: Long) {
        val task = db.downloadTaskDao().getById(id) ?: return
        if (task.state == DownloadState.COMPLETED) return
        db.downloadTaskDao().setState(id, DownloadState.PAUSED)
        mutex.withLock { inFlight.remove(id) }
        workManager.cancelUniqueWork(tag(id))
        pump()
    }

    suspend fun resume(id: Long) {
        db.downloadTaskDao().getById(id) ?: return
        db.downloadTaskDao().setState(id, DownloadState.QUEUED)
        pump()
    }

    /** Re-runs a task without touching files that already downloaded successfully. */
    suspend fun retry(id: Long) {
        db.downloadTaskDao().getById(id) ?: return
        db.downloadTaskDao().resetForQueue(id)
        pump()
    }

    /** Re-attempts pages that a completed download had to skip. */
    suspend fun retryMissing(publicationId: Long) {
        val task = db.downloadTaskDao().getForPublication(publicationId) ?: return
        // A refresh that failed leaves forceRefresh set, which would make this re-download
        // every page instead of only the ones that are still missing.
        db.downloadTaskDao().resetForMissingRetry(task.id)
        pump()
    }

    suspend fun cancel(id: Long) {
        val task = db.downloadTaskDao().getById(id)
        db.downloadTaskDao().setState(id, DownloadState.CANCELLED)
        mutex.withLock { inFlight.remove(id) }
        workManager.cancelUniqueWork(tag(id))
        // Removing the row is what tells a worker that is still finishing that its result is
        // no longer wanted: the worker re-reads the row before it commits.
        db.downloadTaskDao().delete(id)
        task?.let { discardPartialTopic(it) }
        pump()
    }

    /**
     * A cancelled download must not leave half a topic behind: the files are deleted, the page
     * rows go with them and the publication stops claiming to be offline-ready.
     */
    private suspend fun discardPartialTopic(task: DownloadTaskEntity) {
        val publication = db.publicationDao().getById(task.publicationId)
        // Cancelling a refresh must not throw away the copy that is already readable. Only
        // a topic that was never fully downloaded owns the files under its directory.
        if (publication == null || publication.status != PublicationStatus.READY) {
            db.deleteTopicRows(task.publicationId)
            db.publicationDao().markNotDownloaded(task.publicationId)
            deleteTopicFiles(File(context.filesDir, "docs/${task.releaseName}/${task.slug}"))
        }
    }

    /** Cancels the task for a topic, if one exists. Used before deleting downloaded content. */
    suspend fun cancelForPublication(publicationId: Long) {
        val task = db.downloadTaskDao().getForPublication(publicationId) ?: return
        cancel(task.id)
    }

    suspend fun pauseAll() {
        db.downloadTaskDao().getActive()
            .filter { it.state == DownloadState.QUEUED || it.state == DownloadState.RUNNING }
            .forEach {
                db.downloadTaskDao().setState(it.id, DownloadState.PAUSED)
                workManager.cancelUniqueWork(tag(it.id))
            }
        mutex.withLock { inFlight.clear() }
    }

    suspend fun resumeAll() {
        db.downloadTaskDao().getActive()
            .filter { it.state == DownloadState.PAUSED || it.state == DownloadState.FAILED }
            .forEach { db.downloadTaskDao().setState(it.id, DownloadState.QUEUED) }
        pump()
    }

    /** Recreates queued work after the metered-network preference changes. */
    suspend fun requeueQueuedForNetworkChange() {
        db.downloadTaskDao().getQueued().forEach { task ->
            workManager.cancelUniqueWork(tag(task.id))
            enqueueTask(task, ExistingWorkPolicy.REPLACE)
        }
    }

    suspend fun cancelAll() {
        db.downloadTaskDao().getActive().forEach { cancelTask(it) }
        mutex.withLock { inFlight.clear() }
    }

    suspend fun clearFinished() {
        db.downloadTaskDao().clearFinished()
    }

    /**
     * Called by the worker whenever a task stops running. A WorkManager retry keeps its slot
     * so the queue never exceeds [MAX_CONCURRENT] while the retry is pending.
     */
    suspend fun onTaskSettled(taskId: Long, keepSlot: Boolean = false) {
        mutex.withLock { if (!keepSlot) inFlight.remove(taskId) }
        pump()
    }

    private suspend fun pump() {
        mutex.withLock {
            val capacity = MAX_CONCURRENT - inFlight.size
            if (capacity <= 0) return
            db.downloadTaskDao().getQueued()
                .filter { it.id !in inFlight }
                .take(capacity)
                .forEach { task ->
                    inFlight += task.id
                    enqueueTask(task, ExistingWorkPolicy.REPLACE)
                }
        }
    }

    private suspend fun cancelTask(task: DownloadTaskEntity) {
        db.downloadTaskDao().setState(task.id, DownloadState.CANCELLED)
        workManager.cancelUniqueWork(tag(task.id))
        db.downloadTaskDao().delete(task.id)
        discardPartialTopic(task)
    }

    private suspend fun enqueueTask(task: DownloadTaskEntity, policy: ExistingWorkPolicy) {
        val allowMetered = ServiceLocator.allowMeteredDownloads()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (allowMetered) NetworkType.CONNECTED else NetworkType.UNMETERED)
            .build()
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(
                workDataOf(
                    DownloadWorker.KEY_TASK_ID to task.id,
                    DownloadWorker.KEY_OWNER to DocsSourceConfig.OWNER,
                    DownloadWorker.KEY_REPO to DocsSourceConfig.REPO,
                    DownloadWorker.KEY_RELEASE to task.releaseName,
                    DownloadWorker.KEY_PUBLICATION_ID to task.publicationId,
                    DownloadWorker.KEY_SLUG to task.slug,
                )
            )
            .setConstraints(constraints)
            .addTag(tag(task.id))
            .build()
        workManager.enqueueUniqueWork(tag(task.id), policy, request)
    }

    private fun deleteTopicFiles(dir: File) {
        if (!dir.exists()) return
        runCatching { dir.deleteRecursively() }
    }

    companion object {
        private const val MAX_CONCURRENT = 3
        fun tag(id: Long) = "download_task_$id"
    }
}
