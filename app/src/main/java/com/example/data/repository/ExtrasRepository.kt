package com.example.data.repository

import com.example.data.remote.ExtrasApi
import com.example.data.sync.ConnectivityObserver
import com.example.domain.model.DeArrowInfo
import com.example.domain.model.DislikeInfo
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExtrasRepository @Inject constructor(
    private val extrasApi: ExtrasApi,
    private val connectivityObserver: ConnectivityObserver,
) {
    suspend fun getDislikes(videoId: String): DislikeInfo? {
        if (!connectivityObserver.refresh().isOnline) return null
        return extrasApi.fetchDislikes(videoId)
    }

    suspend fun getDeArrow(videoId: String): DeArrowInfo? {
        if (!connectivityObserver.refresh().isOnline) return null
        return extrasApi.fetchDeArrow(videoId)
    }
}
