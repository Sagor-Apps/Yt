package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.cache.SmartCacheManager
import com.example.data.cache.TubeCacheKeyFactory
import com.example.data.local.DownloadDao
import com.example.data.local.SettingsDataStore
import com.example.data.repository.ExtrasRepository
import com.example.data.repository.LibraryRepository
import com.example.data.repository.SponsorBlockRepository
import com.example.data.repository.YouTubeRepository
import com.example.data.sync.ConnectivityObserver
import com.example.domain.model.AudioStreamOption
import com.example.domain.model.DeArrowInfo
import com.example.domain.model.DislikeInfo
import com.example.domain.model.LoopMode
import com.example.domain.model.SponsorAction
import com.example.domain.model.SponsorSegment
import com.example.domain.model.StreamDetails
import com.example.domain.model.SubtitleOption
import com.example.domain.model.VideoItem
import com.example.domain.model.VideoStreamOption
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class ActiveSponsorPrompt(
    val segment: SponsorSegment,
    val label: String,
)

data class PlayerUiState(
    val currentVideo: VideoItem? = null,
    val streamDetails: StreamDetails? = null,
    val queue: List<VideoItem> = emptyList(),
    val currentQueueIndex: Int = -1,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val isAudioOnly: Boolean = false,
    val isPlayingOfflineFile: Boolean = false,
    val loopMode: LoopMode = LoopMode.OFF,
    val isShuffleEnabled: Boolean = false,
    val selectedVideoStream: VideoStreamOption? = null,
    val selectedAudioStream: AudioStreamOption? = null,
    val selectedSubtitle: SubtitleOption? = null,
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val activeSponsorPrompt: ActiveSponsorPrompt? = null,
    val dislikeInfo: DislikeInfo? = null,
    val deArrowInfo: DeArrowInfo? = null,
    val sleepTimerRemainingMinutes: Int? = null,
    val isExpanded: Boolean = false,
    val isInPipMode: Boolean = false,
)

@Singleton
class PlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val youTubeRepository: YouTubeRepository,
    private val libraryRepository: LibraryRepository,
    private val sponsorBlockRepository: SponsorBlockRepository,
    private val extrasRepository: ExtrasRepository,
    private val smartCacheManager: SmartCacheManager,
    private val downloadDao: DownloadDao,
    private val settingsDataStore: SettingsDataStore,
    private val connectivityObserver: ConnectivityObserver,
    private val json: Json,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val queueFile = File(context.filesDir, "queue_state.json")

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _autoSkipUndoEvent = MutableSharedFlow<Pair<SponsorSegment, Long>>(extraBufferCapacity = 4)
    val autoSkipUndoEvent: SharedFlow<Pair<SponsorSegment, Long>> = _autoSkipUndoEvent.asSharedFlow()

    private var mediaController: MediaController? = null
    private var loadJob: Job? = null
    private var tickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private val skippedSegmentsForCurrentPlay = mutableSetOf<String>()
    private var urlRefreshRetryDoneForVideo: String? = null

    init {
        restoreQueueFromDisk()
        scope.launch { ensureControllerConnected() }
        startPositionTicker()
    }

    suspend fun ensureControllerConnected(): MediaController? {
        mediaController?.let { return it }
        return runCatching {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val controller = MediaController.Builder(context, token).buildAsync().await()
            attachListener(controller)
            mediaController = controller
            controller
        }.getOrNull()
    }

    fun getPlayer(): Player? = mediaController

    private fun attachListener(player: Player) {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
                if (!isPlaying) {
                    persistCurrentPosition(incrementCount = false)
                    val vid = _state.value.currentVideo?.id
                    if (vid != null) {
                        scope.launch { smartCacheManager.refreshCacheStatsForVideo(vid) }
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    handlePlaybackEnded()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val current = _state.value.currentVideo ?: return
                if (!_state.value.isPlayingOfflineFile && urlRefreshRetryDoneForVideo != current.id) {
                    // Stream URL likely expired; transparently re-extract and resume!
                    urlRefreshRetryDoneForVideo = current.id
                    val resumeAt = player.currentPosition
                    scope.launch {
                        _events.emit("Refreshing expired stream link…")
                        loadAndPlayInternal(current, resumePositionMs = resumeAt, forceRefresh = true)
                    }
                } else {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.localizedMessage ?: "Playback failed",
                        )
                    }
                }
            }
        })
    }

    fun expandPlayer() = _state.update { it.copy(isExpanded = true) }
    fun collapsePlayer() = _state.update { it.copy(isExpanded = false) }
    fun setPipMode(inPip: Boolean) = _state.update { it.copy(isInPipMode = inPip) }

    fun playVideo(video: VideoItem, queue: List<VideoItem>? = null, startExpanded: Boolean = true) {
        val targetQueue = if (!queue.isNullOrEmpty()) queue else {
            val existing = _state.value.queue
            if (existing.any { it.id == video.id }) existing else listOf(video) + existing
        }
        val idx = targetQueue.indexOfFirst { it.id == video.id }.coerceAtLeast(0)
        _state.update {
            it.copy(
                queue = targetQueue,
                currentQueueIndex = idx,
                isExpanded = startExpanded,
            )
        }
        persistQueueToDisk(targetQueue)
        scope.launch {
            val savedPos = libraryRepository.getSavedPositionMs(video.id)
            loadAndPlayInternal(video, resumePositionMs = savedPos, forceRefresh = false)
        }
    }

    fun playNextInQueue(video: VideoItem) {
        _state.update { st ->
            val currentIdx = st.currentQueueIndex
            val filtered = st.queue.filterNot { it.id == video.id }.toMutableList()
            val insertAt = if (currentIdx >= 0 && currentIdx < filtered.size) currentIdx + 1 else filtered.size
            filtered.add(insertAt, video)
            persistQueueToDisk(filtered)
            st.copy(queue = filtered)
        }
        scope.launch { _events.emit("Playing next: ${video.title}") }
    }

    fun addToQueue(video: VideoItem) {
        _state.update { st ->
            if (st.queue.any { it.id == video.id }) return@update st
            val updated = st.queue + video
            persistQueueToDisk(updated)
            st.copy(queue = updated)
        }
        scope.launch { _events.emit("Added to queue") }
    }

    fun removeFromQueue(index: Int) {
        _state.update { st ->
            if (index !in st.queue.indices) return@update st
            val mutable = st.queue.toMutableList()
            mutable.removeAt(index)
            val newIdx = when {
                mutable.isEmpty() -> -1
                index < st.currentQueueIndex -> st.currentQueueIndex - 1
                index == st.currentQueueIndex -> st.currentQueueIndex.coerceAtMost(mutable.lastIndex)
                else -> st.currentQueueIndex
            }
            persistQueueToDisk(mutable)
            st.copy(queue = mutable, currentQueueIndex = newIdx)
        }
    }

    fun moveQueueItem(from: Int, to: Int) {
        _state.update { st ->
            if (from !in st.queue.indices || to !in st.queue.indices) return@update st
            val mutable = st.queue.toMutableList()
            val item = mutable.removeAt(from)
            mutable.add(to, item)
            val currentId = st.currentVideo?.id
            val newIdx = mutable.indexOfFirst { it.id == currentId }
            persistQueueToDisk(mutable)
            st.copy(queue = mutable, currentQueueIndex = newIdx)
        }
    }

    fun playNext() {
        val st = _state.value
        if (st.queue.isEmpty()) return
        val nextIdx = if (st.isShuffleEnabled && st.queue.size > 1) {
            st.queue.indices.filter { it != st.currentQueueIndex }.random()
        } else {
            st.currentQueueIndex + 1
        }
        if (nextIdx in st.queue.indices) {
            val item = st.queue[nextIdx]
            _state.update { it.copy(currentQueueIndex = nextIdx) }
            scope.launch {
                val savedPos = libraryRepository.getSavedPositionMs(item.id)
                loadAndPlayInternal(item, resumePositionMs = savedPos, forceRefresh = false)
            }
        } else if (st.loopMode == LoopMode.ALL && st.queue.isNotEmpty()) {
            val item = st.queue.first()
            _state.update { it.copy(currentQueueIndex = 0) }
            scope.launch { loadAndPlayInternal(item, resumePositionMs = 0L, forceRefresh = false) }
        }
    }

    fun playPrevious() {
        val player = mediaController
        if (player != null && player.currentPosition > 4000L) {
            player.seekTo(0L)
            return
        }
        val st = _state.value
        val prevIdx = st.currentQueueIndex - 1
        if (prevIdx in st.queue.indices) {
            val item = st.queue[prevIdx]
            _state.update { it.copy(currentQueueIndex = prevIdx) }
            scope.launch {
                val savedPos = libraryRepository.getSavedPositionMs(item.id)
                loadAndPlayInternal(item, resumePositionMs = savedPos, forceRefresh = false)
            }
        }
    }

    private fun handlePlaybackEnded() {
        val st = _state.value
        when {
            st.loopMode == LoopMode.ONE -> {
                mediaController?.seekTo(0L)
                mediaController?.play()
            }
            st.currentQueueIndex + 1 < st.queue.size || (st.loopMode == LoopMode.ALL && st.queue.isNotEmpty()) -> {
                playNext()
            }
            else -> {
                scope.launch {
                    val autoPlay = settingsDataStore.settingsFlow.first().autoplayNext
                    val related = st.streamDetails?.relatedVideos?.firstOrNull()
                    if (autoPlay && related != null) {
                        playVideo(related, queue = st.queue + related, startExpanded = st.isExpanded)
                    }
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun loadAndPlayInternal(
        video: VideoItem,
        resumePositionMs: Long,
        forceRefresh: Boolean,
    ) {
        loadJob?.cancel()
        loadJob = scope.launch {
            skippedSegmentsForCurrentPlay.clear()
            urlRefreshRetryDoneForVideo = null
            _state.update {
                it.copy(
                    currentVideo = video,
                    isLoading = true,
                    errorMessage = null,
                    activeSponsorPrompt = null,
                    sponsorSegments = emptyList(),
                    dislikeInfo = null,
                    deArrowInfo = null,
                )
            }

            val controller = ensureControllerConnected()
            val settings = settingsDataStore.settingsFlow.first()

            // 1. Check permanent local download first!
            val localDownload = downloadDao.getCompletedForVideo(video.id)
            val localFile = localDownload?.filePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }

            // Fetch SponsorBlock + cached stream details in parallel
            val segments = sponsorBlockRepository.getSegments(video.id)

            if (localFile != null && !forceRefresh) {
                val cachedDetails = smartCacheManager.getCachedStreamDetails(video.id)
                val mediaItem = buildLocalMediaItem(video, localFile)
                controller?.apply {
                    setMediaItem(mediaItem)
                    setPlaybackSpeed(settings.defaultPlaybackSpeed)
                    prepare()
                    if (resumePositionMs > 2000L && resumePositionMs < (video.durationSeconds * 1000L - 5000L)) {
                        seekTo(resumePositionMs)
                    }
                    play()
                }
                _state.update {
                    it.copy(
                        isLoading = false,
                        isPlayingOfflineFile = true,
                        streamDetails = cachedDetails,
                        sponsorSegments = segments,
                        playbackSpeed = settings.defaultPlaybackSpeed,
                    )
                }
                libraryRepository.recordWatchProgress(video, resumePositionMs, incrementPlayCount = true)
                return@launch
            }

            // 2. Fetch StreamDetails (checks Room + SimpleCache before calling Extractor!)
            val detailsResult = youTubeRepository.getStreamDetails(video.url.ifBlank { video.id }, forceRefresh)
            detailsResult.onFailure { err ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Unable to extract video streams",
                        sponsorSegments = segments,
                    )
                }
                return@launch
            }

            val details = detailsResult.getOrThrow()
            val netState = connectivityObserver.refresh()
            val preset = if (netState.isWifi) settings.wifiQuality else settings.mobileQuality
            val chosenVideo = pickBestVideoStream(details.videoStreams, preset.maxHeight)
            val chosenAudio = pickBestAudioStream(details.audioStreams)

            // Save stream metadata to Room for offline re-playback
            smartCacheManager.saveStreamMetadata(
                details = details,
                videoItag = chosenVideo?.itag ?: 0,
                audioItag = chosenAudio?.itag ?: 0,
                qualityLabel = chosenVideo?.resolution ?: "Audio",
            )

            prepareExoPlayerStreams(
                details = details,
                videoOption = chosenVideo,
                audioOption = chosenAudio,
                subtitle = null,
                audioOnly = _state.value.isAudioOnly,
                resumePositionMs = resumePositionMs,
                speed = settings.defaultPlaybackSpeed,
            )

            _state.update {
                it.copy(
                    currentVideo = video.copy(
                        title = details.title,
                        channelName = details.channelName,
                        channelUrl = details.channelUrl,
                        channelAvatarUrl = details.channelAvatarUrl.ifBlank { video.channelAvatarUrl },
                        thumbnailUrl = details.thumbnailUrl.ifBlank { video.thumbnailUrl },
                        durationSeconds = details.durationSeconds,
                    ),
                    streamDetails = details,
                    isLoading = false,
                    isPlayingOfflineFile = false,
                    selectedVideoStream = chosenVideo,
                    selectedAudioStream = chosenAudio,
                    sponsorSegments = segments,
                    playbackSpeed = settings.defaultPlaybackSpeed,
                )
            }

            libraryRepository.recordWatchProgress(video, resumePositionMs, incrementPlayCount = true)

            // Preload full video into SimpleCache if enabled
            smartCacheManager.startFullVideoPreloadIfEnabled(
                details = details,
                videoUrl = chosenVideo?.url,
                videoItag = chosenVideo?.itag ?: 0,
                audioUrl = chosenAudio?.url,
                audioItag = chosenAudio?.itag ?: 0,
            )

            // Fetch RYD & DeArrow asynchronously
            launch {
                if (settings.returnYouTubeDislikeEnabled) {
                    val ryd = extrasRepository.getDislikes(details.id)
                    _state.update { it.copy(dislikeInfo = ryd) }
                }
                if (settings.deArrowEnabled) {
                    val da = extrasRepository.getDeArrow(details.id)
                    _state.update { it.copy(deArrowInfo = da) }
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun prepareExoPlayerStreams(
        details: StreamDetails,
        videoOption: VideoStreamOption?,
        audioOption: AudioStreamOption?,
        subtitle: SubtitleOption?,
        audioOnly: Boolean,
        resumePositionMs: Long,
        speed: Float,
    ) {
        val controller = ensureControllerConnected() ?: return
        val metadata = MediaMetadata.Builder()
            .setTitle(details.title)
            .setArtist(details.channelName)
            .setArtworkUri(Uri.parse(details.thumbnailUrl))
            .build()

        val subtitleConfigs = if (subtitle != null) {
            listOf(
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle.url))
                    .setMimeType(subtitle.mimeType.ifBlank { MimeTypes.TEXT_VTT })
                    .setLanguage(subtitle.languageCode)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
            )
        } else {
            emptyList()
        }

        // MediaController talks to PlaybackService over Binder, so for merged DASH streams we
        // can either pass DASH/HLS/Progressive MediaItem or configure ExoPlayer directly via MediaItem!
        // Note: When separate video-only + audio-only streams are used, we can play via ExoPlayer
        // inside PlaybackService OR build a DASH/single-URI MediaItem. Wait: MediaController's
        // setMediaItems(list) doesn't pass MergingMediaSource directly across Binder; instead,
        // if we want MergingMediaSource AND MediaSessionService in the same process, let's build
        // a custom MediaItem with subtitle/tag OR play via a shared local ExoPlayer? Wait:
        // PlaybackService IS in the same app process! Even better: MediaController supports
        // `details.dashMpdUrl` / `details.hlsUrl` OR muxed stream URI, AND if we want true
        // separate video-only + audio-only stream merging (1080p/1440p/4K), we can register the
        // audio track URI in MediaItem's requestMetadata.extras so PlaybackService's MediaSession
        // wraps it in MergingMediaSource, OR let's check: in Media3, `MediaSource.Factory` in
        // PlaybackService receives the `MediaItem`!
        val targetMediaItem = when {
            audioOnly && audioOption != null -> {
                val key = TubeCacheKeyFactory.registerUrlKey(audioOption.url, details.id, audioOption.itag, "audio")
                MediaItem.Builder()
                    .setMediaId("${details.id}_audio_${audioOption.itag}")
                    .setUri(audioOption.url)
                    .setCustomCacheKey(key)
                    .setMediaMetadata(metadata)
                    .build()
            }
            videoOption != null && !videoOption.isVideoOnly -> {
                val key = TubeCacheKeyFactory.registerUrlKey(videoOption.url, details.id, videoOption.itag, "muxed")
                MediaItem.Builder()
                    .setMediaId("${details.id}_muxed_${videoOption.itag}")
                    .setUri(videoOption.url)
                    .setCustomCacheKey(key)
                    .setSubtitleConfigurations(subtitleConfigs)
                    .setMediaMetadata(metadata)
                    .build()
            }
            videoOption != null && audioOption != null -> {
                // Separate DASH video-only + audio-only streams: pass audio URL + cache key via extras
                // AND use a custom MediaSource.Factory? Even simpler & 100% MediaController-compatible:
                // Use ExoPlayer's MediaItem with RequestMetadata extras handled in CustomMediaSourceFactory,
                // OR if dashMpdUrl is null, we can construct a MergingMediaSource directly inside
                // PlaybackService's custom MediaSource.Factory! Let's support that cleanly via extras!
                val vKey = TubeCacheKeyFactory.registerUrlKey(videoOption.url, details.id, videoOption.itag, "video")
                val aKey = TubeCacheKeyFactory.registerUrlKey(audioOption.url, details.id, audioOption.itag, "audio")
                val extras = android.os.Bundle().apply {
                    putString("tube_audio_url", audioOption.url)
                    putString("tube_audio_cache_key", aKey)
                }
                MediaItem.Builder()
                    .setMediaId("${details.id}_v${videoOption.itag}_a${audioOption.itag}")
                    .setUri(videoOption.url)
                    .setCustomCacheKey(vKey)
                    .setSubtitleConfigurations(subtitleConfigs)
                    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setExtras(extras).build())
                    .setMediaMetadata(metadata)
                    .build()
            }
            !details.hlsUrl.isNullOrBlank() -> {
                MediaItem.Builder()
                    .setMediaId("${details.id}_hls")
                    .setUri(details.hlsUrl)
                    .setMimeType(MimeTypes.APPLICATION_M3U8)
                    .setMediaMetadata(metadata)
                    .build()
            }
            audioOption != null -> {
                val key = TubeCacheKeyFactory.registerUrlKey(audioOption.url, details.id, audioOption.itag, "audio")
                MediaItem.Builder()
                    .setMediaId("${details.id}_audio_${audioOption.itag}")
                    .setUri(audioOption.url)
                    .setCustomCacheKey(key)
                    .setMediaMetadata(metadata)
                    .build()
            }
            else -> return
        }

        controller.setMediaItem(targetMediaItem)
        controller.setPlaybackSpeed(speed)
        controller.prepare()
        if (resumePositionMs > 2000L && (details.durationSeconds <= 0 || resumePositionMs < details.durationSeconds * 1000L - 5000L)) {
            controller.seekTo(resumePositionMs)
        }
        controller.play()
    }

    private fun buildLocalMediaItem(video: VideoItem, file: File): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(video.title)
            .setArtist(video.channelName)
            .setArtworkUri(Uri.parse(video.thumbnailUrl))
            .build()
        return MediaItem.Builder()
            .setMediaId("offline_${video.id}")
            .setUri(Uri.fromFile(file))
            .setMediaMetadata(metadata)
            .build()
    }

    fun togglePlayPause() {
        val player = mediaController ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun seekBy(deltaMs: Long) {
        val player = mediaController ?: return
        val target = (player.currentPosition + deltaMs).coerceIn(0L, player.duration.coerceAtLeast(0L))
        player.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3.0f)
        mediaController?.setPlaybackSpeed(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun selectVideoQuality(option: VideoStreamOption) {
        val details = _state.value.streamDetails ?: return
        val audio = _state.value.selectedAudioStream ?: details.audioStreams.firstOrNull()
        val pos = mediaController?.currentPosition ?: _state.value.positionMs
        _state.update { it.copy(selectedVideoStream = option, isAudioOnly = false) }
        scope.launch {
            smartCacheManager.saveStreamMetadata(details, option.itag, audio?.itag ?: 0, option.resolution)
            prepareExoPlayerStreams(details, option, audio, _state.value.selectedSubtitle, false, pos, _state.value.playbackSpeed)
            smartCacheManager.startFullVideoPreloadIfEnabled(details, option.url, option.itag, audio?.url, audio?.itag ?: 0)
        }
    }

    fun selectAudioStream(option: AudioStreamOption) {
        val details = _state.value.streamDetails ?: return
        val video = _state.value.selectedVideoStream
        val pos = mediaController?.currentPosition ?: _state.value.positionMs
        _state.update { it.copy(selectedAudioStream = option) }
        scope.launch {
            prepareExoPlayerStreams(details, video, option, _state.value.selectedSubtitle, _state.value.isAudioOnly, pos, _state.value.playbackSpeed)
        }
    }

    fun selectSubtitle(option: SubtitleOption?) {
        val details = _state.value.streamDetails ?: return
        val pos = mediaController?.currentPosition ?: _state.value.positionMs
        _state.update { it.copy(selectedSubtitle = option) }
        scope.launch {
            prepareExoPlayerStreams(
                details,
                _state.value.selectedVideoStream,
                _state.value.selectedAudioStream,
                option,
                _state.value.isAudioOnly,
                pos,
                _state.value.playbackSpeed,
            )
        }
    }

    fun toggleAudioOnlyMode() {
        val next = !_state.value.isAudioOnly
        val details = _state.value.streamDetails ?: return
        val pos = mediaController?.currentPosition ?: _state.value.positionMs
        _state.update { it.copy(isAudioOnly = next) }
        scope.launch {
            prepareExoPlayerStreams(
                details,
                _state.value.selectedVideoStream,
                _state.value.selectedAudioStream,
                _state.value.selectedSubtitle,
                next,
                pos,
                _state.value.playbackSpeed,
            )
        }
    }

    fun cycleLoopMode() {
        val next = when (_state.value.loopMode) {
            LoopMode.OFF -> LoopMode.ALL
            LoopMode.ALL -> LoopMode.ONE
            LoopMode.ONE -> LoopMode.OFF
        }
        _state.update { it.copy(loopMode = next) }
    }

    fun toggleShuffle() {
        _state.update { it.copy(isShuffleEnabled = !it.isShuffleEnabled) }
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.update { it.copy(sleepTimerRemainingMinutes = null) }
            return
        }
        _state.update { it.copy(sleepTimerRemainingMinutes = minutes) }
        sleepTimerJob = scope.launch {
            var remaining = minutes
            while (remaining > 0) {
                delay(60_000L)
                remaining--
                _state.update { it.copy(sleepTimerRemainingMinutes = if (remaining > 0) remaining else null) }
            }
            mediaController?.pause()
            _events.emit("Sleep timer paused playback")
        }
    }

    fun skipActiveSponsorPrompt() {
        val prompt = _state.value.activeSponsorPrompt ?: return
        skippedSegmentsForCurrentPlay.add(prompt.segment.uuid)
        seekTo(prompt.segment.endMs)
        _state.update { it.copy(activeSponsorPrompt = null) }
    }

    fun undoSponsorSkip(segment: SponsorSegment, previousPositionMs: Long) {
        skippedSegmentsForCurrentPlay.add(segment.uuid)
        seekTo(previousPositionMs)
    }

    fun stopAndDismiss() {
        persistCurrentPosition(incrementCount = false)
        mediaController?.stop()
        mediaController?.clearMediaItems()
        _state.update { PlayerUiState(queue = it.queue) }
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            var tickCounter = 0
            while (true) {
                delay(250L)
                val player = mediaController
                if (player != null) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it > 0L } ?: (_state.value.currentVideo?.durationSeconds?.times(1000L) ?: 0L)
                    val buf = player.bufferedPosition.coerceAtLeast(0L)
                    _state.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            bufferedPositionMs = buf,
                            isPlaying = player.isPlaying,
                        )
                    }
                    if (player.isPlaying) {
                        checkSponsorBlockAtPosition(pos)
                        tickCounter++
                        if (tickCounter % 20 == 0) {
                            persistCurrentPosition(incrementCount = false)
                        }
                    }
                }
            }
        }
    }

    private fun checkSponsorBlockAtPosition(posMs: Long) {
        val segments = _state.value.sponsorSegments
        if (segments.isEmpty()) return

        val active = segments.firstOrNull { posMs in it.startMs until it.endMs }
        if (active == null) {
            if (_state.value.activeSponsorPrompt != null) {
                _state.update { it.copy(activeSponsorPrompt = null) }
            }
            return
        }

        scope.launch {
            val settings = settingsDataStore.settingsFlow.first()
            if (!settings.sponsorBlockEnabled) return@launch
            val cat = active.category ?: return@launch
            val action = settings.sponsorActions[cat] ?: SponsorAction.SHOW_BUTTON
            when (action) {
                SponsorAction.AUTO_SKIP -> {
                    if (skippedSegmentsForCurrentPlay.add(active.uuid)) {
                        val prevPos = posMs
                        seekTo(active.endMs)
                        _autoSkipUndoEvent.emit(active to prevPos)
                    }
                }
                SponsorAction.SHOW_BUTTON -> {
                    _state.update {
                        it.copy(activeSponsorPrompt = ActiveSponsorPrompt(active, "Skip ${cat.displayLabel}"))
                    }
                }
                SponsorAction.SEEKBAR_ONLY, SponsorAction.DISABLED -> {
                    _state.update { it.copy(activeSponsorPrompt = null) }
                }
            }
        }
    }

    private fun persistCurrentPosition(incrementCount: Boolean) {
        val video = _state.value.currentVideo ?: return
        val pos = mediaController?.currentPosition ?: _state.value.positionMs
        scope.launch {
            libraryRepository.recordWatchProgress(video, pos, incrementPlayCount = incrementCount)
        }
    }

    private fun persistQueueToDisk(queue: List<VideoItem>) {
        scope.launch(Dispatchers.IO) {
            runCatching { queueFile.writeText(json.encodeToString(queue.take(100))) }
        }
    }

    private fun restoreQueueFromDisk() {
        scope.launch(Dispatchers.IO) {
            if (!queueFile.exists()) return@launch
            runCatching {
                val restored = json.decodeFromString<List<VideoItem>>(queueFile.readText())
                if (restored.isNotEmpty()) {
                    _state.update { it.copy(queue = restored, currentQueueIndex = 0) }
                }
            }
        }
    }

    private fun pickBestVideoStream(streams: List<VideoStreamOption>, maxHeight: Int): VideoStreamOption? {
        if (streams.isEmpty()) return null
        val withinCap = streams.filter { it.height <= maxHeight }
        val pool = withinCap.ifEmpty { streams }
        return pool.maxWithOrNull(compareBy<VideoStreamOption> { it.height }.thenBy { it.fps }.thenBy { !it.isVideoOnly })
    }

    private fun pickBestAudioStream(streams: List<AudioStreamOption>): AudioStreamOption? {
        if (streams.isEmpty()) return null
        return streams.firstOrNull { it.mimeType.contains("mp4", ignoreCase = true) } ?: streams.first()
    }
}
