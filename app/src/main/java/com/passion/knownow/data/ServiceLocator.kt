package com.passion.knownow.data

import android.content.Context
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.passion.knownow.data.db.KnowNowDatabase
import com.passion.knownow.data.network.GitHubApi
import com.passion.knownow.data.network.HttpFetcher
import com.passion.knownow.data.network.RawApi
import com.passion.knownow.data.repository.DocRepository
import com.passion.knownow.data.repository.GlossaryRepository
import com.passion.knownow.data.repository.DownloadRepository
import com.passion.knownow.data.repository.SearchRepository
import com.passion.knownow.data.repository.StudyRepository
import com.passion.knownow.data.work.GlossarySyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.scalars.ScalarsConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

private val Context.settingsDataStore by preferencesDataStore(name = "knownow_settings")

object ServiceLocator {
    private lateinit var appContext: Context

    /**
     * Work that has to survive the screen that asked for it: saving a reading position when
     * the reader is closed, storing a note the user just wrote. A ViewModel scope is cancelled
     * the moment the back stack entry is destroyed, which would drop the final write.
     */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: KnowNowDatabase by lazy {
        Room.databaseBuilder(appContext, KnowNowDatabase::class.java, "knownow.db")
            .addMigrations(
                KnowNowDatabase.MIGRATION_5_6,
                KnowNowDatabase.MIGRATION_6_7,
                KnowNowDatabase.MIGRATION_7_8,
                KnowNowDatabase.MIGRATION_8_9,
                KnowNowDatabase.MIGRATION_9_10,
                KnowNowDatabase.MIGRATION_10_11,
            )
            .build()
    }

    // All docs come from a public repository. No Authorization header is needed, and retrying
    // belongs in the suspendable download worker - blocking an OkHttp dispatcher thread here
    // multiplied requests (interceptor retries x per-page retries) and amplified 429s.
    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cache(Cache(File(appContext.cacheDir, "http_cache"), 64L * 1024 * 1024))
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            // The default OkHttp dispatcher caps a host at five calls; the downloader runs
            // eight pages at once, so the extra connections are intentional.
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 24
                    maxRequestsPerHost = 16
                }
            )
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .build()
    }

    val fetcher: HttpFetcher by lazy { HttpFetcher(httpClient) }

    val githubApi: GitHubApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .client(httpClient)
            .addConverterFactory(ScalarsConverterFactory.create())
            .build()
            .create(GitHubApi::class.java)
    }

    val rawApi: RawApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://raw.githubusercontent.com/")
            .client(httpClient)
            .addConverterFactory(ScalarsConverterFactory.create())
            .build()
            .create(RawApi::class.java)
    }

    val docRepository: DocRepository by lazy {
        DocRepository(
            githubApi,
            rawApi,
            database,
            File(appContext.cacheDir, "topic_previews"),
            appContext.filesDir,
        )
    }

    val downloadRepository: DownloadRepository by lazy {
        DownloadRepository(
            context = appContext,
            db = database,
            workManager = WorkManager.getInstance(appContext),
            fetcher = fetcher,
        )
    }

    val studyRepository: StudyRepository by lazy { StudyRepository(database) }
    val glossaryRepository: GlossaryRepository by lazy {
        GlossaryRepository(appContext.filesDir) {
            database.releaseDao().observeAll().first().firstOrNull { it.isLatest }?.name
                ?: database.releaseDao().observeAll().first().firstOrNull()?.name
        }
    }
    val searchRepository: SearchRepository by lazy { SearchRepository(database, glossaryRepository) }

    /** Silent, bounded refresh of the small glossary file used for query expansion. */
    fun enqueueGlossarySync(release: String) {
        val request = OneTimeWorkRequestBuilder<GlossarySyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    // Non-essential refresh: never spend mobile data on it.
                    .setRequiredNetworkType(NetworkType.UNMETERED)
                    .build()
            )
            .setInputData(workDataOf(GlossarySyncWorker.KEY_RELEASE to release))
            .build()
        WorkManager.getInstance(appContext)
            // Include the release: a stale finished job for the old release must not block the
            // new one when the latest family changes.
            .enqueueUniqueWork("knownow_glossary_sync_$release", ExistingWorkPolicy.KEEP, request)
    }

    val context: Context get() = appContext
    val dataStore get() = appContext.settingsDataStore

    suspend fun allowMeteredDownloads(): Boolean {
        val key = stringPreferencesKey("allow_metered_downloads")
        return dataStore.data.first()[key] == "true"
    }

    fun init(context: Context) {
        appContext = context.applicationContext
    }
}
