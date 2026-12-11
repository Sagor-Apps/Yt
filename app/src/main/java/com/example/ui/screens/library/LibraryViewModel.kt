package com.example.ui.screens.library

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PlaylistFolderEntity
import com.example.data.repository.BackupRepository
import com.example.data.repository.LibraryRepository
import com.example.data.repository.PlaylistUiSummary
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val backupRepository: BackupRepository,
) : ViewModel() {

    val playlists: StateFlow<List<PlaylistUiSummary>> = libraryRepository.playlistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<PlaylistFolderEntity>> = libraryRepository.foldersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watchHistory: StateFlow<List<VideoItem>> = libraryRepository.watchHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedSmartType = MutableStateFlow<SmartPlaylistType?>(null)
    val selectedSmartType: StateFlow<SmartPlaylistType?> = _selectedSmartType.asStateFlow()

    val recentlyPlayed = libraryRepository.observeSmartPlaylist(SmartPlaylistType.RECENTLY_PLAYED)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val mostPlayed = libraryRepository.observeSmartPlaylist(SmartPlaylistType.MOST_PLAYED)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recentlyAdded = libraryRepository.observeSmartPlaylist(SmartPlaylistType.RECENTLY_ADDED)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val downloaded = libraryRepository.observeSmartPlaylist(SmartPlaylistType.DOWNLOADED)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cachedOffline = libraryRepository.observeSmartPlaylist(SmartPlaylistType.CACHED_OFFLINE)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun createPlaylist(name: String, description: String, folderId: Long?) {
        viewModelScope.launch {
            libraryRepository.createPlaylist(name, description, folderId = folderId)
            _messages.emit("Created playlist \"$name\"")
        }
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            libraryRepository.createFolder(name)
            _messages.emit("Created folder \"$name\"")
        }
    }

    fun deleteFolder(folderId: Long) {
        viewModelScope.launch { libraryRepository.deleteFolder(folderId) }
    }

    fun togglePin(playlistId: Long) {
        viewModelScope.launch { libraryRepository.togglePinPlaylist(playlistId) }
    }

    fun duplicatePlaylist(playlistId: Long) {
        viewModelScope.launch {
            libraryRepository.duplicatePlaylist(playlistId)
            _messages.emit("Duplicated playlist")
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch { libraryRepository.deletePlaylist(playlistId) }
    }

    fun importYouTubePlaylist(url: String) {
        viewModelScope.launch {
            _isImporting.value = true
            libraryRepository.importRemotePlaylist(url)
                .onSuccess { _messages.emit("Playlist imported locally") }
                .onFailure { _messages.emit(it.message ?: "Import failed") }
            _isImporting.value = false
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val jsonStr = backupRepository.exportFullBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(jsonStr.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                _messages.emit("Backup exported")
            }.onFailure {
                _messages.emit("Backup export failed")
            }
        }
    }

    fun restoreBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Cannot read file")
                backupRepository.restoreFromJson(text).getOrThrow()
            }.onSuccess { msg ->
                _messages.emit(msg)
            }.onFailure { err ->
                _messages.emit("Restore failed: ${err.message}")
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            libraryRepository.clearHistory()
            _messages.emit("Watch history cleared")
        }
    }
}
