package com.example.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SettingsDataStore
import com.example.data.repository.LibraryRepository
import com.example.data.repository.YouTubeRepository
import com.example.data.sync.ConnectivityObserver
import com.example.domain.model.SmartPlaylistType
import com.example.domain.model.VideoItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page
import javax.inject.Inject

data class FeedUiState(
    val videos: List<VideoItem> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val selectedCountry: String = "US",
    val hasMore: Boolean = false,
)

@HiltViewModel
class FeedViewModel @Inject constructor(
    private val youTubeRepository: YouTubeRepository,
    private val libraryRepository: LibraryRepository,
    private val settingsDataStore: SettingsDataStore,
    private val connectivityObserver: ConnectivityObserver,
) : ViewModel() {

    private val _trendingState = MutableStateFlow(FeedUiState(isLoading = true))
    val trendingState: StateFlow<FeedUiState> = _trendingState.asStateFlow()

    private var nextTrendingPage: Page? = null

    val offlineVideos: StateFlow<List<VideoItem>> = combine(
        libraryRepository.observeSmartPlaylist(SmartPlaylistType.DOWNLOADED),
        libraryRepository.observeSmartPlaylist(SmartPlaylistType.CACHED_OFFLINE),
    ) { downloaded, cached ->
        (downloaded + cached).distinctBy { it.id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val subscriptionFeed: StateFlow<List<VideoItem>> = libraryRepository.subscriptionFeedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentHistory: StateFlow<List<VideoItem>> = libraryRepository.watchHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            val country = settingsDataStore.settingsFlow.first().contentCountry
            loadTrending(countryCode = country, reset = true)
        }
    }

    fun selectCountry(countryCode: String) {
        viewModelScope.launch {
            settingsDataStore.setContentCountry(countryCode)
            loadTrending(countryCode = countryCode, reset = true)
        }
    }

    fun refreshTrending() {
        loadTrending(countryCode = _trendingState.value.selectedCountry, reset = true)
    }

    fun loadTrending(countryCode: String = _trendingState.value.selectedCountry, reset: Boolean = false) {
        viewModelScope.launch {
            if (!connectivityObserver.refresh().isOnline) {
                _trendingState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        selectedCountry = countryCode,
                        errorMessage = null,
                    )
                }
                return@launch
            }

            if (reset) {
                nextTrendingPage = null
                _trendingState.update {
                    it.copy(isLoading = true, errorMessage = null, selectedCountry = countryCode)
                }
            } else {
                if (_trendingState.value.isLoadingMore || nextTrendingPage == null) return@launch
                _trendingState.update { it.copy(isLoadingMore = true) }
            }

            val result = youTubeRepository.getTrending(
                countryCode = countryCode,
                page = if (reset) null else nextTrendingPage,
            )
            result.onSuccess { paged ->
                nextTrendingPage = paged.nextPage
                _trendingState.update { st ->
                    val merged = if (reset) paged.items else (st.videos + paged.items).distinctBy { it.id }
                    st.copy(
                        videos = merged,
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = null,
                        hasMore = paged.nextPage != null,
                    )
                }
            }.onFailure { err ->
                _trendingState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = err.message ?: "Unable to load feed",
                    )
                }
            }
        }
    }
}
