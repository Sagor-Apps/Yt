package com.example.data.remote

import com.example.domain.model.SponsorCategory
import com.example.domain.model.SponsorSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Privacy-friendly SponsorBlock client using SHA-256 4-char prefix lookup:
 * GET https://sponsor.ajay.app/api/skipSegments/{sha256Prefix}?categories=[...]
 */
@Singleton
class SponsorBlockApi @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) {

    @Serializable
    private data class VideoSegmentsDto(
        val videoID: String,
        val segments: List<SegmentDto> = emptyList(),
    )

    @Serializable
    private data class SegmentDto(
        val category: String,
        val segment: List<Double>,
        val UUID: String,
    )

    suspend fun fetchSegments(videoId: String): List<SponsorSegment> = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext emptyList()
        val prefix = sha256Prefix(videoId, 4)
        val categoriesParam = SponsorCategory.entries.joinToString(
            prefix = "[",
            postfix = "]",
            separator = ",",
        ) { "\"${it.apiKey}\"" }

        val url = "https://sponsor.ajay.app/api/skipSegments/$prefix?categories=$categoriesParam"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()

        runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (response.code == 404) return@use emptyList()
                if (!response.isSuccessful) return@use emptyList()
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@use emptyList()
                val videos = json.decodeFromString<List<VideoSegmentsDto>>(body)
                val matched = videos.firstOrNull { it.videoID == videoId } ?: return@use emptyList()
                matched.segments.mapNotNull { seg ->
                    if (seg.segment.size < 2) return@mapNotNull null
                    val startMs = (seg.segment[0] * 1000.0).toLong().coerceAtLeast(0L)
                    val endMs = (seg.segment[1] * 1000.0).toLong().coerceAtLeast(startMs)
                    SponsorSegment(
                        uuid = seg.UUID,
                        videoId = videoId,
                        categoryKey = seg.category,
                        startMs = startMs,
                        endMs = endMs,
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun sha256Prefix(input: String, length: Int): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(length)
    }
}
