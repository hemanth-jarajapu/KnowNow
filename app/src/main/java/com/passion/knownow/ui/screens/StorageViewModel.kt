package com.passion.knownow.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.db.PublicationEntity
import com.passion.knownow.data.db.ReleaseEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class StorageUiState(
    val topics: List<PublicationEntity> = emptyList(),
    val releases: List<ReleaseEntity> = emptyList(),
    val totalBytes: Long = 0L,
    val totalPages: Int = 0,
    val topicBytes: Map<Long, Long> = emptyMap(),
    val previewCacheBytes: Long = 0L,
    val httpCacheBytes: Long = 0L,
    val loading: Boolean = true,
    val message: String? = null,
)

private data class CacheSizes(val preview: Long = 0L, val http: Long = 0L)

class StorageViewModel : ViewModel() {
    private val db = ServiceLocator.database
    private val cacheSizes = MutableStateFlow(CacheSizes())
    private val topicSizes = MutableStateFlow<Map<Long, Long>>(emptyMap())
    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<StorageUiState> = combine(
        db.publicationDao().observeDownloaded(),
        db.releaseDao().observeAll(),
        cacheSizes,
        topicSizes,
        message,
    ) { topics, releases, caches, sizes, currentMessage ->
        StorageUiState(
            topics = topics,
            releases = releases,
            totalBytes = topics.sumOf { sizes[it.id] ?: it.totalBytes },
            totalPages = topics.sumOf { it.docCount },
            topicBytes = sizes,
            previewCacheBytes = caches.preview,
            httpCacheBytes = caches.http,
            loading = false,
            message = currentMessage,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StorageUiState())

    init {
        refreshCaches()
        viewModelScope.launch {
            db.publicationDao().observeDownloaded().collect { topics ->
                val root = File(ServiceLocator.context.filesDir, "docs")
                val sizes = withContext(Dispatchers.IO) {
                    topics.associate { topic ->
                        topic.id to dirSize(File(root, "${topic.releaseName}/${topic.slug}"))
                    }
                }
                topicSizes.value = sizes
            }
        }
    }

    fun refreshCaches() {
        viewModelScope.launch(Dispatchers.IO) {
            val preview = dirSize(File(ServiceLocator.context.cacheDir, "topic_previews"))
            val http = dirSize(File(ServiceLocator.context.cacheDir, "http_cache"))
            cacheSizes.value = CacheSizes(preview, http)
        }
    }

    fun deleteTopic(pub: PublicationEntity) {
        viewModelScope.launch {
            runCatching {
                ServiceLocator.downloadRepository.cancelForPublication(pub.id)
                ServiceLocator.docRepository.deletePublication(pub)
            }.onSuccess {
                message.value = "Deleted “${pub.title}”"
                refreshCaches()
            }.onFailure {
                message.value = it.message ?: "Couldn't delete this topic"
            }
        }
    }

    fun clearPreviewCache() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                File(ServiceLocator.context.cacheDir, "topic_previews").deleteRecursively()
            }
            cacheSizes.value = cacheSizes.value.copy(preview = 0L)
            message.value = "Topic previews cleared"
        }
    }

    fun clearHttpCache() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { ServiceLocator.httpClient.cache?.evictAll() }
            runCatching { File(ServiceLocator.context.cacheDir, "http_cache").deleteRecursively() }
            cacheSizes.value = cacheSizes.value.copy(http = 0L)
            message.value = "Network cache cleared"
        }
    }

    fun consumeMessage() {
        message.value = null
    }

    private fun dirSize(dir: File): Long = runCatching {
        if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)
}
