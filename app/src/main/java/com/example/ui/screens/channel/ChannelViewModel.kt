package com.example.ui.screens.channel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.LibraryRepository
import com.example.data.repository.YouTubeRepository
import com.example.domain.model.ChannelDetails
import com.example.domain.model.VideoItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import javax.inject.Inject

data class ChannelUiState(
    val details: ChannelDetails? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val selectedTab: Int = 0, // 0=Videos, 1=Shorts, 2=Playlists, 3=About
    val tabVideos: List<VideoItem> = emptyList(),
    val isTabLoading: Boolean = false,
    val isSubscribed: Boolean = false,
)

@HiltViewModel
class ChannelViewModel @Inject constructor(
    private val youTubeRepository: YouTubeRepository,
    private val libraryRepository: LibraryRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ChannelUiState())
    val state: StateFlow<ChannelUiState> = _state.asStateFlow()

    private var loadedUrl: String? = null

    fun load(channelUrl: String) {
        if (channelUrl == loadedUrl && _state.value.details != null) return
        loadedUrl = channelUrl
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            val result = youTubeRepository.getChannelDetails(channelUrl)
            result.onSuccess { ch ->
                _state.update {
                    it.copy(
                        details = ch,
                        tabVideos = ch.videos,
                        isLoading = false,
                    )
                }
                launch {
                    libraryRepository.observeIsSubscribed(ch.id, ch.url).collectLatest { sub ->
                        _state.update { it.copy(isSubscribed = sub) }
                    }
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(isLoading = false, errorMessage = err.message ?: "Failed to load channel")
                }
            }
        }
    }

    fun selectTab(tabIndex: Int) {
        val ch = _state.value.details ?: return
        _state.update { it.copy(selectedTab = tabIndex) }
        if (tabIndex == 0) {
            _state.update { it.copy(tabVideos = ch.videos) }
            return
        }
        if (tabIndex == 3) return

        val filter = when (tabIndex) {
            1 -> ChannelTabs.SHORTS
            2 -> ChannelTabs.PLAYLISTS
            else -> ChannelTabs.VIDEOS
        }
        viewModelScope.launch {
            _state.update { it.copy(isTabLoading = true) }
            val res = youTubeRepository.getChannelTabVideos(ch.url, filter)
            _state.update {
                it.copy(
                    tabVideos = res.getOrDefault(emptyList()),
                    isTabLoading = false,
                )
            }
        }
    }

    fun toggleSubscribe() {
        val ch = _state.value.details ?: return
        viewModelScope.launch {
            libraryRepository.toggleSubscription(
                channelId = ch.id,
                channelUrl = ch.url,
                name = ch.name,
                avatarUrl = ch.avatarUrl,
                subscriberCount = ch.subscriberCount,
            )
        }
    }
}
