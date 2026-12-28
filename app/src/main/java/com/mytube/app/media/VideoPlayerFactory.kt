package com.mytube.app.media

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.mytube.app.data.model.OnlineStreamData
import com.mytube.app.data.model.OnlineStreamSource
import com.mytube.app.data.model.VideoItem
import com.mytube.app.data.preferences.PlaybackProgressStore
import com.mytube.app.online.OkHttpDownloader
import com.mytube.app.util.FormatUtils

/**
 * Factory helper for shared HTTP DataSource, fast-start LoadControl, and stream preparation
 * (supporting both local offline files and online MergingMediaSource + progressive fallback).
 */
object VideoPlayerFactory {

    /**
     * Shared HTTP DataSource factory matching [OkHttpDownloader]'s Chrome User-Agent,
     * headers, cross-protocol redirects, and 15s timeouts to prevent HTTP 403 errors.
     */
    @OptIn(UnstableApi::class)
    fun createOnlineHttpDataSourceFactory(): DefaultHttpDataSource.Factory {
        return DefaultHttpDataSource.Factory()
            .setUserAgent(OkHttpDownloader.USER_AGENT)
            .setDefaultRequestProperties(OkHttpDownloader.DEFAULT_HTTP_HEADERS)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(OkHttpDownloader.CONNECT_TIMEOUT_MS)
            .setReadTimeoutMs(OkHttpDownloader.READ_TIMEOUT_MS)
    }

    /**
     * Tuned LoadControl for ultra-fast start (1s) and smooth mobile playback.
     */
    @OptIn(UnstableApi::class)
    fun createOnlineLoadControl(): DefaultLoadControl {
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 50_000,
                /* bufferForPlaybackMs = */ 1_000,
                /* bufferForPlaybackAfterRebufferMs = */ 2_500
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
    }

    fun create(context: Context): ExoPlayer = SharedPlayerManager.getPlayer(context)

    @OptIn(UnstableApi::class)
    fun createOnlinePlayer(context: Context): ExoPlayer = SharedPlayerManager.getPlayer(context)

    fun prepareVideo(
        player: ExoPlayer,
        video: VideoItem,
        resumePositionMs: Long
    ) {
        val startPosition = if (
            video.durationMs > 0L &&
            resumePositionMs in 2_000L until (video.durationMs - PlaybackProgressStore.NEAR_END_THRESHOLD_MS)
        ) {
            resumePositionMs
        } else {
            0L
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(video.title)
            .setArtist(video.folderName)
            .setDisplayTitle(video.title)
            .apply {
                video.thumbnailFile?.takeIf { it.exists() }?.let { setArtworkUri(Uri.fromFile(it)) }
            }
            .build()

        val mediaItem = MediaItem.Builder()
            .setMediaId(video.id)
            .setUri(Uri.fromFile(video.file))
            .setMediaMetadata(metadata)
            .build()

        player.setMediaItem(mediaItem, startPosition)
        player.prepare()
        player.playWhenReady = true
        SharedPlayerManager.markLoadedSourceKey("offline:${video.id}")
    }

    /**
     * Streams an extracted online YouTube video directly in the shared Media3 ExoPlayer.
     * Uses [MergingMediaSource] for adaptive H.264 video-only + M4A audio-only streams,
     * and supports instant fallback to progressive muxed MP4 if adaptive playback errors.
     */
    @OptIn(UnstableApi::class)
    fun prepareOnlineStream(
        player: ExoPlayer,
        streamData: OnlineStreamData,
        selectedQuality: OnlineStreamSource? = streamData.adaptiveVideoStream,
        forceProgressiveFallback: Boolean = false,
        startPositionMs: Long = 0L
    ) {
        val httpFactory = createOnlineHttpDataSourceFactory()
        val progressiveFactory = ProgressiveMediaSource.Factory(httpFactory)

        val metadata = MediaMetadata.Builder()
            .setTitle(streamData.title)
            .setArtist(streamData.channelName)
            .setDisplayTitle(streamData.title)
            .apply {
                streamData.thumbnailUrl?.takeIf { it.isNotBlank() }?.let { setArtworkUri(Uri.parse(it)) }
            }
            .build()

        val audioStream = streamData.audioStream
        val videoSource = if (forceProgressiveFallback) null else selectedQuality
        val sourceKey: String

        when {
            forceProgressiveFallback && streamData.muxedStreamUrl != null -> {
                val item = MediaItem.Builder()
                    .setMediaId(streamData.videoUrl)
                    .setUri(streamData.muxedStreamUrl)
                    .setMediaMetadata(metadata)
                    .build()
                player.setMediaSource(progressiveFactory.createMediaSource(item), startPositionMs.coerceAtLeast(0L))
                sourceKey = "online:${streamData.videoUrl}:muxed"
            }

            videoSource != null && videoSource.isVideoOnly && audioStream != null -> {
                val videoItem = MediaItem.Builder()
                    .setMediaId(streamData.videoUrl)
                    .setUri(videoSource.url)
                    .setMediaMetadata(metadata)
                    .build()
                val audioItem = MediaItem.Builder()
                    .setMediaId("${streamData.videoUrl}:audio")
                    .setUri(audioStream.url)
                    .build()
                val merged = MergingMediaSource(
                    progressiveFactory.createMediaSource(videoItem),
                    progressiveFactory.createMediaSource(audioItem)
                )
                player.setMediaSource(merged, startPositionMs.coerceAtLeast(0L))
                sourceKey = "online:${streamData.videoUrl}:${videoSource.url}"
            }

            videoSource != null && !videoSource.isVideoOnly -> {
                val item = MediaItem.Builder()
                    .setMediaId(streamData.videoUrl)
                    .setUri(videoSource.url)
                    .setMediaMetadata(metadata)
                    .build()
                player.setMediaSource(progressiveFactory.createMediaSource(item), startPositionMs.coerceAtLeast(0L))
                sourceKey = "online:${streamData.videoUrl}:${videoSource.url}"
            }

            streamData.muxedStreamUrl != null -> {
                val item = MediaItem.Builder()
                    .setMediaId(streamData.videoUrl)
                    .setUri(streamData.muxedStreamUrl)
                    .setMediaMetadata(metadata)
                    .build()
                player.setMediaSource(progressiveFactory.createMediaSource(item), startPositionMs.coerceAtLeast(0L))
                sourceKey = "online:${streamData.videoUrl}:muxed"
            }

            audioStream != null -> {
                val item = MediaItem.Builder()
                    .setMediaId(streamData.videoUrl)
                    .setUri(audioStream.url)
                    .setMediaMetadata(metadata)
                    .build()
                player.setMediaSource(progressiveFactory.createMediaSource(item), startPositionMs.coerceAtLeast(0L))
                sourceKey = "online:${streamData.videoUrl}:audio"
            }

            else -> return
        }

        player.prepare()
        player.playWhenReady = true
        SharedPlayerManager.markLoadedSourceKey(sourceKey)
    }

    fun clampSpeed(speed: Float): Float = FormatUtils.sanitizePlaybackSpeed(speed, MIN_SPEED, MAX_SPEED)

    const val SEEK_INCREMENT_MS = 10_000L
    const val AUTO_HIDE_DELAY_MS = 5_000L
    const val MIN_SPEED = 0.5f
    const val MAX_SPEED = 4.0f
    const val DEFAULT_SPEED = 1.0f
    const val HOLD_BOOST_SPEED = 2.0f
    const val SPEED_STEP = 0.25f
    val SPEED_PRESETS = listOf(0.5f, 1.0f, 1.5f, 2.0f, 2.5f, 3.0f, 4.0f)
}
