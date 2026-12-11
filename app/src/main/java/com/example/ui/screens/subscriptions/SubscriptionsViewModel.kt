package com.example.ui.screens.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SubscriptionEntity
import com.example.data.repository.LibraryRepository
import com.example.domain.model.VideoItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SubscriptionsViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
) : ViewModel() {

    val subscriptions: StateFlow<List<SubscriptionEntity>> = libraryRepository.subscriptionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val feedVideos: StateFlow<List<VideoItem>> = libraryRepository.subscriptionFeedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    fun refreshFeed() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            runCatching { libraryRepository.refreshSubscriptionsFeed() }
            _isRefreshing.value = false
        }
    }

    fun clearNewBadge(channelId: String) {
        viewModelScope.launch { libraryRepository.clearChannelNewBadge(channelId) }
    }

    fun updateGroup(channelId: String, groupName: String) {
        viewModelScope.launch { libraryRepository.updateSubscriptionGroup(channelId, groupName) }
    }
}
