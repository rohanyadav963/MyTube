package com.mytube.app.media

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.mytube.app.data.model.VideoItem
import com.mytube.app.data.preferences.PlaybackProgressStore
import com.mytube.app.util.FormatUtils

/**
 * Factory helper for creating a properly configured video ExoPlayer instance
 * with audio focus handling, becoming-noisy pause, resume support, and safe speed bounds.
 */
object VideoPlayerFactory {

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
