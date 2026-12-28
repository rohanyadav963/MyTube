package com.mytube.app.media

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.mytube.app.data.model.AudioItem
import com.mytube.app.ui.state.AudioPlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Manages a Media3 MediaController bound to [AudioPlaybackService] and exposes
 * reactive playback state for the sticky mini-player and Now Playing screen.
 */
class AudioPlayerController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null

    private val queueLookup = mutableMapOf<String, AudioItem>()
    private var currentQueue: List<AudioItem> = emptyList()

    private val _playbackState = MutableStateFlow(AudioPlaybackState())
    val playbackState: StateFlow<AudioPlaybackState> = _playbackState.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncStateFromPlayer()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncStateFromPlayer()
            if (isPlaying) startProgressPolling() else stopProgressPolling()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncStateFromPlayer()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _playbackState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _playbackState.update { it.copy(repeatMode = repeatMode) }
        }
    }

    init {
        connectToService()
    }

    private fun connectToService() {
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, AudioPlaybackService::class.java)
        )
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val connected = future.get()
                    controller = connected
                    connected.addListener(playerListener)
                    syncStateFromPlayer()
                    if (connected.isPlaying) {
                        startProgressPolling()
                    }
                } catch (_: Exception) {
                    // Connection failed or was cancelled; reconnect on next playback request.
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    private suspend fun awaitController(): MediaController? {
        controller?.let { return it }
        val existingFuture = controllerFuture
        if (existingFuture != null && !existingFuture.isCancelled) {
            return try {
                val connected = existingFuture.await()
                if (controller == null) {
                    controller = connected
                    connected.addListener(playerListener)
                }
                connected
            } catch (_: Exception) {
                null
            }
        }
        connectToService()
        return try {
            val connected = controllerFuture?.await()
            if (connected != null && controller == null) {
                controller = connected
                connected.addListener(playerListener)
            }
            connected
        } catch (_: Exception) {
            null
        }
    }

    fun playTrack(track: AudioItem, queue: List<AudioItem>) {
        val effectiveQueue = if (queue.any { it.id == track.id }) queue else listOf(track) + queue
        currentQueue = effectiveQueue
        queueLookup.clear()
        effectiveQueue.forEach { queueLookup[it.id] = it }

        val startIndex = effectiveQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        val mediaItems = effectiveQueue.map(::toMediaItem)

        scope.launch {
            SharedPlayerManager.ensureServiceStarted(appContext)
            SharedPlayerManager.clearLoadedSourceKey()
            val player = awaitController() ?: return@launch
            player.setMediaItems(mediaItems, startIndex, 0L)
            player.prepare()
            player.play()
            syncStateFromPlayer()
        }
    }

    /**
     * Streams an online video's audio track through [AudioPlaybackService] for background play
     * with lock-screen controls, notification metadata, and the persistent mini-player.
     */
    fun playOnlineAudio(
        streamId: String,
        title: String,
        channelName: String,
        artworkUrl: String?,
        audioStreamUrl: String,
        durationMs: Long,
        startPositionMs: Long = 0L
    ) {
        val onlineItem = AudioItem(
            id = streamId,
            title = title,
            fileName = title,
            filePath = audioStreamUrl,
            coverArtPath = null,
            durationMs = durationMs,
            formattedDuration = com.mytube.app.util.FormatUtils.formatDuration(durationMs),
            fileSizeBytes = 0L,
            formattedSize = "Online",
            lastModifiedMs = System.currentTimeMillis(),
            artist = channelName,
            albumArtUri = artworkUrl,
            folderName = "Online"
        )
        currentQueue = listOf(onlineItem)
        queueLookup.clear()
        queueLookup[onlineItem.id] = onlineItem

        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(channelName)
            .setDisplayTitle(title)
        artworkUrl?.takeIf { it.isNotBlank() }?.let { metadataBuilder.setArtworkUri(Uri.parse(it)) }

        val mediaItem = MediaItem.Builder()
            .setMediaId(streamId)
            .setUri(Uri.parse(audioStreamUrl))
            .setMediaMetadata(metadataBuilder.build())
            .build()

        scope.launch {
            SharedPlayerManager.ensureServiceStarted(appContext)
            SharedPlayerManager.clearLoadedSourceKey()
            val player = awaitController() ?: return@launch
            player.setMediaItem(mediaItem, startPositionMs.coerceAtLeast(0L))
            player.prepare()
            player.play()
            syncStateFromPlayer()
        }
    }

    fun playQueueItem(track: AudioItem) {
        scope.launch {
            val player = awaitController() ?: return@launch
            val index = (0 until player.mediaItemCount).firstOrNull {
                player.getMediaItemAt(it).mediaId == track.id
            }
            if (index != null) {
                player.seekToDefaultPosition(index)
                player.prepare()
                player.play()
                syncStateFromPlayer()
            } else {
                playTrack(track, currentQueue)
            }
        }
    }

    fun togglePlayPause() {
        val player = controller ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.play()
        }
    }

    fun pause() {
        controller?.pause()
    }

    fun seekTo(positionMs: Long) {
        val player = controller ?: return
        val safePosition = positionMs.coerceAtLeast(0L)
        player.seekTo(safePosition)
        _playbackState.update { it.copy(positionMs = safePosition) }
    }

    fun skipNext() {
        val player = controller ?: return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        } else if (player.mediaItemCount > 0) {
            player.seekToDefaultPosition(0)
        }
    }

    fun skipPrevious() {
        val player = controller ?: return
        if (player.currentPosition > 3_000L) {
            player.seekTo(0L)
        } else if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
        } else if (player.mediaItemCount > 0) {
            player.seekToDefaultPosition(player.mediaItemCount - 1)
        }
    }

    fun toggleShuffle() {
        val player = controller ?: return
        player.shuffleModeEnabled = !player.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val player = controller ?: return
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun stopAndClear() {
        stopProgressPolling()
        controller?.stop()
        controller?.clearMediaItems()
        SharedPlayerManager.clearLoadedSourceKey()
        currentQueue = emptyList()
        queueLookup.clear()
        _playbackState.value = AudioPlaybackState()
    }

    fun onTrackDeleted(deletedPath: String) {
        queueLookup.remove(deletedPath)
        currentQueue = currentQueue.filterNot { it.filePath == deletedPath }

        val player = controller
        if (player != null) {
            val idx = (0 until player.mediaItemCount).firstOrNull {
                player.getMediaItemAt(it).mediaId == deletedPath
            }
            if (idx != null) {
                val wasCurrent = player.currentMediaItemIndex == idx
                player.removeMediaItem(idx)
                if (player.mediaItemCount == 0) {
                    stopAndClear()
                    return
                } else if (wasCurrent && !player.isPlaying) {
                    player.prepare()
                }
            }
        }
        syncStateFromPlayer()
    }

    fun syncAvailableLibrary(audios: List<AudioItem>) {
        audios.forEach { audio ->
            if (queueLookup.containsKey(audio.id)) {
                queueLookup[audio.id] = audio
            }
        }
        if (currentQueue.isNotEmpty()) {
            val updatedById = audios.associateBy { it.id }
            currentQueue = currentQueue.mapNotNull { updatedById[it.id] }
            syncStateFromPlayer()
        }
    }

    private fun syncStateFromPlayer() {
        val player = controller ?: return
        val activeId = player.currentMediaItem?.mediaId
        val activeTrack = activeId?.let { queueLookup[it] } ?: activeId?.let { id ->
            val metadata = player.currentMediaItem?.mediaMetadata
            if (metadata != null) {
                AudioItem(
                    id = id,
                    title = metadata.title?.toString() ?: "Track",
                    fileName = id.substringAfterLast('/'),
                    filePath = id,
                    coverArtPath = metadata.artworkUri?.path,
                    durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L,
                    formattedDuration = "",
                    fileSizeBytes = 0L,
                    formattedSize = "",
                    lastModifiedMs = 0L,
                    artist = metadata.artist?.toString() ?: "Local Audio"
                )
            } else {
                null
            }
        }

        val resolvedDuration = when {
            player.duration != C.TIME_UNSET && player.duration > 0L -> player.duration
            activeTrack != null && activeTrack.durationMs > 0L -> activeTrack.durationMs
            else -> 0L
        }

        _playbackState.update {
            it.copy(
                currentTrack = activeTrack,
                queue = currentQueue,
                isPlaying = player.isPlaying,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = resolvedDuration,
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode
            )
        }
    }

    private fun startProgressPolling() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                val player = controller ?: break
                if (!player.isPlaying) break
                val duration = player.duration
                _playbackState.update { state ->
                    state.copy(
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = if (duration != C.TIME_UNSET && duration > 0L) {
                            duration
                        } else {
                            state.durationMs
                        }
                    )
                }
                delay(300L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun toMediaItem(track: AudioItem): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setDisplayTitle(track.title)

        val artworkUri = track.coverArtFile?.takeIf { it.exists() }?.let(Uri::fromFile)
            ?: track.albumArtUri?.let(Uri::parse)
        artworkUri?.let { metadataBuilder.setArtworkUri(it) }

        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(Uri.fromFile(track.file))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    fun release() {
        stopProgressPolling()
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
        scope.cancel()
    }
}
