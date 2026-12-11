package com.example.data.repository

import com.example.data.cache.SmartCacheManager
import com.example.data.extractor.ExtractorMapper
import com.example.data.extractor.ExtractorProvider
import com.example.data.local.DownloadDao
import com.example.data.local.SearchHistoryDao
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.SettingsDataStore
import com.example.data.sync.ConnectivityObserver
import com.example.domain.model.ChannelDetails
import com.example.domain.model.ChannelSummary
import com.example.domain.model.CommentItem
import com.example.domain.model.ExtractorError
import com.example.domain.model.PlaylistDetails
import com.example.domain.model.SearchResultItem
import com.example.domain.model.SearchTypeFilter
import com.example.domain.model.StreamDetails
import com.example.domain.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ListExtractor
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import javax.inject.Inject
import javax.inject.Singleton

data class PagedResult<T>(
    val items: List<T>,
    val nextPage: Page?,
)

@Singleton
class YouTubeRepository @Inject constructor(
    private val extractorProvider: ExtractorProvider,
    private val smartCacheManager: SmartCacheManager,
    private val downloadDao: DownloadDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val settingsDataStore: SettingsDataStore,
    private val connectivityObserver: ConnectivityObserver,
) {

    val searchHistoryFlow: Flow<List<String>> = searchHistoryDao.observeSearchHistory()
        .map { list -> list.map { it.query } }

    private suspend fun prepareExtractorLocale() {
        val settings = settingsDataStore.settingsFlow.first()
        extractorProvider.ensureInitialized(
            languageCode = settings.language.code,
            countryCode = settings.contentCountry,
        )
    }

    suspend fun getTrending(
        countryCode: String? = null,
        page: Page? = null,
    ): Result<PagedResult<VideoItem>> = withContext(Dispatchers.IO) {
        if (!connectivityObserver.refresh().isOnline) {
            return@withContext Result.failure(ExtractorExceptionWrapper(ExtractorError.NetworkUnavailable))
        }
        runCatching {
            val settings = settingsDataStore.settingsFlow.first()
            extractorProvider.ensureInitialized(
                languageCode = settings.language.code,
                countryCode = countryCode ?: settings.contentCountry,
            )
            val service = extractorProvider.youtubeService()
            val kioskList = service.kioskList
            val defaultKioskId = kioskList.defaultKioskId
            val handler = kioskList.getListLinkHandlerFactoryByType(defaultKioskId).fromId(defaultKioskId)

            val itemsPage: ListExtractor.InfoItemsPage<StreamInfoItem> = if (page == null) {
                val info = KioskInfo.getInfo(service, handler.url)
                PagedResult(
                    items = enrichWithOfflineBadges(info.relatedItems.filterIsInstance<StreamInfoItem>().map(ExtractorMapper::toVideoItem)),
                    nextPage = info.nextPage,
                ).let { return@runCatching it }
            } else {
                KioskInfo.getMoreItems(service, handler.url, page)
            }
            PagedResult(
                items = enrichWithOfflineBadges(itemsPage.items.map(ExtractorMapper::toVideoItem)),
                nextPage = itemsPage.nextPage,
            )
        }.recoverCatching { throw ExtractorExceptionWrapper(ExtractorMapper.mapError(it)) }
    }

    suspend fun getSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank() || !connectivityObserver.refresh().isOnline) return@withContext emptyList()
        runCatching {
            prepareExtractorLocale()
            val service = extractorProvider.youtubeService()
            service.suggestionExtractor.suggestionList(query)
        }.getOrDefault(emptyList())
    }

    suspend fun search(
        query: String,
        filter: SearchTypeFilter,
        page: Page? = null,
    ): Result<PagedResult<SearchResultItem>> = withContext(Dispatchers.IO) {
        if (query.isNotBlank() && page == null) {
            searchHistoryDao.insert(SearchHistoryEntity(query = query.trim()))
        }
        if (!connectivityObserver.refresh().isOnline) {
            return@withContext Result.failure(ExtractorExceptionWrapper(ExtractorError.NetworkUnavailable))
        }
        runCatching {
            prepareExtractorLocale()
            val service = extractorProvider.youtubeService()
            val contentFilters = when (filter) {
                SearchTypeFilter.ALL -> emptyList()
                SearchTypeFilter.VIDEOS -> listOf("videos")
                SearchTypeFilter.CHANNELS -> listOf("channels")
                SearchTypeFilter.PLAYLISTS -> listOf("playlists")
            }
            val queryHandler = service.searchQHFactory.fromQuery(query, contentFilters, "")
            val rawItems: List<org.schabi.newpipe.extractor.InfoItem>
            val nextPage: Page?

            if (page == null) {
                val info = SearchInfo.getInfo(service, queryHandler)
                rawItems = info.relatedItems
                nextPage = info.nextPage
            } else {
                val more = SearchInfo.getMoreItems(service, queryHandler, page)
                rawItems = more.items
                nextPage = more.nextPage
            }

            val mapped = rawItems.mapNotNull { item ->
                when (item) {
                    is StreamInfoItem -> SearchResultItem.Video(enrichSingle(ExtractorMapper.toVideoItem(item)))
                    is ChannelInfoItem -> SearchResultItem.Channel(ExtractorMapper.toChannelSummary(item))
                    is PlaylistInfoItem -> SearchResultItem.Playlist(
                        id = item.url.substringAfter("list=").ifBlank { item.url },
                        url = item.url,
                        name = item.name.orEmpty(),
                        uploader = item.uploaderName.orEmpty(),
                        thumbnailUrl = ExtractorMapper.bestImageUrl(item.thumbnails),
                        streamCount = item.streamCount,
                    )
                    else -> null
                }
            }
            PagedResult(mapped, nextPage)
        }.recoverCatching { throw ExtractorExceptionWrapper(ExtractorMapper.mapError(it)) }
    }

    suspend fun deleteSearchQuery(query: String) = searchHistoryDao.delete(query)
    suspend fun clearSearchHistory() = searchHistoryDao.clearAll()

    /**
     * Checks Room + SimpleCache before calling NewPipeExtractor!
     * If offline or fully cached (unless [forceRefresh] for expired URLs), returns local metadata
     * with ZERO network call.
     */
    suspend fun getStreamDetails(
        videoUrlOrId: String,
        forceRefresh: Boolean = false,
    ): Result<StreamDetails> = withContext(Dispatchers.IO) {
        val canonicalUrl = normalizeVideoUrl(videoUrlOrId)
        val videoId = ExtractorMapper.extractVideoId(canonicalUrl)
        val isOnline = connectivityObserver.refresh().isOnline

        if (!forceRefresh) {
            val cachedMeta = smartCacheManager.getCachedStreamDetails(videoId)
            if (cachedMeta != null) {
                val (_, pct) = smartCacheManager.getCacheStatus(videoId)
                val downloadDone = downloadDao.getCompletedForVideo(videoId) != null
                if (!isOnline || pct >= 98 || downloadDone) {
                    return@withContext Result.success(cachedMeta)
                }
            }
        }

        if (!isOnline) {
            val fallbackCached = smartCacheManager.getCachedStreamDetails(videoId)
            if (fallbackCached != null) {
                return@withContext Result.success(fallbackCached)
            }
            return@withContext Result.failure(ExtractorExceptionWrapper(ExtractorError.NetworkUnavailable))
        }

        runCatching {
            prepareExtractorLocale()
            val info = StreamInfo.getInfo(extractorProvider.youtubeService(), canonicalUrl)
            val mapped = ExtractorMapper.toStreamDetails(info)
            mapped.copy(relatedVideos = enrichWithOfflineBadges(mapped.relatedVideos))
        }.recoverCatching { throw ExtractorExceptionWrapper(ExtractorMapper.mapError(it)) }
    }

    suspend fun getChannelDetails(channelUrl: String): Result<ChannelDetails> = withContext(Dispatchers.IO) {
        if (!connectivityObserver.refresh().isOnline) {
            return@withContext Result.failure(ExtractorExceptionWrapper(ExtractorError.NetworkUnavailable))
        }
        runCatching {
            prepareExtractorLocale()
            val service = extractorProvider.youtubeService()
            val info = ChannelInfo.getInfo(service, channelUrl)
            val tabs = info.tabs.orEmpty()
            val videosTab = tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.VIDEOS) } ?: tabs.firstOrNull()
            val shortsTab = tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.SHORTS) }
            val playlistsTab = tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.PLAYLISTS) }

            val initialVideos = if (videosTab != null) {
                runCatching {
                    val tabInfo = ChannelTabInfo.getInfo(service, videosTab)
                    tabInfo.relatedItems.filterIsInstance<StreamInfoItem>().map(ExtractorMapper::toVideoItem)
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }

            ChannelDetails(
                id = info.id.ifBlank { channelUrl.substringAfterLast("/") },
                url = info.url,
                name = info.name.orEmpty(),
                avatarUrl = ExtractorMapper.bestImageUrl(info.avatars),
                bannerUrl = ExtractorMapper.bestImageUrl(info.banners),
                subscriberCount = info.subscriberCount,
                description = info.description.orEmpty(),
                isVerified = info.isVerified,
                videosTabUrl = videosTab?.url,
                shortsTabUrl = shortsTab?.url,
                playlistsTabUrl = playlistsTab?.url,
                videos = enrichWithOfflineBadges(initialVideos),
                hasMoreVideos = false,
            )
        }.recoverCatching { throw ExtractorExceptionWrapper(ExtractorMapper.mapError(it)) }
    }

    suspend fun getChannelTabVideos(
        channelUrl: String,
        tabFilter: String,
    ): Result<List<VideoItem>> = withContext(Dispatchers.IO) {
        if (!connectivityObserver.refresh().isOnline) {
            return@withContext Result.failure(ExtractorExceptionWrapper(ExtractorError.NetworkUnavailable))
        }
        runCatching {
            prepareExtractorLocale()
            val service = extractorProvider.youtubeService()
            val info = ChannelInfo.getInfo(service, channelUrl)
            val tab = info.tabs.orEmpty().firstOrNull { it.contentFilters.contains(tabFilter) }
                ?: return@runCatching emptyList()
            val tabInfo = ChannelTabInfo.getInfo(service, tab)
            enrichWithOfflineBadges(
                tabInfo.relatedItems.filterIsInstance<StreamInfoItem>().map(ExtractorMapper::toVideoItem)
            )
        }.recoverCatching { throw ExtractorExceptionWrapper(ExtractorMapper.mapError(it)) }
    }

    suspend fun getRemotePlaylist(playlistUrl: String): Result<PlaylistDetails> = withContext(Dispatchers.IO) {
        if (!connectivityObserver.refresh().isOnline) {
            return@withContext Result.failure(ExtractorExceptionWrapper(ExtractorError.NetworkUnavailable))
        }
        runCatching {
            prepareExtractorLocale()
            val service = extractorProvider.youtubeService()
            val info = PlaylistInfo.getInfo(service, playlistUrl)
            val allStreams = info.relatedItems.filterIsInstance<StreamInfoItem>().toMutableList()
            var nextPage = info.nextPage
            var guard = 0
            while (nextPage != null && guard < 3) {
                val more = PlaylistInfo.getMoreItems(service, playlistUrl, nextPage)
                allStreams.addAll(more.items)
                nextPage = more.nextPage
                guard++
            }
            PlaylistDetails(
                id = info.id,
                url = info.url,
                name = info.name.orEmpty(),
                uploaderName = info.uploaderName.orEmpty(),
                uploaderUrl = info.uploaderUrl.orEmpty(),
                thumbnailUrl = ExtractorMapper.bestImageUrl(info.thumbnails),
                streamCount = info.streamCount,
                videos = enrichWithOfflineBadges(allStreams.map(ExtractorMapper::toVideoItem)),
                hasMore = nextPage != null,
            )
        }.recoverCatching { throw ExtractorExceptionWrapper(ExtractorMapper.mapError(it)) }
    }

    suspend fun getComments(
        videoUrlOrId: String,
        page: Page? = null,
    ): Result<PagedResult<CommentItem>> = withContext(Dispatchers.IO) {
        if (!connectivityObserver.refresh().isOnline) {
            return@withContext Result.failure(ExtractorExceptionWrapper(ExtractorError.NetworkUnavailable))
        }
        val canonicalUrl = normalizeVideoUrl(videoUrlOrId)
        runCatching {
            prepareExtractorLocale()
            val service = extractorProvider.youtubeService()
            val items: List<CommentsInfoItem>
            val nextPage: Page?
            if (page == null) {
                val info = CommentsInfo.getInfo(service, canonicalUrl)
                items = info?.relatedItems.orEmpty()
                nextPage = info?.nextPage
            } else {
                val more = CommentsInfo.getMoreItems(service, canonicalUrl, page)
                items = more?.items.orEmpty()
                nextPage = more?.nextPage
            }
            PagedResult(items.map(ExtractorMapper::toCommentItem), nextPage)
        }.recoverCatching { throw ExtractorExceptionWrapper(ExtractorMapper.mapError(it)) }
    }

    suspend fun enrichWithOfflineBadges(items: List<VideoItem>): List<VideoItem> {
        return items.map { enrichSingle(it) }
    }

    suspend fun enrichSingle(item: VideoItem): VideoItem {
        val (status, pct) = smartCacheManager.getCacheStatus(item.id)
        val downloaded = downloadDao.getCompletedForVideo(item.id) != null
        return item.copy(
            cacheStatus = status,
            cachedPercentage = pct,
            isDownloaded = downloaded,
        )
    }

    fun normalizeVideoUrl(videoUrlOrId: String): String {
        return if (videoUrlOrId.startsWith("http")) {
            videoUrlOrId
        } else {
            "https://www.youtube.com/watch?v=$videoUrlOrId"
        }
    }
}

class ExtractorExceptionWrapper(val extractorError: ExtractorError) : Exception(extractorError.userMessage)
