package com.example.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.YouTubeRepository
import com.example.domain.model.SearchResultItem
import com.example.domain.model.SearchTypeFilter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    val filter: SearchTypeFilter = SearchTypeFilter.ALL,
    val suggestions: List<String> = emptyList(),
    val results: List<SearchResultItem> = emptyList(),
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val errorMessage: String? = null,
    val hasSubmitted: Boolean = false,
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val youTubeRepository: YouTubeRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    val searchHistory: StateFlow<List<String>> = youTubeRepository.searchHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var suggestionJob: Job? = null
    private var nextPage: Page? = null

    fun onQueryChanged(newQuery: String) {
        _state.update { it.copy(query = newQuery) }
        suggestionJob?.cancel()
        if (newQuery.isBlank()) {
            _state.update { it.copy(suggestions = emptyList(), hasSubmitted = false) }
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(250L)
            val list = youTubeRepository.getSuggestions(newQuery)
            _state.update { it.copy(suggestions = list) }
        }
    }

    fun selectFilter(filter: SearchTypeFilter) {
        _state.update { it.copy(filter = filter) }
        if (_state.value.query.isNotBlank() && _state.value.hasSubmitted) {
            submitSearch(_state.value.query)
        }
    }

    fun submitSearch(queryOverride: String? = null) {
        val target = (queryOverride ?: _state.value.query).trim()
        if (target.isBlank()) return
        suggestionJob?.cancel()
        nextPage = null
        viewModelScope.launch {
            _state.update {
                it.copy(
                    query = target,
                    suggestions = emptyList(),
                    isSearching = true,
                    errorMessage = null,
                    hasSubmitted = true,
                )
            }
            val res = youTubeRepository.search(target, _state.value.filter, page = null)
            res.onSuccess { paged ->
                nextPage = paged.nextPage
                _state.update {
                    it.copy(
                        results = paged.items,
                        isSearching = false,
                        hasMore = paged.nextPage != null,
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isSearching = false,
                        errorMessage = err.message ?: "Search failed",
                    )
                }
            }
        }
    }

    fun loadMore() {
        val page = nextPage ?: return
        if (_state.value.isLoadingMore) return
        viewModelScope.launch {
            _state.update { it.copy(isLoadingMore = true) }
            val res = youTubeRepository.search(_state.value.query, _state.value.filter, page = page)
            res.onSuccess { paged ->
                nextPage = paged.nextPage
                _state.update {
                    it.copy(
                        results = it.results + paged.items,
                        isLoadingMore = false,
                        hasMore = paged.nextPage != null,
                    )
                }
            }.onFailure {
                _state.update { it.copy(isLoadingMore = false) }
            }
        }
    }

    fun deleteHistoryItem(query: String) {
        viewModelScope.launch { youTubeRepository.deleteSearchQuery(query) }
    }

    fun clearHistory() {
        viewModelScope.launch { youTubeRepository.clearSearchHistory() }
    }
}
