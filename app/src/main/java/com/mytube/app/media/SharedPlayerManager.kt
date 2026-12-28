package com.mytube.app.media

import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

/**
 * Owns the single persistent [ExoPlayer] instance shared across:
 * - Full-screen offline & online video playback
 * - Draggable in-app floating video mini-player
 * - Background music & YT Music playback
 * - Foreground [AudioPlaybackService] (MediaSessionService) with lock-screen controls
 *
 * Keeping one shared instance eliminates decoder teardown/recreation lag and allows
 * zero-reload transitions between full-screen player, mini-player, PiP, and screen-off audio.
 */
object SharedPlayerManager {

    @Volatile
    private var exoPlayer: ExoPlayer? = null

    @Volatile
    private var loadedSourceKey: String? = null

    @OptIn(UnstableApi::class)
    fun getPlayer(context: Context): ExoPlayer {
        val existing = exoPlayer
        if (existing != null) return existing
        return synchronized(this) {
            exoPlayer ?: run {
                val appContext = context.applicationContext
                val audioAttributes = AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build()

                val dataSourceFactory = DefaultDataSource.Factory(
                    appContext,
                    VideoPlayerFactory.createOnlineHttpDataSourceFactory()
                )

                ExoPlayer.Builder(appContext)
                    .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                    .setLoadControl(VideoPlayerFactory.createOnlineLoadControl())
                    .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
                    .setHandleAudioBecomingNoisy(true)
                    .setWakeMode(C.WAKE_MODE_LOCAL)
                    .setSeekBackIncrementMs(VideoPlayerFactory.SEEK_INCREMENT_MS)
                    .setSeekForwardIncrementMs(VideoPlayerFactory.SEEK_INCREMENT_MS)
                    .build()
                    .also { exoPlayer = it }
            }
        }
    }

    /**
     * Ensures [AudioPlaybackService] is running so MediaSession lock-screen controls and
     * background screen-off playback remain active for both Videos and YT Music.
     */
    fun ensureServiceStarted(context: Context) {
        try {
            val intent = Intent(context.applicationContext, AudioPlaybackService::class.java)
            ContextCompat.startForegroundService(context.applicationContext, intent)
        } catch (_: Exception) {
            try {
                context.applicationContext.startService(
                    Intent(context.applicationContext, AudioPlaybackService::class.java)
                )
            } catch (_: Exception) {
                // Safe fallback on strict OEM background restrictions
            }
        }
    }

    fun getLoadedSourceKey(): String? = loadedSourceKey

    fun markLoadedSourceKey(key: String?) {
        loadedSourceKey = key
    }

    fun clearLoadedSourceKey() {
        loadedSourceKey = null
    }
}
