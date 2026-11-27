package com.passion.knownow.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.db.DocumentEntity
import com.passion.knownow.data.db.DownloadTaskEntity
import com.passion.knownow.data.db.PublicationEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TopicViewModel(private val publicationId: Long) : ViewModel() {

    private val db = ServiceLocator.database
    private val query = MutableStateFlow("")

    // Observed, not read once: a refresh can add pages while this topic is on screen.
    val publication: StateFlow<PublicationEntity?> =
        db.publicationDao().observeById(publicationId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * The pages of this topic, cleaned up for display.
     *
     * Searching keeps the hierarchy intact: the pages that match are shown together with the
     * sections above them. Filtering the list down to the matches alone left every match
     * without a parent, which flattened the tree and showed raw file names as headings.
     */
    val documents: StateFlow<List<DocumentEntity>> =
        combine(db.documentDao().observeForPublication(publicationId), query) { docs, q ->
            val cleaned = docs.map { doc ->
                doc.copy(
                    title = com.passion.knownow.core.parsing.HtmlEntities.plain(doc.title),
                    description = doc.description?.let(com.passion.knownow.core.parsing.HtmlEntities::plain),
                )
            }
            if (q.isBlank()) {
                cleaned
            } else {
                val byPath = cleaned.associateBy { it.relativePath }
                val matched = cleaned.filter { doc ->
                    doc.title.contains(q, ignoreCase = true) ||
                        doc.relativePath.contains(q, ignoreCase = true) ||
                        doc.description?.contains(q, ignoreCase = true) == true
                }.mapTo(mutableSetOf()) { it.relativePath }
                val ancestors = mutableSetOf<String>()
                matched.forEach { path ->
                    var parent = byPath[path]?.parentPath
                    while (!parent.isNullOrBlank() && ancestors.add(parent)) {
                        parent = byPath[parent]?.parentPath
                    }
                }
                cleaned.filter { it.relativePath in matched || it.relativePath in ancestors }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchQuery: StateFlow<String> = query.asStateFlow()

    /** Set when an action failed, so the screen can say so instead of looking unchanged. */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun clearError() {
        _error.value = null
    }

    val tasks: StateFlow<List<DownloadTaskEntity>> =
        ServiceLocator.downloadRepository.tasks
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setQuery(value: String) {
        query.value = value
    }

    fun refresh(pub: PublicationEntity) {
        viewModelScope.launch {
            runCatching { ServiceLocator.downloadRepository.refresh(pub) }
                .onFailure { _error.value = it.message ?: "Couldn't refresh this topic" }
        }
    }

    fun retryMissing(pub: PublicationEntity) {
        viewModelScope.launch {
            runCatching { ServiceLocator.downloadRepository.retryMissing(pub.id) }
                .onFailure { _error.value = it.message ?: "Couldn't retry the missing pages" }
        }
    }

    /** Downloads the topic so its pages become readable offline. */
    fun download(pub: PublicationEntity) {
        viewModelScope.launch {
            runCatching { ServiceLocator.downloadRepository.enqueue(listOf(pub)) }
                .onFailure { _error.value = it.message ?: "Couldn't start the download" }
        }
    }

    /** Deletes the local topic and its download task after the UI confirms. */
    fun delete(onDeleted: () -> Unit) {
        val pub = publication.value ?: return
        viewModelScope.launch {
            val result = runCatching {
                ServiceLocator.downloadRepository.cancelForPublication(pub.id)
                ServiceLocator.docRepository.deletePublication(pub)
            }
            if (result.isSuccess) {
                onDeleted()
            } else {
                _error.value = result.exceptionOrNull()?.message ?: "Couldn't delete this topic"
            }
        }
    }

    companion object {
        fun factory(publicationId: Long): ViewModelProvider.Factory = viewModelFactory {
            initializer { TopicViewModel(publicationId) }
        }
    }
}
