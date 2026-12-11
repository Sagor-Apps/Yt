package com.example.data.repository

import com.example.data.local.SponsorBlockDao
import com.example.data.local.SponsorSegmentEntity
import com.example.data.remote.SponsorBlockApi
import com.example.data.sync.ConnectivityObserver
import com.example.domain.model.SponsorSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SponsorBlockRepository @Inject constructor(
    private val sponsorBlockApi: SponsorBlockApi,
    private val sponsorBlockDao: SponsorBlockDao,
    private val connectivityObserver: ConnectivityObserver,
) {
    /**
     * Loads cached segments from Room first (works offline and for downloaded videos),
     * then refreshes from SponsorBlock hashed-prefix API when online.
     */
    suspend fun getSegments(videoId: String): List<SponsorSegment> = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext emptyList()
        val cached = sponsorBlockDao.getSegmentsForVideo(videoId).map {
            SponsorSegment(
                uuid = it.uuid,
                videoId = it.videoId,
                categoryKey = it.categoryKey,
                startMs = it.startMs,
                endMs = it.endMs,
            )
        }
        if (cached.isNotEmpty() || !connectivityObserver.refresh().isOnline) {
            return@withContext cached
        }
        val remote = sponsorBlockApi.fetchSegments(videoId)
        if (remote.isNotEmpty()) {
            sponsorBlockDao.deleteForVideo(videoId)
            sponsorBlockDao.insertSegments(
                remote.map {
                    SponsorSegmentEntity(
                        uuid = it.uuid,
                        videoId = it.videoId,
                        categoryKey = it.categoryKey,
                        startMs = it.startMs,
                        endMs = it.endMs,
                    )
                }
            )
        }
        remote
    }
}
