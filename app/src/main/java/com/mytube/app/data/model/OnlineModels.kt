package com.mytube.app.data.model

import androidx.compose.runtime.Immutable
import com.mytube.app.data.local.SubscribedChannelEntity

enum class OnlineSubTab(val label: String) {
    TRENDING("Trending"),
    MUSIC("Music"),
    SUBSCRIPTIONS("Subs"),
    SEARCH("Search")
}

@Immutable
data class OnlineVideoItem(
    val url: String,
    val title: String,
    val channelName: String,
    val channelUrl: String?,
    val channelAvatarUrl: String?,
    val thumbnailUrl: String?,
    val durationSec: Long,
    val formattedDuration: String,
    val viewCount: Long,
    val formattedViews: String,
    val uploadDateText: String
)

@Immutable
data class OnlineStreamSource(
    val url: String,
    val height: Int,
    val qualityLabel: String,
    val mimeType: String,
    val isVideoOnly: Boolean,
    val bitrateBps: Int = 0
)

@Immutable
data class OnlineStreamData(
    val videoUrl: String,
    val title: String,
    val channelName: String,
    val channelUrl: String?,
    val channelAvatarUrl: String?,
    val thumbnailUrl: String?,
    val durationMs: Long,
    val formattedDuration: String,
    val viewCountText: String,
    val uploadDateText: String,
    val selectedQualityLabel: String,
    /** Progressive muxed stream (video + audio together), if available. */
    val muxedStreamUrl: String?,
    /** Best adaptive video-only stream (e.g., 1080p MP4/H.264) for MergingMediaSource. */
    val adaptiveVideoStream: OnlineStreamSource?,
    /** Best adaptive audio-only stream (m4a/mp4 preferred) for MergingMediaSource & Background Play. */
    val audioStream: OnlineStreamSource?,
    /** All available progressive/adaptive video qualities sorted highest-first. */
    val availableVideoQualities: List<OnlineStreamSource>,
    val relatedVideos: List<OnlineVideoItem>
) {
    val usesAdaptiveMerge: Boolean
        get() = adaptiveVideoStream != null && audioStream != null

    val effectiveBackgroundAudioUrl: String?
        get() = audioStream?.url ?: muxedStreamUrl
}

enum class DownloadFormat {
    VIDEO_MP4,
    AUDIO_ONLY
}

@Immutable
data class OnlineDownloadProgress(
    val videoUrl: String,
    val title: String,
    val format: DownloadFormat,
    val progressFraction: Float = 0f,
    val isRunning: Boolean = false,
    val errorMessage: String? = null
)

@Immutable
data class OnlineUiState(
    val selectedSubTab: OnlineSubTab = OnlineSubTab.TRENDING,
    val trendingVideos: List<OnlineVideoItem> = emptyList(),
    val isLoadingTrending: Boolean = false,
    val trendingError: String? = null,
    val musicQuery: String = "",
    val musicTracks: List<OnlineVideoItem> = emptyList(),
    val isLoadingMusic: Boolean = false,
    val musicError: String? = null,
    val subscribedChannels: List<SubscribedChannelEntity> = emptyList(),
    val subscriptionVideos: List<OnlineVideoItem> = emptyList(),
    val isLoadingSubscriptions: Boolean = false,
    val subscriptionsError: String? = null,
    val searchQuery: String = "",
    val searchSuggestions: List<String> = emptyList(),
    val searchResults: List<OnlineVideoItem> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val isExtractingStream: Boolean = false,
    val extractingVideoTitle: String? = null,
    val streamError: String? = null,
    val activeOnlineStream: OnlineStreamData? = null,
    val activeDownload: OnlineDownloadProgress? = null
) {
    fun isChannelSubscribed(channelUrl: String?): Boolean {
        if (channelUrl.isNullOrBlank()) return false
        return subscribedChannels.any { it.channelUrl == channelUrl }
    }
}
