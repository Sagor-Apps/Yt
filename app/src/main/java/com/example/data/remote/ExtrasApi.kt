package com.example.data.remote

import com.example.domain.model.DeArrowInfo
import com.example.domain.model.DislikeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Optional community enhancements: Return YouTube Dislike & DeArrow clean titles.
 */
@Singleton
class ExtrasApi @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) {
    @Serializable
    private data class RydDto(
        val id: String = "",
        val likes: Long = 0L,
        val dislikes: Long = 0L,
        val rating: Double = 0.0,
    )

    @Serializable
    private data class DeArrowDto(
        val titles: List<DeArrowTitleDto> = emptyList(),
        val thumbnails: List<DeArrowThumbDto> = emptyList(),
    )

    @Serializable
    private data class DeArrowTitleDto(
        val title: String = "",
        val original: Boolean = false,
        val votes: Int = 0,
    )

    @Serializable
    private data class DeArrowThumbDto(
        val timestamp: Float? = null,
        val original: Boolean = false,
        val votes: Int = 0,
    )

    suspend fun fetchDislikes(videoId: String): DislikeInfo? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        val request = Request.Builder()
            .url("https://returnyoutubedislikeapi.com/votes?videoId=$videoId")
            .header("Accept", "application/json")
            .build()

        runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@use null
                val dto = json.decodeFromString<RydDto>(body)
                DislikeInfo(
                    videoId = videoId,
                    likes = dto.likes,
                    dislikes = dto.dislikes,
                    rating = dto.rating,
                )
            }
        }.getOrNull()
    }

    suspend fun fetchDeArrow(videoId: String): DeArrowInfo? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        val request = Request.Builder()
            .url("https://sponsor.ajay.app/api/branding?videoID=$videoId")
            .header("Accept", "application/json")
            .build()

        runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@use null
                val dto = json.decodeFromString<DeArrowDto>(body)
                val bestTitle = dto.titles.firstOrNull { !it.original && it.title.isNotBlank() }?.title
                val bestThumbTs = dto.thumbnails.firstOrNull { !it.original }?.timestamp
                if (bestTitle == null && bestThumbTs == null) null
                else DeArrowInfo(videoId, bestTitle, bestThumbTs)
            }
        }.getOrNull()
    }
}
