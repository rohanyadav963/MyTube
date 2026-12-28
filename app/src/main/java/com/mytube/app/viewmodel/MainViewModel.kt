package com.mytube.app.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mytube.app.data.local.MyTubeDatabase
import com.mytube.app.data.local.SubscribedChannelEntity
import com.mytube.app.data.model.AudioItem
import com.mytube.app.data.model.CompressionQuality
import com.mytube.app.data.model.CompressionResult
import com.mytube.app.data.model.CompressionTarget
import com.mytube.app.data.model.CompressionUiState
import com.mytube.app.data.model.DownloadFormat
import com.mytube.app.data.model.MediaType
import com.mytube.app.data.model.OnlineDownloadProgress
import com.mytube.app.data.model.OnlineStreamData
import com.mytube.app.data.model.OnlineSubTab
import com.mytube.app.data.model.OnlineVideoItem
import com.mytube.app.data.model.Playlist
import com.mytube.app.data.model.PlaylistMediaRef
import com.mytube.app.data.model.VideoItem
import com.mytube.app.data.preferences.HiddenMediaStore
import com.mytube.app.data.preferences.PlaybackProgressStore
import com.mytube.app.data.preferences.PlaylistStore
import com.mytube.app.data.repository.LocalMediaRepository
import com.mytube.app.media.AudioPlayerController
import com.mytube.app.media.MediaCompressor
import com.mytube.app.media.SharedPlayerManager
import com.mytube.app.online.HybridWebViewExtractor
import com.mytube.app.online.OnlineDownloadManager
import com.mytube.app.online.OnlineMediaRepository
import com.mytube.app.online.StreamCacheManager
import com.mytube.app.ui.state.HiddenFilter
import com.mytube.app.ui.state.MainTab
import com.mytube.app.ui.state.MyTubeUiState
import com.mytube.app.ui.state.PendingDeleteItem
import com.mytube.app.ui.state.PlaylistDialogState
import com.mytube.app.util.FormatUtils
import com.mytube.app.util.PermissionUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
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
    private val database = MyTubeDatabase.getInstance(application)
    private val subscriptionDao = database.subscribedChannelDao()
    private val onlineRepository = OnlineMediaRepository(HybridWebViewExtractor(application))
    private val onlineDownloadManager = OnlineDownloadManager(application)
    private val compressor = MediaCompressor(application)
    val audioController = AudioPlayerController(application)

    private var compressionJob: Job? = null
    private var suggestionJob: Job? = null
    private var onlineSearchJob: Job? = null
    private var onlineMusicJob: Job? = null
    private var extractStreamJob: Job? = null
    private var onlineDownloadJob: Job? = null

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

        viewModelScope.launch {
            subscriptionDao.observeAll().collect { channels ->
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(subscribedChannels = channels)
                    )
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
        if (tab == MainTab.ONLINE) {
            val online = _uiState.value.onlineState
            when (online.selectedSubTab) {
                OnlineSubTab.TRENDING -> if (online.trendingVideos.isEmpty() && !online.isLoadingTrending) {
                    loadOnlineTrending()
                }
                OnlineSubTab.MUSIC -> if (online.musicTracks.isEmpty() && !online.isLoadingMusic) {
                    loadOnlineMusic(online.musicQuery)
                }
                OnlineSubTab.SUBSCRIPTIONS -> if (online.subscriptionVideos.isEmpty() && !online.isLoadingSubscriptions) {
                    loadSubscriptionFeed()
                }
                OnlineSubTab.SEARCH -> Unit
            }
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
        _uiState.update { state ->
            state.copy(
                activeVideo = video.copy(watchProgressMs = latestProgress),
                videoUpNextQueue = queue,
                isVideoMinimized = false,
                isNowPlayingExpanded = false,
                isInPipMode = false,
                onlineState = state.onlineState.copy(activeOnlineStream = null)
            )
        }
    }

    fun minimizeVideoPlayer() {
        _uiState.update { state ->
            if (state.activeVideo != null || state.onlineState.activeOnlineStream != null) {
                state.copy(isVideoMinimized = true, isInPipMode = false)
            } else {
                state
            }
        }
    }

    fun expandVideoPlayer() {
        _uiState.update {
            it.copy(
                isVideoMinimized = false,
                isNowPlayingExpanded = false
            )
        }
    }

    fun closeVideoPlayer() {
        closeAndStopVideoPlayer()
    }

    fun closeAndStopVideoPlayer() {
        runCatching {
            val player = SharedPlayerManager.getPlayer(getApplication())
            player.pause()
            player.stop()
            player.clearMediaItems()
        }
        SharedPlayerManager.clearLoadedSourceKey()
        _uiState.update { state ->
            state.copy(
                activeVideo = null,
                videoUpNextQueue = emptyList(),
                isVideoMinimized = false,
                isInPipMode = false,
                onlineState = state.onlineState.copy(activeOnlineStream = null)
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
        _uiState.update { state ->
            state.copy(
                activeVideo = null,
                videoUpNextQueue = emptyList(),
                isVideoMinimized = false,
                isInPipMode = false,
                onlineState = state.onlineState.copy(activeOnlineStream = null)
            )
        }
        SharedPlayerManager.clearLoadedSourceKey()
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

    // ---------- Online / Watch Section (NewPipeExtractor) ----------

    fun selectOnlineSubTab(subTab: OnlineSubTab) {
        _uiState.update { state ->
            state.copy(onlineState = state.onlineState.copy(selectedSubTab = subTab))
        }
        val online = _uiState.value.onlineState
        when (subTab) {
            OnlineSubTab.TRENDING -> if (online.trendingVideos.isEmpty() && !online.isLoadingTrending) {
                loadOnlineTrending()
            }
            OnlineSubTab.MUSIC -> if (online.musicTracks.isEmpty() && !online.isLoadingMusic) {
                loadOnlineMusic(online.musicQuery)
            }
            OnlineSubTab.SUBSCRIPTIONS -> if (online.subscribedChannels.isNotEmpty() && online.subscriptionVideos.isEmpty() && !online.isLoadingSubscriptions) {
                loadSubscriptionFeed()
            }
            OnlineSubTab.SEARCH -> Unit
        }
    }

    fun loadOnlineTrending() {
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(onlineState = state.onlineState.copy(isLoadingTrending = true, trendingError = null))
            }
            try {
                val items = onlineRepository.fetchTrending()
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(
                            trendingVideos = items,
                            isLoadingTrending = false,
                            trendingError = null
                        )
                    )
                }
                StreamCacheManager.prefetchTopItems(viewModelScope, items, maxCount = 5) { url ->
                    onlineRepository.extractStreamData(url)
                }
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(
                            isLoadingTrending = false,
                            trendingError = e.localizedMessage ?: "Failed to load Trending videos. Check internet connection."
                        )
                    )
                }
            }
        }
    }

    fun updateOnlineMusicQuery(query: String) {
        _uiState.update { state ->
            state.copy(onlineState = state.onlineState.copy(musicQuery = query))
        }
    }

    fun loadOnlineMusic(query: String) {
        val trimmed = query.trim()
        onlineMusicJob?.cancel()
        onlineMusicJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    onlineState = state.onlineState.copy(
                        musicQuery = trimmed,
                        isLoadingMusic = true,
                        musicError = null
                    )
                )
            }
            try {
                val tracks = onlineRepository.searchYouTubeMusic(trimmed)
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(
                            musicTracks = tracks,
                            isLoadingMusic = false,
                            musicError = if (tracks.isEmpty()) "No songs found." else null
                        )
                    )
                }
                StreamCacheManager.prefetchTopItems(viewModelScope, tracks, maxCount = 5) { url ->
                    onlineRepository.extractStreamData(url)
                }
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(
                            isLoadingMusic = false,
                            musicError = e.localizedMessage ?: "Failed to load Online Music."
                        )
                    )
                }
            }
        }
    }

    fun playOnlineMusicTrack(track: OnlineVideoItem) {
        extractStreamJob?.cancel()
        extractStreamJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    onlineState = state.onlineState.copy(
                        isExtractingStream = true,
                        extractingVideoTitle = track.title,
                        streamError = null
                    )
                )
            }
            try {
                val streamData = onlineRepository.extractStreamData(track.url, fallbackMeta = track)
                val audioUrl = streamData.effectiveBackgroundAudioUrl
                    ?: throw IllegalStateException("No playable audio stream found for this song.")

                SharedPlayerManager.clearLoadedSourceKey()
                _uiState.update { state ->
                    state.copy(
                        activeVideo = null,
                        videoUpNextQueue = emptyList(),
                        isVideoMinimized = false,
                        isInPipMode = false,
                        isNowPlayingExpanded = true,
                        onlineState = state.onlineState.copy(
                            isExtractingStream = false,
                            extractingVideoTitle = null,
                            activeOnlineStream = null
                        )
                    )
                }
                audioController.playOnlineAudio(
                    streamId = streamData.videoUrl,
                    title = streamData.title,
                    channelName = streamData.channelName,
                    artworkUrl = streamData.thumbnailUrl ?: track.thumbnailUrl,
                    audioStreamUrl = audioUrl,
                    durationMs = streamData.durationMs.takeIf { it > 0L } ?: (track.durationSec * 1000L),
                    startPositionMs = 0L
                )
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(
                            isExtractingStream = false,
                            extractingVideoTitle = null,
                            streamError = e.localizedMessage ?: "Failed to play song."
                        ),
                        userMessage = e.localizedMessage ?: "Failed to play online song."
                    )
                }
            }
        }
    }

    fun loadSubscriptionFeed() {
        viewModelScope.launch {
            val channels = subscriptionDao.getAll()
            if (channels.isEmpty()) {
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(
                            subscriptionVideos = emptyList(),
                            isLoadingSubscriptions = false,
                            subscriptionsError = null
                        )
                    )
                }
                return@launch
            }
            _uiState.update { state ->
                state.copy(onlineState = state.onlineState.copy(isLoadingSubscriptions = true, subscriptionsError = null))
            }
            try {
                val aggregated = coroutineScope {
                    channels.map { channel ->
                        async {
                            try {
                                onlineRepository.fetchChannelLatestVideos(channel.channelUrl, limit = 6)
                            } catch (_: Exception) {
                                emptyList()
                            }
                        }
                    }.awaitAll().flatten().distinctBy { it.url }
                }
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(
                            subscriptionVideos = aggregated,
                            isLoadingSubscriptions = false,
                            subscriptionsError = if (aggregated.isEmpty()) "Could not load uploads from subscribed channels." else null
                        )
                    )
                }
                StreamCacheManager.prefetchTopItems(viewModelScope, aggregated, maxCount = 5) { url ->
                    onlineRepository.extractStreamData(url)
                }
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(
                            isLoadingSubscriptions = false,
                            subscriptionsError = e.localizedMessage ?: "Failed to load subscription feed."
                        )
                    )
                }
            }
        }
    }

    fun toggleChannelSubscription(streamData: OnlineStreamData) {
        val channelUrl = streamData.channelUrl ?: return
        viewModelScope.launch {
            val exists = subscriptionDao.isSubscribed(channelUrl)
            if (exists) {
                subscriptionDao.deleteByUrl(channelUrl)
                _uiState.update { it.copy(userMessage = "Unsubscribed from ${streamData.channelName}") }
            } else {
                subscriptionDao.upsert(
                    SubscribedChannelEntity(
                        channelUrl = channelUrl,
                        name = streamData.channelName,
                        avatarUrl = streamData.channelAvatarUrl
                    )
                )
                _uiState.update { it.copy(userMessage = "Subscribed to ${streamData.channelName}") }
            }
        }
    }

    fun unsubscribeChannel(channelUrl: String) {
        viewModelScope.launch {
            subscriptionDao.deleteByUrl(channelUrl)
            _uiState.update { it.copy(userMessage = "Unsubscribed") }
            loadSubscriptionFeed()
        }
    }

    fun updateOnlineSearchQuery(query: String) {
        _uiState.update { state ->
            state.copy(
                onlineState = state.onlineState.copy(searchQuery = query).let { online ->
                    if (query.isBlank()) {
                        online.copy(searchSuggestions = emptyList(), searchResults = emptyList(), searchError = null)
                    } else {
                        online.copy(searchResults = emptyList(), searchError = null)
                    }
                }
            )
        }
        suggestionJob?.cancel()
        if (query.trim().length < 2) return
        suggestionJob = viewModelScope.launch {
            delay(250L)
            val suggestions = onlineRepository.getSearchSuggestions(query)
            _uiState.update { state ->
                if (state.onlineState.searchQuery == query) {
                    state.copy(onlineState = state.onlineState.copy(searchSuggestions = suggestions))
                } else {
                    state
                }
            }
        }
    }

    fun submitOnlineSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        suggestionJob?.cancel()
        onlineSearchJob?.cancel()
        onlineSearchJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    onlineState = state.onlineState.copy(
                        searchQuery = trimmed,
                        searchSuggestions = emptyList(),
                        isSearching = true,
                        searchError = null
                    )
                )
            }
            try {
                val results = onlineRepository.searchYouTube(trimmed)
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(
                            searchResults = results,
                            isSearching = false,
                            searchError = if (results.isEmpty()) "No videos found for \"$trimmed\"." else null
                        )
                    )
                }
                StreamCacheManager.prefetchTopItems(viewModelScope, results, maxCount = 5) { url ->
                    onlineRepository.extractStreamData(url)
                }
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(
                            isSearching = false,
                            searchError = e.localizedMessage ?: "Search failed. Check internet connection."
                        )
                    )
                }
            }
        }
    }

    fun openOnlineVideo(video: OnlineVideoItem) {
        audioController.pause()
        extractStreamJob?.cancel()
        extractStreamJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    activeVideo = null,
                    isVideoMinimized = false,
                    isInPipMode = false,
                    isNowPlayingExpanded = false,
                    onlineState = state.onlineState.copy(
                        isExtractingStream = true,
                        extractingVideoTitle = video.title,
                        streamError = null
                    )
                )
            }
            try {
                val streamData = onlineRepository.extractStreamData(video.url, fallbackMeta = video)
                _uiState.update { state ->
                    state.copy(
                        isVideoMinimized = false,
                        onlineState = state.onlineState.copy(
                            isExtractingStream = false,
                            extractingVideoTitle = null,
                            activeOnlineStream = streamData
                        )
                    )
                }
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(
                            isExtractingStream = false,
                            extractingVideoTitle = null,
                            streamError = e.localizedMessage ?: "Failed to extract video stream."
                        ),
                        userMessage = e.localizedMessage ?: "Failed to load online video."
                    )
                }
            }
        }
    }

    fun requestHybridFallbackForStream(streamData: OnlineStreamData) {
        extractStreamJob?.cancel()
        extractStreamJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    userMessage = "Switching to Hybrid Shield stream..."
                )
            }
            val fallbackMeta = OnlineVideoItem(
                url = streamData.videoUrl,
                title = streamData.title,
                channelName = streamData.channelName,
                channelUrl = streamData.channelUrl,
                channelAvatarUrl = streamData.channelAvatarUrl,
                thumbnailUrl = streamData.thumbnailUrl,
                durationSec = streamData.durationMs / 1000L,
                formattedDuration = streamData.formattedDuration,
                viewCount = 0L,
                formattedViews = streamData.viewCountText,
                uploadDateText = streamData.uploadDateText
            )
            val fallbackData = onlineRepository.extractWithHybridShield(
                videoUrl = streamData.videoUrl,
                fallbackMeta = fallbackMeta
            )
            if (fallbackData != null) {
                SharedPlayerManager.clearLoadedSourceKey()
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(
                            activeOnlineStream = fallbackData
                        )
                    )
                }
            } else {
                _uiState.update { state ->
                    state.copy(
                        userMessage = "Hybrid Shield could not recover a direct stream for this video."
                    )
                }
            }
        }
    }

    fun dismissOnlineStreamExtraction() {
        extractStreamJob?.cancel()
        extractStreamJob = null
        _uiState.update { state ->
            state.copy(
                onlineState = state.onlineState.copy(
                    isExtractingStream = false,
                    extractingVideoTitle = null
                )
            )
        }
    }

    fun closeOnlinePlayer() {
        closeAndStopVideoPlayer()
    }

    fun switchOnlineToBackgroundPlay(streamData: OnlineStreamData, positionMs: Long) {
        val audioUrl = streamData.effectiveBackgroundAudioUrl
        if (audioUrl.isNullOrBlank()) {
            _uiState.update { it.copy(userMessage = "No audio stream available for background play.") }
            return
        }
        SharedPlayerManager.clearLoadedSourceKey()
        _uiState.update { state ->
            state.copy(
                activeVideo = null,
                isVideoMinimized = false,
                isInPipMode = false,
                onlineState = state.onlineState.copy(activeOnlineStream = null),
                userMessage = "Playing audio in background"
            )
        }
        audioController.playOnlineAudio(
            streamId = streamData.videoUrl,
            title = streamData.title,
            channelName = streamData.channelName,
            artworkUrl = streamData.thumbnailUrl,
            audioStreamUrl = audioUrl,
            durationMs = streamData.durationMs,
            startPositionMs = positionMs
        )
    }

    fun downloadOnlineVideoItem(video: OnlineVideoItem, format: DownloadFormat) {
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    onlineState = state.onlineState.copy(
                        activeDownload = OnlineDownloadProgress(
                            videoUrl = video.url,
                            title = video.title,
                            format = format,
                            progressFraction = 0.02f,
                            isRunning = true
                        )
                    )
                )
            }
            try {
                val streamData = onlineRepository.extractStreamData(video.url, fallbackMeta = video)
                downloadOnlineStream(streamData, format)
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(
                            activeDownload = OnlineDownloadProgress(
                                videoUrl = video.url,
                                title = video.title,
                                format = format,
                                isRunning = false,
                                errorMessage = e.localizedMessage ?: "Failed to prepare download"
                            )
                        )
                    )
                }
            }
        }
    }

    fun downloadOnlineStream(streamData: OnlineStreamData, format: DownloadFormat) {
        onlineDownloadJob?.cancel()
        onlineDownloadJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    onlineState = state.onlineState.copy(
                        activeDownload = OnlineDownloadProgress(
                            videoUrl = streamData.videoUrl,
                            title = streamData.title,
                            format = format,
                            progressFraction = 0.02f,
                            isRunning = true
                        )
                    )
                )
            }
            try {
                val file = onlineDownloadManager.download(streamData, format) { fraction ->
                    _uiState.update { state ->
                        state.copy(
                            onlineState = state.onlineState.copy(
                                activeDownload = state.onlineState.activeDownload?.copy(
                                    progressFraction = fraction
                                )
                            )
                        )
                    }
                }
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(activeDownload = null),
                        userMessage = "Saved offline: ${file.name}"
                    )
                }
                refreshMedia()
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        onlineState = state.onlineState.copy(
                            activeDownload = null
                        ),
                        userMessage = "Download failed: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            }
        }
    }

    fun refreshCurrentTab() {
        if (_uiState.value.selectedTab == MainTab.ONLINE) {
            when (_uiState.value.onlineState.selectedSubTab) {
                OnlineSubTab.TRENDING -> loadOnlineTrending()
                OnlineSubTab.MUSIC -> loadOnlineMusic(_uiState.value.onlineState.musicQuery)
                OnlineSubTab.SUBSCRIPTIONS -> loadSubscriptionFeed()
                OnlineSubTab.SEARCH -> {
                    val q = _uiState.value.onlineState.searchQuery
                    if (q.isNotBlank()) submitOnlineSearch(q)
                }
            }
        } else {
            refreshMedia()
        }
    }

    fun consumeUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        compressionJob?.cancel()
        suggestionJob?.cancel()
        onlineSearchJob?.cancel()
        onlineMusicJob?.cancel()
        extractStreamJob?.cancel()
        onlineDownloadJob?.cancel()
        audioController.release()
    }
}
