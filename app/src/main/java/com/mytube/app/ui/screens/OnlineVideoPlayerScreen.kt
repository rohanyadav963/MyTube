package com.mytube.app.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.mytube.app.data.model.DownloadFormat
import com.mytube.app.data.model.OnlineStreamData
import com.mytube.app.data.model.OnlineStreamSource
import com.mytube.app.data.model.OnlineVideoItem
import com.mytube.app.media.SharedPlayerManager
import com.mytube.app.media.VideoPlayerFactory
import com.mytube.app.ui.components.OnlineVideoCard
import com.mytube.app.ui.theme.PlayerOverlayScrim
import com.mytube.app.ui.theme.YouTubeBackground
import com.mytube.app.ui.theme.YouTubeBorder
import com.mytube.app.ui.theme.YouTubeRed
import com.mytube.app.ui.theme.YouTubeSurfaceElevated
import com.mytube.app.ui.theme.YouTubeSurfaceVariant
import com.mytube.app.ui.theme.YouTubeTextPrimary
import com.mytube.app.ui.theme.YouTubeTextSecondary
import com.mytube.app.util.FormatUtils
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ad-free online YouTube player backed by MyTube's Media3 ExoPlayer with MergingMediaSource
 * for 1080p+ adaptive streams. Automatically includes:
 * - 0.5x–4x speed controller (-/+ buttons, slider, presets)
 * - Press & hold left = 2x reverse, right = 2x forward
 * - Double-tap left/right = ±10s seek
 * - Custom draggable seekbar with preview timestamp tooltip
 * - 5-second auto-hide controls, fullscreen landscape, and PiP
 * - Subscribe toggle (Room), Background Play (MediaSessionService), and optional Download
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineVideoPlayerScreen(
    streamData: OnlineStreamData,
    isSubscribed: Boolean,
    isInPipMode: Boolean,
    onToggleSubscribe: () -> Unit,
    onBackgroundPlay: (positionMs: Long) -> Unit,
    onDownloadFormat: (DownloadFormat) -> Unit,
    onSelectRelatedVideo: (OnlineVideoItem) -> Unit,
    onDownloadRelatedVideo: (OnlineVideoItem, DownloadFormat) -> Unit,
    onRequestHybridFallback: (OnlineStreamData) -> Unit,
    onEnterPipMode: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current

    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var isFullscreen by remember { mutableStateOf(isLandscape) }

    val exoPlayer = remember(context) { VideoPlayerFactory.createOnlinePlayer(context) }

    var selectedQuality by remember(streamData.videoUrl) {
        mutableStateOf(
            streamData.adaptiveVideoStream
                ?: streamData.availableVideoQualities.firstOrNull()
        )
    }
    var usingProgressiveFallback by remember(streamData.videoUrl) { mutableStateOf(false) }
    var retryNonce by remember { mutableIntStateOf(0) }
    val latestStreamData by rememberUpdatedState(streamData)

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var bufferedPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(streamData.durationMs.coerceAtLeast(1L)) }
    var isSeeking by remember { mutableStateOf(false) }
    var sliderPositionMs by remember { mutableLongStateOf(0L) }

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    var playbackSpeed by remember { mutableFloatStateOf(VideoPlayerFactory.DEFAULT_SPEED) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }

    var holdMode by remember { mutableStateOf(OnlineHoldMode.NONE) }
    var wasPlayingBeforeReverse by remember { mutableStateOf(false) }
    var savedSpeedBeforeHold by remember { mutableFloatStateOf(VideoPlayerFactory.DEFAULT_SPEED) }
    val latestPlaybackSpeed by rememberUpdatedState(playbackSpeed)
    val isHoldingFor2x = holdMode != OnlineHoldMode.NONE

    var seekSide by remember { mutableStateOf<OnlineSeekSide?>(null) }
    var seekFeedbackSeconds by remember { mutableIntStateOf(0) }
    var seekTrigger by remember { mutableIntStateOf(0) }

    val bumpInteraction = {
        interactionTick++
        if (!controlsVisible) controlsVisible = true
    }

    val applySpeed: (Float) -> Unit = { requested ->
        val safe = VideoPlayerFactory.clampSpeed(requested)
        playbackSpeed = safe
        if (holdMode == OnlineHoldMode.NONE) {
            exoPlayer.playbackParameters = PlaybackParameters(safe)
        } else {
            savedSpeedBeforeHold = safe
        }
        interactionTick++
    }

    val restoreFromTempHold: () -> Unit = {
        val prev = holdMode
        if (prev != OnlineHoldMode.NONE) {
            holdMode = OnlineHoldMode.NONE
            exoPlayer.setSeekParameters(SeekParameters.DEFAULT)
            exoPlayer.playbackParameters = PlaybackParameters(savedSpeedBeforeHold)
            if (prev == OnlineHoldMode.REVERSE_2X && wasPlayingBeforeReverse) {
                wasPlayingBeforeReverse = false
                exoPlayer.play()
            } else {
                wasPlayingBeforeReverse = false
            }
        }
    }

    LaunchedEffect(isLandscape) { isFullscreen = isLandscape }

    var lastLoadedVideoUrl by remember { mutableStateOf<String?>(null) }

    var triedHybridShieldFallback by remember(streamData.videoUrl) { mutableStateOf(false) }

    // Prepare stream only if not already loaded in SharedPlayerManager (zero reload when expanding mini-player!)
    LaunchedEffect(streamData.videoUrl, selectedQuality?.url, usingProgressiveFallback, retryNonce) {
        restoreFromTempHold()
        SharedPlayerManager.ensureServiceStarted(context)
        val expectedKey = when {
            usingProgressiveFallback -> "online:${streamData.videoUrl}:muxed"
            selectedQuality != null -> "online:${streamData.videoUrl}:${selectedQuality!!.url}"
            else -> "online:${streamData.videoUrl}:muxed"
        }
        val alreadyPlayingSameKey = SharedPlayerManager.getLoadedSourceKey() == expectedKey && retryNonce == 0

        if (alreadyPlayingSameKey) {
            isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING
            isPlaying = exoPlayer.isPlaying
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration
            durationMs = if (dur != C.TIME_UNSET && dur > 0L) dur else streamData.durationMs.coerceAtLeast(1L)
            playbackError = null
        } else {
            playbackError = null
            isBuffering = true
            val isSameVideo = lastLoadedVideoUrl == streamData.videoUrl ||
                SharedPlayerManager.getLoadedSourceKey()?.startsWith("online:${streamData.videoUrl}:") == true
            val startPos = if (isSameVideo) {
                exoPlayer.currentPosition.takeIf { it > 0L && it < durationMs - 2_000L } ?: currentPositionMs
            } else {
                currentPositionMs = 0L
                bufferedPositionMs = 0L
                0L
            }
            lastLoadedVideoUrl = streamData.videoUrl
            durationMs = streamData.durationMs.coerceAtLeast(1L)
            VideoPlayerFactory.prepareOnlineStream(
                player = exoPlayer,
                streamData = streamData,
                selectedQuality = selectedQuality,
                forceProgressiveFallback = usingProgressiveFallback,
                startPositionMs = startPos
            )
            exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
        }
        controlsVisible = true
        interactionTick++
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                val dur = exoPlayer.duration
                if (dur != C.TIME_UNSET && dur > 0L) durationMs = dur
                if (playbackState == Player.STATE_ENDED) {
                    isPlaying = false
                    controlsVisible = true
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val activeStream = latestStreamData
                // 1. Instant automatic fallback from MergingMediaSource to progressive muxed MP4
                if (!usingProgressiveFallback && activeStream.muxedStreamUrl != null) {
                    usingProgressiveFallback = true
                    isBuffering = true
                    playbackError = null
                    return
                }
                // 2. Auto-trigger invisible Brave-style Hybrid WebView sniffer fallback once
                if (!triedHybridShieldFallback) {
                    triedHybridShieldFallback = true
                    isBuffering = true
                    playbackError = null
                    onRequestHybridFallback(activeStream)
                    return
                }
                isBuffering = false
                val cause = error.cause
                playbackError = when (cause) {
                    is HttpDataSource.InvalidResponseCodeException ->
                        "Stream blocked (HTTP ${cause.responseCode}). Try refreshing or another quality."
                    is HttpDataSource.HttpDataSourceException ->
                        "Network error loading stream. Check connection and retry."
                    else ->
                        error.localizedMessage ?: "Stream playback error. Try another quality."
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            restoreFromTempHold()
            exoPlayer.removeListener(listener)
            // Do NOT release exoPlayer — SharedPlayerManager keeps it alive for mini-player & background play
        }
    }

    DisposableEffect(lifecycleOwner, isInPipMode) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                restoreFromTempHold()
            }
            // Keep audio playing in background via AudioPlaybackService when minimized or screen turns off
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(isPlaying, activity) {
        val window = activity?.window
        if (isPlaying) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    DisposableEffect(isFullscreen, isInPipMode, activity) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isFullscreen || isInPipMode) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            activity?.window?.let {
                WindowCompat.getInsetsController(it, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }

    LaunchedEffect(exoPlayer, streamData.videoUrl, isPlaying) {
        while (true) {
            if (!isSeeking && holdMode != OnlineHoldMode.REVERSE_2X) {
                currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            bufferedPositionMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration
            if (dur != C.TIME_UNSET && dur > 0L) durationMs = dur
            delay(250L)
        }
    }

    // Smooth 2x reverse scrubbing while holding left side
    LaunchedEffect(holdMode, exoPlayer) {
        if (holdMode == OnlineHoldMode.REVERSE_2X) {
            exoPlayer.setSeekParameters(SeekParameters.CLOSEST_SYNC)
            var cursor = exoPlayer.currentPosition.coerceAtLeast(0L)
            while (holdMode == OnlineHoldMode.REVERSE_2X) {
                val target = (cursor - 300L).coerceAtLeast(0L)
                cursor = target
                currentPositionMs = target
                exoPlayer.seekTo(target)
                if (target <= 0L) break
                delay(150L)
            }
        }
    }

    // 5-second auto-hide timer resetting on every interaction
    LaunchedEffect(controlsVisible, isPlaying, isSeeking, showSpeedSheet, showQualitySheet, showDownloadSheet, interactionTick) {
        if (controlsVisible && isPlaying && !isSeeking && !showSpeedSheet && !showQualitySheet && !showDownloadSheet) {
            delay(VideoPlayerFactory.AUTO_HIDE_DELAY_MS)
            controlsVisible = false
        }
    }

    LaunchedEffect(seekTrigger) {
        if (seekSide != null) {
            delay(750L)
            seekSide = null
            seekFeedbackSeconds = 0
        }
    }

    val toggleFullscreen = {
        bumpInteraction()
        if (isFullscreen) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            isFullscreen = false
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            isFullscreen = true
        }
    }

    BackHandler(enabled = !isInPipMode) {
        if (isFullscreen) toggleFullscreen() else {
            restoreFromTempHold()
            onClose()
        }
    }

    val performSeek: (Boolean) -> Unit = { forward ->
        val delta = if (forward) VideoPlayerFactory.SEEK_INCREMENT_MS else -VideoPlayerFactory.SEEK_INCREMENT_MS
        val target = (exoPlayer.currentPosition + delta).coerceIn(0L, durationMs)
        exoPlayer.seekTo(target)
        currentPositionMs = target
        val side = if (forward) OnlineSeekSide.RIGHT else OnlineSeekSide.LEFT
        seekFeedbackSeconds = if (seekSide == side) seekFeedbackSeconds + 10 else 10
        seekSide = side
        seekTrigger++
        interactionTick++
    }

    val playerModifier = if (isFullscreen || isInPipMode) {
        Modifier.fillMaxSize()
    } else {
        Modifier.fillMaxWidth().aspectRatio(16f / 9f)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(if (!isFullscreen && !isInPipMode) Modifier.statusBarsPadding() else Modifier)
    ) {
        Box(modifier = playerModifier.background(Color.Black), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        player = exoPlayer
                    }
                },
                update = { it.player = exoPlayer },
                modifier = Modifier.fillMaxSize()
            )

            if (!isInPipMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(streamData.videoUrl, durationMs) {
                            detectTapGestures(
                                onTap = {
                                    if (!isHoldingFor2x) {
                                        controlsVisible = !controlsVisible
                                        if (controlsVisible) interactionTick++
                                    }
                                },
                                onDoubleTap = { offset ->
                                    if (!isHoldingFor2x) {
                                        performSeek(offset.x >= size.width / 2f)
                                    }
                                },
                                onLongPress = { offset ->
                                    val isRight = offset.x >= size.width / 2f
                                    savedSpeedBeforeHold = latestPlaybackSpeed
                                    if (isRight) {
                                        holdMode = OnlineHoldMode.FORWARD_2X
                                        exoPlayer.playbackParameters =
                                            PlaybackParameters(VideoPlayerFactory.HOLD_BOOST_SPEED)
                                    } else {
                                        wasPlayingBeforeReverse = exoPlayer.isPlaying
                                        exoPlayer.pause()
                                        holdMode = OnlineHoldMode.REVERSE_2X
                                    }
                                },
                                onPress = {
                                    try {
                                        awaitRelease()
                                    } finally {
                                        restoreFromTempHold()
                                    }
                                }
                            )
                        }
                )
            }

            if (isBuffering && playbackError == null && !isHoldingFor2x) {
                CircularProgressIndicator(color = YouTubeRed, modifier = Modifier.size(40.dp))
            }

            if (playbackError != null) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.82f))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = playbackError ?: "Playback error",
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            playbackError = null
                            isBuffering = true
                            if (!usingProgressiveFallback && streamData.muxedStreamUrl != null) {
                                usingProgressiveFallback = true
                            } else {
                                retryNonce++
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed)
                    ) {
                        Text(if (!usingProgressiveFallback && streamData.muxedStreamUrl != null) "Try 360p Fallback" else "Retry")
                    }
                }
            }

            // 2x reverse / forward hold indicator pill
            androidx.compose.animation.AnimatedVisibility(
                visible = isHoldingFor2x && !isInPipMode,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp)
            ) {
                val isReverse = holdMode == OnlineHoldMode.REVERSE_2X
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isReverse) {
                        Icon(Icons.Rounded.FastRewind, null, tint = YouTubeRed, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("2x reverse • ${FormatUtils.formatDuration(currentPositionMs)}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Text("2x speed", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Rounded.FastForward, null, tint = YouTubeRed, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // Double-tap ±10s badges
            androidx.compose.animation.AnimatedVisibility(
                visible = !isInPipMode && seekSide == OnlineSeekSide.LEFT,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 36.dp)
            ) {
                OnlineSeekPill(isForward = false, seconds = seekFeedbackSeconds)
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = !isInPipMode && seekSide == OnlineSeekSide.RIGHT,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 36.dp)
            ) {
                OnlineSeekPill(isForward = true, seconds = seekFeedbackSeconds)
            }

            // Custom YouTube-style overlay controls
            androidx.compose.animation.AnimatedVisibility(
                visible = controlsVisible && !isInPipMode && !isHoldingFor2x && playbackError == null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(PlayerOverlayScrim, Color.Black.copy(alpha = 0.28f), PlayerOverlayScrim)
                            )
                        )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { if (isFullscreen) toggleFullscreen() else onClose() }) {
                                Icon(Icons.Rounded.KeyboardArrowDown, "Minimize", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                            if (isFullscreen) {
                                Text(streamData.title, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            // Quality chip (e.g., 1080p)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.Black.copy(alpha = 0.5f))
                                    .clickable {
                                        bumpInteraction()
                                        showQualitySheet = true
                                    }
                                    .padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.HighQuality, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(selectedQuality?.qualityLabel ?: streamData.selectedQualityLabel, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }

                            // Speed chip
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.Black.copy(alpha = 0.5f))
                                    .clickable {
                                        bumpInteraction()
                                        showSpeedSheet = true
                                    }
                                    .padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Speed, null, tint = if (abs(playbackSpeed - 1f) > 0.01f) YouTubeRed else Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(FormatUtils.formatPlaybackSpeed(playbackSpeed), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }

                            IconButton(onClick = { bumpInteraction(); onEnterPipMode() }) {
                                Icon(Icons.Rounded.PictureInPictureAlt, "PiP", tint = Color.White)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        IconButton(
                            onClick = { performSeek(false) },
                            modifier = Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))
                        ) {
                            Icon(Icons.Rounded.Replay10, "Rewind 10s", tint = Color.White, modifier = Modifier.size(26.dp))
                        }

                        IconButton(
                            onClick = {
                                bumpInteraction()
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            },
                            modifier = Modifier.size(62.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.58f))
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp)
                            )
                        }

                        IconButton(
                            onClick = { performSeek(true) },
                            modifier = Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))
                        ) {
                            Icon(Icons.Rounded.Forward10, "Forward 10s", tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        val displayPos = if (isSeeking) sliderPositionMs else currentPositionMs
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(FormatUtils.formatDuration(displayPos), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(" / ${FormatUtils.formatDuration(durationMs)}", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
                            }
                            IconButton(onClick = toggleFullscreen, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                    contentDescription = "Fullscreen",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        OnlineSeekBar(
                            positionMs = displayPos,
                            bufferedMs = bufferedPositionMs,
                            durationMs = durationMs,
                            isDragging = isSeeking,
                            onSeekStart = { target -> isSeeking = true; sliderPositionMs = target; interactionTick++ },
                            onSeekChange = { target -> sliderPositionMs = target; interactionTick++ },
                            onSeekEnd = { target -> exoPlayer.seekTo(target); currentPositionMs = target; isSeeking = false; interactionTick++ }
                        )
                    }
                }
            }
        }

        // Portrait details: title, Subscribe button, Background Play, Download, Related Videos
        if (!isFullscreen && !isInPipMode) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().background(YouTubeBackground).navigationBarsPadding(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item(key = "online_meta") {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(streamData.title, style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp), color = YouTubeTextPrimary)
                        Spacer(modifier = Modifier.height(6.dp))
                        val meta = buildList {
                            add("Ad-Free")
                            if (streamData.viewCountText.isNotBlank()) add(streamData.viewCountText)
                            if (streamData.uploadDateText.isNotBlank()) add(streamData.uploadDateText)
                        }
                        Text(meta.joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = YouTubeTextSecondary)

                        Spacer(modifier = Modifier.height(12.dp))

                        // Channel row + Subscribe button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier.size(38.dp).clip(CircleShape).background(YouTubeSurfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!streamData.channelAvatarUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(streamData.channelAvatarUrl).crossfade(true).build(),
                                            contentDescription = streamData.channelName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Text(streamData.channelName.take(1).uppercase(), color = YouTubeTextPrimary, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = streamData.channelName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = YouTubeTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (!streamData.channelUrl.isNullOrBlank()) {
                                Button(
                                    onClick = onToggleSubscribe,
                                    shape = RoundedCornerShape(20.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSubscribed) YouTubeSurfaceVariant else Color.White,
                                        contentColor = if (isSubscribed) YouTubeTextPrimary else Color.Black
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                                ) {
                                    if (isSubscribed) {
                                        Icon(Icons.Rounded.NotificationsActive, null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    Text(if (isSubscribed) "Subscribed" else "Subscribe", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Action chips: Background Play, Download, Quality, Speed, PiP
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OnlineActionChip(
                                icon = Icons.Rounded.Headphones,
                                label = "Background Play",
                                highlight = true,
                                onClick = {
                                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                                    exoPlayer.pause()
                                    onBackgroundPlay(pos)
                                }
                            )
                            OnlineActionChip(
                                icon = Icons.Rounded.Download,
                                label = "Download",
                                onClick = { showDownloadSheet = true }
                            )
                            OnlineActionChip(
                                icon = Icons.Rounded.HighQuality,
                                label = selectedQuality?.qualityLabel ?: streamData.selectedQualityLabel,
                                onClick = { showQualitySheet = true }
                            )
                            OnlineActionChip(
                                icon = Icons.Rounded.Speed,
                                label = "Speed ${FormatUtils.formatPlaybackSpeed(playbackSpeed)}",
                                onClick = { showSpeedSheet = true }
                            )
                            OnlineActionChip(
                                icon = Icons.Rounded.PictureInPictureAlt,
                                label = "PiP",
                                onClick = onEnterPipMode
                            )
                        }
                    }
                }

                if (streamData.relatedVideos.isNotEmpty()) {
                    item(key = "related_header") {
                        Text(
                            text = "Up Next",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = YouTubeTextPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    items(items = streamData.relatedVideos, key = { it.url }) { related ->
                        OnlineVideoCard(
                            video = related,
                            onClick = { onSelectRelatedVideo(related) },
                            onDownloadClick = { format -> onDownloadRelatedVideo(related, format) }
                        )
                    }
                }
            }
        }
    }

    // Quality Sheet
    if (showQualitySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { showQualitySheet = false }, sheetState = sheetState, containerColor = YouTubeSurfaceElevated) {
            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 24.dp)) {
                Text("Stream Quality", style = MaterialTheme.typography.titleLarge, color = YouTubeTextPrimary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
                streamData.availableVideoQualities.forEach { q ->
                    val selected = selectedQuality?.url == q.url
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable {
                            usingProgressiveFallback = false
                            selectedQuality = q
                            retryNonce++
                            showQualitySheet = false
                        }.padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(q.qualityLabel, color = if (selected) YouTubeRed else YouTubeTextPrimary, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                            Text(
                                text = if (q.isVideoOnly) "Adaptive (MergingMediaSource)" else "Progressive muxed",
                                style = MaterialTheme.typography.labelSmall,
                                color = YouTubeTextSecondary
                            )
                        }
                        if (selected) Icon(Icons.Rounded.Check, null, tint = YouTubeRed)
                    }
                }
            }
        }
    }

    // Download Options Sheet
    if (showDownloadSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { showDownloadSheet = false }, sheetState = sheetState, containerColor = YouTubeSurfaceElevated) {
            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Save Offline (Optional)", style = MaterialTheme.typography.titleLarge, color = YouTubeTextPrimary)
                Text("Saves directly into MyTube's offline library folders with matching .jpg artwork.", style = MaterialTheme.typography.bodySmall, color = YouTubeTextSecondary)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = YouTubeSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().clickable { showDownloadSheet = false; onDownloadFormat(DownloadFormat.VIDEO_MP4) }
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.VideoFile, null, tint = YouTubeRed)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Video (.mp4 + .jpg)", color = YouTubeTextPrimary, fontWeight = FontWeight.SemiBold)
                            Text("Saved to Download/YouTube_Videos", style = MaterialTheme.typography.labelSmall, color = YouTubeTextSecondary)
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = YouTubeSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().clickable { showDownloadSheet = false; onDownloadFormat(DownloadFormat.AUDIO_ONLY) }
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AudioFile, null, tint = YouTubeRed)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Audio (m4a/mp3 + .jpg)", color = YouTubeTextPrimary, fontWeight = FontWeight.SemiBold)
                            Text("Saved to Download/YouTube_Audio", style = MaterialTheme.typography.labelSmall, color = YouTubeTextSecondary)
                        }
                    }
                }
            }
        }
    }

    // 0.5x–4x Playback Speed Sheet
    if (showSpeedSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { showSpeedSheet = false; interactionTick++ }, sheetState = sheetState, containerColor = YouTubeSurfaceElevated) {
            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Playback Speed", style = MaterialTheme.typography.titleLarge, color = YouTubeTextPrimary)
                    TextButton(onClick = { applySpeed(VideoPlayerFactory.DEFAULT_SPEED) }) { Text("Reset (1x)", color = YouTubeRed) }
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Surface(shape = CircleShape, color = YouTubeSurfaceVariant, modifier = Modifier.size(48.dp).clip(CircleShape).clickable { applySpeed(playbackSpeed - VideoPlayerFactory.SPEED_STEP) }) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Remove, "Decrease speed", tint = YouTubeTextPrimary) }
                    }
                    Text(FormatUtils.formatPlaybackSpeed(playbackSpeed), style = MaterialTheme.typography.headlineSmall.copy(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold), color = YouTubeRed)
                    Surface(shape = CircleShape, color = YouTubeSurfaceVariant, modifier = Modifier.size(48.dp).clip(CircleShape).clickable { applySpeed(playbackSpeed + VideoPlayerFactory.SPEED_STEP) }) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Increase speed", tint = YouTubeTextPrimary) }
                    }
                }
                Slider(
                    value = playbackSpeed.coerceIn(VideoPlayerFactory.MIN_SPEED, VideoPlayerFactory.MAX_SPEED),
                    onValueChange = { applySpeed(it) },
                    valueRange = VideoPlayerFactory.MIN_SPEED..VideoPlayerFactory.MAX_SPEED,
                    colors = SliderDefaults.colors(thumbColor = YouTubeRed, activeTrackColor = YouTubeRed, inactiveTrackColor = Color.White.copy(alpha = 0.25f))
                )
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoPlayerFactory.SPEED_PRESETS.forEach { preset ->
                        val selected = abs(playbackSpeed - preset) < 0.02f
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) YouTubeRed else YouTubeSurfaceVariant,
                            border = BorderStroke(1.dp, if (selected) YouTubeRed else YouTubeBorder),
                            modifier = Modifier.clickable { applySpeed(preset) }
                        ) {
                            Text(FormatUtils.formatPlaybackSpeed(preset), color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                    }
                }
            }
        }
    }
}

private enum class OnlineSeekSide { LEFT, RIGHT }
private enum class OnlineHoldMode { NONE, REVERSE_2X, FORWARD_2X }

@Composable
private fun OnlineActionChip(icon: ImageVector, label: String, highlight: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (highlight) YouTubeRed.copy(alpha = 0.2f) else YouTubeSurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (highlight) YouTubeRed else YouTubeTextPrimary, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = YouTubeTextPrimary)
    }
}

@Composable
private fun OnlineSeekPill(isForward: Boolean, seconds: Int) {
    Column(
        modifier = Modifier.clip(RoundedCornerShape(28.dp)).background(Color.Black.copy(alpha = 0.65f)).padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(if (isForward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind, null, tint = Color.White, modifier = Modifier.size(26.dp))
        Text("${seconds}s", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun OnlineSeekBar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    isDragging: Boolean,
    onSeekStart: (Long) -> Unit,
    onSeekChange: (Long) -> Unit,
    onSeekEnd: (Long) -> Unit
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val playedFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val bufferedFraction = (bufferedMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    var trackWidthPx by remember { mutableIntStateOf(1) }
    val density = LocalDensity.current
    val thumbRadius = if (isDragging) 9.dp else 6.dp
    val trackHeight = if (isDragging) 5.dp else 3.dp
    val toMs: (Float) -> Long = { x -> ((x / trackWidthPx.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) * safeDuration).toLong() }

    Box(modifier = Modifier.fillMaxWidth().height(34.dp), contentAlignment = Alignment.BottomCenter) {
        if (isDragging) {
            val offsetX = (playedFraction * trackWidthPx - with(density) { 26.dp.toPx() }).roundToInt()
                .coerceIn(0, (trackWidthPx - with(density) { 52.dp.toPx() }.roundToInt()).coerceAtLeast(0))
            Box(
                modifier = Modifier.align(Alignment.TopStart).offset { IntOffset(offsetX, -with(density) { 10.dp.roundToPx() }) }
                    .clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.85f)).padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(FormatUtils.formatDuration(positionMs), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        Box(
            modifier = Modifier.fillMaxWidth().height(28.dp)
                .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                .pointerInput(safeDuration) { detectTapGestures { val t = toMs(it.x); onSeekStart(t); onSeekEnd(t) } }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures(
                        onDragStart = { onSeekStart(toMs(it.x)) },
                        onHorizontalDrag = { change, _ -> change.consume(); onSeekChange(toMs(change.position.x)) },
                        onDragEnd = { onSeekEnd(positionMs) },
                        onDragCancel = { onSeekEnd(positionMs) }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(24.dp)) {
                val h = trackHeight.toPx()
                val cy = size.height / 2f
                val corner = CornerRadius(h / 2f, h / 2f)
                drawRoundRect(Color.White.copy(alpha = 0.28f), Offset(0f, cy - h / 2f), Size(size.width, h), corner)
                drawRoundRect(Color.White.copy(alpha = 0.45f), Offset(0f, cy - h / 2f), Size(size.width * bufferedFraction, h), corner)
                val pw = size.width * playedFraction
                drawRoundRect(YouTubeRed, Offset(0f, cy - h / 2f), Size(pw, h), corner)
                if (isDragging) drawCircle(YouTubeRed.copy(alpha = 0.28f), (thumbRadius + 5.dp).toPx(), Offset(pw, cy))
                drawCircle(YouTubeRed, thumbRadius.toPx(), Offset(pw, cy))
            }
        }
    }
}
