package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class PlaylistWithStats(
    val id: Long,
    val name: String,
    val description: String,
    val notes: String,
    val customCoverUri: String?,
    val folderId: Long?,
    val isPinned: Boolean,
    val isWatchLater: Boolean,
    val remoteUrl: String?,
    val sortOrder: String,
    val loopMode: String,
    val lastPlayedVideoId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val videoCount: Int,
    val totalDurationSeconds: Long,
)

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlist_folders ORDER BY name ASC")
    fun observeFolders(): Flow<List<PlaylistFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: PlaylistFolderEntity): Long

    @Query("DELETE FROM playlist_folders WHERE id = :folderId")
    suspend fun deleteFolder(folderId: Long)

    @Query(
        """
        SELECT p.*, COUNT(pi.id) AS videoCount, COALESCE(SUM(pi.durationSeconds), 0) AS totalDurationSeconds
        FROM playlists p
        LEFT JOIN playlist_items pi ON p.id = pi.playlistId
        GROUP BY p.id
        ORDER BY p.isWatchLater DESC, p.isPinned DESC, p.updatedAt DESC
        """,
    )
    fun observePlaylistsWithStats(): Flow<List<PlaylistWithStats>>

    @Query("SELECT * FROM playlists ORDER BY isWatchLater DESC, isPinned DESC, updatedAt DESC")
    suspend fun getAllPlaylistsOnce(): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?>

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    suspend fun getPlaylistById(playlistId: Long): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE isWatchLater = 1 LIMIT 1")
    suspend fun getWatchLaterPlaylist(): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Update
    suspend fun updatePlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :playlistId AND isWatchLater = 0")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position ASC, addedAt ASC")
    fun observePlaylistItems(playlistId: Long): Flow<List<PlaylistItemEntity>>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position ASC, addedAt ASC")
    suspend fun getPlaylistItemsOnce(playlistId: Long): List<PlaylistItemEntity>

    @Query("SELECT * FROM playlist_items ORDER BY addedAt DESC")
    suspend fun getAllPlaylistItemsOnce(): List<PlaylistItemEntity>

    @Query("SELECT thumbnailUrl FROM playlist_items WHERE playlistId = :playlistId AND thumbnailUrl != '' ORDER BY position ASC LIMIT 4")
    suspend fun getCoverThumbnails(playlistId: Long): List<String>

    @Query("SELECT COUNT(*) FROM playlist_items WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun countVideoInPlaylist(playlistId: Long, videoId: String): Int

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun getNextPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: PlaylistItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<PlaylistItemEntity>)

    @Update
    suspend fun updateItems(items: List<PlaylistItemEntity>)

    @Query("DELETE FROM playlist_items WHERE id = :itemId")
    suspend fun deleteItemById(itemId: Long)

    @Query("DELETE FROM playlist_items WHERE id IN (:itemIds)")
    suspend fun deleteItemsByIds(itemIds: List<Long>)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND isUnavailable = 1")
    suspend fun deleteUnavailableItems(playlistId: Long): Int

    @Query("UPDATE playlist_items SET isUnavailable = 1 WHERE videoId = :videoId")
    suspend fun markVideoUnavailable(videoId: String)

    @Query("UPDATE playlist_items SET watchedProgressMs = :progressMs, playCount = playCount + :incrementPlay WHERE videoId = :videoId")
    suspend fun updateVideoProgress(videoId: String, progressMs: Long, incrementPlay: Int)

    @Query("SELECT * FROM playlist_items ORDER BY addedAt DESC LIMIT 100")
    fun observeRecentlyAddedItems(): Flow<List<PlaylistItemEntity>>

    @Query("UPDATE playlists SET updatedAt = :timestamp WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: Long, timestamp: Long = System.currentTimeMillis())

    @Transaction
    suspend fun reorderItems(playlistId: Long, orderedIds: List<Long>) {
        val current = getPlaylistItemsOnce(playlistId).associateBy { it.id }
        val updated = orderedIds.mapIndexedNotNull { idx, id ->
            current[id]?.copy(position = idx)
        }
        if (updated.isNotEmpty()) {
            updateItems(updated)
            touchPlaylist(playlistId)
        }
    }
}

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY name ASC")
    fun observeSubscriptions(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions ORDER BY name ASC")
    suspend fun getAllSubscriptionsOnce(): List<SubscriptionEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM subscriptions WHERE channelId = :channelId OR url = :channelUrl)")
    fun observeIsSubscribed(channelId: String, channelUrl: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubscription(subscription: SubscriptionEntity)

    @Query("DELETE FROM subscriptions WHERE channelId = :channelId")
    suspend fun deleteSubscription(channelId: String)

    @Query("UPDATE subscriptions SET hasNewVideos = 0 WHERE channelId = :channelId")
    suspend fun clearNewBadge(channelId: String)

    @Query("SELECT * FROM subscription_videos ORDER BY fetchedAt DESC LIMIT 200")
    fun observeSubscriptionFeed(): Flow<List<SubscriptionVideoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFeedVideos(videos: List<SubscriptionVideoEntity>)

    @Query("DELETE FROM subscription_videos WHERE channelId = :channelId")
    suspend fun deleteVideosForChannel(channelId: String)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM watch_history ORDER BY lastWatchedAt DESC")
    fun observeHistory(): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history ORDER BY playCount DESC, lastWatchedAt DESC LIMIT 100")
    fun observeMostPlayed(): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history ORDER BY lastWatchedAt DESC LIMIT 100")
    suspend fun getHistoryOnce(): List<WatchHistoryEntity>

    @Query("SELECT * FROM watch_history WHERE videoId = :videoId LIMIT 1")
    suspend fun getByVideoId(videoId: String): WatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE videoId = :videoId")
    suspend fun deleteByVideoId(videoId: String)

    @Query("DELETE FROM watch_history")
    suspend fun clearAll()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM download_items ORDER BY createdAt DESC")
    fun observeDownloads(): Flow<List<DownloadItemEntity>>

    @Query("SELECT * FROM download_items WHERE status = 'COMPLETED' ORDER BY createdAt DESC")
    fun observeCompletedDownloads(): Flow<List<DownloadItemEntity>>

    @Query("SELECT * FROM download_items WHERE videoId = :videoId AND status = 'COMPLETED' LIMIT 1")
    suspend fun getCompletedForVideo(videoId: String): DownloadItemEntity?

    @Query("SELECT * FROM download_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadItemEntity?

    @Query("SELECT COUNT(*) FROM download_items WHERE status IN ('DOWNLOADING', 'MUXING')")
    suspend fun countActiveDownloads(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DownloadItemEntity)

    @Query("DELETE FROM download_items WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface CacheMetadataDao {
    @Query("SELECT * FROM cached_stream_metadata ORDER BY lastPlayedAt DESC")
    fun observeAll(): Flow<List<CachedStreamMetadataEntity>>

    @Query("SELECT * FROM cached_stream_metadata WHERE videoId = :videoId LIMIT 1")
    suspend fun getByVideoId(videoId: String): CachedStreamMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedStreamMetadataEntity)

    @Query("DELETE FROM cached_stream_metadata WHERE videoId = :videoId")
    suspend fun deleteByVideoId(videoId: String)

    @Query("DELETE FROM cached_stream_metadata")
    suspend fun clearAll()
}

@Dao
interface SponsorBlockDao {
    @Query("SELECT * FROM sponsorblock_segments WHERE videoId = :videoId ORDER BY startMs ASC")
    suspend fun getSegmentsForVideo(videoId: String): List<SponsorSegmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<SponsorSegmentEntity>)

    @Query("DELETE FROM sponsorblock_segments WHERE videoId = :videoId")
    suspend fun deleteForVideo(videoId: String)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY timestamp DESC LIMIT 30")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}
