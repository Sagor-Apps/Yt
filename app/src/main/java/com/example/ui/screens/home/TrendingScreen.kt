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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
fun TrendingScreen(
    viewModel: FeedViewModel,
    isOnline: Boolean,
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
    val state by viewModel.trendingState.collectAsStateWithLifecycle()
    val offlineVideos by viewModel.offlineVideos.collectAsStateWithLifecycle()

    val countries = listOf(
        "US" to "United States",
        "BD" to "Bangladesh",
        "IN" to "India",
        "GB" to "United Kingdom",
        "DE" to "Germany",
        "JP" to "Japan",
        "CA" to "Canada",
        "AU" to "Australia",
    )

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.nav_trending),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            },
            actions = {
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Default.Search, contentDescription = stringResource(R.string.nav_search))
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )

        if (!isOnline) {
            OfflineBanner(
                onRetry = {
                    onRetryConnectivity()
                    viewModel.refreshTrending()
                },
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item {
                Icon(
                    Icons.Default.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
            items(countries) { (code, name) ->
                FilterChip(
                    selected = state.selectedCountry == code,
                    onClick = { viewModel.selectCountry(code) },
                    label = { Text("$name ($code)") },
                )
            }
        }

        val listToDisplay = if (isOnline) state.videos else offlineVideos

        when {
            isOnline && state.isLoading && listToDisplay.isEmpty() -> {
                LazyColumn(contentPadding = PaddingValues(16.dp)) {
                    items(5) { ShimmerVideoCard() }
                }
            }
            isOnline && state.errorMessage != null && listToDisplay.isEmpty() -> {
                ErrorStateCard(
                    message = state.errorMessage!!,
                    onRetry = { viewModel.refreshTrending() },
                )
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(listToDisplay, key = { it.id }) { video ->
                        VideoCard(
                            video = video,
                            onClick = { onPlayVideo(video, listToDisplay) },
                            onChannelClick = if (video.channelUrl.isNotBlank()) ({ onOpenChannel(video.channelUrl) }) else null,
                            onPlayNext = { onPlayNext(video) },
                            onAddToQueue = { onAddToQueue(video) },
                            onAddToPlaylist = { onAddToPlaylist(video) },
                            onWatchLater = { onWatchLater(video) },
                            onShare = { onShare(video) },
                        )
                    }
                    if (isOnline && state.hasMore) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                OutlinedButton(
                                    enabled = !state.isLoadingMore,
                                    onClick = { viewModel.loadTrending(reset = false) },
                                ) {
                                    Text(if (state.isLoadingMore) "Loading…" else "Load more")
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(80.dp)) }
                }
            }
        }
    }
}
