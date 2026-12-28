package com.mytube.app.data.model

import androidx.compose.runtime.Immutable
import java.io.File

@Immutable
data class AudioItem(
    val id: String,
    val title: String,
    val fileName: String,
    val filePath: String,
    val coverArtPath: String?,
    val durationMs: Long,
    val formattedDuration: String,
    val fileSizeBytes: Long,
    val formattedSize: String,
    val lastModifiedMs: Long,
    val artist: String = "Local Audio",
    val album: String = "",
    val folderName: String = "Audio",
    val parentFolderPath: String = "",
    val albumArtUri: String? = null,
    val mediaStoreId: Long? = null,
    val mimeType: String = "audio/mpeg",
    val isHidden: Boolean = false
) {
    val file: File get() = File(filePath)
    val coverArtFile: File? get() = coverArtPath?.let(::File)
}
