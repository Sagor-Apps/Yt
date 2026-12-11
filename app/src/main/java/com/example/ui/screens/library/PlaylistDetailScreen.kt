package com.example.ui.screens.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.PlaylistItemEntity
import com.example.domain.model.LoopMode
import com.example.domain.model.PlaylistSortOrder
import com.example.domain.model.SmartPlaylistType
import com.example.domain.model.VideoItem
import com.example.ui.components.VideoCard
import com.example.ui.util.Formatters
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlistId: Long,
    onBack: () -> Unit,
    onPlayVideo: (VideoItem, List<VideoItem>) -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    viewModel: PlaylistDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(playlistId) { viewModel.load(playlistId) }

    val playlist by viewModel.playlist.collectAsStateWithLifecycle()
    val items by viewModel.filteredSortedItems.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val allPlaylists by viewModel.allPlaylists.collectAsStateWithLifecycle()

    var multiSelectIds by remember { mutableStateOf(setOf<Long>()) }
    val inMultiSelect = multiSelectIds.isNotEmpty()
    var showEditDialog by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showMoveCopyDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val m3uLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri -> uri?.let(viewModel::exportM3uToUri) }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> uri?.let(viewModel::exportCsvToUri) }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val pl = playlist ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            viewModel.updateMeta(
                name = pl.name,
                description = pl.description,
                notes = pl.notes,
                customCoverUri = uri.toString(),
                folderId = pl.folderId,
                isPinned = pl.isPinned,
                sortOrder = runCatching { PlaylistSortOrder.valueOf(pl.sortOrder) }.getOrDefault(PlaylistSortOrder.MANUAL),
                loopMode = runCatching { LoopMode.valueOf(pl.loopMode) }.getOrDefault(LoopMode.OFF),
            )
        }
    }

    val videoList = remember(items) {
        items.map { with(viewModel) { it.toVideoItem() } }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    if (inMultiSelect) {
                        Text("${multiSelectIds.size} selected")
                    } else {
                        Text(playlist?.name ?: "Playlist")
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (inMultiSelect) multiSelectIds = emptySet() else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (inMultiSelect) {
                        IconButton(onClick = {
                            val selected = items.filter { it.id in multiSelectIds }
                            selected.forEach { onPlayNext(with(viewModel) { it.toVideoItem() }) }
                            multiSelectIds = emptySet()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = "Bulk Play Next")
                        }
                        IconButton(onClick = { showMoveCopyDialog = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "Move/Copy")
                        }
                        IconButton(onClick = {
                            val selected = items.filter { it.id in multiSelectIds }
                            viewModel.bulkDownload(selected)
                            multiSelectIds = emptySet()
                        }) {
                            Icon(Icons.Default.Download, contentDescription = "Bulk Download")
                        }
                        IconButton(onClick = {
                            viewModel.bulkDelete(multiSelectIds.toList())
                            multiSelectIds = emptySet()
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Bulk Delete")
                        }
                    } else {
                        if (playlist?.remoteUrl != null) {
                            IconButton(onClick = viewModel::syncRemote) {
                                Icon(Icons.Default.Sync, contentDescription = "Sync remote playlist")
                            }
                        }
                        IconButton(onClick = { showEditDialog = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit playlist")
                        }
                        IconButton(onClick = viewModel::cleanUnavailable) {
                            Icon(Icons.Default.CleaningServices, contentDescription = "Clean unavailable")
                        }
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.Default.FileDownload, contentDescription = "Sort & Export")
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                PlaylistSortOrder.entries.forEach { order ->
                                    DropdownMenuItem(
                                        text = { Text("Sort: ${order.name.lowercase().replace('_', ' ')}") },
                                        onClick = {
                                            showSortMenu = false
                                            playlist?.let { pl ->
                                                viewModel.updateMeta(
                                                    pl.name, pl.description, pl.notes, pl.customCoverUri,
                                                    pl.folderId, pl.isPinned, order,
                                                    runCatching { LoopMode.valueOf(pl.loopMode) }.getOrDefault(LoopMode.OFF),
                                                )
                                            }
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Pick Custom Cover") },
                                    onClick = {
                                        showSortMenu = false
                                        coverPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Export M3U") },
                                    onClick = { showSortMenu = false; m3uLauncher.launch("${playlist?.name ?: "playlist"}.m3u") },
                                )
                                DropdownMenuItem(
                                    text = { Text("Export CSV") },
                                    onClick = { showSortMenu = false; csvLauncher.launch("${playlist?.name ?: "playlist"}.csv") },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                val pl = playlist
                if (pl != null) {
                    val totalSecs = items.sumOf { it.durationSeconds }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlaylistCoverThumbnail(
                            customCoverUri = pl.customCoverUri,
                            mosaicUrls = items.map { it.thumbnailUrl }.filter { it.isNotBlank() }.take(4),
                            modifier = Modifier.size(width = 112.dp, height = 78.dp),
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pl.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${items.size} videos • ${Formatters.formatDuration(totalSecs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (pl.description.isNotBlank()) {
                                Text(pl.description, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                            }
                            if (pl.notes.isNotBlank()) {
                                Text("Notes: ${pl.notes}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            enabled = videoList.isNotEmpty(),
                            onClick = {
                                val resumeTarget = pl.lastPlayedVideoId?.let { lastId ->
                                    videoList.firstOrNull { it.id == lastId }
                                } ?: videoList.first()
                                viewModel.markLastPlayed(resumeTarget.id)
                                onPlayVideo(resumeTarget, videoList)
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (pl.lastPlayedVideoId != null) "Resume" else stringResource(R.string.action_play_all))
                        }

                        FilledTonalButton(
                            enabled = videoList.isNotEmpty(),
                            onClick = {
                                val shuffled = videoList.shuffled()
                                onPlayVideo(shuffled.first(), shuffled)
                            },
                        ) {
                            Icon(Icons.Default.Shuffle, contentDescription = "Shuffle")
                        }

                        FilledTonalButton(
                            enabled = items.isNotEmpty(),
                            onClick = { viewModel.bulkDownload(items) },
                        ) {
                            Icon(Icons.Default.Download, contentDescription = "Download All")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = viewModel::setSearchQuery,
                        placeholder = { Text("Filter in playlist…") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }

            itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                val dismissState = rememberSwipeToDismissBoxState(
                    confirmValueChange = { value ->
                        when (value) {
                            SwipeToDismissBoxValue.EndToStart -> {
                                viewModel.removeItemWithUndo(item) { deleted ->
                                    scope.launch {
                                        val res = snackbarHostState.showSnackbar(
                                            message = "Removed ${deleted.title}",
                                            actionLabel = "Undo",
                                            duration = SnackbarDuration.Short,
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            viewModel.restoreItem(deleted)
                                        }
                                    }
                                }
                                true
                            }
                            SwipeToDismissBoxValue.StartToEnd -> {
                                onPlayNext(with(viewModel) { item.toVideoItem() })
                                scope.launch { snackbarHostState.showSnackbar("Playing next") }
                                false
                            }
                            SwipeToDismissBoxValue.Settled -> false
                        }
                    }
                )

                SwipeToDismissBox(
                    state = dismissState,
                    backgroundContent = {
                        val bgColor by animateColorAsState(
                            when (dismissState.targetValue) {
                                SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.errorContainer
                                SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primaryContainer
                                else -> Color.Transparent
                            },
                            label = "swipe_bg",
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(14.dp))
                                .background(bgColor)
                                .padding(horizontal = 20.dp),
                            contentAlignment = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) Alignment.CenterEnd else Alignment.CenterStart,
                        ) {
                            Text(
                                if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) "Remove" else "Play Next",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    },
                ) {
                    val selected = item.id in multiSelectIds
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (inMultiSelect) {
                                    multiSelectIds = if (selected) multiSelectIds - item.id else multiSelectIds + item.id
                                } else {
                                    viewModel.markLastPlayed(item.videoId)
                                    onPlayVideo(with(viewModel) { item.toVideoItem() }, videoList)
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = selected,
                                onCheckedChange = {
                                    multiSelectIds = if (selected) multiSelectIds - item.id else multiSelectIds + item.id
                                },
                            )
                            AsyncImage(
                                model = item.thumbnailUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 92.dp, height = 54.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${item.channelName} • ${Formatters.formatDuration(item.durationSeconds)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (item.watchedProgressMs > 0L && item.durationSeconds > 0L) {
                                    LinearProgressIndicator(
                                        progress = { (item.watchedProgressMs / (item.durationSeconds * 1000f)).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(2.dp),
                                    )
                                }
                            }
                            // Drag handle for reordering
                            var dragOffsetY by remember { mutableStateOf(0f) }
                            Icon(
                                Icons.Default.DragHandle,
                                contentDescription = "Reorder",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(4.dp)
                                    .pointerInput(index, items.size) {
                                        detectDragGesturesAfterLongPress(
                                            onDragEnd = { dragOffsetY = 0f },
                                            onDragCancel = { dragOffsetY = 0f },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetY += dragAmount.y
                                                if (dragOffsetY > 72f && index < items.lastIndex) {
                                                    viewModel.moveItem(index, index + 1)
                                                    dragOffsetY = 0f
                                                } else if (dragOffsetY < -72f && index > 0) {
                                                    viewModel.moveItem(index, index - 1)
                                                    dragOffsetY = 0f
                                                }
                                            },
                                        )
                                    },
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
    }

    if (showEditDialog && playlist != null) {
        val pl = playlist!!
        var name by remember { mutableStateOf(pl.name) }
        var desc by remember { mutableStateOf(pl.description) }
        var notes by remember { mutableStateOf(pl.notes) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") })
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Personal Notes") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateMeta(
                        name, desc, notes, pl.customCoverUri, pl.folderId, pl.isPinned,
                        runCatching { PlaylistSortOrder.valueOf(pl.sortOrder) }.getOrDefault(PlaylistSortOrder.MANUAL),
                        runCatching { LoopMode.valueOf(pl.loopMode) }.getOrDefault(LoopMode.OFF),
                    )
                    showEditDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditDialog = false }) { Text("Cancel") } },
        )
    }

    if (showMoveCopyDialog) {
        val selected = items.filter { it.id in multiSelectIds }
        AlertDialog(
            onDismissRequest = { showMoveCopyDialog = false },
            title = { Text("Move or Copy ${selected.size} items") },
            text = {
                Column {
                    allPlaylists.filter { it.id != playlistId }.forEach { target ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(target.name, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                viewModel.bulkMoveOrCopy(selected, target.id, move = false)
                                multiSelectIds = emptySet()
                                showMoveCopyDialog = false
                            }) { Text("Copy") }
                            TextButton(onClick = {
                                viewModel.bulkMoveOrCopy(selected, target.id, move = true)
                                multiSelectIds = emptySet()
                                showMoveCopyDialog = false
                            }) { Text("Move") }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showMoveCopyDialog = false }) { Text("Close") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartPlaylistScreen(
    type: SmartPlaylistType,
    onBack: () -> Unit,
    onPlayVideo: (VideoItem, List<VideoItem>) -> Unit,
    onOpenChannel: (String) -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    onAddToQueue: (VideoItem) -> Unit,
    onAddToPlaylist: (VideoItem) -> Unit,
    onWatchLater: (VideoItem) -> Unit,
    onShare: (VideoItem) -> Unit,
    viewModel: PlaylistDetailViewModel = hiltViewModel(),
) {
    val videos by remember(type) { viewModel.observeSmart(type) }.collectAsStateWithLifecycle(emptyList())
    val title = when (type) {
        SmartPlaylistType.RECENTLY_PLAYED -> "Recently Played"
        SmartPlaylistType.MOST_PLAYED -> "Most Played"
        SmartPlaylistType.RECENTLY_ADDED -> "Recently Added"
        SmartPlaylistType.DOWNLOADED -> "Downloaded"
        SmartPlaylistType.CACHED_OFFLINE -> "Cached / Offline-Ready"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(videos, key = { _, v -> v.id }) { _, video ->
                VideoCard(
                    video = video,
                    onClick = { onPlayVideo(video, videos) },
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
