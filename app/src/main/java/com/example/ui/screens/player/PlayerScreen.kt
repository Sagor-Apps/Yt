package com.example.ui.screens.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.model.DownloadMediaType
import com.example.domain.model.LoopMode
import com.example.domain.model.VideoItem
import com.example.player.PlayerController
import com.example.player.PlayerUiState
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.SeekBarWithSponsors
import com.example.ui.components.VideoCard
import com.example.ui.util.Formatters

@Composable
fun MiniPlayerBar(
    state: PlayerUiState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val video = state.currentVideo ?: return
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onExpand)
            .testTag("mini_player_bar"),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
    ) {
        Column {
            if (state.durationMs > 0L) {
                LinearProgressIndicator(
                    progress = { (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 64.dp, height = 38.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.deArrowInfo?.cleanTitle ?: video.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (state.isAudioOnly) "Audio Only • ${video.channelName}" else video.channelName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                IconButton(onClick = onTogglePlayPause, modifier = Modifier.testTag("mini_play_pause")) {
                    Icon(
                        if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next")
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss player")
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    onCollapse: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenChannel: (String) -> Unit,
    onAddToPlaylist: (VideoItem) -> Unit,
    onShare: (VideoItem) -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.playerState.collectAsStateWithLifecycle()
    val commentsState by viewModel.commentsState.collectAsStateWithLifecycle()
    val isSubscribed by viewModel.isSubscribed.collectAsStateWithLifecycle()
    val controller = viewModel.playerController

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val snackbarHostState = remember { SnackbarHostState() }

    var isFullscreen by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var isZoomed by remember { mutableStateOf(false) }
    var isLongPress2x by remember { mutableStateOf(false) }
    var savedSpeedBeforeLongPress by remember { mutableFloatStateOf(1.0f) }
    var gestureFeedback by remember { mutableStateOf<String?>(null) }
    var showDescription by remember { mutableStateOf(false) }
    var activeTab by remember { mutableIntStateOf(0) } // 0=Related, 1=Comments, 2=Queue

    var showQualityDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showDownloadDialog by remember { mutableStateOf(false) }
    var showSaveQueueDialog by remember { mutableStateOf(false) }
    var brightnessLevel by remember { mutableFloatStateOf(0.6f) }

    BackHandler {
        if (isFullscreen) {
            isFullscreen = false
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            onCollapse()
        }
    }

    LaunchedEffect(Unit) {
        controller.events.collect { snackbarHostState.showSnackbar(it) }
    }
    LaunchedEffect(Unit) {
        viewModel.uiMessages.collect { snackbarHostState.showSnackbar(it) }
    }
    LaunchedEffect(Unit) {
        controller.autoSkipUndoEvent.collect { (segment, prevPos) ->
            val res = snackbarHostState.showSnackbar(
                message = "Skipped ${segment.category?.displayLabel ?: "segment"}",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short,
            )
            if (res == SnackbarResult.ActionPerformed) {
                controller.undoSponsorSkip(segment, prevPos)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .let { if (isFullscreen) it else it.statusBarsPadding().navigationBarsPadding() },
        ) {
            // Video Surface + Gestures + Custom Controls
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .let { if (isFullscreen) it.fillMaxHeight() else it.aspectRatio(16f / 9f) }
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoom, _ ->
                            if (zoom > 1.15f) isZoomed = true
                            else if (zoom < 0.9f) isZoomed = false
                        }
                    }
                    .pointerInput(state.playbackSpeed) {
                        detectTapGestures(
                            onTap = { showControls = !showControls },
                            onDoubleTap = { offset ->
                                if (offset.x < size.width / 2f) {
                                    controller.seekBy(-10_000L)
                                    gestureFeedback = "-10s"
                                } else {
                                    controller.seekBy(10_000L)
                                    gestureFeedback = "+10s"
                                }
                            },
                            onLongPress = {
                                savedSpeedBeforeLongPress = state.playbackSpeed
                                isLongPress2x = true
                                controller.setPlaybackSpeed(2.0f)
                                gestureFeedback = "2.0x >>"
                            },
                        )
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            do {
                                val event = awaitPointerEvent()
                            } while (event.changes.any { it.pressed })
                            if (isLongPress2x) {
                                isLongPress2x = false
                                controller.setPlaybackSpeed(savedSpeedBeforeLongPress)
                                gestureFeedback = null
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { change, dragAmount ->
                            change.consume()
                            val isLeft = change.position.x < size.width / 2f
                            if (isLeft) {
                                brightnessLevel = (brightnessLevel - dragAmount / 500f).coerceIn(0.05f, 1f)
                                activity?.window?.let { win ->
                                    win.attributes = win.attributes.apply {
                                        screenBrightness = brightnessLevel
                                    }
                                }
                                gestureFeedback = "Brightness ${(brightnessLevel * 100).toInt()}%"
                            } else {
                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                val delta = if (dragAmount < -18f) 1 else if (dragAmount > 18f) -1 else 0
                                if (delta != 0) {
                                    val next = (cur + delta).coerceIn(0, maxVol)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                    gestureFeedback = "Volume ${(next * 100) / maxVol.coerceAtLeast(1)}%"
                                }
                            }
                        }
                    },
            ) {
                val player = controller.getPlayer()
                if (!state.isAudioOnly && player != null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                            }
                        },
                        update = { view ->
                            view.player = player
                            view.resizeMode = if (isZoomed) {
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            } else {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    AsyncImage(
                        model = state.currentVideo?.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (state.isAudioOnly) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.align(Alignment.Center),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.Headphones, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Audio-Only Mode", color = Color.White)
                            }
                        }
                    }
                }

                if (state.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                // Gesture feedback badge
                if (gestureFeedback != null) {
                    LaunchedEffect(gestureFeedback, isLongPress2x) {
                        if (!isLongPress2x) {
                            kotlinx.coroutines.delay(900L)
                            gestureFeedback = null
                        }
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 14.dp),
                    ) {
                        Text(
                            text = gestureFeedback!!,
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                // SponsorBlock floating Skip button (when action == SHOW_BUTTON)
                state.activeSponsorPrompt?.let { prompt ->
                    Button(
                        onClick = controller::skipActiveSponsorPrompt,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = if (showControls) 58.dp else 16.dp),
                    ) {
                        Text(prompt.label)
                    }
                }

                // Player Controls Overlay
                androidx.compose.animation.AnimatedVisibility(
                    visible = showControls && !state.isInPipMode,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.42f))
                            .padding(8.dp),
                    ) {
                        // Top bar
                        Row(
                            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = {
                                if (isFullscreen) {
                                    isFullscreen = false
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                } else {
                                    onCollapse()
                                }
                            }) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Collapse player", tint = Color.White)
                            }

                            Row {
                                IconButton(onClick = controller::toggleAudioOnlyMode) {
                                    Icon(
                                        if (state.isAudioOnly) Icons.Default.Videocam else Icons.Default.Headphones,
                                        contentDescription = "Toggle Audio Only",
                                        tint = if (state.isAudioOnly) MaterialTheme.colorScheme.primary else Color.White,
                                    )
                                }
                                IconButton(onClick = onEnterPip) {
                                    Icon(Icons.Default.PictureInPictureAlt, contentDescription = "Picture in Picture", tint = Color.White)
                                }
                                IconButton(onClick = { showQualityDialog = true }) {
                                    Icon(Icons.Default.HighQuality, contentDescription = "Quality", tint = Color.White)
                                }
                                IconButton(onClick = { showSubtitleDialog = true }) {
                                    Icon(Icons.Default.ClosedCaption, contentDescription = "Subtitles", tint = Color.White)
                                }
                                IconButton(onClick = { showSpeedDialog = true }) {
                                    Icon(Icons.Default.Speed, contentDescription = "Speed", tint = Color.White)
                                }
                                IconButton(onClick = { showSleepDialog = true }) {
                                    Icon(
                                        Icons.Default.Bedtime,
                                        contentDescription = "Sleep Timer",
                                        tint = if (state.sleepTimerRemainingMinutes != null) MaterialTheme.colorScheme.primary else Color.White,
                                    )
                                }
                            }
                        }

                        // Center transport buttons
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = controller::playPrevious) {
                                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(34.dp))
                            }
                            IconButton(onClick = { controller.seekBy(-10_000L) }) {
                                Icon(Icons.Default.Replay10, contentDescription = "Rewind 10s", tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                            IconButton(
                                onClick = controller::togglePlayPause,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            ) {
                                Icon(
                                    if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                            IconButton(onClick = { controller.seekBy(10_000L) }) {
                                Icon(Icons.Default.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                            IconButton(onClick = controller::playNext) {
                                Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(34.dp))
                            }
                        }

                        // Bottom seekbar + timestamps + fullscreen
                        Column(modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)) {
                            SeekBarWithSponsors(
                                positionMs = state.positionMs,
                                durationMs = state.durationMs,
                                bufferedMs = state.bufferedPositionMs,
                                segments = state.sponsorSegments,
                                onSeekTo = controller::seekTo,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${Formatters.formatDurationMs(state.positionMs)} / ${Formatters.formatDurationMs(state.durationMs)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${state.selectedVideoStream?.resolution ?: "Auto"} • ${state.playbackSpeed}x",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.85f),
                                    )
                                    IconButton(onClick = {
                                        isFullscreen = !isFullscreen
                                        activity?.requestedOrientation = if (isFullscreen) {
                                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        } else {
                                            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                        }
                                    }) {
                                        Icon(
                                            if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                            contentDescription = "Fullscreen",
                                            tint = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isFullscreen || state.isInPipMode) return@Column

            // Scrollable Video Details + Related + Comments + Queue
            val video = state.currentVideo
            val details = state.streamDetails

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.errorMessage != null) {
                    item {
                        ErrorStateCard(
                            message = state.errorMessage!!,
                            onRetry = {
                                video?.let { controller.playVideo(it, state.queue) }
                            },
                        )
                    }
                }

                if (video != null) {
                    item {
                        Text(
                            text = state.deArrowInfo?.cleanTitle ?: details?.title ?: video.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val views = details?.viewCount ?: video.viewCount
                        val date = details?.uploadDateText ?: video.uploadDateText
                        val meta = buildList {
                            if (views >= 0) add("${Formatters.formatCount(views)} views")
                            if (date.isNotBlank()) add(date)
                            if (state.isPlayingOfflineFile) add("Playing Offline")
                        }.joinToString(" • ")
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable { showDescription = !showDescription },
                        )
                    }

                    // Channel Row
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    val url = details?.channelUrl ?: video.channelUrl
                                    if (url.isNotBlank()) onOpenChannel(url)
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = details?.channelAvatarUrl ?: video.channelAvatarUrl,
                                contentDescription = video.channelName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(details?.channelName ?: video.channelName, style = MaterialTheme.typography.titleMedium)
                                val subs = details?.subscriberCount ?: -1L
                                if (subs >= 0) {
                                    Text(
                                        "${Formatters.formatCount(subs)} subscribers",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Button(
                                onClick = viewModel::toggleSubscribe,
                                colors = if (isSubscribed) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors(),
                            ) {
                                Text(if (isSubscribed) stringResource(R.string.channel_subscribed) else stringResource(R.string.channel_subscribe))
                            }
                        }
                    }

                    // Action Pills (Like / Dislike RYD / Download / Playlist / Share)
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                val likes = state.dislikeInfo?.likes ?: details?.likeCount ?: -1L
                                val dislikes = state.dislikeInfo?.dislikes ?: -1L
                                FilledTonalButton(onClick = {}) {
                                    Icon(Icons.Default.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (likes >= 0) Formatters.formatCount(likes) else "Like")
                                    if (dislikes >= 0) {
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Icon(Icons.Default.ThumbDown, contentDescription = "Dislikes", modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(Formatters.formatCount(dislikes))
                                    }
                                }
                            }
                            item {
                                FilledTonalButton(
                                    enabled = details != null,
                                    onClick = { showDownloadDialog = true },
                                    modifier = Modifier.testTag("player_download_button"),
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Download")
                                }
                            }
                            item {
                                FilledTonalButton(onClick = { onAddToPlaylist(video) }) {
                                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save")
                                }
                            }
                            item {
                                FilledTonalButton(onClick = { onShare(video) }) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_share))
                                }
                            }
                        }
                    }

                    // Expandable Description with Clickable Timestamps & URLs
                    if (details != null && details.description.isNotBlank()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showDescription = !showDescription },
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = if (showDescription) "Description (tap to collapse)" else "Description (tap to expand • clickable timestamps)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    if (showDescription) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        ClickableDescriptionText(
                                            rawText = details.description,
                                            onTimestampClick = controller::seekTo,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Tabs: Related | Comments | Queue
                    item {
                        TabRow(selectedTabIndex = activeTab) {
                            Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Related") })
                            Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Comments") })
                            Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("Queue (${state.queue.size})") })
                        }
                    }

                    when (activeTab) {
                        0 -> {
                            val related = details?.relatedVideos.orEmpty()
                            items(related, key = { it.id }) { rel ->
                                VideoCard(
                                    video = rel,
                                    onClick = { viewModel.playVideo(rel, related) },
                                    onChannelClick = if (rel.channelUrl.isNotBlank()) ({ onOpenChannel(rel.channelUrl) }) else null,
                                    onPlayNext = { controller.playNextInQueue(rel) },
                                    onAddToQueue = { controller.addToQueue(rel) },
                                    onAddToPlaylist = { onAddToPlaylist(rel) },
                                    onShare = { onShare(rel) },
                                )
                            }
                        }

                        1 -> {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Comments (${commentsState.comments.size})", style = MaterialTheme.typography.titleSmall)
                                    TextButton(onClick = viewModel::toggleCommentsSort) {
                                        Text(if (commentsState.sortNewestFirst) "Sorted: Newest" else "Sorted: Top")
                                    }
                                }
                            }
                            items(commentsState.comments, key = { it.id }) { comment ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(modifier = Modifier.padding(12.dp)) {
                                        AsyncImage(
                                            model = comment.authorAvatarUrl,
                                            contentDescription = comment.authorName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(32.dp).clip(CircleShape),
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${comment.authorName} • ${comment.publishedTimeText}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(comment.text, style = MaterialTheme.typography.bodyMedium)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                "👍 ${comment.likeCount}  •  ${comment.replyCount} replies",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                            if (commentsState.hasMore) {
                                item {
                                    OutlinedButton(
                                        onClick = { viewModel.loadComments(video.id, reset = false) },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("Load more comments")
                                    }
                                }
                            }
                        }

                        2 -> {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row {
                                        IconButton(onClick = controller::toggleShuffle) {
                                            Icon(
                                                Icons.Default.Shuffle,
                                                contentDescription = "Shuffle",
                                                tint = if (state.isShuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                        IconButton(onClick = controller::cycleLoopMode) {
                                            Icon(
                                                if (state.loopMode == LoopMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                                contentDescription = "Loop mode",
                                                tint = if (state.loopMode != LoopMode.OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                    FilledTonalButton(onClick = { showSaveQueueDialog = true }) {
                                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Save as Playlist")
                                    }
                                }
                            }
                            itemsIndexed(state.queue) { idx, qItem ->
                                val active = idx == state.currentQueueIndex
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { controller.playVideo(qItem, state.queue) },
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        AsyncImage(
                                            model = qItem.thumbnailUrl,
                                            contentDescription = qItem.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(width = 76.dp, height = 44.dp).clip(RoundedCornerShape(6.dp)),
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(qItem.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(qItem.channelName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(onClick = { controller.removeFromQueue(idx) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Remove from queue")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Quality Picker Dialog
    if (showQualityDialog && state.streamDetails != null) {
        val details = state.streamDetails!!
        AlertDialog(
            onDismissRequest = { showQualityDialog = false },
            title = { Text("Select Video Quality") },
            text = {
                LazyColumn(modifier = Modifier.height(280.dp)) {
                    items(details.videoStreams) { opt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    controller.selectVideoQuality(opt)
                                    showQualityDialog = false
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("${opt.resolution} ${if (opt.fps > 30) "${opt.fps}fps" else ""} (${opt.formatName})")
                            if (opt.itag == state.selectedVideoStream?.itag) {
                                Text("Active", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showQualityDialog = false }) { Text("Close") } },
        )
    }

    // Speed Dialog
    if (showSpeedDialog) {
        val speeds = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Playback Speed") },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    items(speeds) { spd ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    controller.setPlaybackSpeed(spd)
                                    showSpeedDialog = false
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("${spd}x")
                            if (spd == state.playbackSpeed) Text("Active", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSpeedDialog = false }) { Text("Close") } },
        )
    }

    // Subtitles & Audio Track Dialog
    if (showSubtitleDialog && state.streamDetails != null) {
        val details = state.streamDetails!!
        AlertDialog(
            onDismissRequest = { showSubtitleDialog = false },
            title = { Text("Subtitles & Audio Tracks") },
            text = {
                LazyColumn(modifier = Modifier.height(280.dp)) {
                    item { Text("Captions", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                    item {
                        Text(
                            "Off",
                            modifier = Modifier.fillMaxWidth().clickable {
                                controller.selectSubtitle(null)
                                showSubtitleDialog = false
                            }.padding(vertical = 8.dp),
                        )
                    }
                    items(details.subtitles) { sub ->
                        Text(
                            "${sub.displayName}${if (sub.isAutoGenerated) " (Auto)" else ""}",
                            modifier = Modifier.fillMaxWidth().clickable {
                                controller.selectSubtitle(sub)
                                showSubtitleDialog = false
                            }.padding(vertical = 8.dp),
                        )
                    }
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Audio Streams", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    items(details.audioStreams) { aud ->
                        Text(
                            "${aud.formatName} • ${aud.averageBitrate} kbps ${aud.audioTrackName}",
                            modifier = Modifier.fillMaxWidth().clickable {
                                controller.selectAudioStream(aud)
                                showSubtitleDialog = false
                            }.padding(vertical = 8.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSubtitleDialog = false }) { Text("Close") } },
        )
    }

    // Sleep Timer Dialog
    if (showSleepDialog) {
        val options = listOf(null to "Off", 15 to "15 min", 30 to "30 min", 45 to "45 min", 60 to "60 min", 90 to "90 min")
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text("Sleep Timer") },
            text = {
                Column {
                    options.forEach { (mins, label) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                controller.setSleepTimer(mins)
                                showSleepDialog = false
                            }.padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(label)
                            if (state.sleepTimerRemainingMinutes == mins) Text("Active", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSleepDialog = false }) { Text("Close") } },
        )
    }

    // Download Quality / Audio-Only Picker
    if (showDownloadDialog && state.streamDetails != null) {
        val details = state.streamDetails!!
        AlertDialog(
            onDismissRequest = { showDownloadDialog = false },
            title = { Text("Download Video or Audio") },
            text = {
                LazyColumn(modifier = Modifier.height(300.dp)) {
                    item { Text("Video (Muxed MP4)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                    items(details.videoStreams.distinctBy { it.resolution }) { vOpt ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                viewModel.enqueueDownload(
                                    DownloadMediaType.VIDEO_MUXED,
                                    vOpt,
                                    details.audioStreams.firstOrNull(),
                                )
                                showDownloadDialog = false
                            }.padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("${vOpt.resolution} (${vOpt.formatName})")
                            Text(if (vOpt.isVideoOnly) "DASH Mux" else "Direct", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Audio Only", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    items(details.audioStreams) { aOpt ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                viewModel.enqueueDownload(DownloadMediaType.AUDIO_ONLY, null, aOpt)
                                showDownloadDialog = false
                            }.padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("${aOpt.averageBitrate} kbps (${aOpt.formatName})")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDownloadDialog = false }) { Text("Cancel") } },
        )
    }

    if (showSaveQueueDialog) {
        var name by remember { mutableStateOf("Queue Mix") }
        AlertDialog(
            onDismissRequest = { showSaveQueueDialog = false },
            title = { Text("Save Queue as Playlist") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Playlist name") }, singleLine = true)
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        viewModel.saveQueueAsPlaylist(name)
                        showSaveQueueDialog = false
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSaveQueueDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ClickableDescriptionText(
    rawText: String,
    onTimestampClick: (Long) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val linkColor = MaterialTheme.colorScheme.primary
    val textColor = MaterialTheme.colorScheme.onSurface

    val annotated = remember(rawText) {
        val tsRegex = Regex("\\b(?:\\d{1,2}:)?\\d{1,2}:\\d{2}\\b")
        val urlRegex = Regex("https?://\\S+")
        buildAnnotatedString {
            append(rawText)
            tsRegex.findAll(rawText).forEach { match ->
                addStyle(
                    SpanStyle(color = linkColor, fontWeight = FontWeight.SemiBold),
                    match.range.first,
                    match.range.last + 1,
                )
                addStringAnnotation("TS", match.value, match.range.first, match.range.last + 1)
            }
            urlRegex.findAll(rawText).forEach { match ->
                addStyle(
                    SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                    match.range.first,
                    match.range.last + 1,
                )
                addStringAnnotation("URL", match.value, match.range.first, match.range.last + 1)
            }
        }
    }

    @Suppress("DEPRECATION")
    ClickableText(
        text = annotated,
        style = MaterialTheme.typography.bodySmall.copy(color = textColor),
        onClick = { offset ->
            annotated.getStringAnnotations(offset, offset).firstOrNull()?.let { ann ->
                when (ann.tag) {
                    "TS" -> Formatters.parseTimestampToMs(ann.item)?.let(onTimestampClick)
                    "URL" -> runCatching { uriHandler.openUri(ann.item) }
                }
            }
        },
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
