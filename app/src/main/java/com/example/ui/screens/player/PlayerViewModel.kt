package com.example.ui.screens.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.download.DownloadManagerHelper
import com.example.data.repository.LibraryRepository
import com.example.data.repository.YouTubeRepository
import com.example.domain.model.AudioStreamOption
import com.example.domain.model.CommentItem
import com.example.domain.model.DownloadMediaType
import com.example.domain.model.VideoItem
import com.example.domain.model.VideoStreamOption
import com.example.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page
import javax.inject.Inject

data class CommentsUiState(
    val comments: List<CommentItem> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val hasMore: Boolean = false,
    val sortNewestFirst: Boolean = false,
)

@HiltViewModel
class PlayerViewModel @Inject constructor(
    val playerController: PlayerController,
    private val youTubeRepository: YouTubeRepository,
    private val libraryRepository: LibraryRepository,
    private val downloadManagerHelper: DownloadManagerHelper,
) : ViewModel() {

    val playerState = playerController.state

    private val _commentsState = MutableStateFlow(CommentsUiState())
    val commentsState: StateFlow<CommentsUiState> = _commentsState.asStateFlow()

    private val _isSubscribed = MutableStateFlow(false)
    val isSubscribed: StateFlow<Boolean> = _isSubscribed.asStateFlow()

    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val uiMessages: SharedFlow<String> = _uiMessages.asSharedFlow()

    private var nextCommentsPage: Page? = null
    private var loadedCommentsForVideoId: String? = null

    init {
        viewModelScope.launch {
            playerController.state.collectLatest { st ->
                val details = st.streamDetails
                if (details != null && details.channelUrl.isNotBlank()) {
                    launch {
                        libraryRepository.observeIsSubscribed(
                            details.channelUrl.substringAfterLast("/"),
                            details.channelUrl,
                        ).collectLatest { _isSubscribed.value = it }
                    }
                }
                val vid = st.currentVideo?.id
                if (!vid.isNullOrBlank() && vid != loadedCommentsForVideoId && !st.isPlayingOfflineFile) {
                    loadComments(vid, reset = true)
                }
            }
        }
    }

    fun loadComments(videoId: String, reset: Boolean = true) {
        viewModelScope.launch {
            if (reset) {
                loadedCommentsForVideoId = videoId
                nextCommentsPage = null
                _commentsState.update { it.copy(isLoading = true, errorMessage = null) }
            }
            val result = youTubeRepository.getComments(videoId, page = if (reset) null else nextCommentsPage)
            result.onSuccess { paged ->
                nextCommentsPage = paged.nextPage
                _commentsState.update { st ->
                    val merged = if (reset) paged.items else st.comments + paged.items
                    st.copy(
                        comments = merged,
                        isLoading = false,
                        hasMore = paged.nextPage != null,
                    )
                }
            }.onFailure { err ->
                _commentsState.update { it.copy(isLoading = false, errorMessage = err.message) }
            }
        }
    }

    fun toggleCommentsSort() {
        _commentsState.update { st ->
            val newest = !st.sortNewestFirst
            val sorted = if (newest) st.comments.reversed() else st.comments.sortedByDescending { it.likeCount }
            st.copy(sortNewestFirst = newest, comments = sorted)
        }
    }

    fun toggleSubscribe() {
        val details = playerState.value.streamDetails ?: return
        viewModelScope.launch {
            val chId = details.channelUrl.substringAfterLast("/").ifBlank { details.channelName }
            val subbed = libraryRepository.toggleSubscription(
                channelId = chId,
                channelUrl = details.channelUrl,
                name = details.channelName,
                avatarUrl = details.channelAvatarUrl,
                subscriberCount = details.subscriberCount,
            )
            _uiMessages.emit(if (subbed) "Subscribed to ${details.channelName}" else "Unsubscribed")
        }
    }

    fun enqueueDownload(
        mediaType: DownloadMediaType,
        videoOption: VideoStreamOption?,
        audioOption: AudioStreamOption?,
    ) {
        val details = playerState.value.streamDetails ?: return
        viewModelScope.launch {
            downloadManagerHelper.enqueueDownload(details, mediaType, videoOption, audioOption)
            _uiMessages.emit("Download started: ${details.title}")
        }
    }

    fun saveQueueAsPlaylist(name: String) {
        val queue = playerState.value.queue
        if (queue.isEmpty()) return
        viewModelScope.launch {
            val id = libraryRepository.createPlaylist(name, description = "Saved from playback queue")
            queue.forEach { video ->
                libraryRepository.addVideoToPlaylist(id, video, allowDuplicate = true)
            }
            _uiMessages.emit("Saved queue as \"$name\"")
        }
    }

    fun playVideo(video: VideoItem, queue: List<VideoItem>) {
        playerController.playVideo(video, queue, startExpanded = true)
    }
}
