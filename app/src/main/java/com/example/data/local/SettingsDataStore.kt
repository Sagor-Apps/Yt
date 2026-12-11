package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AccentPalette
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppThemeMode
import com.example.domain.model.CacheSizeLimit
import com.example.domain.model.QualityPreset
import com.example.domain.model.SponsorAction
import com.example.domain.model.SponsorCategory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tube_settings")

data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val dynamicColor: Boolean = true,
    val accentPalette: AccentPalette = AccentPalette.CRIMSON,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val contentCountry: String = "US",
    val wifiQuality: QualityPreset = QualityPreset.Q_1080P,
    val mobileQuality: QualityPreset = QualityPreset.Q_480P,
    val defaultPlaybackSpeed: Float = 1.0f,
    val autoplayNext: Boolean = true,
    val backgroundPlayEnabled: Boolean = true,
    val pipEnabled: Boolean = true,
    val downloadFolderUri: String? = null,
    val concurrentDownloadLimit: Int = 2,
    val downloadWifiOnly: Boolean = false,
    val cacheSizeLimit: CacheSizeLimit = CacheSizeLimit.GB_1,
    val cacheFullVideoWhilePlaying: Boolean = false,
    val cacheWifiOnly: Boolean = true,
    val sponsorBlockEnabled: Boolean = true,
    val sponsorActions: Map<SponsorCategory, SponsorAction> = SponsorCategory.entries.associateWith { cat ->
        when (cat) {
            SponsorCategory.SPONSOR -> SponsorAction.AUTO_SKIP
            SponsorCategory.SELF_PROMO, SponsorCategory.INTERACTION -> SponsorAction.SHOW_BUTTON
            SponsorCategory.INTRO, SponsorCategory.OUTRO -> SponsorAction.SHOW_BUTTON
            SponsorCategory.PREVIEW, SponsorCategory.MUSIC_OFFTOPIC, SponsorCategory.FILLER -> SponsorAction.SEEKBAR_ONLY
        }
    },
    val returnYouTubeDislikeEnabled: Boolean = true,
    val deArrowEnabled: Boolean = false,
    val autoCleanUnavailablePlaylistVideos: Boolean = false,
    val pauseWatchHistory: Boolean = false,
)

@Singleton
class SettingsDataStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val LANGUAGE = stringPreferencesKey("language")
        val CONTENT_COUNTRY = stringPreferencesKey("content_country")
        val WIFI_QUALITY = stringPreferencesKey("wifi_quality")
        val MOBILE_QUALITY = stringPreferencesKey("mobile_quality")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val AUTOPLAY = booleanPreferencesKey("autoplay")
        val BACKGROUND_PLAY = booleanPreferencesKey("background_play")
        val PIP_ENABLED = booleanPreferencesKey("pip_enabled")
        val DOWNLOAD_FOLDER_URI = stringPreferencesKey("download_folder_uri")
        val CONCURRENT_DOWNLOADS = intPreferencesKey("concurrent_downloads")
        val DOWNLOAD_WIFI_ONLY = booleanPreferencesKey("download_wifi_only")
        val CACHE_SIZE_LIMIT = stringPreferencesKey("cache_size_limit")
        val CACHE_FULL_VIDEO = booleanPreferencesKey("cache_full_video")
        val CACHE_WIFI_ONLY = booleanPreferencesKey("cache_wifi_only")
        val SPONSORBLOCK_ENABLED = booleanPreferencesKey("sponsorblock_enabled")
        val RYD_ENABLED = booleanPreferencesKey("ryd_enabled")
        val DEARROW_ENABLED = booleanPreferencesKey("dearrow_enabled")
        val AUTO_CLEAN_PLAYLISTS = booleanPreferencesKey("auto_clean_playlists")
        val PAUSE_WATCH_HISTORY = booleanPreferencesKey("pause_watch_history")

        fun sponsorActionKey(category: SponsorCategory) = stringPreferencesKey("sb_action_${category.apiKey}")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val defaultSettings = AppSettings()
        val sponsorMap = SponsorCategory.entries.associateWith { cat ->
            val stored = prefs[Keys.sponsorActionKey(cat)]
            stored?.let { runCatching { SponsorAction.valueOf(it) }.getOrNull() }
                ?: defaultSettings.sponsorActions[cat]
                ?: SponsorAction.SHOW_BUTTON
        }
        AppSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() } ?: AppThemeMode.DARK,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            accentPalette = prefs[Keys.ACCENT_PALETTE]?.let { runCatching { AccentPalette.valueOf(it) }.getOrNull() } ?: AccentPalette.CRIMSON,
            language = prefs[Keys.LANGUAGE]?.let { code -> AppLanguage.entries.find { it.code == code } } ?: AppLanguage.ENGLISH,
            contentCountry = prefs[Keys.CONTENT_COUNTRY] ?: "US",
            wifiQuality = prefs[Keys.WIFI_QUALITY]?.let { runCatching { QualityPreset.valueOf(it) }.getOrNull() } ?: QualityPreset.Q_1080P,
            mobileQuality = prefs[Keys.MOBILE_QUALITY]?.let { runCatching { QualityPreset.valueOf(it) }.getOrNull() } ?: QualityPreset.Q_480P,
            defaultPlaybackSpeed = prefs[Keys.DEFAULT_SPEED] ?: 1.0f,
            autoplayNext = prefs[Keys.AUTOPLAY] ?: true,
            backgroundPlayEnabled = prefs[Keys.BACKGROUND_PLAY] ?: true,
            pipEnabled = prefs[Keys.PIP_ENABLED] ?: true,
            downloadFolderUri = prefs[Keys.DOWNLOAD_FOLDER_URI],
            concurrentDownloadLimit = (prefs[Keys.CONCURRENT_DOWNLOADS] ?: 2).coerceIn(1, 5),
            downloadWifiOnly = prefs[Keys.DOWNLOAD_WIFI_ONLY] ?: false,
            cacheSizeLimit = prefs[Keys.CACHE_SIZE_LIMIT]?.let { runCatching { CacheSizeLimit.valueOf(it) }.getOrNull() } ?: CacheSizeLimit.GB_1,
            cacheFullVideoWhilePlaying = prefs[Keys.CACHE_FULL_VIDEO] ?: false,
            cacheWifiOnly = prefs[Keys.CACHE_WIFI_ONLY] ?: true,
            sponsorBlockEnabled = prefs[Keys.SPONSORBLOCK_ENABLED] ?: true,
            sponsorActions = sponsorMap,
            returnYouTubeDislikeEnabled = prefs[Keys.RYD_ENABLED] ?: true,
            deArrowEnabled = prefs[Keys.DEARROW_ENABLED] ?: false,
            autoCleanUnavailablePlaylistVideos = prefs[Keys.AUTO_CLEAN_PLAYLISTS] ?: false,
            pauseWatchHistory = prefs[Keys.PAUSE_WATCH_HISTORY] ?: false,
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) = context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setDynamicColor(enabled: Boolean) = context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    suspend fun setAccentPalette(palette: AccentPalette) = context.dataStore.edit { it[Keys.ACCENT_PALETTE] = palette.name }
    suspend fun setLanguage(language: AppLanguage) = context.dataStore.edit { it[Keys.LANGUAGE] = language.code }
    suspend fun setContentCountry(country: String) = context.dataStore.edit { it[Keys.CONTENT_COUNTRY] = country }
    suspend fun setWifiQuality(quality: QualityPreset) = context.dataStore.edit { it[Keys.WIFI_QUALITY] = quality.name }
    suspend fun setMobileQuality(quality: QualityPreset) = context.dataStore.edit { it[Keys.MOBILE_QUALITY] = quality.name }
    suspend fun setDefaultSpeed(speed: Float) = context.dataStore.edit { it[Keys.DEFAULT_SPEED] = speed }
    suspend fun setAutoplay(enabled: Boolean) = context.dataStore.edit { it[Keys.AUTOPLAY] = enabled }
    suspend fun setBackgroundPlay(enabled: Boolean) = context.dataStore.edit { it[Keys.BACKGROUND_PLAY] = enabled }
    suspend fun setPipEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.PIP_ENABLED] = enabled }
    suspend fun setDownloadFolderUri(uri: String?) = context.dataStore.edit {
        if (uri == null) it.remove(Keys.DOWNLOAD_FOLDER_URI) else it[Keys.DOWNLOAD_FOLDER_URI] = uri
    }
    suspend fun setConcurrentDownloadLimit(limit: Int) = context.dataStore.edit { it[Keys.CONCURRENT_DOWNLOADS] = limit.coerceIn(1, 5) }
    suspend fun setDownloadWifiOnly(wifiOnly: Boolean) = context.dataStore.edit { it[Keys.DOWNLOAD_WIFI_ONLY] = wifiOnly }
    suspend fun setCacheSizeLimit(limit: CacheSizeLimit) = context.dataStore.edit { it[Keys.CACHE_SIZE_LIMIT] = limit.name }
    suspend fun setCacheFullVideoWhilePlaying(enabled: Boolean) = context.dataStore.edit { it[Keys.CACHE_FULL_VIDEO] = enabled }
    suspend fun setCacheWifiOnly(wifiOnly: Boolean) = context.dataStore.edit { it[Keys.CACHE_WIFI_ONLY] = wifiOnly }
    suspend fun setSponsorBlockEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.SPONSORBLOCK_ENABLED] = enabled }
    suspend fun setSponsorAction(category: SponsorCategory, action: SponsorAction) = context.dataStore.edit {
        it[Keys.sponsorActionKey(category)] = action.name
    }
    suspend fun setRydEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.RYD_ENABLED] = enabled }
    suspend fun setDeArrowEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.DEARROW_ENABLED] = enabled }
    suspend fun setAutoCleanPlaylists(enabled: Boolean) = context.dataStore.edit { it[Keys.AUTO_CLEAN_PLAYLISTS] = enabled }
    suspend fun setPauseWatchHistory(paused: Boolean) = context.dataStore.edit { it[Keys.PAUSE_WATCH_HISTORY] = paused }
}
