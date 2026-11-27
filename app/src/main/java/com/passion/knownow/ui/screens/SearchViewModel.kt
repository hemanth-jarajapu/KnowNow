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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onCompletion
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

    private val results = _query
        .debounce(180)
        .flatMapLatest { q ->
            if (q.isBlank()) {
                _searching.value = false
                flowOf(emptyList())
            } else {
                _searching.value = true
                repository.search(q, q.toFtsQuery())
                    .onCompletion { _searching.value = false }
            }
        }

    val state: StateFlow<SearchUiState> = combine(
        _query,
        results,
        repository.observeRecent(),
        _searching,
    ) { q, hits, recent, searching ->
        SearchUiState(query = q, results = hits, recent = recent, searching = searching)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun setQuery(value: String) {
        _query.value = value
    }

    fun clear() {
        _query.value = ""
    }

    /**
     * FTS4 treats punctuation as operators. Quoting each term and adding a prefix wildcard
     * gives the "type a few letters" behaviour people expect from docs search while keeping
     * arbitrary user input from turning into a syntax error.
     */
    private fun String.toFtsQuery(): String = trim()
        // Identifiers such as `sys_user` and `com.glide.awa` are tokenised into words by
        // SQLite, so split on punctuation as well as whitespace and require every word.
        .split(Regex("""[^A-Za-z0-9]+"""))
        .filter { it.isNotBlank() }
        .joinToString(" ") { term -> "\"$term\"*" }
}
