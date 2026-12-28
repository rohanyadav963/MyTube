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
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream
import java.util.Locale

/**
 * Wraps NewPipeExtractor calls on [Dispatchers.IO] to power ad-free Trending (India),
 * Subscriptions feed, Search + autocomplete, and adaptive 1080p+ stream extraction.
 */
class OnlineMediaRepository(
    private val hybridExtractor: HybridWebViewExtractor? = null
) {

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

    /**
     * Uses NewPipe's `music_songs` content filter to search YT Music tracks directly.
     */
    suspend fun searchYouTubeMusic(query: String): List<OnlineVideoItem> = withContext(Dispatchers.IO) {
        val trimmed = query.trim().ifEmpty { "trending songs india" }
        ensureInitialized()
        val searchExtractor = ServiceList.YouTube.getSearchExtractor(
            trimmed,
            listOf(MUSIC_SONGS_FILTER),
            ""
        )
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

    /**
     * Tiered hybrid extraction pipeline:
     * 1. In-memory [StreamCacheManager] LRU cache (instant start)
     * 2. Primary fast engine: NewPipeExtractor
     * 3. Secondary fallback engine: Invisible [HybridWebViewExtractor] with Brave-style [AdShieldInterceptor]
     */
    suspend fun extractStreamData(
        videoUrl: String,
        fallbackMeta: OnlineVideoItem? = null,
        bypassCache: Boolean = false
    ): OnlineStreamData = withContext(Dispatchers.IO) {
        if (!bypassCache) {
            StreamCacheManager.get(videoUrl)?.let { return@withContext it }
        }

        val primaryResult = runCatching {
            extractWithNewPipe(videoUrl)
        }

        primaryResult.getOrNull()?.let { data ->
            StreamCacheManager.put(videoUrl, data)
            return@withContext data
        }

        val primaryError = primaryResult.exceptionOrNull()

        // Tier 3: Invisible Brave-style Hybrid WebView sniffer fallback
        val fallbackData = hybridExtractor?.extractStreamFallback(videoUrl, fallbackMeta)
        if (fallbackData != null) {
            StreamCacheManager.put(videoUrl, fallbackData)
            return@withContext fallbackData
        }

        throw (primaryError ?: IllegalStateException("Could not extract playable stream URLs."))
    }

    suspend fun extractWithHybridShield(
        videoUrl: String,
        fallbackMeta: OnlineVideoItem? = null
    ): OnlineStreamData? = withContext(Dispatchers.IO) {
        val data = hybridExtractor?.extractStreamFallback(videoUrl, fallbackMeta)
        if (data != null) {
            StreamCacheManager.put(videoUrl, data)
        }
        data
    }

    private fun extractWithNewPipe(videoUrl: String): OnlineStreamData {
        ensureInitialized()
        val info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl)

        // Progressive muxed streams (built-in audio, e.g., 360p/720p MP4) — ideal instant fallback
        val progressiveStreams = info.videoStreams
            .filter { !it.isVideoOnly() && it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.content.isNotBlank() }
            .sortedWith(
                compareByDescending<VideoStream> { it.format == MediaFormat.MPEG_4 }
                    .thenByDescending { videoCodecPriority(it.codec) }
                    .thenByDescending { it.height }
            )

        // Adaptive video-only streams: prefer H.264/AVC in MPEG_4 over VP9/AV1 for maximum Android HW compatibility
        val adaptiveVideoOnly = info.videoOnlyStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.content.isNotBlank() }
            .sortedWith(
                compareByDescending<VideoStream> { videoCodecPriority(it.codec) }
                    .thenByDescending { it.format == MediaFormat.MPEG_4 }
                    .thenByDescending { it.height }
                    .thenByDescending { it.bitrate }
            )

        // Audio-only streams: prefer original track + M4A/AAC + highest bitrate for MergingMediaSource
        val audioOnlyStreams = info.audioStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.content.isNotBlank() }
            .sortedWith(
                compareByDescending<AudioStream> { audioTrackPriority(it.audioTrackType) }
                    .thenByDescending { it.format == MediaFormat.M4A }
                    .thenByDescending { audioCodecPriority(it.codec) }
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

        // Build deduplicated selectable quality list picking the MOST compatible codec per resolution
        val qualityByHeight = linkedMapOf<Int, OnlineStreamSource>()

        if (bestAudio != null) {
            val groupedByHeight = adaptiveVideoOnly
                .filter { it.height in 144..1440 }
                .groupBy { it.height }

            for ((height, candidates) in groupedByHeight) {
                // Explicitly select H.264/AVC MPEG_4 over VP9/AV1 for this exact resolution
                val bestCandidate = candidates.sortedWith(
                    compareByDescending<VideoStream> { videoCodecPriority(it.codec) }
                        .thenByDescending { it.format == MediaFormat.MPEG_4 }
                        .thenByDescending { it.fps in 24..30 }
                        .thenByDescending { it.bitrate }
                ).first()

                qualityByHeight[height] = OnlineStreamSource(
                    url = bestCandidate.content,
                    height = height,
                    qualityLabel = "${height}p",
                    mimeType = bestCandidate.format?.mimeType ?: "video/mp4",
                    isVideoOnly = true,
                    bitrateBps = bestCandidate.bitrate
                )
            }
        }

        // Fill any missing resolutions with progressive muxed streams (guaranteed video+audio)
        for (p in progressiveStreams) {
            val h = p.height
            if (h > 0 && h !in qualityByHeight) {
                qualityByHeight[h] = OnlineStreamSource(
                    url = p.content,
                    height = h,
                    qualityLabel = "${h}p",
                    mimeType = p.format?.mimeType ?: "video/mp4",
                    isVideoOnly = false,
                    bitrateBps = p.bitrate
                )
            }
        }

        val sortedQualities = qualityByHeight.values.sortedByDescending { it.height }

        // Default to 720p H.264/AVC (fast & reliable) or 1080p if available; fallback to highest progressive
        val preferredStream = sortedQualities.firstOrNull { it.isVideoOnly && it.height == 720 }
            ?: sortedQualities.firstOrNull { it.isVideoOnly && it.height == 1080 }
            ?: sortedQualities.firstOrNull { it.isVideoOnly && it.height in 480..1080 }
            ?: sortedQualities.firstOrNull { !it.isVideoOnly }
            ?: sortedQualities.firstOrNull()

        val bestMuxedUrl = progressiveStreams.firstOrNull()?.content
        if (preferredStream == null && bestMuxedUrl == null && bestAudio == null) {
            throw IllegalStateException("No playable stream URLs were found for this video.")
        }

        val selectedLabel = preferredStream?.qualityLabel
            ?: if (progressiveStreams.isNotEmpty()) "${progressiveStreams.first().height}p" else "Audio"

        val related = mapStreamItems(info.relatedItems).take(16)
        val durationMs = (info.duration.coerceAtLeast(0L)) * 1000L

        return OnlineStreamData(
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
            adaptiveVideoStream = preferredStream,
            audioStream = bestAudio,
            availableVideoQualities = sortedQualities,
            relatedVideos = related
        )
    }

    /**
     * Prioritizes H.264/AVC (universally hardware-decoded on Android) above VP9 and AV1.
     */
    private fun videoCodecPriority(codec: String?): Int {
        val c = codec?.lowercase(Locale.US) ?: return 1
        return when {
            c.startsWith("avc") || c.contains("h264") -> 4
            c.startsWith("mp4v") -> 3
            c.startsWith("vp9") || c.startsWith("vp09") -> 2
            c.startsWith("av01") || c.contains("av1") -> 0
            else -> 1
        }
    }

    private fun audioCodecPriority(codec: String?): Int {
        val c = codec?.lowercase(Locale.US) ?: return 1
        return when {
            c.startsWith("mp4a") || c.contains("aac") -> 3
            c.contains("opus") -> 1
            else -> 2
        }
    }

    private fun audioTrackPriority(trackType: AudioTrackType?): Int {
        return when (trackType) {
            AudioTrackType.ORIGINAL -> 3
            null -> 2
            AudioTrackType.DUBBED -> 1
            else -> 0
        }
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
        const val MUSIC_SONGS_FILTER = "music_songs"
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
