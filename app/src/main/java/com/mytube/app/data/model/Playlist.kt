package com.mytube.app.data.model

import androidx.compose.runtime.Immutable

enum class MediaType {
    VIDEO,
    AUDIO
}

@Immutable
data class PlaylistMediaRef(
    val mediaPath: String,
    val mediaType: MediaType,
    val fallbackTitle: String = ""
)

@Immutable
data class Playlist(
    val id: String,
    val name: String,
    val items: List<PlaylistMediaRef> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val videoCount: Int get() = items.count { it.mediaType == MediaType.VIDEO }
    val audioCount: Int get() = items.count { it.mediaType == MediaType.AUDIO }
}
