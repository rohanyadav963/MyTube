package com.mytube.app.media

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.mytube.app.MainActivity
import com.mytube.app.MyTubeApplication
import com.mytube.app.R

/**
 * Foreground MediaSessionService attached to [SharedPlayerManager]'s persistent ExoPlayer.
 * Enables seamless background audio playback and lock-screen controls for BOTH:
 * - Online & Offline Videos
 * - Offline Music & Online YT Music
 */
class AudioPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(MyTubeApplication.AUDIO_NOTIFICATION_CHANNEL_ID)
            .setChannelName(R.string.audio_notification_channel_name)
            .build()
        setMediaNotificationProvider(notificationProvider)

        val sharedPlayer = SharedPlayerManager.getPlayer(this)

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_MUSIC_PLAYER, true)
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, sharedPlayer)
            .setId(SESSION_ID)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = mediaSession?.player
        if (currentPlayer == null ||
            !currentPlayer.playWhenReady ||
            currentPlayer.mediaItemCount == 0 ||
            currentPlayer.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        // Only release the MediaSession wrapper; SharedPlayerManager owns the persistent ExoPlayer
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        const val SESSION_ID = "mytube_music_session"
        const val EXTRA_OPEN_MUSIC_PLAYER = "extra_open_music_player"
        private const val REQUEST_CODE_OPEN_APP = 1001
    }
}
