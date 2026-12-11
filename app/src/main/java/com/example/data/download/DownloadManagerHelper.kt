package com.example.data.download

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.cache.SmartCacheManager
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadItemEntity
import com.example.data.local.SettingsDataStore
import com.example.domain.model.AudioStreamOption
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadMediaType
import com.example.domain.model.DownloadStatus
import com.example.domain.model.StreamDetails
import com.example.domain.model.VideoItem
import com.example.domain.model.VideoStreamOption
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadManagerHelper @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workManager: WorkManager,
    private val downloadDao: DownloadDao,
    private val smartCacheManager: SmartCacheManager,
    private val settingsDataStore: SettingsDataStore,
) {
    val downloadsFlow: Flow<List<DownloadItem>> = downloadDao.observeDownloads().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun enqueueDownload(
        details: StreamDetails,
        mediaType: DownloadMediaType,
        videoOption: VideoStreamOption?,
        audioOption: AudioStreamOption?,
        playlistId: Long? = null,
    ): String = withContext(Dispatchers.IO) {
        val id = "${details.id}_${mediaType.name}_${videoOption?.itag ?: audioOption?.itag ?: 0}"
        val qualityLabel = when (mediaType) {
            DownloadMediaType.AUDIO_ONLY -> "${audioOption?.averageBitrate ?: 128} kbps (${audioOption?.formatName ?: "M4A"})"
            DownloadMediaType.VIDEO_MUXED -> videoOption?.resolution ?: "Auto"
        }
        val entity = DownloadItemEntity(
            id = id,
            videoId = details.id,
            url = details.url,
            title = details.title,
            channelName = details.channelName,
            thumbnailUrl = details.thumbnailUrl,
            durationSeconds = details.durationSeconds,
            mediaType = mediaType.name,
            qualityLabel = qualityLabel,
            selectedVideoItag = videoOption?.itag ?: 0,
            selectedAudioItag = audioOption?.itag ?: 0,
            status = DownloadStatus.QUEUED.name,
            playlistId = playlistId,
        )
        downloadDao.upsert(entity)
        scheduleWorker(id)
        id
    }

    suspend fun enqueuePlaylistDownload(videos: List<VideoItem>, playlistId: Long) = withContext(Dispatchers.IO) {
        for (v in videos) {
            val id = "${v.id}_VIDEO_MUXED_auto"
            if (downloadDao.getById(id)?.status == DownloadStatus.COMPLETED.name) continue
            downloadDao.upsert(
                DownloadItemEntity(
                    id = id,
                    videoId = v.id,
                    url = v.url,
                    title = v.title,
                    channelName = v.channelName,
                    thumbnailUrl = v.thumbnailUrl,
                    durationSeconds = v.durationSeconds,
                    mediaType = DownloadMediaType.VIDEO_MUXED.name,
                    qualityLabel = "Best",
                    selectedVideoItag = 0,
                    selectedAudioItag = 0,
                    status = DownloadStatus.QUEUED.name,
                    playlistId = playlistId,
                )
            )
            scheduleWorker(id)
        }
    }

    /**
     * Converts a cached video in SmartCache into a permanent offline download ("Keep this video")
     * without re-downloading when streams are already cached.
     */
    suspend fun keepCachedVideoAsDownload(videoId: String): Boolean = withContext(Dispatchers.IO) {
        val details = smartCacheManager.getCachedStreamDetails(videoId) ?: return@withContext false
        val downloadsDir = File(context.filesDir, "downloads").apply { mkdirs() }
        val safeName = details.title.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").trim().take(60).ifBlank { videoId }
        val targetFile = File(downloadsDir, "${safeName}_$videoId.mp4")

        val muxed = details.videoStreams.firstOrNull { !it.isVideoOnly }
        if (muxed != null) {
            val ok = smartCacheManager.exportCachedStreamToFile(videoId, muxed.itag, "muxed", muxed.url, targetFile)
            if (ok) {
                downloadDao.upsert(
                    DownloadItemEntity(
                        id = "${videoId}_kept_${UUID.randomUUID().toString().take(6)}",
                        videoId = videoId,
                        url = details.url,
                        title = details.title,
                        channelName = details.channelName,
                        thumbnailUrl = details.thumbnailUrl,
                        durationSeconds = details.durationSeconds,
                        mediaType = DownloadMediaType.VIDEO_MUXED.name,
                        qualityLabel = muxed.resolution,
                        selectedVideoItag = muxed.itag,
                        selectedAudioItag = 0,
                        status = DownloadStatus.COMPLETED.name,
                        progressPercent = 100,
                        downloadedBytes = targetFile.length(),
                        totalBytes = targetFile.length(),
                        filePath = targetFile.absolutePath,
                    )
                )
                return@withContext true
            }
        }

        // Fallback: enqueue regular download at best available cached quality
        val vOpt = details.videoStreams.firstOrNull()
        val aOpt = details.audioStreams.firstOrNull()
        enqueueDownload(details, DownloadMediaType.VIDEO_MUXED, vOpt, aOpt)
        true
    }

    suspend fun pauseDownload(id: String) = withContext(Dispatchers.IO) {
        val current = downloadDao.getById(id) ?: return@withContext
        downloadDao.upsert(current.copy(status = DownloadStatus.PAUSED.name))
        workManager.cancelUniqueWork("dl_$id")
    }

    suspend fun resumeOrRetryDownload(id: String) = withContext(Dispatchers.IO) {
        val current = downloadDao.getById(id) ?: return@withContext
        downloadDao.upsert(current.copy(status = DownloadStatus.QUEUED.name, errorMessage = null))
        scheduleWorker(id)
    }

    suspend fun cancelDownload(id: String) = withContext(Dispatchers.IO) {
        val current = downloadDao.getById(id) ?: return@withContext
        downloadDao.upsert(current.copy(status = DownloadStatus.CANCELLED.name))
        workManager.cancelUniqueWork("dl_$id")
        cleanupTempFiles(id)
    }

    suspend fun deleteDownload(id: String) = withContext(Dispatchers.IO) {
        workManager.cancelUniqueWork("dl_$id")
        val current = downloadDao.getById(id)
        current?.filePath?.let { path -> runCatching { File(path).delete() } }
        cleanupTempFiles(id)
        downloadDao.deleteById(id)
    }

    suspend fun exportDownloadToFolder(id: String, treeUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val item = downloadDao.getById(id) ?: return@withContext false
        val path = item.filePath ?: return@withContext false
        val file = File(path)
        if (!file.exists()) return@withContext false

        return@withContext runCatching {
            val dir = DocumentFile.fromTreeUri(context, treeUri) ?: return@runCatching false
            val mime = if (file.extension.equals("mp4", true)) "video/mp4" else "audio/mp4"
            val doc = dir.createFile(mime, file.name) ?: return@runCatching false
            context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            }
            downloadDao.upsert(item.copy(exportedUri = doc.uri.toString()))
            true
        }.getOrDefault(false)
    }

    fun calculateTotalDownloadStorageBytes(): Long {
        val dir = File(context.filesDir, "downloads")
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private suspend fun scheduleWorker(downloadId: String) {
        val settings = settingsDataStore.settingsFlow.first()
        val netType = if (settings.downloadWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(netType)
            .build()

        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(DownloadWorker.KEY_DOWNLOAD_ID to downloadId))
            .addTag("tube_download")
            .build()

        workManager.enqueueUniqueWork(
            "dl_$downloadId",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    private fun cleanupTempFiles(id: String) {
        val dir = File(context.filesDir, "downloads")
        listOf("${id}_audio.part", "${id}_muxed.part", "${id}_v.part", "${id}_a.part").forEach {
            runCatching { File(dir, it).delete() }
        }
    }

    private fun DownloadItemEntity.toDomain() = DownloadItem(
        id = id,
        videoId = videoId,
        title = title,
        channelName = channelName,
        thumbnailUrl = thumbnailUrl,
        durationSeconds = durationSeconds,
        mediaType = runCatching { DownloadMediaType.valueOf(mediaType) }.getOrDefault(DownloadMediaType.VIDEO_MUXED),
        qualityLabel = qualityLabel,
        status = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED),
        progressPercent = progressPercent,
        downloadedBytes = downloadedBytes,
        totalBytes = totalBytes,
        filePath = filePath,
        exportedUri = exportedUri,
        errorMessage = errorMessage,
        createdAt = createdAt,
        playlistId = playlistId,
    )
}
