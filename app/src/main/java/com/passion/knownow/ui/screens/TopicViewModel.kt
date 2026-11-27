package com.passion.knownow.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.db.DocumentEntity
import com.passion.knownow.data.db.PublicationEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class TopicViewModel(private val publicationId: Long) : ViewModel() {

    private val db = ServiceLocator.database
    private val query = MutableStateFlow("")

    // Observed, not read once: a refresh can add pages while this topic is on screen.
    val publication: StateFlow<PublicationEntity?> =
        db.publicationDao().observeById(publicationId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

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
                cleaned.filter { doc ->
                    doc.title.contains(q, ignoreCase = true) ||
                        doc.relativePath.contains(q, ignoreCase = true) ||
                        doc.description?.contains(q, ignoreCase = true) == true
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchQuery: StateFlow<String> = query.asStateFlow()

    fun setQuery(value: String) {
        query.value = value
    }

    companion object {
        fun factory(publicationId: Long): ViewModelProvider.Factory = viewModelFactory {
            initializer { TopicViewModel(publicationId) }
        }
    }
}
