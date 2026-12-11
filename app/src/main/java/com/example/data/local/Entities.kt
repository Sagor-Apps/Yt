package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "playlist_folders")
data class PlaylistFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playlists",
    indices = [Index("folderId"), Index("isPinned")],
)
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String = "",
    val notes: String = "",
    val customCoverUri: String? = null,
    val folderId: Long? = null,
    val isPinned: Boolean = false,
    val isWatchLater: Boolean = false,
    val remoteUrl: String? = null,
    val sortOrder: String = "MANUAL",
    val loopMode: String = "OFF",
    val lastPlayedVideoId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playlist_items",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("playlistId"), Index("videoId")],
)
data class PlaylistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val playlistId: Long,
    val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelUrl: String = "",
    val thumbnailUrl: String = "",
    val durationSeconds: Long = 0L,
    val position: Int = 0,
    val addedAt: Long = System.currentTimeMillis(),
    val playCount: Int = 0,
    val watchedProgressMs: Long = 0L,
    val isUnavailable: Boolean = false,
)

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey val channelId: String,
    val url: String,
    val name: String,
    val avatarUrl: String = "",
    val subscriberCount: Long = -1L,
    val groupName: String = "General",
    val subscribedAt: Long = System.currentTimeMillis(),
    val lastCheckedAt: Long = 0L,
    val hasNewVideos: Boolean = false,
)

@Entity(
    tableName = "subscription_videos",
    indices = [Index("channelId"), Index("fetchedAt")],
)
data class SubscriptionVideoEntity(
    @PrimaryKey val videoId: String,
    val channelId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelUrl: String,
    val channelAvatarUrl: String,
    val thumbnailUrl: String,
    val durationSeconds: Long,
    val viewCount: Long,
    val uploadDateText: String,
    val fetchedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelUrl: String = "",
    val channelAvatarUrl: String = "",
    val thumbnailUrl: String = "",
    val durationSeconds: Long = 0L,
    val positionMs: Long = 0L,
    val playCount: Int = 1,
    val lastWatchedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "download_items", indices = [Index("videoId"), Index("status")])
data class DownloadItemEntity(
    @PrimaryKey val id: String,
    val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val durationSeconds: Long,
    val mediaType: String,
    val qualityLabel: String,
    val selectedVideoItag: Int,
    val selectedAudioItag: Int,
    val status: String,
    val progressPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val filePath: String? = null,
    val exportedUri: String? = null,
    val errorMessage: String? = null,
    val playlistId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "cached_stream_metadata")
data class CachedStreamMetadataEntity(
    @PrimaryKey val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelUrl: String,
    val channelAvatarUrl: String,
    val thumbnailUrl: String,
    val durationSeconds: Long,
    val selectedVideoItag: Int,
    val selectedAudioItag: Int,
    val qualityLabel: String,
    val streamDetailsJson: String,
    val bytesCached: Long = 0L,
    val totalEstimatedBytes: Long = 0L,
    val cachedPercentage: Int = 0,
    val isFullyCached: Boolean = false,
    val lastPlayedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "sponsorblock_segments",
    indices = [Index("videoId")],
)
data class SponsorSegmentEntity(
    @PrimaryKey val uuid: String,
    val videoId: String,
    val categoryKey: String,
    val startMs: Long,
    val endMs: Long,
    val cachedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val timestamp: Long = System.currentTimeMillis(),
)
