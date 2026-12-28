package com.mytube.app.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mytube.app.data.model.AudioItem
import com.mytube.app.data.model.CompressionQuality
import com.mytube.app.data.model.CompressionResult
import com.mytube.app.data.model.CompressionTarget
import com.mytube.app.data.model.CompressionUiState
import com.mytube.app.data.model.MediaType
import com.mytube.app.data.model.Playlist
import com.mytube.app.data.model.PlaylistMediaRef
import com.mytube.app.data.model.VideoItem
import com.mytube.app.data.preferences.HiddenMediaStore
import com.mytube.app.data.preferences.PlaybackProgressStore
import com.mytube.app.data.preferences.PlaylistStore
import com.mytube.app.data.repository.LocalMediaRepository
import com.mytube.app.media.AudioPlayerController
import com.mytube.app.media.MediaCompressor
import com.mytube.app.ui.state.HiddenFilter
import com.mytube.app.ui.state.MainTab
import com.mytube.app.ui.state.MyTubeUiState
import com.mytube.app.ui.state.PendingDeleteItem
import com.mytube.app.ui.state.PlaylistDialogState
import com.mytube.app.util.FormatUtils
import com.mytube.app.util.PermissionUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val progressStore = PlaybackProgressStore(application)
    private val hiddenMediaStore = HiddenMediaStore(application)
    private val playlistStore = PlaylistStore(application)
    private val repository = LocalMediaRepository(application, progressStore, hiddenMediaStore)
    private val compressor = MediaCompressor(application)
    val audioController = AudioPlayerController(application)

    private var compressionJob: Job? = null

    private val _uiState = MutableStateFlow(
        MyTubeUiState(
            hasStoragePermission = PermissionUtils.hasStoragePermission(application),
            playlists = playlistStore.loadPlaylists(),
            videosFolderPath = repository.videosFolderPath,
            audioFolderPath = repository.audioFolderPath,
            compressedFolderPath = repository.compressedFolderPath
        )
    )
    val uiState: StateFlow<MyTubeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            audioController.playbackState.collect { playbackState ->
                _uiState.update { state ->
                    state.copy(audioPlayback = playbackState)
                }
            }
        }

        if (_uiState.value.hasStoragePermission) {
            refreshMedia()
        }
    }

    fun onResumeCheckPermissionAndRefresh() {
        val granted = PermissionUtils.hasStoragePermission(getApplication())
        val wasGranted = _uiState.value.hasStoragePermission
        _uiState.update { it.copy(hasStoragePermission = granted) }

        if (granted && (!wasGranted || (_uiState.value.allVideos.isEmpty() && _uiState.value.allAudios.isEmpty()))) {
            refreshMedia()
        } else if (granted && _uiState.value.activeVideo == null && !_uiState.value.compressionState.isRunning) {
            refreshMedia()
        }
    }

    fun refreshMedia() {
        if (!PermissionUtils.hasStoragePermission(getApplication())) {
            _uiState.update { it.copy(hasStoragePermission = false, isRefreshing = false) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(hasStoragePermission = true, isRefreshing = true) }
            try {
                val library = repository.scanMediaLibrary()
                audioController.syncAvailableLibrary(library.allAudios)
                _uiState.update { state ->
                    val availableVideoFolders = library.allVideos.filterNot { it.isHidden }
                        .map { it.folderName }.toSet()
                    val availableAudioFolders = library.allAudios.filterNot { it.isHidden }
                        .map { it.folderName }.toSet()
                    state.copy(
                        allVideos = library.allVideos,
                        allAudios = library.allAudios,
                        playlists = playlistStore.loadPlaylists(),
                        selectedVideoFolder = state.selectedVideoFolder?.takeIf { it in availableVideoFolders },
                        selectedAudioFolder = state.selectedAudioFolder?.takeIf { it in availableAudioFolders },
                        videosFolderPath = library.videosFolderPath,
                        audioFolderPath = library.audioFolderPath,
                        compressedFolderPath = library.compressedFolderPath,
                        isRefreshing = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        userMessage = "Failed to scan local media: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { state ->
            state.copy(
                selectedTab = tab,
                selectedPlaylistId = if (tab == MainTab.MY_PLAYLISTS) state.selectedPlaylistId else null
            )
        }
    }

    fun setSearchExpanded(expanded: Boolean) {
        _uiState.update {
            it.copy(
                isSearchExpanded = expanded,
                searchQuery = if (!expanded) "" else it.searchQuery
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectVideoFolder(folder: String?) {
        _uiState.update { it.copy(selectedVideoFolder = folder) }
    }

    fun selectAudioFolder(folder: String?) {
        _uiState.update { it.copy(selectedAudioFolder = folder) }
    }

    fun selectHiddenFilter(filter: HiddenFilter) {
        _uiState.update { it.copy(hiddenFilter = filter) }
    }

    // ---------- Video Playback ----------

    fun openVideo(video: VideoItem, customQueue: List<VideoItem>? = null) {
        audioController.pause()
        val latestProgress = repository.getVideoProgress(video.filePath)
        val queue = (customQueue ?: _uiState.value.filteredVideos.ifEmpty { _uiState.value.visibleVideos })
            .filterNot { it.id == video.id }
        _uiState.update {
            it.copy(
                activeVideo = video.copy(watchProgressMs = latestProgress),
                videoUpNextQueue = queue,
                isNowPlayingExpanded = false
            )
        }
    }

    fun closeVideoPlayer() {
        _uiState.update {
            it.copy(
                activeVideo = null,
                videoUpNextQueue = emptyList(),
                isInPipMode = false
            )
        }
    }

    fun setPipMode(inPip: Boolean) {
        _uiState.update { it.copy(isInPipMode = inPip) }
    }

    fun saveVideoProgress(filePath: String, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        repository.saveVideoProgress(filePath, positionMs, durationMs)
        _uiState.update { state ->
            state.copy(
                allVideos = state.allVideos.map { video ->
                    if (video.filePath == filePath) {
                        video.copy(watchProgressMs = positionMs.coerceIn(0L, durationMs))
                    } else {
                        video
                    }
                },
                activeVideo = state.activeVideo?.let { active ->
                    if (active.filePath == filePath) {
                        active.copy(watchProgressMs = positionMs.coerceIn(0L, durationMs))
                    } else {
                        active
                    }
                }
            )
        }
    }

    // ---------- Audio Playback ----------

    fun playAudio(audio: AudioItem, customQueue: List<AudioItem>? = null) {
        val currentList = customQueue ?: _uiState.value.filteredAudios.ifEmpty { _uiState.value.visibleAudios }
        audioController.playTrack(audio, currentList)
    }

    fun playQueueItem(audio: AudioItem) {
        audioController.playQueueItem(audio)
    }

    fun setNowPlayingExpanded(expanded: Boolean) {
        _uiState.update { it.copy(isNowPlayingExpanded = expanded) }
    }

    // ---------- Feature 5: Hide / Unhide (Never modifies original files) ----------

    fun hideVideo(video: VideoItem) {
        repository.hideMedia(video.filePath)
        _uiState.update { state ->
            state.copy(
                allVideos = state.allVideos.map {
                    if (it.filePath == video.filePath) it.copy(isHidden = true) else it
                },
                userMessage = "Hidden \"${video.title}\". Original file kept safe."
            )
        }
    }

    fun unhideVideo(video: VideoItem) {
        repository.unhideMedia(video.filePath)
        _uiState.update { state ->
            state.copy(
                allVideos = state.allVideos.map {
                    if (it.filePath == video.filePath) it.copy(isHidden = false) else it
                },
                userMessage = "Restored \"${video.title}\" to System Videos"
            )
        }
    }

    fun hideAudio(audio: AudioItem) {
        repository.hideMedia(audio.filePath)
        _uiState.update { state ->
            state.copy(
                allAudios = state.allAudios.map {
                    if (it.filePath == audio.filePath) it.copy(isHidden = true) else it
                },
                userMessage = "Hidden \"${audio.title}\". Original file kept safe."
            )
        }
    }

    fun unhideAudio(audio: AudioItem) {
        repository.unhideMedia(audio.filePath)
        _uiState.update { state ->
            state.copy(
                allAudios = state.allAudios.map {
                    if (it.filePath == audio.filePath) it.copy(isHidden = false) else it
                },
                userMessage = "Restored \"${audio.title}\" to System Audio"
            )
        }
    }

    // ---------- Feature 3: Playlist Management (Reference-based, zero duplication) ----------

    fun openCreatePlaylistDialog() {
        _uiState.update { it.copy(playlistDialogState = PlaylistDialogState.Create) }
    }

    fun openRenamePlaylistDialog(playlist: Playlist) {
        _uiState.update { it.copy(playlistDialogState = PlaylistDialogState.Rename(playlist)) }
    }

    fun openDeletePlaylistDialog(playlist: Playlist) {
        _uiState.update { it.copy(playlistDialogState = PlaylistDialogState.DeleteConfirm(playlist)) }
    }

    fun dismissPlaylistDialog() {
        _uiState.update { it.copy(playlistDialogState = null) }
    }

    fun createPlaylist(name: String): Playlist {
        val created = playlistStore.createPlaylist(name)
        _uiState.update {
            it.copy(
                playlists = playlistStore.loadPlaylists(),
                playlistDialogState = null,
                userMessage = "Created playlist \"${created.name}\""
            )
        }
        return created
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        val updated = playlistStore.renamePlaylist(playlistId, newName)
        _uiState.update {
            it.copy(
                playlists = updated,
                playlistDialogState = null,
                userMessage = "Renamed playlist to \"$newName\""
            )
        }
    }

    fun deletePlaylist(playlistId: String) {
        val name = _uiState.value.playlists.firstOrNull { it.id == playlistId }?.name ?: "playlist"
        val updated = playlistStore.deletePlaylist(playlistId)
        _uiState.update { state ->
            state.copy(
                playlists = updated,
                selectedPlaylistId = if (state.selectedPlaylistId == playlistId) null else state.selectedPlaylistId,
                playlistDialogState = null,
                userMessage = "Deleted \"$name\" (media files kept safe)"
            )
        }
    }

    fun selectPlaylist(playlistId: String?) {
        _uiState.update { it.copy(selectedPlaylistId = playlistId) }
    }

    fun requestAddVideoToPlaylist(video: VideoItem) {
        _uiState.update {
            it.copy(
                pendingAddToPlaylistRef = PlaylistMediaRef(
                    mediaPath = video.filePath,
                    mediaType = MediaType.VIDEO,
                    fallbackTitle = video.title
                )
            )
        }
    }

    fun requestAddAudioToPlaylist(audio: AudioItem) {
        _uiState.update {
            it.copy(
                pendingAddToPlaylistRef = PlaylistMediaRef(
                    mediaPath = audio.filePath,
                    mediaType = MediaType.AUDIO,
                    fallbackTitle = audio.title
                )
            )
        }
    }

    fun dismissAddToPlaylistSheet() {
        _uiState.update { it.copy(pendingAddToPlaylistRef = null) }
    }

    fun savePlaylistMembership(selectedPlaylistIds: Set<String>) {
        val ref = _uiState.value.pendingAddToPlaylistRef ?: return
        val updated = playlistStore.updateMembership(ref, selectedPlaylistIds)
        _uiState.update {
            it.copy(
                playlists = updated,
                pendingAddToPlaylistRef = null,
                userMessage = if (selectedPlaylistIds.isEmpty()) {
                    "Updated playlists"
                } else {
                    "Saved \"${ref.fallbackTitle}\" to ${selectedPlaylistIds.size} playlist${if (selectedPlaylistIds.size == 1) "" else "s"}"
                }
            )
        }
    }

    fun removeItemFromPlaylist(playlistId: String, mediaPath: String) {
        val updated = playlistStore.removeItemFromPlaylist(playlistId, mediaPath)
        _uiState.update {
            it.copy(
                playlists = updated,
                userMessage = "Removed from playlist (original file preserved)"
            )
        }
    }

    fun playPlaylist(playlist: Playlist, startRef: PlaylistMediaRef?) {
        val state = _uiState.value
        val availableVideos = playlist.items
            .filter { it.mediaType == MediaType.VIDEO }
            .mapNotNull { ref -> state.findVideoByPath(ref.mediaPath) }
        val availableAudios = playlist.items
            .filter { it.mediaType == MediaType.AUDIO }
            .mapNotNull { ref -> state.findAudioByPath(ref.mediaPath) }

        if (availableVideos.isEmpty() && availableAudios.isEmpty()) {
            _uiState.update { it.copy(userMessage = "No available media files in this playlist.") }
            return
        }

        val effectiveStart = startRef ?: playlist.items.firstOrNull { ref ->
            when (ref.mediaType) {
                MediaType.VIDEO -> state.findVideoByPath(ref.mediaPath) != null
                MediaType.AUDIO -> state.findAudioByPath(ref.mediaPath) != null
            }
        } ?: return

        if (effectiveStart.mediaType == MediaType.VIDEO) {
            val video = state.findVideoByPath(effectiveStart.mediaPath) ?: return
            openVideo(video, customQueue = availableVideos)
        } else {
            val audio = state.findAudioByPath(effectiveStart.mediaPath) ?: return
            playAudio(audio, customQueue = availableAudios)
            setNowPlayingExpanded(true)
        }
    }

    // ---------- Feature 4: Video & Audio Compression ----------

    fun requestCompressVideo(video: VideoItem) {
        _uiState.update {
            it.copy(
                compressionState = CompressionUiState(
                    target = CompressionTarget(
                        mediaPath = video.filePath,
                        title = video.title,
                        fileName = video.fileName,
                        mediaType = MediaType.VIDEO,
                        fileSizeBytes = video.fileSizeBytes,
                        formattedSize = video.formattedSize,
                        durationMs = video.durationMs,
                        formattedDuration = video.formattedDuration,
                        mimeType = video.mimeType
                    ),
                    selectedQuality = CompressionQuality.BALANCED
                )
            )
        }
    }

    fun requestCompressAudio(audio: AudioItem) {
        _uiState.update {
            it.copy(
                compressionState = CompressionUiState(
                    target = CompressionTarget(
                        mediaPath = audio.filePath,
                        title = audio.title,
                        fileName = audio.fileName,
                        mediaType = MediaType.AUDIO,
                        fileSizeBytes = audio.fileSizeBytes,
                        formattedSize = audio.formattedSize,
                        durationMs = audio.durationMs,
                        formattedDuration = audio.formattedDuration,
                        mimeType = audio.mimeType
                    ),
                    selectedQuality = CompressionQuality.BALANCED
                )
            )
        }
    }

    fun selectCompressionQuality(quality: CompressionQuality) {
        _uiState.update { state ->
            state.copy(
                compressionState = state.compressionState.copy(
                    selectedQuality = quality,
                    errorMessage = null
                )
            )
        }
    }

    fun setCompressionOutputFolder(treeUri: Uri, label: String) {
        _uiState.update { state ->
            state.copy(
                compressionState = state.compressionState.copy(
                    customOutputTreeUri = treeUri,
                    customOutputFolderLabel = label
                )
            )
        }
    }

    fun clearCompressionOutputFolder() {
        _uiState.update { state ->
            state.copy(
                compressionState = state.compressionState.copy(
                    customOutputTreeUri = null,
                    customOutputFolderLabel = null
                )
            )
        }
    }

    fun startCompression() {
        val current = _uiState.value.compressionState
        val target = current.target ?: return
        if (current.isRunning) return

        compressionJob?.cancel()
        compressionJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    compressionState = state.compressionState.copy(
                        isRunning = true,
                        progressFraction = 0.02f,
                        statusText = "Starting...",
                        result = null,
                        errorMessage = null
                    )
                )
            }
            try {
                val result = compressor.compress(
                    target = target,
                    quality = current.selectedQuality,
                    customOutputTreeUri = current.customOutputTreeUri,
                    customOutputFolderLabel = current.customOutputFolderLabel,
                    onProgress = { fraction, label ->
                        _uiState.update { state ->
                            state.copy(
                                compressionState = state.compressionState.copy(
                                    progressFraction = fraction,
                                    statusText = label
                                )
                            )
                        }
                    }
                )
                _uiState.update { state ->
                    state.copy(
                        compressionState = state.compressionState.copy(
                            isRunning = false,
                            progressFraction = 1f,
                            statusText = "Complete",
                            result = result,
                            errorMessage = null
                        )
                    )
                }
                refreshMedia()
            } catch (_: CancellationException) {
                _uiState.update { state ->
                    state.copy(
                        compressionState = state.compressionState.copy(
                            isRunning = false,
                            progressFraction = 0f,
                            statusText = "",
                            errorMessage = "Compression cancelled."
                        )
                    )
                }
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        compressionState = state.compressionState.copy(
                            isRunning = false,
                            progressFraction = 0f,
                            statusText = "",
                            errorMessage = e.localizedMessage ?: "Compression failed for this file."
                        )
                    )
                }
            }
        }
    }

    fun cancelCompression() {
        compressionJob?.cancel()
        compressionJob = null
    }

    fun dismissCompressionSheet() {
        if (_uiState.value.compressionState.isRunning) return
        _uiState.update { it.copy(compressionState = CompressionUiState()) }
    }

    fun previewCompressedResult(result: CompressionResult) {
        val outputPath = result.outputPath
        dismissCompressionSheet()

        if (outputPath != null) {
            val file = File(outputPath)
            if (file.exists()) {
                if (result.mediaType == MediaType.VIDEO) {
                    val existing = _uiState.value.findVideoByPath(outputPath)
                    val videoToPlay = existing ?: VideoItem(
                        id = outputPath,
                        title = FormatUtils.cleanTitle(file.nameWithoutExtension),
                        fileName = file.name,
                        filePath = outputPath,
                        thumbnailPath = null,
                        durationMs = 0L,
                        formattedDuration = "0:00",
                        fileSizeBytes = file.length(),
                        formattedSize = FormatUtils.formatFileSizeMb(file.length()),
                        lastModifiedMs = file.lastModified(),
                        folderName = file.parentFile?.name ?: "Compressed"
                    )
                    openVideo(videoToPlay)
                } else {
                    val existing = _uiState.value.findAudioByPath(outputPath)
                    val audioToPlay = existing ?: AudioItem(
                        id = outputPath,
                        title = FormatUtils.cleanTitle(file.nameWithoutExtension),
                        fileName = file.name,
                        filePath = outputPath,
                        coverArtPath = null,
                        durationMs = 0L,
                        formattedDuration = "0:00",
                        fileSizeBytes = file.length(),
                        formattedSize = FormatUtils.formatFileSizeMb(file.length()),
                        lastModifiedMs = file.lastModified(),
                        folderName = file.parentFile?.name ?: "Compressed"
                    )
                    playAudio(audioToPlay, listOf(audioToPlay))
                    setNowPlayingExpanded(true)
                }
                return
            }
        }
        _uiState.update {
            it.copy(userMessage = "Compressed file saved to ${result.outputFolderLabel}/${result.outputFileName}")
        }
    }

    // ---------- Permanent Deletion (Explicit User Confirmation Only) ----------

    fun requestDeleteVideo(video: VideoItem) {
        _uiState.update { it.copy(pendingDeleteItem = PendingDeleteItem.Video(video)) }
    }

    fun requestDeleteAudio(audio: AudioItem) {
        _uiState.update { it.copy(pendingDeleteItem = PendingDeleteItem.Audio(audio)) }
    }

    fun dismissDeleteDialog() {
        _uiState.update { it.copy(pendingDeleteItem = null) }
    }

    fun confirmDeletePendingItem() {
        val target = _uiState.value.pendingDeleteItem ?: return
        _uiState.update { it.copy(pendingDeleteItem = null) }

        viewModelScope.launch {
            val result = repository.deleteMediaAndArtwork(target.mediaPath, target.artworkPath)
            if (result.isSuccess) {
                if (target.isVideo) {
                    _uiState.update { state ->
                        val updatedVideos = state.allVideos.filterNot { it.filePath == target.mediaPath }
                        val updatedActive = if (state.activeVideo?.filePath == target.mediaPath) null else state.activeVideo
                        state.copy(
                            allVideos = updatedVideos,
                            activeVideo = updatedActive,
                            userMessage = if (result.deletedArtwork) {
                                "Deleted \"${target.title}\" and thumbnail"
                            } else {
                                "Deleted \"${target.title}\""
                            }
                        )
                    }
                } else {
                    audioController.onTrackDeleted(target.mediaPath)
                    _uiState.update { state ->
                        val updatedAudios = state.allAudios.filterNot { it.filePath == target.mediaPath }
                        state.copy(
                            allAudios = updatedAudios,
                            isNowPlayingExpanded = if (updatedAudios.isEmpty()) false else state.isNowPlayingExpanded,
                            userMessage = if (result.deletedArtwork) {
                                "Deleted \"${target.title}\" and cover art"
                            } else {
                                "Deleted \"${target.title}\""
                            }
                        )
                    }
                }
            } else {
                _uiState.update {
                    it.copy(
                        userMessage = "Could not delete \"${target.title}\". Check storage permissions."
                    )
                }
            }
        }
    }

    fun consumeUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        compressionJob?.cancel()
        audioController.release()
    }
}
