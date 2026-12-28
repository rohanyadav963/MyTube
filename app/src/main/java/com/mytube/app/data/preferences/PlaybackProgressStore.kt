package com.mytube.app.data.preferences

import android.content.Context
import android.content.SharedPreferences

/**
 * Lightweight persistent store for video resume-playback timestamps.
 * Stored as SharedPreferences keyed by canonical file path so progress survives app restarts.
 */
class PlaybackProgressStore(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun getProgress(filePath: String): Long {
        return prefs.getLong(keyFor(filePath), 0L)
    }

    fun getAllProgress(): Map<String, Long> {
        val result = mutableMapOf<String, Long>()
        prefs.all.forEach { (key, value) ->
            if (key.startsWith(KEY_PREFIX) && value is Long && value > 0L) {
                result[key.removePrefix(KEY_PREFIX)] = value
            }
        }
        return result
    }

    fun saveProgress(filePath: String, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        // If user reached the final 3 seconds or >= 97% of the video, store 99.5% so bar shows watched
        // and auto-restarts near beginning when opened again; otherwise save exact resume position.
        val normalized = when {
            positionMs < MIN_RESUME_MS -> 0L
            positionMs >= durationMs - NEAR_END_THRESHOLD_MS -> durationMs
            else -> positionMs
        }
        prefs.edit().putLong(keyFor(filePath), normalized).apply()
    }

    fun clearProgress(filePath: String) {
        prefs.edit().remove(keyFor(filePath)).apply()
    }

    private fun keyFor(filePath: String): String = "$KEY_PREFIX$filePath"

    companion object {
        private const val PREFS_NAME = "mytube_playback_progress"
        private const val KEY_PREFIX = "progress_"
        private const val MIN_RESUME_MS = 2_000L
        const val NEAR_END_THRESHOLD_MS = 3_000L
    }
}
