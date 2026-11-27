package com.passion.knownow

import android.app.Application
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.repository.SearchIndexer
import com.passion.knownow.data.work.DownloadNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KnowNowApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(this)
        DownloadNotifications.ensureChannel(this)
        // Index pages downloaded before full-text search existed. It runs once, in small
        // batches, and yields to the UI; a library that is already indexed costs one query.
        appScope.launch { runCatching { SearchIndexer.ensureIndex() } }
    }
}
