package com.passion.knownow.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.data.db.RecentDocRow
import com.passion.knownow.data.db.SearchRow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

data class SearchUiState(
    val query: String = "",
    val results: List<SearchRow> = emptyList(),
    val recent: List<RecentDocRow> = emptyList(),
    val searching: Boolean = false,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel : ViewModel() {
    private val repository = ServiceLocator.searchRepository
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    private val _searching = MutableStateFlow(false)

    /** Ties each result list to the query that produced it, so debounce can't show stale hits. */
    private data class SearchResult(val query: String, val hits: List<SearchRow>)

    private val results = _query
        .debounce(180)
        .flatMapLatest { q ->
            if (q.isBlank()) {
                flowOf(SearchResult(q, emptyList()))
            } else {
                repository.search(q)
                    .map { SearchResult(q, it) }
                    .catch { emit(SearchResult(q, emptyList())) }
            }
        }
        .onEach { result ->
            // A cancelled query never reaches here, so the spinner stays on until the query
            // that is actually displayed has finished.
            if (result.query == _query.value) _searching.value = false
        }

    val state: StateFlow<SearchUiState> = combine(
        _query,
        results,
        repository.observeRecent(),
        _searching,
    ) { q, result, recent, searching ->
        SearchUiState(
            query = q,
            results = if (result.query == q) result.hits else emptyList(),
            recent = recent,
            searching = searching,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun setQuery(value: String) {
        _query.value = value
        _searching.value = value.isNotBlank()
    }

    fun clear() {
        _query.value = ""
        _searching.value = false
    }
}
