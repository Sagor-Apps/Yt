package com.example.ui.screens.library

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.download.DownloadManagerHelper
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistFolderEntity
import com.example.data.local.PlaylistItemEntity
import com.example.data.repository.LibraryRepository
import com.example.data.repository.PlaylistUiSummary
import com.example.domain.model.LoopMode
import com.example.domain.model.PlaylistSortOrder
import com.example.domain.model.SmartPlaylistType
import com.example.domain.model.VideoItem
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlaylistDetailViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val downloadManagerHelper: DownloadManagerHelper,
) : ViewModel() {

    private val _playlistId = MutableStateFlow(-1L)
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val allPlaylists: StateFlow<List<PlaylistUiSummary>> = libraryRepository.playlistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<PlaylistFolderEntity>> = libraryRepository.foldersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _playlist = MutableStateFlow<PlaylistEntity?>(null)
    val playlist: StateFlow<PlaylistEntity?> = _playlist.asStateFlow()

    private val _rawItems = MutableStateFlow<List<PlaylistItemEntity>>(emptyList())

    val filteredSortedItems: StateFlow<List<PlaylistItemEntity>> = combine(
        _rawItems,
        _playlist,
        _searchQuery,
    ) { items, pl, query ->
        val filtered = if (query.isBlank()) items else items.filter {
            it.title.contains(query, ignoreCase = true) || it.channelName.contains(query, ignoreCase = true)
        }
        val order = pl?.sortOrder?.let { runCatching { PlaylistSortOrder.valueOf(it) }.getOrNull() }
            ?: PlaylistSortOrder.MANUAL
        when (order) {
            PlaylistSortOrder.MANUAL -> filtered.sortedBy { it.position }
            PlaylistSortOrder.DATE_ADDED_DESC -> filtered.sortedByDescending { it.addedAt }
            PlaylistSortOrder.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
            PlaylistSortOrder.CHANNEL_ASC -> filtered.sortedBy { it.channelName.lowercase() }
            PlaylistSortOrder.DURATION_DESC -> filtered.sortedByDescending { it.durationSeconds }
            PlaylistSortOrder.MOST_WATCHED -> filtered.sortedByDescending { it.playCount }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun load(playlistId: Long) {
        if (_playlistId.value == playlistId) return
        _playlistId.value = playlistId
        viewModelScope.launch {
            launch { libraryRepository.observePlaylist(playlistId).collect { _playlist.value = it } }
            launch { libraryRepository.observePlaylistItems(playlistId).collect { _rawItems.value = it } }
        }
    }

    fun observeSmart(type: SmartPlaylistType) = libraryRepository.observeSmartPlaylist(type)

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun updateMeta(
        name: String,
        description: String,
        notes: String,
        customCoverUri: String?,
        folderId: Long?,
        isPinned: Boolean,
        sortOrder: PlaylistSortOrder,
        loopMode: LoopMode,
    ) {
        val id = _playlistId.value
        if (id <= 0L) return
        viewModelScope.launch {
            libraryRepository.updatePlaylistMeta(
                id, name, description, notes, customCoverUri, folderId, isPinned, sortOrder, loopMode,
            )
        }
    }

    fun syncRemote() {
        val id = _playlistId.value
        if (id <= 0L) return
        viewModelScope.launch {
            libraryRepository.syncRemotePlaylist(id)
                .onSuccess { count -> _messages.emit("Synced ($count new videos added)") }
                .onFailure { _messages.emit(it.message ?: "Sync failed") }
        }
    }

    fun removeItemWithUndo(item: PlaylistItemEntity, onUndoReady: (PlaylistItemEntity) -> Unit) {
        viewModelScope.launch {
            libraryRepository.removePlaylistItem(item.id)
            onUndoReady(item)
        }
    }

    fun restoreItem(item: PlaylistItemEntity) {
        viewModelScope.launch { libraryRepository.restorePlaylistItem(item) }
    }

    fun moveItem(fromIndex: Int, toIndex: Int) {
        val list = filteredSortedItems.value.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices) return
        val moved = list.removeAt(fromIndex)
        list.add(toIndex, moved)
        viewModelScope.launch {
            libraryRepository.reorderPlaylistItems(_playlistId.value, list.map { it.id })
        }
    }

    fun bulkDelete(ids: List<Long>) {
        viewModelScope.launch {
            libraryRepository.bulkDeleteItems(ids)
            _messages.emit("Removed ${ids.size} items")
        }
    }

    fun bulkMoveOrCopy(items: List<PlaylistItemEntity>, targetPlaylistId: Long, move: Boolean) {
        viewModelScope.launch {
            libraryRepository.bulkMoveOrCopyItems(items, targetPlaylistId, move)
            _messages.emit(if (move) "Moved ${items.size} items" else "Copied ${items.size} items")
        }
    }

    fun bulkDownload(items: List<PlaylistItemEntity>) {
        viewModelScope.launch {
            downloadManagerHelper.enqueuePlaylistDownload(items.map { it.toVideoItem() }, _playlistId.value)
            _messages.emit("Queued ${items.size} downloads")
        }
    }

    fun cleanUnavailable() {
        viewModelScope.launch {
            val removed = libraryRepository.cleanUnavailableItems(_playlistId.value)
            _messages.emit("Cleaned $removed unavailable videos")
        }
    }

    fun markLastPlayed(videoId: String) {
        val id = _playlistId.value
        if (id > 0L) {
            viewModelScope.launch { libraryRepository.setLastPlayedInPlaylist(id, videoId) }
        }
    }

    fun exportM3uToUri(uri: Uri) {
        viewModelScope.launch {
            val text = libraryRepository.exportPlaylistAsM3u(_playlistId.value)
            writeTextToUri(uri, text, "Exported M3U playlist")
        }
    }

    fun exportCsvToUri(uri: Uri) {
        viewModelScope.launch {
            val text = libraryRepository.exportPlaylistAsCsv(_playlistId.value)
            writeTextToUri(uri, text, "Exported CSV playlist")
        }
    }

    private suspend fun writeTextToUri(uri: Uri, text: String, successMsg: String) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
            }
        }.onSuccess { _messages.emit(successMsg) }
            .onFailure { _messages.emit("Export failed") }
    }

    fun PlaylistItemEntity.toVideoItem() = VideoItem(
        id = videoId,
        url = url,
        title = title,
        channelName = channelName,
        channelUrl = channelUrl,
        thumbnailUrl = thumbnailUrl,
        durationSeconds = durationSeconds,
        watchedProgressMs = watchedProgressMs,
    )
}
