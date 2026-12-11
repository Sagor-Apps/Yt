package com.example.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.VideoItem
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.OfflineBanner
import com.example.ui.components.ShimmerVideoCard
import com.example.ui.components.VideoCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: FeedViewModel,
    isOnline: Boolean,
    isExpandedWidth: Boolean,
    onOpenSearch: () -> Unit,
    onPlayVideo: (VideoItem, List<VideoItem>) -> Unit,
    onOpenChannel: (String) -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    onAddToQueue: (VideoItem) -> Unit,
    onAddToPlaylist: (VideoItem) -> Unit,
    onWatchLater: (VideoItem) -> Unit,
    onShare: (VideoItem) -> Unit,
    onRetryConnectivity: () -> Unit,
) {
    val trendingState by viewModel.trendingState.collectAsStateWithLifecycle()
    val offlineVideos by viewModel.offlineVideos.collectAsStateWithLifecycle()
    val subFeed by viewModel.subscriptionFeed.collectAsStateWithLifecycle()
    val history by viewModel.recentHistory.collectAsStateWithLifecycle()

    var filterTab by remember { mutableStateOf("All") }
    val tabs = listOf("All", "Subscriptions", "Continue Watching", "Offline Ready")

    val displayedVideos = remember(filterTab, isOnline, trendingState.videos, subFeed, history, offlineVideos) {
        if (!isOnline) {
            offlineVideos
        } else {
            when (filterTab) {
                "Subscriptions" -> subFeed.ifEmpty { trendingState.videos }
                "Continue Watching" -> history.filter { it.watchedProgressMs > 0L }.ifEmpty { history }
                "Offline Ready" -> offlineVideos
                else -> (subFeed.take(6) + trendingState.videos).distinctBy { it.id }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = {
                        onRetryConnectivity()
                        viewModel.refreshTrending()
                    },
                    modifier = Modifier.testTag("home_refresh_button"),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.action_refresh))
                }
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.testTag("home_search_button"),
                ) {
                    Icon(Icons.Default.Search, contentDescription = stringResource(R.string.nav_search))
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
            ),
        )

        if (!isOnline) {
            OfflineBanner(
                onRetry = {
                    onRetryConnectivity()
                    viewModel.refreshTrending()
                },
            )
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(tabs) { tab ->
                    FilterChip(
                        selected = filterTab == tab,
                        onClick = { filterTab = tab },
                        label = { Text(tab) },
                    )
                }
            }
        }

        when {
            isOnline && trendingState.isLoading && displayedVideos.isEmpty() -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(5) { ShimmerVideoCard() }
                }
            }
            isOnline && trendingState.errorMessage != null && displayedVideos.isEmpty() -> {
                ErrorStateCard(
                    message = trendingState.errorMessage!!,
                    onRetry = { viewModel.refreshTrending() },
                )
            }
            displayedVideos.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        Icons.Default.CloudDone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (!isOnline) stringResource(R.string.empty_offline_videos) else stringResource(R.string.empty_home_feed),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            isExpandedWidth -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 310.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(displayedVideos, key = { it.id }) { video ->
                        VideoCard(
                            video = video,
                            onClick = { onPlayVideo(video, displayedVideos) },
                            onChannelClick = if (video.channelUrl.isNotBlank()) ({ onOpenChannel(video.channelUrl) }) else null,
                            onPlayNext = { onPlayNext(video) },
                            onAddToQueue = { onAddToQueue(video) },
                            onAddToPlaylist = { onAddToPlaylist(video) },
                            onWatchLater = { onWatchLater(video) },
                            onShare = { onShare(video) },
                        )
                    }
                }
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(displayedVideos, key = { it.id }) { video ->
                        VideoCard(
                            video = video,
                            onClick = { onPlayVideo(video, displayedVideos) },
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
