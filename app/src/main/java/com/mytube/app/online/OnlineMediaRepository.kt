package com.mytube.app.online

import com.mytube.app.data.model.OnlineStreamData
import com.mytube.app.data.model.OnlineStreamSource
import com.mytube.app.data.model.OnlineVideoItem
import com.mytube.app.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.linkhandler.ChannelTabs
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream
import java.util.Locale

/**
 * Wraps NewPipeExtractor calls on [Dispatchers.IO] to power ad-free Trending (India),
 * Subscriptions feed, Search + autocomplete, and adaptive 1080p+ stream extraction.
 */
class OnlineMediaRepository {

    init {
        ensureInitialized()
    }

    suspend fun fetchTrending(): List<OnlineVideoItem> = withContext(Dispatchers.IO) {
        ensureInitialized()
        val kioskExtractor = ServiceList.YouTube.kioskList.defaultKioskExtractor
        kioskExtractor.forceContentCountry(INDIA_COUNTRY)
        kioskExtractor.forceLocalization(INDIA_LOCALIZATION)
        kioskExtractor.fetchPage()
        mapStreamItems(kioskExtractor.initialPage.items)
    }

    suspend fun searchYouTube(query: String): List<OnlineVideoItem> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        ensureInitialized()
        val searchExtractor = ServiceList.YouTube.getSearchExtractor(trimmed)
        searchExtractor.forceContentCountry(INDIA_COUNTRY)
        searchExtractor.forceLocalization(INDIA_LOCALIZATION)
        searchExtractor.fetchPage()
        mapStreamItems(searchExtractor.initialPage.items)
    }

    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        ensureInitialized()
        try {
            ServiceList.YouTube.suggestionExtractor
                .suggestionList(trimmed)
                .take(8)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchChannelLatestVideos(
        channelUrl: String,
        limit: Int = 8
    ): List<OnlineVideoItem> = withContext(Dispatchers.IO) {
        ensureInitialized()
        val channelExtractor = ServiceList.YouTube.getChannelExtractor(channelUrl)
        channelExtractor.forceContentCountry(INDIA_COUNTRY)
        channelExtractor.forceLocalization(INDIA_LOCALIZATION)
        channelExtractor.fetchPage()

        val videosTab = channelExtractor.tabs.firstOrNull { tab ->
            tab.contentFilters.any { it.equals(ChannelTabs.VIDEOS, ignoreCase = true) }
        } ?: channelExtractor.tabs.firstOrNull()
            ?: return@withContext emptyList()

        val tabExtractor = ServiceList.YouTube.getChannelTabExtractor(videosTab)
        tabExtractor.fetchPage()
        mapStreamItems(tabExtractor.initialPage.items).take(limit)
    }

    suspend fun extractStreamData(videoUrl: String): OnlineStreamData = withContext(Dispatchers.IO) {
        ensureInitialized()
        val info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl)

        val progressiveStreams = info.videoStreams
            .filter { !it.isVideoOnly && it.isUrl && it.content.isNotBlank() }
            .sortedWith(
                compareByDescending<VideoStream> { it.height }
                    .thenByDescending { it.format == MediaFormat.MPEG_4 }
            )

        val adaptiveVideoOnly = info.videoOnlyStreams
            .filter { it.isUrl && it.content.isNotBlank() }
            .sortedWith(
                compareByDescending<VideoStream> { it.format == MediaFormat.MPEG_4 }
                    .thenByDescending { it.height }
                    .thenByDescending { it.bitrate }
            )

        val audioOnlyStreams = info.audioStreams
            .filter { it.isUrl && it.content.isNotBlank() }
            .sortedWith(
                compareByDescending<AudioStream> {
                    it.format == MediaFormat.M4A || it.format == MediaFormat.MP4_DASH
                }
                    .thenByDescending { it.averageBitrate }
            )

        val bestAudio = audioOnlyStreams.firstOrNull()?.let { stream ->
            OnlineStreamSource(
                url = stream.content,
                height = 0,
                qualityLabel = "${stream.averageBitrate.takeIf { it > 0 } ?: 128} kbps",
                mimeType = stream.format?.mimeType ?: "audio/mp4",
                isVideoOnly = false,
                bitrateBps = (stream.averageBitrate.coerceAtLeast(64)) * 1000
            )
        }

        // Build clean selectable quality list (prefer adaptive MP4 1080p/720p/480p/360p for MergingMediaSource)
        val mergedQualitySources = mutableListOf<OnlineStreamSource>()
        val seenHeights = mutableSetOf<Int>()

        if (bestAudio != null) {
            for (v in adaptiveVideoOnly) {
                val h = v.height
                if (h > 0 && h !in seenHeights && h <= 1440) {
                    seenHeights.add(h)
                    mergedQualitySources.add(
                        OnlineStreamSource(
                            url = v.content,
                            height = h,
                            qualityLabel = "${h}p",
                            mimeType = v.format?.mimeType ?: "video/mp4",
                            isVideoOnly = true,
                            bitrateBps = v.bitrate
                        )
                    )
                }
            }
        }

        // Include progressive fallbacks for any missing resolutions (or when no separate audio exists)
        for (p in progressiveStreams) {
            val h = p.height
            if (h > 0 && h !in seenHeights) {
                seenHeights.add(h)
                mergedQualitySources.add(
                    OnlineStreamSource(
                        url = p.content,
                        height = h,
                        qualityLabel = "${h}p",
                        mimeType = p.format?.mimeType ?: "video/mp4",
                        isVideoOnly = false,
                        bitrateBps = p.bitrate
                    )
                )
            }
        }

        val sortedQualities = mergedQualitySources.sortedByDescending { it.height }
        val preferredAdaptiveVideo = sortedQualities
            .firstOrNull { it.isVideoOnly && it.height == 1080 }
            ?: sortedQualities.firstOrNull { it.isVideoOnly && it.height in 720..1080 }
            ?: sortedQualities.firstOrNull { it.isVideoOnly }

        val bestMuxedUrl = progressiveStreams.firstOrNull()?.content
        if (preferredAdaptiveVideo == null && bestMuxedUrl == null && bestAudio == null) {
            throw IllegalStateException("No playable stream URLs were found for this video.")
        }

        val selectedLabel = when {
            preferredAdaptiveVideo != null && bestAudio != null -> preferredAdaptiveVideo.qualityLabel
            progressiveStreams.isNotEmpty() -> "${progressiveStreams.first().height}p"
            else -> "Audio"
        }

        val related = mapStreamItems(info.relatedItems).take(16)
        val durationMs = (info.duration.coerceAtLeast(0L)) * 1000L

        OnlineStreamData(
            videoUrl = videoUrl,
            title = info.name ?: "Video",
            channelName = info.uploaderName ?: "YouTube",
            channelUrl = info.uploaderUrl?.takeIf { it.isNotBlank() },
            channelAvatarUrl = bestImageUrl(info.uploaderAvatars),
            thumbnailUrl = bestImageUrl(info.thumbnails),
            durationMs = durationMs,
            formattedDuration = FormatUtils.formatDuration(durationMs),
            viewCountText = formatViews(info.viewCount),
            uploadDateText = info.textualUploadDate ?: "",
            selectedQualityLabel = selectedLabel,
            muxedStreamUrl = bestMuxedUrl,
            adaptiveVideoStream = preferredAdaptiveVideo,
            audioStream = bestAudio,
            availableVideoQualities = sortedQualities,
            relatedVideos = related
        )
    }

    private fun mapStreamItems(items: List<InfoItem>): List<OnlineVideoItem> {
        return items.filterIsInstance<StreamInfoItem>()
            .filter { !it.url.isNullOrBlank() }
            .map { item ->
                val durSec = item.duration.coerceAtLeast(0L)
                OnlineVideoItem(
                    url = item.url,
                    title = item.name ?: "Untitled Video",
                    channelName = item.uploaderName ?: "YouTube",
                    channelUrl = item.uploaderUrl?.takeIf { it.isNotBlank() },
                    channelAvatarUrl = bestImageUrl(item.uploaderAvatars),
                    thumbnailUrl = bestImageUrl(item.thumbnails),
                    durationSec = durSec,
                    formattedDuration = if (durSec > 0L) FormatUtils.formatDuration(durSec * 1000L) else "LIVE",
                    viewCount = item.viewCount,
                    formattedViews = formatViews(item.viewCount),
                    uploadDateText = item.textualUploadDate ?: ""
                )
            }
    }

    private fun bestImageUrl(images: List<Image>?): String? {
        if (images.isNullOrEmpty()) return null
        return images.maxByOrNull { it.width }?.url ?: images.firstOrNull()?.url
    }

    companion object {
        val INDIA_LOCALIZATION: Localization = Localization("en", "IN")
        val INDIA_COUNTRY: ContentCountry = ContentCountry("IN")

        @Volatile
        private var initialized = false

        fun ensureInitialized() {
            if (initialized) return
            synchronized(this) {
                if (!initialized) {
                    NewPipe.init(
                        OkHttpDownloader.getInstance(),
                        INDIA_LOCALIZATION,
                        INDIA_COUNTRY
                    )
                    initialized = true
                }
            }
        }

        fun formatViews(views: Long): String {
            if (views < 0L) return ""
            return when {
                views >= 1_000_000_000L -> String.format(Locale.US, "%.1fB views", views / 1_000_000_000.0)
                views >= 1_000_000L -> String.format(Locale.US, "%.1fM views", views / 1_000_000.0)
                views >= 1_000L -> String.format(Locale.US, "%.1fK views", views / 1_000.0)
                else -> "$views views"
            }
        }
    }
}
