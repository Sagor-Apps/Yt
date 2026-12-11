package com.example.ui.screens.playlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.example.R
import com.example.data.repository.LibraryRepository
import com.example.data.repository.YouTubeRepository
import com.example.domain.model.PlaylistDetails
import com.example.domain.model.VideoItem
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.ShimmerVideoCard
import com.example.ui.components.VideoCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RemotePlaylistViewModel @Inject constructor(
    private val youTubeRepository: YouTubeRepository,
    private val libraryRepository: LibraryRepository,
) : ViewModel() {
    suspend fun load(url: String) = youTubeRepository.getRemotePlaylist(url)
    suspend fun importPlaylist(url: String) = libraryRepository.importRemotePlaylist(url)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemotePlaylistScreen(
    playlistUrl: String,
    onBack: () -> Unit,
    onPlayVideo: (VideoItem, List<VideoItem>) -> Unit,
    onOpenChannel: (String) -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    onAddToQueue: (VideoItem) -> Unit,
    onAddToPlaylist: (VideoItem) -> Unit,
    onWatchLater: (VideoItem) -> Unit,
    onShare: (VideoItem) -> Unit,
    onImported: (Long) -> Unit,
    viewModel: RemotePlaylistViewModel = hiltViewModel(),
) {
    var details by remember { mutableStateOf<PlaylistDetails?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var isImporting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(playlistUrl) {
        isLoading = true
        error = null
        viewModel.load(playlistUrl)
            .onSuccess { details = it; isLoading = false }
            .onFailure { error = it.message; isLoading = false }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(details?.name ?: "Playlist") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )

        when {
            isLoading -> LazyColumn(contentPadding = PaddingValues(16.dp)) { items(4) { ShimmerVideoCard() } }
            error != null -> ErrorStateCard(message = error!!, onRetry = {
                scope.launch {
                    isLoading = true
                    error = null
                    viewModel.load(playlistUrl)
                        .onSuccess { details = it; isLoading = false }
                        .onFailure { error = it.message; isLoading = false }
                }
            })
            details != null -> {
                val pl = details!!
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        Text(pl.uploaderName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                enabled = pl.videos.isNotEmpty(),
                                onClick = { pl.videos.firstOrNull()?.let { onPlayVideo(it, pl.videos) } },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_play_all))
                            }
                            FilledTonalButton(
                                enabled = !isImporting,
                                onClick = {
                                    scope.launch {
                                        isImporting = true
                                        viewModel.importPlaylist(playlistUrl).onSuccess { newId ->
                                            isImporting = false
                                            onImported(newId)
                                        }.onFailure { isImporting = false }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isImporting) "Importing…" else "Import Local")
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    items(pl.videos, key = { it.id }) { video ->
                        VideoCard(
                            video = video,
                            onClick = { onPlayVideo(video, pl.videos) },
                            onChannelClick = if (video.channelUrl.isNotBlank()) ({ onOpenChannel(video.channelUrl) }) else null,
                            onPlayNext = { onPlayNext(video) },
                            onAddToQueue = { onAddToQueue(video) },
                            onAddToPlaylist = { onAddToPlaylist(video) },
                            onWatchLater = { onWatchLater(video) },
                            onShare = { onShare(video) },
                        )
                    }
                    item { Spacer(modifier = Modifier.height(80.dp)) }
                }
            }
        }
    }
}
