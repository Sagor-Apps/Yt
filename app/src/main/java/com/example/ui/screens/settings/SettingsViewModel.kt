package com.example.ui.screens.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.cache.SmartCacheManager
import com.example.data.download.DownloadManagerHelper
import com.example.data.extractor.ExtractorProvider
import com.example.data.local.AppSettings
import com.example.data.local.SettingsDataStore
import com.example.data.repository.LibraryRepository
import com.example.domain.model.AccentPalette
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppThemeMode
import com.example.domain.model.CacheSizeLimit
import com.example.domain.model.CachedVideoInfo
import com.example.domain.model.QualityPreset
import com.example.domain.model.SponsorAction
import com.example.domain.model.SponsorCategory
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsDataStore: SettingsDataStore,
    private val smartCacheManager: SmartCacheManager,
    private val downloadManagerHelper: DownloadManagerHelper,
    private val libraryRepository: LibraryRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val cachedVideos: StateFlow<List<CachedVideoInfo>> = smartCacheManager.cachedVideosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _totalCacheBytes = MutableStateFlow(smartCacheManager.totalCacheBytesUsed())
    val totalCacheBytes: StateFlow<Long> = _totalCacheBytes.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val appVersion: String = BuildConfig.VERSION_NAME
    val extractorVersion: String = ExtractorProvider.NEWPIPE_EXTRACTOR_VERSION

    fun refreshCacheStats() {
        _totalCacheBytes.value = smartCacheManager.totalCacheBytesUsed()
    }

    fun setThemeMode(mode: AppThemeMode) = viewModelScope.launch { settingsDataStore.setThemeMode(mode) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { settingsDataStore.setDynamicColor(enabled) }
    fun setAccentPalette(palette: AccentPalette) = viewModelScope.launch { settingsDataStore.setAccentPalette(palette) }
    fun setLanguage(lang: AppLanguage) = viewModelScope.launch { settingsDataStore.setLanguage(lang) }
    fun setContentCountry(country: String) = viewModelScope.launch { settingsDataStore.setContentCountry(country) }
    fun setWifiQuality(q: QualityPreset) = viewModelScope.launch { settingsDataStore.setWifiQuality(q) }
    fun setMobileQuality(q: QualityPreset) = viewModelScope.launch { settingsDataStore.setMobileQuality(q) }
    fun setDefaultSpeed(s: Float) = viewModelScope.launch { settingsDataStore.setDefaultSpeed(s) }
    fun setAutoplay(b: Boolean) = viewModelScope.launch { settingsDataStore.setAutoplay(b) }
    fun setBackgroundPlay(b: Boolean) = viewModelScope.launch { settingsDataStore.setBackgroundPlay(b) }
    fun setPipEnabled(b: Boolean) = viewModelScope.launch { settingsDataStore.setPipEnabled(b) }
    fun setConcurrentDownloads(limit: Int) = viewModelScope.launch { settingsDataStore.setConcurrentDownloadLimit(limit) }
    fun setDownloadWifiOnly(b: Boolean) = viewModelScope.launch { settingsDataStore.setDownloadWifiOnly(b) }
    fun setCacheSizeLimit(limit: CacheSizeLimit) = viewModelScope.launch { settingsDataStore.setCacheSizeLimit(limit) }
    fun setCacheFullVideo(b: Boolean) = viewModelScope.launch { settingsDataStore.setCacheFullVideoWhilePlaying(b) }
    fun setCacheWifiOnly(b: Boolean) = viewModelScope.launch { settingsDataStore.setCacheWifiOnly(b) }
    fun setSponsorBlockEnabled(b: Boolean) = viewModelScope.launch { settingsDataStore.setSponsorBlockEnabled(b) }
    fun setSponsorAction(cat: SponsorCategory, act: SponsorAction) = viewModelScope.launch { settingsDataStore.setSponsorAction(cat, act) }
    fun setRydEnabled(b: Boolean) = viewModelScope.launch { settingsDataStore.setRydEnabled(b) }
    fun setDeArrowEnabled(b: Boolean) = viewModelScope.launch { settingsDataStore.setDeArrowEnabled(b) }
    fun setAutoCleanPlaylists(b: Boolean) = viewModelScope.launch { settingsDataStore.setAutoCleanPlaylists(b) }
    fun setPauseWatchHistory(b: Boolean) = viewModelScope.launch { settingsDataStore.setPauseWatchHistory(b) }

    fun setDownloadFolderUri(uri: Uri?) {
        viewModelScope.launch {
            if (uri != null) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
            }
            settingsDataStore.setDownloadFolderUri(uri?.toString())
            _messages.emit(if (uri != null) "Download folder configured" else "Cleared custom download folder")
        }
    }

    fun deleteCachedVideo(videoId: String) {
        viewModelScope.launch {
            smartCacheManager.deleteCachedVideo(videoId)
            refreshCacheStats()
            _messages.emit("Removed from cache")
        }
    }

    fun keepCachedVideo(videoId: String) {
        viewModelScope.launch {
            val ok = downloadManagerHelper.keepCachedVideoAsDownload(videoId)
            _messages.emit(if (ok) "Saved permanently to Downloads" else "Could not convert cached video")
        }
    }

    fun clearAllCache() {
        viewModelScope.launch {
            smartCacheManager.clearAllCache()
            refreshCacheStats()
            _messages.emit("Playback cache cleared")
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            libraryRepository.clearHistory()
            _messages.emit("Watch history cleared")
        }
    }
}
