package com.passion.knownow

import android.app.Application
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.repository.SearchIndexer
import com.passion.knownow.data.work.DownloadNotifications
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class KnowNowApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(this)
        DownloadNotifications.ensureChannel(this)
        // Index pages downloaded before full-text search existed. It runs once, in small
        // batches, and yields to the UI; a library that is already indexed costs one query.
        ServiceLocator.appScope.launch { runCatching { SearchIndexer.ensureIndex() } }
        // A process kill leaves a download row behind that says RUNNING while WorkManager has
        // no job for it. The sweep runs here, before any worker can start, so a live download
        // can never cancel its own job.
        ServiceLocator.appScope.launch {
            runCatching { ServiceLocator.downloadRepository.recoverStuckTasks() }
        }
        // One ~135 KB file for offline query expansion. The worker is unique, connected-only,
        // and skips the fetch when a fresh copy (or the downloaded topic) is already present.
        ServiceLocator.appScope.launch {
            val releases = runCatching {
                ServiceLocator.database.releaseDao().observeAll().first()
            }.getOrDefault(emptyList())
            releases.firstOrNull { it.isLatest }?.name?.let(ServiceLocator::enqueueGlossarySync)
        }
    }
}
