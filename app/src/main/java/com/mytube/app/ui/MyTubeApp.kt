package com.mytube.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mytube.app.ui.components.AddToPlaylistSheet
import com.mytube.app.ui.components.AppTopBar
import com.mytube.app.ui.components.CompressionSheet
import com.mytube.app.ui.components.DeleteConfirmationDialog
import com.mytube.app.ui.components.DeletePlaylistDialog
import com.mytube.app.ui.components.FloatingVideoMiniPlayer
import com.mytube.app.ui.components.MiniMusicPlayer
import com.mytube.app.ui.components.MyTubeBottomNavBar
import com.mytube.app.ui.components.PermissionScreen
import com.mytube.app.ui.components.PlaylistNameDialog
import com.mytube.app.ui.screens.HiddenMediaScreen
import com.mytube.app.ui.screens.MusicScreen
import com.mytube.app.ui.screens.NowPlayingSheet
import com.mytube.app.ui.screens.OnlineScreen
import com.mytube.app.ui.screens.OnlineVideoPlayerScreen
import com.mytube.app.ui.screens.PlaylistsScreen
import com.mytube.app.ui.screens.VideoPlayerScreen
import com.mytube.app.ui.screens.VideosScreen
import com.mytube.app.ui.state.MainTab
import com.mytube.app.ui.state.PlaylistDialogState
import com.mytube.app.ui.theme.YouTubeBackground
import com.mytube.app.ui.theme.YouTubeMusicGradientMid
import com.mytube.app.ui.theme.YouTubeMusicGradientTop
import com.mytube.app.ui.theme.YouTubeRed
import com.mytube.app.ui.theme.YouTubeSurfaceElevated
import com.mytube.app.ui.theme.YouTubeTextPrimary
import com.mytube.app.ui.theme.YouTubeTextSecondary
import com.mytube.app.viewmodel.MainViewModel

@Composable
fun MyTubeApp(
    viewModel: MainViewModel,
    onRequestRuntimePermissions: () -> Unit,
    onOpenAllFilesSettings: () -> Unit,
    onPickCompressionOutputFolder: () -> Unit,
    onEnterPipMode: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onResumeCheckPermissionAndRefresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.userMessage) {
        val message = uiState.userMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeUserMessage()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val musicBackground = Brush.verticalGradient(
            colors = listOf(
                YouTubeMusicGradientTop,
                YouTubeMusicGradientMid,
                YouTubeBackground,
                YouTubeBackground
            )
        )
        val rootModifier = if (uiState.selectedTab == MainTab.SYSTEM_AUDIO) {
            Modifier.fillMaxSize().background(musicBackground)
        } else {
            Modifier.fillMaxSize().background(YouTubeBackground)
        }

        Scaffold(
            modifier = rootModifier,
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = YouTubeSurfaceElevated,
                        contentColor = YouTubeTextPrimary
                    )
                }
            },
            topBar = {
                AppTopBar(
                    selectedTab = uiState.selectedTab,
                    isSearchExpanded = uiState.isSearchExpanded,
                    searchQuery = uiState.searchQuery,
                    isRefreshing = if (uiState.selectedTab == MainTab.ONLINE) {
                        uiState.onlineState.isLoadingTrending ||
                            uiState.onlineState.isLoadingMusic ||
                            uiState.onlineState.isLoadingSubscriptions
                    } else {
                        uiState.isRefreshing
                    },
                    onSearchExpandedChange = viewModel::setSearchExpanded,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onRefreshClick = viewModel::refreshCurrentTab
                )
            },
            bottomBar = {
                Column {
                    AnimatedVisibility(
                        visible = uiState.audioPlayback.hasActiveTrack &&
                            uiState.activeVideo == null &&
                            uiState.onlineState.activeOnlineStream == null,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut()
                    ) {
                        MiniMusicPlayer(
                            playbackState = uiState.audioPlayback,
                            onExpandClick = { viewModel.setNowPlayingExpanded(true) },
                            onPlayPauseClick = viewModel.audioController::togglePlayPause,
                            onNextClick = viewModel.audioController::skipNext,
                            onCloseClick = viewModel.audioController::stopAndClear
                        )
                    }

                    MyTubeBottomNavBar(
                        selectedTab = uiState.selectedTab,
                        videoCount = uiState.visibleVideos.size,
                        musicCount = uiState.visibleAudios.size,
                        hiddenCount = uiState.hiddenCount,
                        playlistCount = uiState.playlists.size,
                        onSelectTab = viewModel::selectTab
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when {
                    // Online section works independently without needing offline storage permissions
                    uiState.selectedTab == MainTab.ONLINE -> {
                        OnlineScreen(
                            state = uiState.onlineState,
                            onSelectSubTab = viewModel::selectOnlineSubTab,
                            onRefreshTrending = viewModel::loadOnlineTrending,
                            onMusicQueryChange = viewModel::updateOnlineMusicQuery,
                            onSubmitMusicSearch = viewModel::loadOnlineMusic,
                            onMusicTrackClick = viewModel::playOnlineMusicTrack,
                            onRefreshSubscriptions = viewModel::loadSubscriptionFeed,
                            onUnsubscribeChannel = viewModel::unsubscribeChannel,
                            onSearchQueryChange = viewModel::updateOnlineSearchQuery,
                            onSubmitSearch = viewModel::submitOnlineSearch,
                            onVideoClick = viewModel::openOnlineVideo,
                            onDownloadClick = { video, format ->
                                if (!uiState.hasStoragePermission) {
                                    onOpenAllFilesSettings()
                                } else {
                                    viewModel.downloadOnlineVideoItem(video, format)
                                }
                            }
                        )
                    }

                    !uiState.hasStoragePermission -> {
                        PermissionScreen(
                            videosFolderPath = uiState.videosFolderPath,
                            audioFolderPath = uiState.audioFolderPath,
                            onRequestPermissions = onRequestRuntimePermissions,
                            onOpenAllFilesSettings = onOpenAllFilesSettings
                        )
                    }

                    uiState.selectedTab == MainTab.SYSTEM_VIDEOS -> {
                        VideosScreen(
                            videos = uiState.filteredVideos,
                            folders = uiState.videoFolders,
                            selectedFolder = uiState.selectedVideoFolder,
                            searchQuery = uiState.searchQuery,
                            videosFolderPath = uiState.videosFolderPath,
                            onSelectFolder = viewModel::selectVideoFolder,
                            onVideoClick = { viewModel.openVideo(it) },
                            onAddToPlaylist = viewModel::requestAddVideoToPlaylist,
                            onCompressVideo = viewModel::requestCompressVideo,
                            onHideVideo = viewModel::hideVideo,
                            onDeleteVideo = viewModel::requestDeleteVideo,
                            onRefreshClick = viewModel::refreshMedia
                        )
                    }

                    uiState.selectedTab == MainTab.SYSTEM_AUDIO -> {
                        MusicScreen(
                            audios = uiState.filteredAudios,
                            folders = uiState.audioFolders,
                            selectedFolder = uiState.selectedAudioFolder,
                            activeTrackId = uiState.audioPlayback.currentTrack?.id,
                            isPlaying = uiState.audioPlayback.isPlaying,
                            searchQuery = uiState.searchQuery,
                            audioFolderPath = uiState.audioFolderPath,
                            onSelectFolder = viewModel::selectAudioFolder,
                            onTrackClick = { viewModel.playAudio(it) },
                            onAddToPlaylist = viewModel::requestAddAudioToPlaylist,
                            onCompressTrack = viewModel::requestCompressAudio,
                            onHideTrack = viewModel::hideAudio,
                            onDeleteTrack = viewModel::requestDeleteAudio,
                            onPlayAllClick = {
                                val list = uiState.filteredAudios
                                if (list.isNotEmpty()) {
                                    if (uiState.audioPlayback.shuffleEnabled) {
                                        viewModel.audioController.toggleShuffle()
                                    }
                                    viewModel.playAudio(list.first(), list)
                                }
                            },
                            onShufflePlayClick = {
                                val list = uiState.filteredAudios
                                if (list.isNotEmpty()) {
                                    if (!uiState.audioPlayback.shuffleEnabled) {
                                        viewModel.audioController.toggleShuffle()
                                    }
                                    viewModel.playAudio(list.random(), list)
                                }
                            },
                            onRefreshClick = viewModel::refreshMedia
                        )
                    }

                    uiState.selectedTab == MainTab.HIDDEN_MEDIA -> {
                        HiddenMediaScreen(
                            hiddenVideos = uiState.filteredHiddenVideos,
                            hiddenAudios = uiState.filteredHiddenAudios,
                            selectedFilter = uiState.hiddenFilter,
                            activeAudioId = uiState.audioPlayback.currentTrack?.id,
                            isAudioPlaying = uiState.audioPlayback.isPlaying,
                            searchQuery = uiState.searchQuery,
                            onSelectFilter = viewModel::selectHiddenFilter,
                            onVideoClick = { viewModel.openVideo(it, uiState.hiddenVideos) },
                            onAudioClick = { viewModel.playAudio(it, uiState.hiddenAudios) },
                            onAddVideoToPlaylist = viewModel::requestAddVideoToPlaylist,
                            onAddAudioToPlaylist = viewModel::requestAddAudioToPlaylist,
                            onCompressVideo = viewModel::requestCompressVideo,
                            onCompressAudio = viewModel::requestCompressAudio,
                            onUnhideVideo = viewModel::unhideVideo,
                            onUnhideAudio = viewModel::unhideAudio,
                            onDeleteVideo = viewModel::requestDeleteVideo,
                            onDeleteAudio = viewModel::requestDeleteAudio
                        )
                    }

                    uiState.selectedTab == MainTab.MY_PLAYLISTS -> {
                        PlaylistsScreen(
                            playlists = uiState.playlists,
                            selectedPlaylist = uiState.selectedPlaylist,
                            allVideos = uiState.allVideos,
                            allAudios = uiState.allAudios,
                            onCreatePlaylistClick = viewModel::openCreatePlaylistDialog,
                            onSelectPlaylist = viewModel::selectPlaylist,
                            onRenamePlaylistClick = viewModel::openRenamePlaylistDialog,
                            onDeletePlaylistClick = viewModel::openDeletePlaylistDialog,
                            onPlayPlaylist = viewModel::playPlaylist,
                            onRemoveRefFromPlaylist = viewModel::removeItemFromPlaylist
                        )
                    }
                }
            }
        }

        // Expandable YouTube Music Now Playing overlay
        AnimatedVisibility(
            visible = uiState.isNowPlayingExpanded &&
                uiState.audioPlayback.hasActiveTrack &&
                uiState.activeVideo == null &&
                uiState.onlineState.activeOnlineStream == null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            NowPlayingSheet(
                playbackState = uiState.audioPlayback,
                onCollapse = { viewModel.setNowPlayingExpanded(false) },
                onPlayPause = viewModel.audioController::togglePlayPause,
                onNext = viewModel.audioController::skipNext,
                onPrevious = viewModel.audioController::skipPrevious,
                onSeekTo = viewModel.audioController::seekTo,
                onToggleShuffle = viewModel.audioController::toggleShuffle,
                onCycleRepeat = viewModel.audioController::cycleRepeatMode,
                onSelectQueueItem = viewModel::playQueueItem,
                onAddToPlaylist = viewModel::requestAddAudioToPlaylist,
                onCompressTrack = viewModel::requestCompressAudio
            )
        }

        // Offline Video Player overlay
        val activeVideo = uiState.activeVideo
        if (activeVideo != null && (!uiState.isVideoMinimized || uiState.isInPipMode)) {
            VideoPlayerScreen(
                video = activeVideo,
                upNextVideos = uiState.videoUpNextQueue,
                isInPipMode = uiState.isInPipMode,
                onSelectVideo = { viewModel.openVideo(it, listOf(activeVideo) + uiState.videoUpNextQueue) },
                onSaveProgress = viewModel::saveVideoProgress,
                onAddToPlaylist = viewModel::requestAddVideoToPlaylist,
                onCompressVideo = viewModel::requestCompressVideo,
                onEnterPipMode = onEnterPipMode,
                onClose = viewModel::minimizeVideoPlayer
            )
        }

        // Online Ad-Free Streaming Player overlay (MergingMediaSource 1080p+, Subscribe, Background Play, Download, Hybrid Shield)
        val activeOnline = uiState.onlineState.activeOnlineStream
        if (activeOnline != null && (!uiState.isVideoMinimized || uiState.isInPipMode)) {
            OnlineVideoPlayerScreen(
                streamData = activeOnline,
                isSubscribed = uiState.onlineState.isChannelSubscribed(activeOnline.channelUrl),
                isInPipMode = uiState.isInPipMode,
                onToggleSubscribe = { viewModel.toggleChannelSubscription(activeOnline) },
                onBackgroundPlay = { pos -> viewModel.switchOnlineToBackgroundPlay(activeOnline, pos) },
                onDownloadFormat = { format ->
                    if (!uiState.hasStoragePermission) {
                        onOpenAllFilesSettings()
                    } else {
                        viewModel.downloadOnlineStream(activeOnline, format)
                    }
                },
                onSelectRelatedVideo = viewModel::openOnlineVideo,
                onDownloadRelatedVideo = { related, format ->
                    if (!uiState.hasStoragePermission) {
                        onOpenAllFilesSettings()
                    } else {
                        viewModel.downloadOnlineVideoItem(related, format)
                    }
                },
                onRequestHybridFallback = viewModel::requestHybridFallbackForStream,
                onEnterPipMode = onEnterPipMode,
                onClose = viewModel::minimizeVideoPlayer
            )
        }

        // Draggable YouTube-style in-app floating video mini-player
        if (uiState.isVideoMinimized && !uiState.isInPipMode && (activeVideo != null || activeOnline != null)) {
            FloatingVideoMiniPlayer(
                title = activeVideo?.title ?: activeOnline?.title.orEmpty(),
                onExpand = viewModel::expandVideoPlayer,
                onClose = viewModel::closeAndStopVideoPlayer,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 84.dp)
            )
        }

        // Stream extraction loading dialog
        if (uiState.onlineState.isExtractingStream) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable(enabled = false) {},
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 32.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(YouTubeSurfaceElevated)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = YouTubeRed)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Loading ad-free stream...",
                        style = MaterialTheme.typography.titleSmall,
                        color = YouTubeTextPrimary
                    )
                    uiState.onlineState.extractingVideoTitle?.let { t ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = t,
                            style = MaterialTheme.typography.bodySmall,
                            color = YouTubeTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = viewModel::dismissOnlineStreamExtraction) {
                        Text("Cancel", color = YouTubeRed)
                    }
                }
            }
        }

        // Add to Playlist multi-select sheet
        val addRef = uiState.pendingAddToPlaylistRef
        if (addRef != null) {
            AddToPlaylistSheet(
                mediaRef = addRef,
                playlists = uiState.playlists,
                initialSelectedIds = uiState.playlistsContaining(addRef.mediaPath),
                onCreatePlaylist = viewModel::createPlaylist,
                onSaveMembership = viewModel::savePlaylistMembership,
                onDismiss = viewModel::dismissAddToPlaylistSheet
            )
        }

        // Create / Rename / Delete Playlist dialogs
        when (val dialog = uiState.playlistDialogState) {
            is PlaylistDialogState.Create -> PlaylistNameDialog(
                title = "New playlist",
                confirmLabel = "Create",
                onConfirm = { viewModel.createPlaylist(it) },
                onDismiss = viewModel::dismissPlaylistDialog
            )

            is PlaylistDialogState.Rename -> PlaylistNameDialog(
                title = "Rename playlist",
                confirmLabel = "Save",
                initialName = dialog.playlist.name,
                onConfirm = { viewModel.renamePlaylist(dialog.playlist.id, it) },
                onDismiss = viewModel::dismissPlaylistDialog
            )

            is PlaylistDialogState.DeleteConfirm -> DeletePlaylistDialog(
                playlistName = dialog.playlist.name,
                onConfirm = { viewModel.deletePlaylist(dialog.playlist.id) },
                onDismiss = viewModel::dismissPlaylistDialog
            )

            null -> Unit
        }

        // Video & Audio Compression Sheet
        if (uiState.compressionState.isVisible) {
            CompressionSheet(
                state = uiState.compressionState,
                defaultFolderLabel = "Download/MyTube_Compressed",
                onSelectQuality = viewModel::selectCompressionQuality,
                onPickOutputFolder = onPickCompressionOutputFolder,
                onClearOutputFolder = viewModel::clearCompressionOutputFolder,
                onStartCompression = viewModel::startCompression,
                onCancelCompression = viewModel::cancelCompression,
                onPreviewResult = viewModel::previewCompressedResult,
                onDismiss = viewModel::dismissCompressionSheet
            )
        }

        // Permanent deletion confirmation dialog
        val pendingDelete = uiState.pendingDeleteItem
        if (pendingDelete != null) {
            DeleteConfirmationDialog(
                item = pendingDelete,
                onConfirm = viewModel::confirmDeletePendingItem,
                onDismiss = viewModel::dismissDeleteDialog
            )
        }
    }
}
