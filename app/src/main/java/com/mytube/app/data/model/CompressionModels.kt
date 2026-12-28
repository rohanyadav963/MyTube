package com.mytube.app.data.model

import android.net.Uri
import androidx.compose.runtime.Immutable

enum class CompressionQuality(
    val displayName: String,
    val description: String,
    val isLossless: Boolean,
    val videoMaxDimension: Int,
    val videoBitrateBps: Int,
    val audioBitrateBps: Int,
    val fileSuffix: String
) {
    LOSSLESS_REMUX(
        displayName = "Lossless Remux",
        description = "Stream-copy container cleanup without re-encoding (0% quality loss; size savings vary).",
        isLossless = true,
        videoMaxDimension = 0,
        videoBitrateBps = 0,
        audioBitrateBps = 0,
        fileSuffix = "lossless"
    ),
    HIGH_QUALITY(
        displayName = "High Quality (Lossy)",
        description = "Video: up to 1080p H.264 (~4 Mbps) • Audio: AAC-LC 192 kbps.",
        isLossless = false,
        videoMaxDimension = 1080,
        videoBitrateBps = 4_000_000,
        audioBitrateBps = 192_000,
        fileSuffix = "hq"
    ),
    BALANCED(
        displayName = "Balanced (Recommended)",
        description = "Video: up to 720p H.264 (~2 Mbps) • Audio: AAC-LC 128 kbps.",
        isLossless = false,
        videoMaxDimension = 720,
        videoBitrateBps = 2_000_000,
        audioBitrateBps = 128_000,
        fileSuffix = "balanced"
    ),
    COMPACT(
        displayName = "Compact Size (Lossy)",
        description = "Video: up to 480p H.264 (~950 kbps) • Audio: AAC-LC 96 kbps.",
        isLossless = false,
        videoMaxDimension = 480,
        videoBitrateBps = 950_000,
        audioBitrateBps = 96_000,
        fileSuffix = "compact"
    )
}

@Immutable
data class CompressionTarget(
    val mediaPath: String,
    val title: String,
    val fileName: String,
    val mediaType: MediaType,
    val fileSizeBytes: Long,
    val formattedSize: String,
    val durationMs: Long,
    val formattedDuration: String,
    val mimeType: String
)

@Immutable
data class CompressionResult(
    val originalPath: String,
    val outputPath: String?,
    val outputUri: Uri?,
    val outputFileName: String,
    val outputFolderLabel: String,
    val mediaType: MediaType,
    val quality: CompressionQuality,
    val originalSizeBytes: Long,
    val compressedSizeBytes: Long,
    val wasStreamCopied: Boolean,
    val note: String? = null
)

@Immutable
data class CompressionUiState(
    val target: CompressionTarget? = null,
    val selectedQuality: CompressionQuality = CompressionQuality.BALANCED,
    val customOutputTreeUri: Uri? = null,
    val customOutputFolderLabel: String? = null,
    val isRunning: Boolean = false,
    val progressFraction: Float = 0f,
    val statusText: String = "",
    val result: CompressionResult? = null,
    val errorMessage: String? = null
) {
    val isVisible: Boolean get() = target != null
}
