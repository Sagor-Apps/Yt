package com.example.data.repository

import com.example.data.cache.SmartCacheManager
import com.example.data.extractor.ExtractorMapper
import com.example.data.local.DownloadDao
import com.example.data.local.HistoryDao
import com.example.data.local.PlaylistDao
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistFolderEntity
import com.example.data.local.PlaylistItemEntity
import com.example.data.local.PlaylistWithStats
import com.example.data.local.SettingsDataStore
import com.example.data.local.SubscriptionDao
import com.example.data.local.SubscriptionEntity
import com.example.data.local.SubscriptionVideoEntity
import com.example.data.local.WatchHistoryEntity
import com.example.domain.model.LoopMode
import com.example.domain.model.PlaylistSortOrder
import com.example.domain.model.SmartPlaylistType
import com.example.domain.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class PlaylistUiSummary(
    val id: Long,
    val name: String,
    val description: String,
    val notes: String,
    val customCoverUri: String?,
    val mosaicThumbnails: List<String>,
    val folderId: Long?,
    val isPinned: Boolean,
    val isWatchLater: Boolean,
    val remoteUrl: String?,
    val sortOrder: PlaylistSortOrder,
    val loopMode: LoopMode,
    val lastPlayedVideoId: String?,
    val videoCount: Int,
    val totalDurationSeconds: Long,
    val updatedAt: Long,
)

@Singleton
class LibraryRepository @Inject constructor(
    private val playlistDao: PlaylistDao,
    private val subscriptionDao: SubscriptionDao,
    private val historyDao: HistoryDao,
    private val downloadDao: DownloadDao,
    private val smartCacheManager: SmartCacheManager,
    private val settingsDataStore: SettingsDataStore,
    private val youTubeRepository: YouTubeRepository,
) {

    val foldersFlow: Flow<List<PlaylistFolderEntity>> = playlistDao.observeFolders()

    val playlistsFlow: Flow<List<PlaylistUiSummary>> = playlistDao.observePlaylistsWithStats().map { list ->
        list.map { stats ->
            val thumbs = playlistDao.getCoverThumbnails(stats.id)
            stats.toSummary(thumbs)
        }
    }

    val subscriptionsFlow: Flow<List<SubscriptionEntity>> = subscriptionDao.observeSubscriptions()

    val subscriptionFeedFlow: Flow<List<VideoItem>> = subscriptionDao.observeSubscriptionFeed().map { items ->
        items.map {
            VideoItem(
                id = it.videoId,
                url = it.url,
                title = it.title,
                channelName = it.channelName,
                channelUrl = it.channelUrl,
                channelAvatarUrl = it.channelAvatarUrl,
                thumbnailUrl = it.thumbnailUrl,
                durationSeconds = it.durationSeconds,
                viewCount = it.viewCount,
                uploadDateText = it.uploadDateText,
            )
        }
    }

    val watchHistoryFlow: Flow<List<VideoItem>> = historyDao.observeHistory().map { list ->
        list.map { it.toVideoItem() }
    }

    suspend fun ensureWatchLaterExists(): Long = withContext(Dispatchers.IO) {
        playlistDao.getWatchLaterPlaylist()?.id ?: playlistDao.insertPlaylist(
            PlaylistEntity(
                name = "Watch Later",
                description = "Saved videos to watch anytime",
                isWatchLater = true,
                isPinned = true,
            )
        )
    }

    suspend fun createFolder(name: String): Long =
        playlistDao.insertFolder(PlaylistFolderEntity(name = name.trim()))

    suspend fun deleteFolder(folderId: Long) = playlistDao.deleteFolder(folderId)

    suspend fun createPlaylist(
        name: String,
        description: String = "",
        notes: String = "",
        folderId: Long? = null,
    ): Long = playlistDao.insertPlaylist(
        PlaylistEntity(
            name = name.trim(),
            description = description.trim(),
            notes = notes.trim(),
            folderId = folderId,
        )
    )

    suspend fun updatePlaylistMeta(
        playlistId: Long,
        name: String,
        description: String,
        notes: String,
        customCoverUri: String?,
        folderId: Long?,
        isPinned: Boolean,
        sortOrder: PlaylistSortOrder,
        loopMode: LoopMode,
    ) {
        val current = playlistDao.getPlaylistById(playlistId) ?: return
        playlistDao.updatePlaylist(
            current.copy(
                name = name.trim(),
                description = description,
                notes = notes,
                customCoverUri = customCoverUri,
                folderId = folderId,
                isPinned = isPinned,
                sortOrder = sortOrder.name,
                loopMode = loopMode.name,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun togglePinPlaylist(playlistId: Long) {
        val current = playlistDao.getPlaylistById(playlistId) ?: return
        playlistDao.updatePlaylist(current.copy(isPinned = !current.isPinned, updatedAt = System.currentTimeMillis()))
    }

    suspend fun duplicatePlaylist(playlistId: Long): Long? = withContext(Dispatchers.IO) {
        val source = playlistDao.getPlaylistById(playlistId) ?: return@withContext null
        val items = playlistDao.getPlaylistItemsOnce(playlistId)
        val newId = playlistDao.insertPlaylist(
            source.copy(
                id = 0L,
                name = "${source.name} (Copy)",
                isWatchLater = false,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
            )
        )
        playlistDao.insertItems(items.mapIndexed { idx, item -> item.copy(id = 0L, playlistId = newId, position = idx) })
        newId
    }

    suspend fun deletePlaylist(playlistId: Long) = playlistDao.deletePlaylist(playlistId)

    fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?> = playlistDao.observePlaylist(playlistId)

    fun observePlaylistItems(playlistId: Long): Flow<List<PlaylistItemEntity>> =
        playlistDao.observePlaylistItems(playlistId)

    suspend fun isDuplicateInPlaylist(playlistId: Long, videoId: String): Boolean =
        playlistDao.countVideoInPlaylist(playlistId, videoId) > 0

    suspend fun addVideoToPlaylist(
        playlistId: Long,
        video: VideoItem,
        allowDuplicate: Boolean = false,
    ): Boolean = withContext(Dispatchers.IO) {
        if (!allowDuplicate && playlistDao.countVideoInPlaylist(playlistId, video.id) > 0) {
            return@withContext false
        }
        val pos = playlistDao.getNextPosition(playlistId)
        playlistDao.insertItem(
            PlaylistItemEntity(
                playlistId = playlistId,
                videoId = video.id,
                url = video.url,
                title = video.title,
                channelName = video.channelName,
                channelUrl = video.channelUrl,
                thumbnailUrl = video.thumbnailUrl,
                durationSeconds = video.durationSeconds,
                position = pos,
            )
        )
        playlistDao.touchPlaylist(playlistId)
        true
    }

    suspend fun removePlaylistItem(itemId: Long) = playlistDao.deleteItemById(itemId)

    suspend fun restorePlaylistItem(item: PlaylistItemEntity) = playlistDao.insertItem(item)

    suspend fun bulkDeleteItems(itemIds: List<Long>) = playlistDao.deleteItemsByIds(itemIds)

    suspend fun bulkMoveOrCopyItems(
        items: List<PlaylistItemEntity>,
        targetPlaylistId: Long,
        move: Boolean,
    ) = withContext(Dispatchers.IO) {
        var nextPos = playlistDao.getNextPosition(targetPlaylistId)
        val copies = items.map { item ->
            item.copy(id = 0L, playlistId = targetPlaylistId, position = nextPos++, addedAt = System.currentTimeMillis())
        }
        playlistDao.insertItems(copies)
        playlistDao.touchPlaylist(targetPlaylistId)
        if (move) {
            playlistDao.deleteItemsByIds(items.map { it.id })
        }
    }

    suspend fun reorderPlaylistItems(playlistId: Long, orderedIds: List<Long>) =
        playlistDao.reorderItems(playlistId, orderedIds)

    suspend fun cleanUnavailableItems(playlistId: Long): Int =
        playlistDao.deleteUnavailableItems(playlistId)

    suspend fun setLastPlayedInPlaylist(playlistId: Long, videoId: String) {
        val current = playlistDao.getPlaylistById(playlistId) ?: return
        playlistDao.updatePlaylist(current.copy(lastPlayedVideoId = videoId))
    }

    suspend fun importRemotePlaylist(url: String): Result<Long> = withContext(Dispatchers.IO) {
        val detailsResult = youTubeRepository.getRemotePlaylist(url)
        detailsResult.map { details ->
            val playlistId = playlistDao.insertPlaylist(
                PlaylistEntity(
                    name = details.name.ifBlank { "Imported Playlist" },
                    description = "Imported from ${details.uploaderName}",
                    remoteUrl = details.url,
                )
            )
            val entities = details.videos.mapIndexed { index, v ->
                PlaylistItemEntity(
                    playlistId = playlistId,
                    videoId = v.id,
                    url = v.url,
                    title = v.title,
                    channelName = v.channelName,
                    channelUrl = v.channelUrl,
                    thumbnailUrl = v.thumbnailUrl,
                    durationSeconds = v.durationSeconds,
                    position = index,
                )
            }
            playlistDao.insertItems(entities)
            playlistId
        }
    }

    suspend fun syncRemotePlaylist(playlistId: Long): Result<Int> = withContext(Dispatchers.IO) {
        val entity = playlistDao.getPlaylistById(playlistId)
            ?: return@withContext Result.failure(IllegalArgumentException("Playlist not found"))
        val remoteUrl = entity.remoteUrl
            ?: return@withContext Result.failure(IllegalStateException("Not a synced remote playlist"))
        val detailsResult = youTubeRepository.getRemotePlaylist(remoteUrl)
        detailsResult.map { details ->
            val existingIds = playlistDao.getPlaylistItemsOnce(playlistId).map { it.videoId }.toSet()
            var nextPos = playlistDao.getNextPosition(playlistId)
            val newItems = details.videos.filter { it.id !in existingIds }.map { v ->
                PlaylistItemEntity(
                    playlistId = playlistId,
                    videoId = v.id,
                    url = v.url,
                    title = v.title,
                    channelName = v.channelName,
                    channelUrl = v.channelUrl,
                    thumbnailUrl = v.thumbnailUrl,
                    durationSeconds = v.durationSeconds,
                    position = nextPos++,
                )
            }
            if (newItems.isNotEmpty()) {
                playlistDao.insertItems(newItems)
                playlistDao.touchPlaylist(playlistId)
            }
            newItems.size
        }
    }

    fun observeSmartPlaylist(type: SmartPlaylistType): Flow<List<VideoItem>> {
        return when (type) {
            SmartPlaylistType.RECENTLY_PLAYED -> historyDao.observeHistory().map { list -> list.map { it.toVideoItem() } }
            SmartPlaylistType.MOST_PLAYED -> historyDao.observeMostPlayed().map { list -> list.map { it.toVideoItem() } }
            SmartPlaylistType.RECENTLY_ADDED -> playlistDao.observeRecentlyAddedItems().map { list ->
                list.distinctBy { it.videoId }.map { it.toVideoItem() }
            }
            SmartPlaylistType.DOWNLOADED -> downloadDao.observeCompletedDownloads().map { list ->
                list.map {
                    VideoItem(
                        id = it.videoId,
                        url = it.url,
                        title = it.title,
                        channelName = it.channelName,
                        thumbnailUrl = it.thumbnailUrl,
                        durationSeconds = it.durationSeconds,
                        isDownloaded = true,
                    )
                }
            }
            SmartPlaylistType.CACHED_OFFLINE -> smartCacheManager.cachedVideosFlow.map { list ->
                list.map {
                    VideoItem(
                        id = it.videoId,
                        url = "https://www.youtube.com/watch?v=${it.videoId}",
                        title = it.title,
                        channelName = it.channelName,
                        thumbnailUrl = it.thumbnailUrl,
                        durationSeconds = it.durationSeconds,
                        cachedPercentage = it.cachedPercentage,
                        cacheStatus = if (it.isFullyCached) com.example.domain.model.CacheStatus.FULL else com.example.domain.model.CacheStatus.PARTIAL,
                    )
                }
            }
        }
    }

    suspend fun exportPlaylistAsM3u(playlistId: Long): String = withContext(Dispatchers.IO) {
        val items = playlistDao.getPlaylistItemsOnce(playlistId)
        buildString {
            appendLine("#EXTM3U")
            items.forEach { item ->
                appendLine("#EXTINF:${item.durationSeconds},${item.channelName} - ${item.title}")
                appendLine(item.url)
            }
        }
    }

    suspend fun exportPlaylistAsCsv(playlistId: Long): String = withContext(Dispatchers.IO) {
        val items = playlistDao.getPlaylistItemsOnce(playlistId)
        buildString {
            appendLine("video_id,title,channel,duration_seconds,url")
            items.forEach { item ->
                val escTitle = "\"${item.title.replace("\"", "\"\"")}\""
                val escChannel = "\"${item.channelName.replace("\"", "\"\"")}\""
                appendLine("${item.videoId},$escTitle,$escChannel,${item.durationSeconds},${item.url}")
            }
        }
    }

    suspend fun toggleSubscription(
        channelId: String,
        channelUrl: String,
        name: String,
        avatarUrl: String,
        subscriberCount: Long,
        groupName: String = "General",
    ): Boolean = withContext(Dispatchers.IO) {
        val existing = subscriptionDao.getAllSubscriptionsOnce().any { it.channelId == channelId || it.url == channelUrl }
        if (existing) {
            subscriptionDao.deleteSubscription(channelId)
            subscriptionDao.deleteVideosForChannel(channelId)
            false
        } else {
            subscriptionDao.upsertSubscription(
                SubscriptionEntity(
                    channelId = channelId,
                    url = channelUrl,
                    name = name,
                    avatarUrl = avatarUrl,
                    subscriberCount = subscriberCount,
                    groupName = groupName,
                )
            )
            true
        }
    }

    fun observeIsSubscribed(channelId: String, channelUrl: String): Flow<Boolean> =
        subscriptionDao.observeIsSubscribed(channelId, channelUrl)

    suspend fun updateSubscriptionGroup(channelId: String, groupName: String) {
        val sub = subscriptionDao.getAllSubscriptionsOnce().firstOrNull { it.channelId == channelId } ?: return
        subscriptionDao.upsertSubscription(sub.copy(groupName = groupName.trim().ifBlank { "General" }))
    }

    suspend fun clearChannelNewBadge(channelId: String) = subscriptionDao.clearNewBadge(channelId)

    suspend fun refreshSubscriptionsFeed(): Int = withContext(Dispatchers.IO) {
        val subs = subscriptionDao.getAllSubscriptionsOnce()
        var addedCount = 0
        for (sub in subs) {
            val details = youTubeRepository.getChannelDetails(sub.url).getOrNull() ?: continue
            val videos = details.videos.take(8)
            val entities = videos.map { v ->
                SubscriptionVideoEntity(
                    videoId = v.id,
                    channelId = sub.channelId,
                    url = v.url,
                    title = v.title,
                    channelName = details.name,
                    channelUrl = details.url,
                    channelAvatarUrl = details.avatarUrl,
                    thumbnailUrl = v.thumbnailUrl,
                    durationSeconds = v.durationSeconds,
                    viewCount = v.viewCount,
                    uploadDateText = v.uploadDateText,
                )
            }
            if (entities.isNotEmpty()) {
                subscriptionDao.insertFeedVideos(entities)
                subscriptionDao.upsertSubscription(
                    sub.copy(
                        lastCheckedAt = System.currentTimeMillis(),
                        hasNewVideos = true,
                        avatarUrl = details.avatarUrl.ifBlank { sub.avatarUrl },
                    )
                )
                addedCount += entities.size
            }
        }
        addedCount
    }

    suspend fun recordWatchProgress(
        video: VideoItem,
        positionMs: Long,
        incrementPlayCount: Boolean,
    ) = withContext(Dispatchers.IO) {
        val settings = settingsDataStore.settingsFlow.first()
        if (!settings.pauseWatchHistory) {
            val existing = historyDao.getByVideoId(video.id)
            historyDao.upsert(
                WatchHistoryEntity(
                    videoId = video.id,
                    url = video.url,
                    title = video.title,
                    channelName = video.channelName,
                    channelUrl = video.channelUrl,
                    channelAvatarUrl = video.channelAvatarUrl,
                    thumbnailUrl = video.thumbnailUrl,
                    durationSeconds = video.durationSeconds,
                    positionMs = positionMs,
                    playCount = (existing?.playCount ?: 0) + if (incrementPlayCount) 1 else 0,
                    lastWatchedAt = System.currentTimeMillis(),
                )
            )
        }
        playlistDao.updateVideoProgress(video.id, positionMs, if (incrementPlayCount) 1 else 0)
    }

    suspend fun getSavedPositionMs(videoId: String): Long = withContext(Dispatchers.IO) {
        historyDao.getByVideoId(videoId)?.positionMs ?: 0L
    }

    suspend fun removeFromHistory(videoId: String) = historyDao.deleteByVideoId(videoId)
    suspend fun clearHistory() = historyDao.clearAll()

    private fun PlaylistWithStats.toSummary(thumbs: List<String>) = PlaylistUiSummary(
        id = id,
        name = name,
        description = description,
        notes = notes,
        customCoverUri = customCoverUri,
        mosaicThumbnails = thumbs,
        folderId = folderId,
        isPinned = isPinned,
        isWatchLater = isWatchLater,
        remoteUrl = remoteUrl,
        sortOrder = runCatching { PlaylistSortOrder.valueOf(sortOrder) }.getOrDefault(PlaylistSortOrder.MANUAL),
        loopMode = runCatching { LoopMode.valueOf(loopMode) }.getOrDefault(LoopMode.OFF),
        lastPlayedVideoId = lastPlayedVideoId,
        videoCount = videoCount,
        totalDurationSeconds = totalDurationSeconds,
        updatedAt = updatedAt,
    )

    private fun WatchHistoryEntity.toVideoItem() = VideoItem(
        id = videoId,
        url = url,
        title = title,
        channelName = channelName,
        channelUrl = channelUrl,
        channelAvatarUrl = channelAvatarUrl,
        thumbnailUrl = thumbnailUrl,
        durationSeconds = durationSeconds,
        watchedProgressMs = positionMs,
    )

    private fun PlaylistItemEntity.toVideoItem() = VideoItem(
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
