package com.example.data.repository

import com.example.data.local.HistoryDao
import com.example.data.local.PlaylistDao
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistFolderEntity
import com.example.data.local.PlaylistItemEntity
import com.example.data.local.SubscriptionDao
import com.example.data.local.SubscriptionEntity
import com.example.data.local.WatchHistoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Full JSON backup & restore (plus NewPipe JSON subscription import compatibility).
 */
@Singleton
class BackupRepository @Inject constructor(
    private val playlistDao: PlaylistDao,
    private val subscriptionDao: SubscriptionDao,
    private val historyDao: HistoryDao,
    private val json: Json,
) {
    @Serializable
    data class TubeBackup(
        val version: Int = 1,
        val exportedAt: Long = System.currentTimeMillis(),
        val folders: List<FolderBackup> = emptyList(),
        val playlists: List<PlaylistBackup> = emptyList(),
        val subscriptions: List<SubscriptionBackup> = emptyList(),
        val history: List<HistoryBackup> = emptyList(),
    )

    @Serializable
    data class FolderBackup(val id: Long, val name: String, val createdAt: Long)

    @Serializable
    data class PlaylistBackup(
        val name: String,
        val description: String = "",
        val notes: String = "",
        val isPinned: Boolean = false,
        val isWatchLater: Boolean = false,
        val remoteUrl: String? = null,
        val items: List<PlaylistItemBackup> = emptyList(),
    )

    @Serializable
    data class PlaylistItemBackup(
        val videoId: String,
        val url: String,
        val title: String,
        val channelName: String,
        val channelUrl: String = "",
        val thumbnailUrl: String = "",
        val durationSeconds: Long = 0L,
    )

    @Serializable
    data class SubscriptionBackup(
        val channelId: String,
        val url: String,
        val name: String,
        val avatarUrl: String = "",
        val groupName: String = "General",
    )

    @Serializable
    data class HistoryBackup(
        val videoId: String,
        val url: String,
        val title: String,
        val channelName: String,
        val thumbnailUrl: String = "",
        val durationSeconds: Long = 0L,
        val positionMs: Long = 0L,
        val lastWatchedAt: Long = 0L,
    )

    // NewPipe export compatibility DTO
    @Serializable
    private data class NewPipeExportDto(
        val subscriptions: List<NewPipeSubDto> = emptyList(),
    )

    @Serializable
    private data class NewPipeSubDto(
        val service_id: Int = 0,
        val url: String = "",
        val name: String = "",
    )

    suspend fun exportFullBackupJson(): String = withContext(Dispatchers.IO) {
        val folders = emptyList<FolderBackup>()
        val allPlaylists = playlistDao.getAllPlaylistsOnce().map { p ->
            val items = playlistDao.getPlaylistItemsOnce(p.id).map {
                PlaylistItemBackup(
                    videoId = it.videoId,
                    url = it.url,
                    title = it.title,
                    channelName = it.channelName,
                    channelUrl = it.channelUrl,
                    thumbnailUrl = it.thumbnailUrl,
                    durationSeconds = it.durationSeconds,
                )
            }
            PlaylistBackup(
                name = p.name,
                description = p.description,
                notes = p.notes,
                isPinned = p.isPinned,
                isWatchLater = p.isWatchLater,
                remoteUrl = p.remoteUrl,
                items = items,
            )
        }
        val subs = subscriptionDao.getAllSubscriptionsOnce().map {
            SubscriptionBackup(it.channelId, it.url, it.name, it.avatarUrl, it.groupName)
        }
        val hist = historyDao.getHistoryOnce().map {
            HistoryBackup(it.videoId, it.url, it.title, it.channelName, it.thumbnailUrl, it.durationSeconds, it.positionMs, it.lastWatchedAt)
        }
        json.encodeToString(TubeBackup(folders = folders, playlists = allPlaylists, subscriptions = subs, history = hist))
    }

    suspend fun restoreFromJson(rawJson: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            // Try Tube full backup format first
            if (rawJson.contains("\"playlists\"") || rawJson.contains("\"history\"")) {
                val backup = json.decodeFromString<TubeBackup>(rawJson)
                backup.folders.forEach { playlistDao.insertFolder(PlaylistFolderEntity(name = it.name, createdAt = it.createdAt)) }
                backup.playlists.forEach { pb ->
                    val targetId = if (pb.isWatchLater) {
                        playlistDao.getWatchLaterPlaylist()?.id ?: playlistDao.insertPlaylist(
                            PlaylistEntity(name = pb.name, description = pb.description, notes = pb.notes, isPinned = true, isWatchLater = true)
                        )
                    } else {
                        playlistDao.insertPlaylist(
                            PlaylistEntity(name = pb.name, description = pb.description, notes = pb.notes, isPinned = pb.isPinned, remoteUrl = pb.remoteUrl)
                        )
                    }
                    val entities = pb.items.mapIndexed { idx, item ->
                        PlaylistItemEntity(
                            playlistId = targetId,
                            videoId = item.videoId,
                            url = item.url,
                            title = item.title,
                            channelName = item.channelName,
                            channelUrl = item.channelUrl,
                            thumbnailUrl = item.thumbnailUrl,
                            durationSeconds = item.durationSeconds,
                            position = idx,
                        )
                    }
                    playlistDao.insertItems(entities)
                }
                backup.subscriptions.forEach { s ->
                    subscriptionDao.upsertSubscription(
                        SubscriptionEntity(channelId = s.channelId, url = s.url, name = s.name, avatarUrl = s.avatarUrl, groupName = s.groupName)
                    )
                }
                backup.history.forEach { h ->
                    historyDao.upsert(
                        WatchHistoryEntity(
                            videoId = h.videoId,
                            url = h.url,
                            title = h.title,
                            channelName = h.channelName,
                            thumbnailUrl = h.thumbnailUrl,
                            durationSeconds = h.durationSeconds,
                            positionMs = h.positionMs,
                            lastWatchedAt = h.lastWatchedAt,
                        )
                    )
                }
                "Restored ${backup.playlists.size} playlists & ${backup.subscriptions.size} subscriptions"
            } else {
                // Fallback: NewPipe subscriptions JSON import
                val np = json.decodeFromString<NewPipeExportDto>(rawJson)
                val ytSubs = np.subscriptions.filter { it.service_id == 0 && it.url.isNotBlank() }
                ytSubs.forEach { sub ->
                    val id = sub.url.substringAfterLast("/").ifBlank { sub.url }
                    subscriptionDao.upsertSubscription(
                        SubscriptionEntity(channelId = id, url = sub.url, name = sub.name.ifBlank { id })
                    )
                }
                "Imported ${ytSubs.size} NewPipe subscriptions"
            }
        }
    }
}
