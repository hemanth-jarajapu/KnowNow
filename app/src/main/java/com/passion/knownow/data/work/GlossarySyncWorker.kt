package com.passion.knownow.data.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.passion.knownow.data.DocsSourceConfig
import com.passion.knownow.data.ServiceLocator
import java.io.File
import java.io.IOException

/**
 * Keeps one small glossary file on the device so search can use canonical ServiceNow terms
 * and acronyms offline. This is deliberately not a normal topic download: no database rows,
 * no foreground notification, and no entry in the user's download queue.
 */
class GlossarySyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val release = inputData.getString(KEY_RELEASE)
            ?: return Result.failure(workDataOf(KEY_ERROR to "Missing release"))
        if (release.isBlank()) return Result.failure(workDataOf(KEY_ERROR to "Empty release"))

        val target = File(applicationContext.filesDir, "glossary/$release.md")
        if (target.isFile && System.currentTimeMillis() - target.lastModified() < MAX_AGE_MS) {
            return Result.success()
        }
        // Reuse a copy the user downloaded as a topic rather than fetching it twice.
        val downloaded = File(applicationContext.filesDir, "docs/$release/glossary/now-platform-glossary.md")
        if (downloaded.isFile) return Result.success()

        val url = DocsSourceConfig.rawUrl(
            "${DocsSourceConfig.OWNER}/${DocsSourceConfig.REPO}/$release/markdown/glossary/now-platform-glossary.md"
        )
        return try {
            val bytes = ServiceLocator.fetcher.downloadToFile(url, target)
            if (bytes <= 0L) {
                target.delete()
                Result.retry()
            } else {
                ServiceLocator.glossaryRepository.invalidate()
                Result.success()
            }
        } catch (e: IOException) {
            // A non-essential 135 KB file must not retry forever on a flaky connection.
            if (runAttemptCount >= MAX_ATTEMPTS) Result.failure() else Result.retry()
        } catch (e: IllegalStateException) {
            Result.failure(workDataOf(KEY_ERROR to e.message.orEmpty()))
        }
    }

    companion object {
        const val KEY_RELEASE = "release"
        const val KEY_ERROR = "error"
        private const val MAX_AGE_MS = 7 * 24 * 60 * 60 * 1000L
        private const val MAX_ATTEMPTS = 3
    }
}
