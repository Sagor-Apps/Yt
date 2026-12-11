package com.example.data.extractor

import com.example.domain.model.AudioStreamOption
import com.example.domain.model.ChannelSummary
import com.example.domain.model.CommentItem
import com.example.domain.model.ExtractorError
import com.example.domain.model.StreamDetails
import com.example.domain.model.SubtitleOption
import com.example.domain.model.VideoItem
import com.example.domain.model.VideoStreamOption
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.ParsingException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.SubtitlesStream
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.IOException
import java.net.UnknownHostException
import java.util.Locale

object ExtractorMapper {

    fun bestImageUrl(images: List<Image>?): String {
        if (images.isNullOrEmpty()) return ""
        return images.maxByOrNull { it.width * it.height }?.url.orEmpty()
    }

    fun extractVideoId(url: String): String {
        if (url.isBlank()) return ""
        return when {
            url.contains("v=") -> url.substringAfter("v=").substringBefore("&").substringBefore("#")
            url.contains("youtu.be/") -> url.substringAfter("youtu.be/").substringBefore("?").substringBefore("/")
            url.contains("/shorts/") -> url.substringAfter("/shorts/").substringBefore("?").substringBefore("/")
            url.contains("/embed/") -> url.substringAfter("/embed/").substringBefore("?").substringBefore("/")
            else -> url.hashCode().toString()
        }
    }

    fun toVideoItem(item: StreamInfoItem): VideoItem {
        val id = extractVideoId(item.url)
        val isLive = item.streamType == StreamType.LIVE_STREAM || item.streamType == StreamType.AUDIO_LIVE_STREAM
        return VideoItem(
            id = id,
            url = item.url,
            title = item.name.orEmpty(),
            channelName = item.uploaderName.orEmpty(),
            channelUrl = item.uploaderUrl.orEmpty(),
            channelAvatarUrl = bestImageUrl(item.uploaderAvatars),
            thumbnailUrl = bestImageUrl(item.thumbnails).ifEmpty {
                if (id.isNotBlank()) "https://i.ytimg.com/vi/$id/hqdefault.jpg" else ""
            },
            durationSeconds = item.duration.coerceAtLeast(0L),
            viewCount = item.viewCount,
            uploadDateText = item.textualUploadDate.orEmpty(),
            isLive = isLive,
            isShort = item.isShortFormContent,
        )
    }

    fun toChannelSummary(item: ChannelInfoItem): ChannelSummary {
        return ChannelSummary(
            id = item.url.substringAfterLast("/").ifBlank { item.url },
            url = item.url,
            name = item.name.orEmpty(),
            avatarUrl = bestImageUrl(item.thumbnails),
            subscriberCount = item.subscriberCount,
            description = item.description.orEmpty(),
            isVerified = item.isVerified,
        )
    }

    fun toStreamDetails(info: StreamInfo): StreamDetails {
        val videoOptions = buildList {
            info.videoStreams.orEmpty().forEach { stream ->
                mapVideoStream(stream, isVideoOnly = false)?.let(::add)
            }
            info.videoOnlyStreams.orEmpty().forEach { stream ->
                mapVideoStream(stream, isVideoOnly = true)?.let(::add)
            }
        }.sortedWith(compareByDescending<VideoStreamOption> { it.height }.thenByDescending { it.fps }.thenBy { it.isVideoOnly })

        val audioOptions = info.audioStreams.orEmpty().mapNotNull { mapAudioStream(it) }
            .sortedByDescending { it.averageBitrate }

        val subtitles = info.subtitles.orEmpty().mapNotNull { mapSubtitle(it) }

        val related = info.relatedItems.orEmpty()
            .filterIsInstance<StreamInfoItem>()
            .map { toVideoItem(it) }

        return StreamDetails(
            id = info.id.ifBlank { extractVideoId(info.url) },
            url = info.url,
            title = info.name.orEmpty(),
            channelName = info.uploaderName.orEmpty(),
            channelUrl = info.uploaderUrl.orEmpty(),
            channelAvatarUrl = bestImageUrl(info.uploaderAvatars),
            subscriberCount = info.uploaderSubscriberCount,
            thumbnailUrl = bestImageUrl(info.thumbnails).ifEmpty {
                "https://i.ytimg.com/vi/${info.id}/hqdefault.jpg"
            },
            durationSeconds = info.duration.coerceAtLeast(0L),
            viewCount = info.viewCount,
            likeCount = info.likeCount,
            uploadDateText = info.textualUploadDate.orEmpty(),
            description = info.description?.content.orEmpty(),
            isLive = info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM,
            hlsUrl = info.hlsUrl?.takeIf { it.isNotBlank() },
            dashMpdUrl = info.dashMpdUrl?.takeIf { it.isNotBlank() },
            videoStreams = videoOptions,
            audioStreams = audioOptions,
            subtitles = subtitles,
            relatedVideos = related,
        )
    }

    private fun mapVideoStream(stream: VideoStream, isVideoOnly: Boolean): VideoStreamOption? {
        val url = stream.content?.takeIf { it.isNotBlank() } ?: return null
        val resolution = stream.resolution.orEmpty().ifBlank { "${stream.height}p" }
        val height = parseHeight(resolution, stream.height)
        return VideoStreamOption(
            itag = stream.itag,
            url = url,
            resolution = resolution,
            height = height,
            fps = stream.fps,
            formatName = stream.format?.name ?: "MP4",
            mimeType = stream.format?.mimeType ?: "video/mp4",
            bitrate = stream.bitrate,
            isVideoOnly = isVideoOnly,
            codec = stream.codec.orEmpty(),
            contentLength = stream.itagItem?.contentLength ?: -1L,
        )
    }

    private fun mapAudioStream(stream: AudioStream): AudioStreamOption? {
        val url = stream.content?.takeIf { it.isNotBlank() } ?: return null
        return AudioStreamOption(
            itag = stream.itag,
            url = url,
            averageBitrate = stream.averageBitrate,
            formatName = stream.format?.name ?: "M4A",
            mimeType = stream.format?.mimeType ?: "audio/mp4",
            audioTrackName = stream.audioTrackName.orEmpty(),
            audioTrackId = stream.audioTrackId.orEmpty(),
            isDefault = stream.audioTrackType?.name?.contains("ORIGINAL", ignoreCase = true) == true,
            codec = stream.codec.orEmpty(),
            contentLength = stream.itagItem?.contentLength ?: -1L,
        )
    }

    private fun mapSubtitle(sub: SubtitlesStream): SubtitleOption? {
        val url = sub.content?.takeIf { it.isNotBlank() } ?: return null
        val locale = sub.locale ?: Locale.ENGLISH
        return SubtitleOption(
            languageCode = sub.languageTag.orEmpty().ifBlank { locale.language },
            displayName = sub.displayLanguageName.orEmpty().ifBlank { locale.displayName },
            url = url,
            mimeType = sub.format?.mimeType ?: "text/vtt",
            isAutoGenerated = sub.isAutoGenerated,
        )
    }

    fun toCommentItem(item: CommentsInfoItem): CommentItem {
        return CommentItem(
            id = item.commentId.orEmpty().ifBlank { item.hashCode().toString() },
            authorName = item.uploaderName.orEmpty(),
            authorAvatarUrl = bestImageUrl(item.uploaderAvatars),
            authorUrl = item.uploaderUrl.orEmpty(),
            text = item.commentText?.content.orEmpty(),
            likeCount = item.likeCount,
            publishedTimeText = item.textualUploadDate.orEmpty(),
            isHearted = item.isHeartedByUploader,
            isPinned = item.isPinned,
            replyCount = item.replyCount,
            hasReplies = item.replies != null,
        )
    }

    private fun parseHeight(resolution: String, rawHeight: Int): Int {
        if (rawHeight > 0) return rawHeight
        return resolution.filter { it.isDigit() }.toIntOrNull() ?: 0
    }

    fun mapError(throwable: Throwable): ExtractorError {
        return when (throwable) {
            is ReCaptchaException -> ExtractorError.RecaptchaRequired(throwable.url)
            is AgeRestrictedContentException -> ExtractorError.AgeRestricted(throwable.message.orEmpty())
            is GeographicRestrictionException -> ExtractorError.RegionBlocked(throwable.message.orEmpty())
            is ContentNotAvailableException -> ExtractorError.ContentUnavailable(throwable.message.orEmpty())
            is ParsingException -> ExtractorError.ParsingFailed(throwable.message.orEmpty())
            is UnknownHostException -> ExtractorError.NetworkUnavailable
            is IOException -> ExtractorError.Unknown("Network error: ${throwable.localizedMessage ?: "connection failed"}")
            else -> ExtractorError.Unknown(throwable.localizedMessage ?: throwable.javaClass.simpleName)
        }
    }
}
