package com.mytube.app.data.model

import androidx.compose.runtime.Immutable
import java.io.File

@Immutable
data class VideoItem(
    val id: String,
    val title: String,
    val fileName: String,
    val filePath: String,
    val thumbnailPath: String?,
    val durationMs: Long,
    val formattedDuration: String,
    val fileSizeBytes: Long,
    val formattedSize: String,
    val lastModifiedMs: Long,
    val watchProgressMs: Long = 0L,
    val folderName: String = "Videos",
    val parentFolderPath: String = "",
    val mediaStoreId: Long? = null,
    val mimeType: String = "video/mp4",
    val isHidden: Boolean = false
) {
    val file: File get() = File(filePath)
    val thumbnailFile: File? get() = thumbnailPath?.let(::File)
    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (watchProgressMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}
