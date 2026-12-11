package com.example.data.cache

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheKeyFactory
import java.util.concurrent.ConcurrentHashMap

/**
 * Deterministic Media3 [CacheKeyFactory] for Tube.
 *
 * Extractor stream URLs expire every few hours and contain rotating query parameters.
 * We never key the cache on the raw URL; instead we key on `tube:{videoId}:{itag}:{streamType}`
 * supplied via [MediaItem.Builder.setCustomCacheKey] / [DataSpec.key] or registered in-memory
 * for redirected CDN URLs.
 */
@OptIn(UnstableApi::class)
object TubeCacheKeyFactory : CacheKeyFactory {

    private val urlToStableKey = ConcurrentHashMap<String, String>()

    fun buildKey(videoId: String, itag: Int, streamType: String): String {
        return "tube:$videoId:$itag:$streamType"
    }

    fun registerUrlKey(url: String, videoId: String, itag: Int, streamType: String): String {
        val stable = buildKey(videoId, itag, streamType)
        urlToStableKey[stripVolatileParams(url)] = stable
        return stable
    }

    override fun buildCacheKey(dataSpec: DataSpec): String {
        val explicitKey = dataSpec.key
        if (!explicitKey.isNullOrBlank() && explicitKey.startsWith("tube:")) {
            return explicitKey
        }
        val uriString = dataSpec.uri.toString()
        val registered = urlToStableKey[stripVolatileParams(uriString)]
        if (registered != null) return registered

        val itag = dataSpec.uri.getQueryParameter("itag")
        val id = dataSpec.uri.getQueryParameter("id")
        if (!itag.isNullOrBlank() && !id.isNullOrBlank()) {
            return "tube:$id:$itag:stream"
        }
        return explicitKey ?: uriString
    }

    private fun stripVolatileParams(rawUrl: String): String {
        return runCatching {
            val uri = Uri.parse(rawUrl)
            val itag = uri.getQueryParameter("itag").orEmpty()
            val id = uri.getQueryParameter("id").orEmpty()
            "${uri.host.orEmpty()}${uri.path.orEmpty()}|$id|$itag"
        }.getOrDefault(rawUrl)
    }
}
