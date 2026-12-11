package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.cache.SmartCacheManager
import com.example.data.local.AppSettings
import com.example.data.local.SettingsDataStore
import com.example.data.repository.LibraryRepository
import com.example.data.repository.PlaylistUiSummary
import com.example.data.sync.ConnectivityObserver
import com.example.data.sync.NetworkState
import com.example.domain.model.VideoItem
import com.example.player.PlayerController
import com.example.player.PlayerUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    settingsDataStore: SettingsDataStore,
    private val connectivityObserver: ConnectivityObserver,
    private val libraryRepository: LibraryRepository,
    val playerController: PlayerController,
    smartCacheManager: SmartCacheManager,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val networkState: StateFlow<NetworkState> = connectivityObserver.networkState

    val lowStorageWarning: StateFlow<Boolean> = smartCacheManager.lowStorageWarning

    val playlists: StateFlow<List<PlaylistUiSummary>> = libraryRepository.playlistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playerState: StateFlow<PlayerUiState> = playerController.state

    fun refreshConnectivity() {
        connectivityObserver.refresh()
    }

    fun playVideo(video: VideoItem, queue: List<VideoItem>? = null) {
        playerController.playVideo(video, queue, startExpanded = true)
    }

    fun playNextInQueue(video: VideoItem) {
        playerController.playNextInQueue(video)
    }

    fun addToQueue(video: VideoItem) {
        playerController.addToQueue(video)
    }

    fun addToWatchLater(video: VideoItem) {
        viewModelScope.launch {
            val id = libraryRepository.ensureWatchLaterExists()
            libraryRepository.addVideoToPlaylist(id, video, allowDuplicate = false)
        }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch {
            libraryRepository.createPlaylist(name)
        }
    }

    suspend fun findDuplicatePlaylists(videoId: String, playlistIds: List<Long>): List<PlaylistUiSummary> {
        val current = playlists.value.filter { it.id in playlistIds }
        return current.filter { libraryRepository.isDuplicateInPlaylist(it.id, videoId) }
    }

    fun addVideoToPlaylists(video: VideoItem, playlistIds: List<Long>, allowDuplicates: Boolean) {
        viewModelScope.launch {
            playlistIds.forEach { pid ->
                libraryRepository.addVideoToPlaylist(pid, video, allowDuplicate = allowDuplicates)
            }
        }
    }
}
