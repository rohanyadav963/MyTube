package com.mytube.app.media

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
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
 * Factory helper for creating properly configured ExoPlayer instances supporting both
 * local offline files and smooth ad-free online streaming (MergingMediaSource + fallback + buffering).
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
     * Tuned LoadControl for fast startup and stutter-free playback on 5G / mobile networks.
     */
    @OptIn(UnstableApi::class)
    fun createOnlineLoadControl(): DefaultLoadControl {
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 50_000,
                /* bufferForPlaybackMs = */ 1_500,
                /* bufferForPlaybackAfterRebufferMs = */ 3_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
    }

    fun create(context: Context): ExoPlayer {
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()

        return ExoPlayer.Builder(context.applicationContext)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(SEEK_INCREMENT_MS)
            .setSeekForwardIncrementMs(SEEK_INCREMENT_MS)
            .build()
    }

    @OptIn(UnstableApi::class)
    fun createOnlinePlayer(context: Context): ExoPlayer {
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()

        return ExoPlayer.Builder(context.applicationContext)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setLoadControl(createOnlineLoadControl())
            .setSeekBackIncrementMs(SEEK_INCREMENT_MS)
            .setSeekForwardIncrementMs(SEEK_INCREMENT_MS)
            .build()
    }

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

        val mediaItem = MediaItem.Builder()
            .setMediaId(video.id)
            .setUri(Uri.fromFile(video.file))
            .build()

        player.setMediaItem(mediaItem, startPosition)
        player.prepare()
        player.playWhenReady = true
    }

    /**
     * Streams an extracted online YouTube video directly in Media3 ExoPlayer.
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

        val audioStream = streamData.audioStream
        val videoSource = if (forceProgressiveFallback) null else selectedQuality

        when {
            forceProgressiveFallback && streamData.muxedStreamUrl != null -> {
                val progressive = progressiveFactory.createMediaSource(
                    MediaItem.fromUri(streamData.muxedStreamUrl)
                )
                player.setMediaSource(progressive, startPositionMs.coerceAtLeast(0L))
            }

            videoSource != null && videoSource.isVideoOnly && audioStream != null -> {
                val videoMediaSource = progressiveFactory.createMediaSource(
                    MediaItem.fromUri(videoSource.url)
                )
                val audioMediaSource = progressiveFactory.createMediaSource(
                    MediaItem.fromUri(audioStream.url)
                )
                val merged = MergingMediaSource(videoMediaSource, audioMediaSource)
                player.setMediaSource(merged, startPositionMs.coerceAtLeast(0L))
            }

            videoSource != null && !videoSource.isVideoOnly -> {
                val progressive = progressiveFactory.createMediaSource(
                    MediaItem.fromUri(videoSource.url)
                )
                player.setMediaSource(progressive, startPositionMs.coerceAtLeast(0L))
            }

            streamData.muxedStreamUrl != null -> {
                val progressive = progressiveFactory.createMediaSource(
                    MediaItem.fromUri(streamData.muxedStreamUrl)
                )
                player.setMediaSource(progressive, startPositionMs.coerceAtLeast(0L))
            }

            audioStream != null -> {
                val audioOnly = progressiveFactory.createMediaSource(
                    MediaItem.fromUri(audioStream.url)
                )
                player.setMediaSource(audioOnly, startPositionMs.coerceAtLeast(0L))
            }
        }

        player.prepare()
        player.playWhenReady = true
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
