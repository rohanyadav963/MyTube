package com.mytube.app.util

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object FormatUtils {

    /**
     * Converts raw filename (without extension) into a clean display title
     * by replacing underscores with spaces and collapsing repeated whitespace.
     */
    fun cleanTitle(fileNameWithoutExtension: String): String {
        return fileNameWithoutExtension
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifEmpty { fileNameWithoutExtension }
    }

    /**
     * Formats duration in milliseconds as MM:SS or HH:MM:SS.
     */
    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return "0:00"
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    /**
     * Formats file size in MB (e.g., "24.6 MB") or GB when >= 1024 MB.
     */
    fun formatFileSizeMb(bytes: Long): String {
        if (bytes <= 0L) return "0.0 MB"
        val mb = bytes / (1024.0 * 1024.0)
        return when {
            mb >= 1024.0 -> String.format(Locale.US, "%.2f GB", mb / 1024.0)
            mb < 0.1 -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.1f MB", mb)
        }
    }

    /**
     * Clamps and snaps playback speed cleanly within [0.5x, 4.0x] in 0.05x increments
     * while preventing NaN/Infinity/invalid values.
     */
    fun sanitizePlaybackSpeed(speed: Float, min: Float = 0.5f, max: Float = 4.0f): Float {
        if (speed.isNaN() || speed.isInfinite()) return 1.0f
        val clamped = speed.coerceIn(min, max)
        return (clamped * 20f).roundToInt() / 20f
    }

    /**
     * Formats playback speed label cleanly (e.g., "1x", "1.25x", "1.5x", "2.5x", "4x").
     */
    fun formatPlaybackSpeed(speed: Float): String {
        val safe = sanitizePlaybackSpeed(speed)
        val roundedInt = safe.roundToInt()
        return if (abs(safe - roundedInt) < 0.001f) {
            "${roundedInt}x"
        } else {
            val formatted = String.format(Locale.US, "%.2f", safe)
                .trimEnd('0')
                .trimEnd('.')
            "${formatted}x"
        }
    }

    /**
     * Formats human-readable compression savings percentage.
     */
    fun formatCompressionSavings(originalBytes: Long, compressedBytes: Long): String {
        if (originalBytes <= 0L) return "0%"
        val diff = originalBytes - compressedBytes
        val pct = (diff.toDouble() / originalBytes.toDouble()) * 100.0
        return if (pct >= 0.0) {
            String.format(Locale.US, "%.1f%% smaller", pct)
        } else {
            String.format(Locale.US, "%.1f%% larger", abs(pct))
        }
    }
}
