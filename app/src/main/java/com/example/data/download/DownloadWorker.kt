package com.example.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.documentfile.provider.DocumentFile
import androidx.hilt.work.HiltWorker
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.data.extractor.OkHttpDownloader
import com.example.data.local.DownloadDao
import com.example.data.local.SettingsDataStore
import com.example.data.repository.YouTubeRepository
import com.example.domain.model.DownloadMediaType
import com.example.domain.model.DownloadStatus
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import kotlin.coroutines.resume

@HiltWorker
class DownloadWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val downloadDao: DownloadDao,
    private val youTubeRepository: YouTubeRepository,
    private val settingsDataStore: SettingsDataStore,
    private val okHttpClient: OkHttpClient,
) : CoroutineWorker(context, params) {

    companion object {
        const val KEY_DOWNLOAD_ID = "download_id"
        const val CHANNEL_ID = "tube_downloads_channel"
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val downloadId = inputData.getString(KEY_DOWNLOAD_ID) ?: return@withContext Result.failure()
        val entity = downloadDao.getById(downloadId) ?: return@withContext Result.failure()
        if (entity.status == DownloadStatus.CANCELLED.name || entity.status == DownloadStatus.PAUSED.name) {
            return@withContext Result.success()
        }

        ensureNotificationChannel()
        setForeground(createForegroundInfo(entity.id.hashCode(), entity.title, 0, "Preparing download…"))

        downloadDao.upsert(entity.copy(status = DownloadStatus.DOWNLOADING.name, errorMessage = null))

        // Always re-extract fresh stream URLs in case a queued/paused download resumed hours later
        val detailsResult = youTubeRepository.getStreamDetails(entity.url, forceRefresh = true)
        val details = detailsResult.getOrElse { err ->
            downloadDao.upsert(
                entity.copy(
                    status = DownloadStatus.FAILED.name,
                    errorMessage = err.message ?: "Stream extraction failed",
                )
            )
            return@withContext Result.failure()
        }

        val downloadsDir = File(context.filesDir, "downloads").apply { mkdirs() }
        val mediaType = runCatching { DownloadMediaType.valueOf(entity.mediaType) }
            .getOrDefault(DownloadMediaType.VIDEO_MUXED)

        val audioStream = details.audioStreams.firstOrNull { it.itag == entity.selectedAudioItag }
            ?: details.audioStreams.firstOrNull()
        val videoStream = details.videoStreams.firstOrNull { it.itag == entity.selectedVideoItag }
            ?: details.videoStreams.firstOrNull()

        val safeName = sanitizeFilename("${entity.title}_${entity.videoId}")

        return@withContext try {
            val finalFile: File
            if (mediaType == DownloadMediaType.AUDIO_ONLY) {
                val stream = audioStream ?: error("No audio stream available")
                val ext = if (stream.mimeType.contains("webm")) "webm" else "m4a"
                val partFile = File(downloadsDir, "${entity.id}_audio.part")
                finalFile = File(downloadsDir, "$safeName.$ext")
                downloadFileResumable(stream.url, partFile) { downloaded, total ->
                    val pct = if (total > 0) ((downloaded * 100L) / total).toInt().coerceIn(0, 99) else 0
                    updateProgress(downloadId, pct, downloaded, total)
                }
                if (isStopped) return@withContext handleStopped(downloadId)
                partFile.renameTo(finalFile)
            } else {
                val vStream = videoStream ?: error("No video stream available")
                if (!vStream.isVideoOnly) {
                    val partFile = File(downloadsDir, "${entity.id}_muxed.part")
                    finalFile = File(downloadsDir, "$safeName.mp4")
                    downloadFileResumable(vStream.url, partFile) { downloaded, total ->
                        val pct = if (total > 0) ((downloaded * 100L) / total).toInt().coerceIn(0, 99) else 0
                        updateProgress(downloadId, pct, downloaded, total)
                    }
                    if (isStopped) return@withContext handleStopped(downloadId)
                    partFile.renameTo(finalFile)
                } else {
                    val aStream = audioStream ?: error("No audio stream available for DASH muxing")
                    val vPart = File(downloadsDir, "${entity.id}_v.part")
                    val aPart = File(downloadsDir, "${entity.id}_a.part")
                    finalFile = File(downloadsDir, "$safeName.mp4")

                    downloadFileResumable(vStream.url, vPart) { downloaded, total ->
                        val pct = if (total > 0) ((downloaded * 70L) / total).toInt().coerceIn(0, 70) else 0
                        updateProgress(downloadId, pct, downloaded, total)
                    }
                    if (isStopped) return@withContext handleStopped(downloadId)

                    downloadFileResumable(aStream.url, aPart) { downloaded, total ->
                        val pct = 70 + if (total > 0) ((downloaded * 25L) / total).toInt().coerceIn(0, 25) else 0
                        updateProgress(downloadId, pct, vPart.length() + downloaded, vPart.length() + total)
                    }
                    if (isStopped) return@withContext handleStopped(downloadId)

                    val latest = downloadDao.getById(downloadId) ?: entity
                    downloadDao.upsert(latest.copy(status = DownloadStatus.MUXING.name, progressPercent = 96))
                    setForeground(createForegroundInfo(entity.id.hashCode(), entity.title, 96, "Muxing video & audio…"))

                    val muxOk = muxStreams(vPart, aPart, finalFile)
                    if (!muxOk) error("Failed to mux video and audio streams")
                    vPart.delete()
                    aPart.delete()
                }
            }

            // Optional SAF export to user-selected folder
            val exportedUri = exportToSafFolderIfConfigured(finalFile)

            val doneEntity = (downloadDao.getById(downloadId) ?: entity).copy(
                status = DownloadStatus.COMPLETED.name,
                progressPercent = 100,
                downloadedBytes = finalFile.length(),
                totalBytes = finalFile.length(),
                filePath = finalFile.absolutePath,
                exportedUri = exportedUri,
                errorMessage = null,
            )
            downloadDao.upsert(doneEntity)
            Result.success()
        } catch (e: Exception) {
            val latest = downloadDao.getById(downloadId) ?: entity
            if (latest.status == DownloadStatus.PAUSED.name || latest.status == DownloadStatus.CANCELLED.name) {
                Result.success()
            } else {
                downloadDao.upsert(
                    latest.copy(
                        status = DownloadStatus.FAILED.name,
                        errorMessage = e.localizedMessage ?: "Download failed",
                    )
                )
                Result.failure()
            }
        }
    }

    private suspend fun handleStopped(downloadId: String): Result {
        val current = downloadDao.getById(downloadId)
        if (current != null && current.status == DownloadStatus.DOWNLOADING.name) {
            downloadDao.upsert(current.copy(status = DownloadStatus.PAUSED.name))
        }
        return Result.success()
    }

    private suspend fun updateProgress(id: String, pct: Int, downloaded: Long, total: Long) {
        val current = downloadDao.getById(id) ?: return
        if (current.status != DownloadStatus.DOWNLOADING.name) return
        downloadDao.upsert(
            current.copy(
                progressPercent = pct,
                downloadedBytes = downloaded,
                totalBytes = maxOf(total, downloaded),
            )
        )
        setForeground(createForegroundInfo(id.hashCode(), current.title, pct, "$pct% downloaded"))
    }

    private fun downloadFileResumable(
        url: String,
        destFile: File,
        onProgress: suspend (Long, Long) -> Unit,
    ) {
        val existingBytes = if (destFile.exists()) destFile.length() else 0L
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", OkHttpDownloader.USER_AGENT)
            .header("Referer", "https://www.youtube.com/")
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (response.code == 416) return // Already fully downloaded
            if (!response.isSuccessful && response.code != 206) {
                error("HTTP ${response.code}: ${response.message}")
            }
            val body = response.body ?: error("Empty response body")
            val isPartial = response.code == 206
            val contentLen = body.contentLength()
            val totalLen = if (contentLen > 0) {
                if (isPartial) existingBytes + contentLen else contentLen
            } else -1L

            var written = if (isPartial) existingBytes else 0L
            FileOutputStream(destFile, isPartial).use { fos ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var lastEmitTime = 0L
                    while (!isStopped) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        fos.write(buffer, 0, read)
                        written += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitTime > 450L) {
                            lastEmitTime = now
                            kotlinx.coroutines.runBlocking { onProgress(written, totalLen) }
                        }
                    }
                }
            }
            kotlinx.coroutines.runBlocking { onProgress(written, maxOf(totalLen, written)) }
        }
    }

    /**
     * Muxes separate DASH video + audio tracks.
     * Uses fast zero-copy [MediaMuxer] first for MP4/M4A (H264+AAC) streams, then falls back
     * to AndroidX Media3 [Transformer] when container/codec remuxing is required (e.g., WebM VP9/Opus).
     */
    private suspend fun muxStreams(videoFile: File, audioFile: File, outputFile: File): Boolean {
        if (outputFile.exists()) outputFile.delete()
        val fastSuccess = runCatching { muxWithMediaMuxer(videoFile, audioFile, outputFile) }.getOrDefault(false)
        if (fastSuccess && outputFile.exists() && outputFile.length() > 0L) return true
        if (outputFile.exists()) outputFile.delete()
        return muxWithMedia3Transformer(videoFile, audioFile, outputFile)
    }

    private fun muxWithMediaMuxer(videoFile: File, audioFile: File, outputFile: File): Boolean {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            var vTrackIdx = -1
            var vFormat: MediaFormat? = null
            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    vTrackIdx = i
                    vFormat = fmt
                    break
                }
            }

            var aTrackIdx = -1
            var aFormat: MediaFormat? = null
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    aTrackIdx = i
                    aFormat = fmt
                    break
                }
            }

            if (vTrackIdx < 0 || aTrackIdx < 0 || vFormat == null || aFormat == null) return false

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outVideoTrack = muxer.addTrack(vFormat)
            val outAudioTrack = muxer.addTrack(aFormat)
            muxer.start()

            videoExtractor.selectTrack(vTrackIdx)
            audioExtractor.selectTrack(aTrackIdx)

            val buffer = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()

            while (true) {
                buffer.clear()
                val size = videoExtractor.readSampleData(buffer, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = videoExtractor.sampleTime
                @Suppress("DEPRECATION")
                info.flags = videoExtractor.sampleFlags
                muxer.writeSampleData(outVideoTrack, buffer, info)
                videoExtractor.advance()
            }

            while (true) {
                buffer.clear()
                val size = audioExtractor.readSampleData(buffer, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = audioExtractor.sampleTime
                @Suppress("DEPRECATION")
                info.flags = audioExtractor.sampleFlags
                muxer.writeSampleData(outAudioTrack, buffer, info)
                audioExtractor.advance()
            }

            muxer.stop()
            return true
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun muxWithMedia3Transformer(
        videoFile: File,
        audioFile: File,
        outputFile: File,
    ): Boolean = suspendCancellableCoroutine { cont ->
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            val videoEdited = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(videoFile)))
                .setRemoveAudio(true)
                .build()
            val audioEdited = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(audioFile)))
                .setRemoveVideo(true)
                .build()

            val videoSeq = EditedMediaItemSequence.Builder(listOf(videoEdited)).build()
            val audioSeq = EditedMediaItemSequence.Builder(listOf(audioEdited)).build()
            val composition = Composition.Builder(listOf(videoSeq, audioSeq)).build()

            val transformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        if (cont.isActive) cont.resume(false)
                    }
                })
                .build()

            transformer.start(composition, outputFile.absolutePath)
            cont.invokeOnCancellation {
                mainHandler.post { runCatching { transformer.cancel() } }
            }
        }
    }

    private suspend fun exportToSafFolderIfConfigured(sourceFile: File): String? {
        val folderUriStr = settingsDataStore.settingsFlow.first().downloadFolderUri ?: return null
        return runCatching {
            val treeUri = Uri.parse(folderUriStr)
            val dir = DocumentFile.fromTreeUri(context, treeUri) ?: return@runCatching null
            val mime = if (sourceFile.extension.equals("mp4", true)) "video/mp4" else "audio/mp4"
            val doc = dir.createFile(mime, sourceFile.name) ?: return@runCatching null
            context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            doc.uri.toString()
        }.getOrNull()
    }

    private fun createForegroundInfo(
        notificationId: Int,
        title: String,
        progress: Int,
        statusText: String,
    ): ForegroundInfo {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, progress == 0)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun ensureNotificationChannel() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Downloads",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Background video and audio downloads"
                }
            )
        }
    }

    private fun sanitizeFilename(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").trim().take(80).ifBlank { "tube_media" }
    }
}
