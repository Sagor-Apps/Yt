package com.example.data.extractor

import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Central provider for NewPipeExtractor initialization, localization, and version metadata.
 * Updating NewPipeExtractor only requires bumping `newpipeExtractor` in `gradle/libs.versions.toml`
 * and adjusting mappings in this package if upstream APIs change.
 */
@Singleton
class ExtractorProvider @Inject constructor(
    okHttpClient: OkHttpClient,
) {
    private val downloader = OkHttpDownloader(okHttpClient)

    @Volatile
    private var initialized = false

    @Volatile
    var currentCountryCode: String = "US"
        private set

    @Volatile
    var currentLanguageCode: String = "en"
        private set

    init {
        ensureInitialized(currentLanguageCode, currentCountryCode)
    }

    @Synchronized
    fun ensureInitialized(
        languageCode: String = currentLanguageCode,
        countryCode: String = currentCountryCode,
    ) {
        if (!initialized || languageCode != currentLanguageCode || countryCode != currentCountryCode) {
            currentLanguageCode = languageCode
            currentCountryCode = countryCode
            NewPipe.init(
                downloader,
                Localization(languageCode, countryCode),
                ContentCountry(countryCode),
            )
            initialized = true
        }
    }

    fun youtubeService(): StreamingService {
        ensureInitialized()
        return ServiceList.YouTube
    }

    companion object {
        const val NEWPIPE_EXTRACTOR_VERSION = "v0.27.1"
    }
}
