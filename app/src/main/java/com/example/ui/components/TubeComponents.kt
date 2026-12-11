package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.repository.PlaylistUiSummary
import com.example.domain.model.CacheStatus
import com.example.domain.model.SponsorSegment
import com.example.domain.model.VideoItem
import com.example.ui.util.Formatters
import kotlinx.coroutines.launch

@Composable
fun VideoCard(
    video: VideoItem,
    onClick: () -> Unit,
    onChannelClick: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onWatchLater: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 12.dp)
            .testTag("video_card_${video.id}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )

            // Offline / Cache status badge (top-left)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (video.isDownloaded) {
                    BadgePill(
                        text = stringResource(R.string.badge_downloaded),
                        icon = { Icon(Icons.Default.DownloadDone, contentDescription = null, modifier = Modifier.size(13.dp)) },
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                        contentColor = Color.White,
                    )
                } else if (video.cacheStatus == CacheStatus.FULL) {
                    BadgePill(
                        text = stringResource(R.string.badge_fully_cached),
                        icon = { Icon(Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(13.dp)) },
                        containerColor = Color(0xFF14532D).copy(alpha = 0.9f),
                        contentColor = Color(0xFFD1FAE5),
                    )
                } else if (video.cacheStatus == CacheStatus.PARTIAL) {
                    BadgePill(
                        text = "${stringResource(R.string.badge_partially_cached)} (${video.cachedPercentage}%)",
                        icon = null,
                        containerColor = Color.Black.copy(alpha = 0.72f),
                        contentColor = Color.White,
                    )
                }
            }

            // Duration / Live badge (bottom-right)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (video.isLive) Color(0xFFE11D48) else Color.Black.copy(alpha = 0.78f)
                    )
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(
                    text = if (video.isLive) "LIVE" else Formatters.formatDuration(video.durationSeconds),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Watched progress bar at bottom of thumbnail
            if (video.watchedProgressMs > 0L && video.durationSeconds > 0L) {
                val frac = (video.watchedProgressMs / (video.durationSeconds * 1000f)).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { frac },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(alpha = 0.25f),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (video.channelAvatarUrl.isNotBlank()) {
                AsyncImage(
                    model = video.channelAvatarUrl,
                    contentDescription = video.channelName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(enabled = onChannelClick != null) { onChannelClick?.invoke() },
                )
                Spacer(modifier = Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                val metaParts = buildList {
                    if (video.channelName.isNotBlank()) add(video.channelName)
                    if (video.viewCount >= 0L) add("${Formatters.formatCount(video.viewCount)} views")
                    if (video.uploadDateText.isNotBlank()) add(video.uploadDateText)
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("video_menu_${video.id}"),
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    onPlayNext?.let {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_play_next)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null) },
                            onClick = { menuExpanded = false; it() },
                        )
                    }
                    onAddToQueue?.let {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_add_to_queue)) },
                            leadingIcon = { Icon(Icons.Default.Queue, contentDescription = null) },
                            onClick = { menuExpanded = false; it() },
                        )
                    }
                    onAddToPlaylist?.let {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_add_to_playlist)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null) },
                            onClick = { menuExpanded = false; it() },
                        )
                    }
                    onWatchLater?.let {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_watch_later)) },
                            leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null) },
                            onClick = { menuExpanded = false; it() },
                        )
                    }
                    onShare?.let {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_share)) },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                            onClick = { menuExpanded = false; it() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BadgePill(
    text: String,
    icon: (@Composable () -> Unit)?,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(8.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            icon?.invoke()
            Text(text = text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun ShimmerVideoCard(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "shimmer_alpha",
    )
    val base = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)

    Column(modifier = modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(base),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(38.dp).clip(CircleShape).background(base))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Box(modifier = Modifier.fillMaxWidth(0.85f).height(14.dp).clip(RoundedCornerShape(6.dp)).background(base))
                Spacer(modifier = Modifier.height(6.dp))
                Box(modifier = Modifier.fillMaxWidth(0.55f).height(11.dp).clip(RoundedCornerShape(6.dp)).background(base))
            }
        }
    }
}

@Composable
fun OfflineBanner(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        color = Color(0xFF451A03),
        contentColor = Color(0xFFFDE68A),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.CloudOff, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.offline_banner_message),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.action_retry), color = Color(0xFFFCD34D))
            }
        }
    }
}

@Composable
fun ErrorStateCard(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (onRetry != null) {
                Spacer(modifier = Modifier.height(16.dp))
                FilledTonalButton(onClick = onRetry, modifier = Modifier.testTag("retry_button")) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_retry))
                }
            }
        }
    }
}

@Composable
fun SeekBarWithSponsors(
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    segments: List<SponsorSegment>,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = Color.White.copy(alpha = 0.25f)
    val bufferedColor = Color.White.copy(alpha = 0.45f)
    val safeDuration = durationMs.coerceAtLeast(1L)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(safeDuration) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeekTo((frac * safeDuration).toLong())
                }
            }
            .pointerInput(safeDuration) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeekTo((frac * safeDuration).toLong())
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
        ) {
            val h = size.height
            val w = size.width
            // Background track
            drawRoundRect(
                color = trackColor,
                size = Size(w, h),
                cornerRadius = CornerRadius(h / 2f, h / 2f),
            )
            // Buffered bar
            val bufW = ((bufferedMs.toFloat() / safeDuration) * w).coerceIn(0f, w)
            drawRoundRect(
                color = bufferedColor,
                size = Size(bufW, h),
                cornerRadius = CornerRadius(h / 2f, h / 2f),
            )
            // Played bar
            val posW = ((positionMs.toFloat() / safeDuration) * w).coerceIn(0f, w)
            drawRoundRect(
                color = primaryColor,
                size = Size(posW, h),
                cornerRadius = CornerRadius(h / 2f, h / 2f),
            )
            // SponsorBlock colored overlay segments
            segments.forEach { seg ->
                val catColor = Color(seg.category?.colorHex ?: 0xFF00D400)
                val startX = ((seg.startMs.toFloat() / safeDuration) * w).coerceIn(0f, w)
                val endX = ((seg.endMs.toFloat() / safeDuration) * w).coerceIn(startX, w)
                if (endX - startX >= 2f) {
                    drawRect(
                        color = catColor.copy(alpha = 0.85f),
                        topLeft = Offset(startX, 0f),
                        size = Size(endX - startX, h),
                    )
                }
            }
            // Thumb
            drawCircle(
                color = primaryColor,
                radius = 7.dp.toPx(),
                center = Offset(posW, h / 2f),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistBottomSheet(
    video: VideoItem,
    playlists: List<PlaylistUiSummary>,
    onDismiss: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onAddSelected: (playlistIds: List<Long>, allowDuplicates: Boolean) -> Unit,
    checkDuplicates: suspend (List<Long>) -> List<PlaylistUiSummary>,
) {
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var newPlaylistName by remember { mutableStateOf("") }
    var duplicateConflicts by remember { mutableStateOf<List<PlaylistUiSummary>>(emptyList()) }
    var showCreateField by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.action_add_to_playlist),
                    style = MaterialTheme.typography.titleLarge,
                )
                TextButton(onClick = { showCreateField = !showCreateField }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.playlist_new))
                }
            }

            if (showCreateField) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        label = { Text(stringResource(R.string.playlist_name_hint)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = newPlaylistName.isNotBlank(),
                        onClick = {
                            onCreatePlaylist(newPlaylistName)
                            newPlaylistName = ""
                            showCreateField = false
                        },
                    ) {
                        Text(stringResource(R.string.action_create))
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            playlists.forEach { playlist ->
                val checked = playlist.id in selectedIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            selectedIds = if (checked) selectedIds - playlist.id else selectedIds + playlist.id
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = {
                            selectedIds = if (checked) selectedIds - playlist.id else selectedIds + playlist.id
                        },
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(playlist.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${playlist.videoCount} videos",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val scope = androidx.compose.runtime.rememberCoroutineScope()
            Button(
                enabled = selectedIds.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val ids = selectedIds.toList()
                    scope.launch {
                        val dups = checkDuplicates(ids)
                        if (dups.isNotEmpty()) {
                            duplicateConflicts = dups
                        } else {
                            onAddSelected(ids, false)
                            onDismiss()
                        }
                    }
                },
            ) {
                Text(stringResource(R.string.action_done))
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    if (duplicateConflicts.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { duplicateConflicts = emptyList() },
            title = { Text(stringResource(R.string.duplicate_title)) },
            text = {
                Text(
                    "\"${video.title}\" is already in: ${duplicateConflicts.joinToString { it.name }}. Skip or add anyway?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onAddSelected(selectedIds.toList(), true)
                        duplicateConflicts = emptyList()
                        onDismiss()
                    },
                ) {
                    Text(stringResource(R.string.action_add_anyway))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onAddSelected(selectedIds.toList(), false)
                        duplicateConflicts = emptyList()
                        onDismiss()
                    },
                ) {
                    Text(stringResource(R.string.action_skip_duplicates))
                }
            },
        )
    }
}
