package com.mytube.app.ui.state

import androidx.compose.runtime.Immutable
import com.mytube.app.data.model.AudioItem
import com.mytube.app.data.model.CompressionUiState
import com.mytube.app.data.model.MediaType
import com.mytube.app.data.model.Playlist
import com.mytube.app.data.model.PlaylistMediaRef
import com.mytube.app.data.model.VideoItem

enum class MainTab {
    SYSTEM_VIDEOS,
    SYSTEM_AUDIO,
    HIDDEN_MEDIA,
    MY_PLAYLISTS
}

enum class HiddenFilter {
    ALL,
    VIDEOS,
    AUDIO
}

sealed interface PendingDeleteItem {
    val title: String
    val mediaPath: String
    val artworkPath: String?
    val isVideo: Boolean

    data class Video(val item: VideoItem) : PendingDeleteItem {
        override val title: String get() = item.title
        override val mediaPath: String get() = item.filePath
        override val artworkPath: String? get() = item.thumbnailPath
        override val isVideo: Boolean get() = true
    }

    data class Audio(val item: AudioItem) : PendingDeleteItem {
        override val title: String get() = item.title
        override val mediaPath: String get() = item.filePath
        override val artworkPath: String? get() = item.coverArtPath
        override val isVideo: Boolean get() = false
    }
}

sealed interface PlaylistDialogState {
    data object Create : PlaylistDialogState
    data class Rename(val playlist: Playlist) : PlaylistDialogState
    data class DeleteConfirm(val playlist: Playlist) : PlaylistDialogState
}

@Immutable
data class AudioPlaybackState(
    val currentTrack: AudioItem? = null,
    val queue: List<AudioItem> = emptyList(),
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0 // Player.REPEAT_MODE_OFF = 0, ONE = 1, ALL = 2
) {
    val hasActiveTrack: Boolean get() = currentTrack != null
    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

@Immutable
data class MyTubeUiState(
    val hasStoragePermission: Boolean = false,
    val selectedTab: MainTab = MainTab.SYSTEM_VIDEOS,
    val isSearchExpanded: Boolean = false,
    val searchQuery: String = "",
    val selectedVideoFolder: String? = null,
    val selectedAudioFolder: String? = null,
    val hiddenFilter: HiddenFilter = HiddenFilter.ALL,
    val isRefreshing: Boolean = false,
    val allVideos: List<VideoItem> = emptyList(),
    val allAudios: List<AudioItem> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val selectedPlaylistId: String? = null,
    val videosFolderPath: String = "/storage/emulated/0/Download/YouTube_Videos",
    val audioFolderPath: String = "/storage/emulated/0/Download/YouTube_Audio",
    val compressedFolderPath: String = "/storage/emulated/0/Download/MyTube_Compressed",
    val activeVideo: VideoItem? = null,
    val videoUpNextQueue: List<VideoItem> = emptyList(),
    val isNowPlayingExpanded: Boolean = false,
    val isInPipMode: Boolean = false,
    val pendingDeleteItem: PendingDeleteItem? = null,
    val pendingAddToPlaylistRef: PlaylistMediaRef? = null,
    val playlistDialogState: PlaylistDialogState? = null,
    val compressionState: CompressionUiState = CompressionUiState(),
    val audioPlayback: AudioPlaybackState = AudioPlaybackState(),
    val userMessage: String? = null
) {
    val visibleVideos: List<VideoItem>
        get() = allVideos.filterNot { it.isHidden }

    val visibleAudios: List<AudioItem>
        get() = allAudios.filterNot { it.isHidden }

    val hiddenVideos: List<VideoItem>
        get() = allVideos.filter { it.isHidden }

    val hiddenAudios: List<AudioItem>
        get() = allAudios.filter { it.isHidden }

    val hiddenCount: Int
        get() = hiddenVideos.size + hiddenAudios.size

    val videoFolders: List<String>
        get() = visibleVideos.map { it.folderName }.distinct().sorted()

    val audioFolders: List<String>
        get() = visibleAudios.map { it.folderName }.distinct().sorted()

    val filteredVideos: List<VideoItem>
        get() {
            val query = searchQuery.trim()
            return visibleVideos.filter { video ->
                val matchesFolder = selectedVideoFolder == null ||
                    video.folderName.equals(selectedVideoFolder, ignoreCase = true)
                val matchesQuery = query.isEmpty() ||
                    video.title.contains(query, ignoreCase = true) ||
                    video.fileName.contains(query, ignoreCase = true) ||
                    video.folderName.contains(query, ignoreCase = true)
                matchesFolder && matchesQuery
            }
        }

    val filteredAudios: List<AudioItem>
        get() {
            val query = searchQuery.trim()
            return visibleAudios.filter { audio ->
                val matchesFolder = selectedAudioFolder == null ||
                    audio.folderName.equals(selectedAudioFolder, ignoreCase = true)
                val matchesQuery = query.isEmpty() ||
                    audio.title.contains(query, ignoreCase = true) ||
                    audio.artist.contains(query, ignoreCase = true) ||
                    audio.album.contains(query, ignoreCase = true) ||
                    audio.folderName.contains(query, ignoreCase = true) ||
                    audio.fileName.contains(query, ignoreCase = true)
                matchesFolder && matchesQuery
            }
        }

    val filteredHiddenVideos: List<VideoItem>
        get() {
            val query = searchQuery.trim()
            if (hiddenFilter == HiddenFilter.AUDIO) return emptyList()
            return hiddenVideos.filter { video ->
                query.isEmpty() ||
                    video.title.contains(query, ignoreCase = true) ||
                    video.folderName.contains(query, ignoreCase = true) ||
                    video.fileName.contains(query, ignoreCase = true)
            }
        }

    val filteredHiddenAudios: List<AudioItem>
        get() {
            val query = searchQuery.trim()
            if (hiddenFilter == HiddenFilter.VIDEOS) return emptyList()
            return hiddenAudios.filter { audio ->
                query.isEmpty() ||
                    audio.title.contains(query, ignoreCase = true) ||
                    audio.artist.contains(query, ignoreCase = true) ||
                    audio.folderName.contains(query, ignoreCase = true) ||
                    audio.fileName.contains(query, ignoreCase = true)
            }
        }

    val selectedPlaylist: Playlist?
        get() = selectedPlaylistId?.let { id -> playlists.firstOrNull { it.id == id } }

    fun findVideoByPath(path: String): VideoItem? = allVideos.firstOrNull { it.filePath == path }
    fun findAudioByPath(path: String): AudioItem? = allAudios.firstOrNull { it.filePath == path }

    fun playlistsContaining(mediaPath: String): Set<String> =
        playlists.filter { pl -> pl.items.any { it.mediaPath == mediaPath } }.map { it.id }.toSet()

    fun resolvePlaylistCount(playlist: Playlist): Int = playlist.items.size

    fun countAvailableInPlaylist(playlist: Playlist): Int {
        return playlist.items.count { ref ->
            when (ref.mediaType) {
                MediaType.VIDEO -> findVideoByPath(ref.mediaPath) != null
                MediaType.AUDIO -> findAudioByPath(ref.mediaPath) != null
            }
        }
    }
}
