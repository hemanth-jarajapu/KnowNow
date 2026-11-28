package com.passion.knownow.data.repository

import com.passion.knownow.core.search.GlossaryIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Reads the upstream glossary page that the app keeps on device.
 *
 * The page is used for query expansion only: it is never searchable on its own and never
 * downloaded as part of a normal topic, so the cost is one small file per release. If the
 * user has downloaded the "ServiceNow AI Platform glossary" topic, that copy is reused.
 */
class GlossaryRepository(
    private val filesDir: File,
    private val release: suspend () -> String?,
) {
    private val mutex = Mutex()
    @Volatile private var cachedPath: String? = null
    @Volatile private var cachedIndex: GlossaryIndex? = null

    suspend fun expansionsFor(words: Collection<String>): List<List<String>> = withContext(Dispatchers.IO) {
        val path = resolve(release()) ?: return@withContext emptyList()
        val index = if (path == cachedPath) {
            cachedIndex
        } else {
            mutex.withLock {
                if (cachedPath == path) {
                    cachedIndex
                } else {
                    runCatching { File(path).readText() }
                        .getOrNull()
                        ?.let { GlossaryIndex.parse(it) }
                        .also {
                            cachedIndex = it
                            cachedPath = path
                        }
                }
            }
        }
        index?.expand(words).orEmpty()
    }

    private fun resolve(releaseNameInput: String?): String? {
        val releaseName = releaseNameInput?.takeIf { it.isNotBlank() } ?: return null
        val downloaded = File(filesDir, "docs/$releaseName/glossary/now-platform-glossary.md")
        if (downloaded.isFile) return downloaded.path
        val synced = File(filesDir, "glossary/$releaseName.md")
        return synced.takeIf { it.isFile }?.path
    }

    /** Test hook: drops the in-memory parse so a refreshed file is picked up. */
    fun invalidate() {
        cachedPath = null
        cachedIndex = null
    }
}
