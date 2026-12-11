package com.example.data.cache

import android.content.Context
import android.net.Uri
import android.os.StatFs
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.example.data.extractor.OkHttpDownloader
import com.example.data.local.CacheMetadataDao
import com.example.data.local.CachedStreamMetadataEntity
import com.example.data.local.SettingsDataStore
import com.example.data.sync.ConnectivityObserver
import com.example.domain.model.CacheSizeLimit
import com.example.domain.model.CacheStatus
import com.example.domain.model.CachedVideoInfo
import com.example.domain.model.StreamDetails
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages the singleton Media3 [SimpleCache], custom cache keys, full-video pre-caching via
 * [CacheWriter], low-storage protection, corruption recovery, and Room metadata persistence so
 * cached videos can play completely offline without calling NewPipeExtractor.
 */
@OptIn(UnstableApi::class)
@Singleton
class SmartCacheManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val cacheMetadataDao: CacheMetadataDao,
    private val settingsDataStore: SettingsDataStore,
    private val connectivityObserver: ConnectivityObserver,
    private val json: Json,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheDir = File(context.cacheDir, "tube_media_cache")

    @Volatile
    private var cacheInstance: SimpleCache? = null

    @Volatile
    private var currentMaxBytes: Long = CacheSizeLimit.GB_1.bytes

    private var activePreloadJob: Job? = null

    private val _lowStorageWarning = MutableStateFlow(false)
    val lowStorageWarning: StateFlow<Boolean> = _lowStorageWarning.asStateFlow()

    val cachedVideosFlow: Flow<List<CachedVideoInfo>> = cacheMetadataDao.observeAll().map { list ->
        list.map { entity ->
            CachedVideoInfo(
                videoId = entity.videoId,
                title = entity.title,
                channelName = entity.channelName,
                thumbnailUrl = entity.thumbnailUrl,
                durationSeconds = entity.durationSeconds,
                selectedItag = entity.selectedVideoItag,
                qualityLabel = entity.qualityLabel,
                bytesCached = entity.bytesCached,
                totalEstimatedBytes = entity.totalEstimatedBytes,
                cachedPercentage = entity.cachedPercentage,
                isFullyCached = entity.isFullyCached,
                lastPlayedAt = entity.lastPlayedAt,
            )
        }
    }

    init {
        scope.launch {
            val settings = settingsDataStore.settingsFlow.first()
            currentMaxBytes = settings.cacheSizeLimit.bytes
            getOrCreateCache(currentMaxBytes)
        }
    }

    @Synchronized
    fun getOrCreateCache(maxBytes: Long = currentMaxBytes): SimpleCache {
        cacheInstance?.let { return it }
        currentMaxBytes = maxBytes
        if (!cacheDir.exists()) cacheDir.mkdirs()

        val evictor: CacheEvictor = if (maxBytes == Long.MAX_VALUE) {
            NoOpCacheEvictor()
        } else {
            LeastRecentlyUsedCacheEvictor(maxBytes)
        }

        return try {
            val dbProvider = StandaloneDatabaseProvider(context)
            SimpleCache(cacheDir, evictor, dbProvider).also { cacheInstance = it }
        } catch (_: Exception) {
            // Corruption recovery: wipe corrupted cache directory and recreate cleanly.
            runCatching { cacheDir.deleteRecursively() }
            cacheDir.mkdirs()
            val dbProvider = StandaloneDatabaseProvider(context)
            SimpleCache(cacheDir, evictor, dbProvider).also { cacheInstance = it }
        }
    }

    fun upstreamHttpFactory(): DataSource.Factory {
        return OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent(OkHttpDownloader.USER_AGENT)
            .setDefaultRequestProperties(
                mapOf("Referer" to "https://www.youtube.com/")
            )
    }

    fun createCacheDataSourceFactory(offlineOnly: Boolean = false): CacheDataSource.Factory {
        val cache = getOrCreateCache()
        val factory = CacheDataSource.Factory()
            .setCache(cache)
            .setCacheKeyFactory(TubeCacheKeyFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        return if (offlineOnly) {
            factory.setUpstreamDataSourceFactory(null)
        } else {
            factory.setUpstreamDataSourceFactory(upstreamHttpFactory())
        }
    }

    fun isLowStorage(): Boolean {
        return runCatching {
            if (!cacheDir.exists()) cacheDir.mkdirs()
            val stat = StatFs(cacheDir.absolutePath)
            val low = stat.availableBytes < 150L * 1024L * 1024L
            _lowStorageWarning.value = low
            low
        }.getOrDefault(false)
    }

    suspend fun getCachedStreamDetails(videoId: String): StreamDetails? = withContext(Dispatchers.IO) {
        val entity = cacheMetadataDao.getByVideoId(videoId) ?: return@withContext null
        runCatching { json.decodeFromString<StreamDetails>(entity.streamDetailsJson) }.getOrNull()
    }

    suspend fun getCacheStatus(videoId: String): Pair<CacheStatus, Int> = withContext(Dispatchers.IO) {
        val entity = cacheMetadataDao.getByVideoId(videoId) ?: return@withContext (CacheStatus.NONE to 0)
        val status = when {
            entity.isFullyCached -> CacheStatus.FULL
            entity.bytesCached > 0L -> CacheStatus.PARTIAL
            else -> CacheStatus.NONE
        }
        status to entity.cachedPercentage
    }

    suspend fun saveStreamMetadata(
        details: StreamDetails,
        videoItag: Int,
        audioItag: Int,
        qualityLabel: String,
    ) = withContext(Dispatchers.IO) {
        val existing = cacheMetadataDao.getByVideoId(details.id)
        val estimatedTotal = estimateTotalBytes(details, videoItag, audioItag)
        val cachedBytes = computeCachedBytes(details.id, videoItag, audioItag)
        val pct = if (estimatedTotal > 0L) ((cachedBytes * 100L) / estimatedTotal).toInt().coerceIn(0, 100) else (existing?.cachedPercentage ?: 0)
        val fully = existing?.isFullyCached == true || (estimatedTotal > 0L && cachedBytes >= (estimatedTotal * 98L) / 100L)

        cacheMetadataDao.upsert(
            CachedStreamMetadataEntity(
                videoId = details.id,
                url = details.url,
                title = details.title,
                channelName = details.channelName,
                channelUrl = details.channelUrl,
                channelAvatarUrl = details.channelAvatarUrl,
                thumbnailUrl = details.thumbnailUrl,
                durationSeconds = details.durationSeconds,
                selectedVideoItag = videoItag,
                selectedAudioItag = audioItag,
                qualityLabel = qualityLabel,
                streamDetailsJson = json.encodeToString(details),
                bytesCached = maxOf(cachedBytes, existing?.bytesCached ?: 0L),
                totalEstimatedBytes = maxOf(estimatedTotal, existing?.totalEstimatedBytes ?: 0L),
                cachedPercentage = maxOf(pct, existing?.cachedPercentage ?: 0),
                isFullyCached = fully,
                lastPlayedAt = System.currentTimeMillis(),
            )
        )
    }

    fun startFullVideoPreloadIfEnabled(
        details: StreamDetails,
        videoUrl: String?,
        videoItag: Int,
        audioUrl: String?,
        audioItag: Int,
    ) {
        activePreloadJob?.cancel()
        activePreloadJob = scope.launch {
            val settings = settingsDataStore.settingsFlow.first()
            if (!settings.cacheFullVideoWhilePlaying) return@launch
            val net = connectivityObserver.refresh()
            if (!net.isOnline) return@launch
            if (settings.cacheWifiOnly && !net.isWifi) return@launch
            if (isLowStorage()) return@launch

            val cacheDs = createCacheDataSourceFactory(offlineOnly = false).createDataSource()
            val streamsToCache = buildList {
                if (!videoUrl.isNullOrBlank() && videoItag > 0) {
                    val key = TubeCacheKeyFactory.registerUrlKey(videoUrl, details.id, videoItag, "video")
                    add(DataSpec.Builder().setUri(Uri.parse(videoUrl)).setKey(key).build())
                }
                if (!audioUrl.isNullOrBlank() && audioItag > 0) {
                    val key = TubeCacheKeyFactory.registerUrlKey(audioUrl, details.id, audioItag, "audio")
                    add(DataSpec.Builder().setUri(Uri.parse(audioUrl)).setKey(key).build())
                }
            }

            for (spec in streamsToCache) {
                if (isLowStorage()) break
                runCatching {
                    val writer = CacheWriter(cacheDs, spec, null) { _, _, _ ->
                        // Progress periodically updated after writer finishes or via refresh
                    }
                    writer.cache()
                }
            }
            refreshCacheStatsForVideo(details.id)
        }
    }

    suspend fun refreshCacheStatsForVideo(videoId: String) = withContext(Dispatchers.IO) {
        val entity = cacheMetadataDao.getByVideoId(videoId) ?: return@withContext
        val cachedBytes = computeCachedBytes(videoId, entity.selectedVideoItag, entity.selectedAudioItag)
        val total = entity.totalEstimatedBytes
        val pct = if (total > 0L) ((cachedBytes * 100L) / total).toInt().coerceIn(0, 100) else entity.cachedPercentage
        val fully = total > 0L && cachedBytes >= (total * 98L) / 100L
        cacheMetadataDao.upsert(
            entity.copy(
                bytesCached = cachedBytes,
                cachedPercentage = pct,
                isFullyCached = fully,
                lastPlayedAt = System.currentTimeMillis(),
            )
        )
    }

    fun computeCachedBytes(videoId: String, videoItag: Int, audioItag: Int): Long {
        val cache = getOrCreateCache()
        var total = 0L
        if (videoItag > 0) {
            val vKey = TubeCacheKeyFactory.buildKey(videoId, videoItag, "video")
            total += runCatching { cache.getCachedBytes(vKey, 0L, Long.MAX_VALUE) }.getOrDefault(0L)
            val muxedKey = TubeCacheKeyFactory.buildKey(videoId, videoItag, "muxed")
            total += runCatching { cache.getCachedBytes(muxedKey, 0L, Long.MAX_VALUE) }.getOrDefault(0L)
        }
        if (audioItag > 0) {
            val aKey = TubeCacheKeyFactory.buildKey(videoId, audioItag, "audio")
            total += runCatching { cache.getCachedBytes(aKey, 0L, Long.MAX_VALUE) }.getOrDefault(0L)
        }
        return total
    }

    fun hasAnyCachedContent(videoId: String, videoItag: Int, audioItag: Int): Boolean {
        return computeCachedBytes(videoId, videoItag, audioItag) > 0L
    }

    fun totalCacheBytesUsed(): Long {
        return runCatching { getOrCreateCache().cacheSpace }.getOrDefault(0L)
    }

    suspend fun deleteCachedVideo(videoId: String) = withContext(Dispatchers.IO) {
        val entity = cacheMetadataDao.getByVideoId(videoId)
        val cache = getOrCreateCache()
        if (entity != null) {
            listOf(
                TubeCacheKeyFactory.buildKey(videoId, entity.selectedVideoItag, "video"),
                TubeCacheKeyFactory.buildKey(videoId, entity.selectedVideoItag, "muxed"),
                TubeCacheKeyFactory.buildKey(videoId, entity.selectedAudioItag, "audio"),
            ).forEach { key ->
                runCatching { cache.removeResource(key) }
            }
        }
        cacheMetadataDao.deleteByVideoId(videoId)
    }

    suspend fun clearAllCache() = withContext(Dispatchers.IO) {
        activePreloadJob?.cancel()
        val cache = getOrCreateCache()
        cache.keys.toList().forEach { key ->
            runCatching { cache.removeResource(key) }
        }
        cacheMetadataDao.clearAll()
    }

    /**
     * Reads cached stream spans directly from [SimpleCache] into a standalone file
     * (used by "Keep this video" when converting a cached stream into a permanent download).
     */
    suspend fun exportCachedStreamToFile(
        videoId: String,
        itag: Int,
        streamType: String,
        streamUrl: String,
        targetFile: File,
    ): Boolean = withContext(Dispatchers.IO) {
        val key = TubeCacheKeyFactory.buildKey(videoId, itag, streamType)
        val cache = getOrCreateCache()
        val cachedBytes = runCatching { cache.getCachedBytes(key, 0L, Long.MAX_VALUE) }.getOrDefault(0L)
        if (cachedBytes <= 0L) return@withContext false

        val ds = createCacheDataSourceFactory(offlineOnly = true).createDataSource()
        val spec = DataSpec.Builder().setUri(Uri.parse(streamUrl)).setKey(key).build()
        return@withContext runCatching {
            ds.open(spec)
            targetFile.parentFile?.mkdirs()
            FileOutputStream(targetFile).use { fos ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = ds.read(buffer, 0, buffer.size)
                    if (read <= 0) break
                    fos.write(buffer, 0, read)
                }
            }
            ds.close()
            targetFile.exists() && targetFile.length() > 0L
        }.getOrElse {
            runCatching { ds.close() }
            false
        }
    }

    private fun estimateTotalBytes(details: StreamDetails, videoItag: Int, audioItag: Int): Long {
        val vLen = details.videoStreams.firstOrNull { it.itag == videoItag }?.contentLength?.takeIf { it > 0L }
            ?: details.videoStreams.firstOrNull { it.itag == videoItag }?.let {
                if (details.durationSeconds > 0 && it.bitrate > 0) (it.bitrate.toLong() * details.durationSeconds) / 8L else 0L
            } ?: 0L
        val aLen = details.audioStreams.firstOrNull { it.itag == audioItag }?.contentLength?.takeIf { it > 0L }
            ?: details.audioStreams.firstOrNull { it.itag == audioItag }?.let {
                if (details.durationSeconds > 0 && it.averageBitrate > 0) (it.averageBitrate.toLong() * 1000L * details.durationSeconds) / 8L else 0L
            } ?: 0L
        return vLen + aLen
    }
}
