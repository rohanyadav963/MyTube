package com.mytube.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.mytube.app.online.OnlineMediaRepository

class MyTubeApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        createPlaybackNotificationChannel()
        initNewPipeExtractor()
    }

    private fun initNewPipeExtractor() {
        try {
            OnlineMediaRepository.ensureInitialized()
        } catch (_: Exception) {
            // Safe fallback: repository retries initialization lazily on first online request
        }
    }

    private fun createPlaybackNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                AUDIO_NOTIFICATION_CHANNEL_ID,
                getString(R.string.audio_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.audio_notification_channel_description)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val AUDIO_NOTIFICATION_CHANNEL_ID = "mytube_audio_playback"
    }
}
