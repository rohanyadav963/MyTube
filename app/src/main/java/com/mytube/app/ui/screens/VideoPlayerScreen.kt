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
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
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
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.mytube.app.data.model.VideoItem
import com.mytube.app.media.SharedPlayerManager
import com.mytube.app.media.VideoPlayerFactory
import com.mytube.app.ui.components.VideoThumbnailImage
import com.mytube.app.ui.theme.BadgeScrim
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

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
    video: VideoItem,
    upNextVideos: List<VideoItem>,
    isInPipMode: Boolean,
    onSelectVideo: (VideoItem) -> Unit,
    onSaveProgress: (filePath: String, positionMs: Long, durationMs: Long) -> Unit,
    onAddToPlaylist: (VideoItem) -> Unit,
    onCompressVideo: (VideoItem) -> Unit,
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

    val exoPlayer = remember(context) { VideoPlayerFactory.create(context) }

    var isPlaying by remember { mutableStateOf(true) }
    var currentPositionMs by remember { mutableLongStateOf(video.watchProgressMs) }
    var bufferedPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(video.durationMs.coerceAtLeast(1L)) }
    var isSeeking by remember { mutableStateOf(false) }
    var sliderPositionMs by remember { mutableLongStateOf(0L) }

    // Feature 7: Controls visibility + interaction counter resetting the exact 5s auto-hide timer
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    // Feature 1: Playback speed [0.5x..4.0x], default 1.0x
    var playbackSpeed by remember { mutableFloatStateOf(VideoPlayerFactory.DEFAULT_SPEED) }
    var showSpeedSheet by remember { mutableStateOf(false) }

    // Feature 2: Press-and-hold left = 2x reverse back, right = 2x forward speed
    var holdMode by remember { mutableStateOf(HoldMode.NONE) }
    var wasPlayingBeforeReverse by remember { mutableStateOf(false) }
    var savedSpeedBeforeHold by remember { mutableFloatStateOf(VideoPlayerFactory.DEFAULT_SPEED) }
    val latestPlaybackSpeed by rememberUpdatedState(playbackSpeed)
    val isHoldingFor2x = holdMode != HoldMode.NONE

    // Double-tap seek feedback state
    var seekFeedbackSide by remember { mutableStateOf<SeekSide?>(null) }
    var seekFeedbackSeconds by remember { mutableIntStateOf(0) }
    var seekFeedbackTrigger by remember { mutableIntStateOf(0) }

    val bumpInteraction = {
        interactionTick++
        if (!controlsVisible) controlsVisible = true
    }

    val applySpeed: (Float) -> Unit = { requested ->
        val safeSpeed = VideoPlayerFactory.clampSpeed(requested)
        playbackSpeed = safeSpeed
        if (holdMode == HoldMode.NONE) {
            exoPlayer.playbackParameters = PlaybackParameters(safeSpeed)
        } else {
            savedSpeedBeforeHold = safeSpeed
        }
        interactionTick++
    }

    val restoreFromTempHold: () -> Unit = {
        val prevMode = holdMode
        if (prevMode != HoldMode.NONE) {
            holdMode = HoldMode.NONE
            exoPlayer.setSeekParameters(SeekParameters.DEFAULT)
            exoPlayer.playbackParameters = PlaybackParameters(savedSpeedBeforeHold)
            if (prevMode == HoldMode.REVERSE_2X && wasPlayingBeforeReverse) {
                wasPlayingBeforeReverse = false
                exoPlayer.play()
            } else {
                wasPlayingBeforeReverse = false
            }
        }
    }

    LaunchedEffect(isLandscape) {
        isFullscreen = isLandscape
    }

    // Prepare selected video only if not already loaded in the shared persistent ExoPlayer
    LaunchedEffect(video.id) {
        restoreFromTempHold()
        SharedPlayerManager.ensureServiceStarted(context)
        val sourceKey = "offline:${video.id}"
        if (SharedPlayerManager.getLoadedSourceKey() != sourceKey) {
            currentPositionMs = video.watchProgressMs
            durationMs = video.durationMs.coerceAtLeast(1L)
            VideoPlayerFactory.prepareVideo(
                player = exoPlayer,
                video = video,
                resumePositionMs = video.watchProgressMs
            )
            exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
        } else {
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration
            durationMs = if (dur != C.TIME_UNSET && dur > 0L) dur else video.durationMs.coerceAtLeast(1L)
            isPlaying = exoPlayer.isPlaying
        }
        controlsVisible = true
        interactionTick++
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing) {
                    val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: durationMs
                    onSaveProgress(video.filePath, exoPlayer.currentPosition, dur)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val dur = exoPlayer.duration
                if (dur != C.TIME_UNSET && dur > 0L) {
                    durationMs = dur
                }
                if (playbackState == Player.STATE_ENDED) {
                    isPlaying = false
                    controlsVisible = true
                    onSaveProgress(video.filePath, durationMs, durationMs)
                }
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                // Keep UI readout synchronized with ExoPlayer when not in temporary hold
                if (!isHoldingFor2x) {
                    val actual = VideoPlayerFactory.clampSpeed(playbackParameters.speed)
                    if (abs(actual - playbackSpeed) > 0.01f) {
                        playbackSpeed = actual
                    }
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            restoreFromTempHold()
            val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: durationMs
            onSaveProgress(video.filePath, exoPlayer.currentPosition, dur)
            exoPlayer.removeListener(listener)
            // Do NOT release exoPlayer — SharedPlayerManager keeps it alive for mini-player & background play
        }
    }

    DisposableEffect(lifecycleOwner, isInPipMode) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                restoreFromTempHold()
                val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: durationMs
                onSaveProgress(video.filePath, exoPlayer.currentPosition, dur)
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
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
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
            val windowRestore = activity?.window
            if (windowRestore != null) {
                WindowCompat.getInsetsController(windowRestore, view)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Periodic UI position, buffer, & resume progress persistence
    LaunchedEffect(exoPlayer, video.id, isPlaying) {
        var tick = 0
        while (true) {
            if (!isSeeking && holdMode != HoldMode.REVERSE_2X) {
                currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            bufferedPositionMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration
            if (dur != C.TIME_UNSET && dur > 0L) {
                durationMs = dur
            }
            tick++
            if (isPlaying && tick % 6 == 0) {
                onSaveProgress(video.filePath, exoPlayer.currentPosition, durationMs)
            }
            delay(250L)
        }
    }

    // Smooth 2x reverse scrubbing loop while holding the left side of the video
    // (ExoPlayer doesn't natively decode negative playback speeds, so stepping backward
    // 300ms every 150ms produces smooth 2x reverse playback across all Android codecs.)
    LaunchedEffect(holdMode, exoPlayer) {
        if (holdMode == HoldMode.REVERSE_2X) {
            exoPlayer.setSeekParameters(SeekParameters.CLOSEST_SYNC)
            var cursorMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            while (holdMode == HoldMode.REVERSE_2X) {
                val targetMs = (cursorMs - 300L).coerceAtLeast(0L)
                cursorMs = targetMs
                currentPositionMs = targetMs
                exoPlayer.seekTo(targetMs)
                if (targetMs <= 0L) break
                delay(150L)
            }
        }
    }

    // Feature 7: Exact 5-second auto-hide timer resetting on every interaction
    LaunchedEffect(controlsVisible, isPlaying, isSeeking, showSpeedSheet, interactionTick) {
        if (controlsVisible && isPlaying && !isSeeking && !showSpeedSheet) {
            delay(VideoPlayerFactory.AUTO_HIDE_DELAY_MS)
            controlsVisible = false
        }
    }

    LaunchedEffect(seekFeedbackTrigger) {
        if (seekFeedbackSide != null) {
            delay(750L)
            seekFeedbackSide = null
            seekFeedbackSeconds = 0
        }
    }

    val toggleFullscreenOrientation = {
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
        if (isFullscreen) {
            toggleFullscreenOrientation()
        } else {
            restoreFromTempHold()
            val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: durationMs
            onSaveProgress(video.filePath, exoPlayer.currentPosition, dur)
            onClose()
        }
    }

    val performRelativeSeek: (Boolean) -> Unit = { forward ->
        val delta = if (forward) VideoPlayerFactory.SEEK_INCREMENT_MS else -VideoPlayerFactory.SEEK_INCREMENT_MS
        val target = (exoPlayer.currentPosition + delta).coerceIn(0L, durationMs)
        exoPlayer.seekTo(target)
        currentPositionMs = target
        val side = if (forward) SeekSide.RIGHT else SeekSide.LEFT
        seekFeedbackSeconds = if (seekFeedbackSide == side) seekFeedbackSeconds + 10 else 10
        seekFeedbackSide = side
        seekFeedbackTrigger++
        interactionTick++
    }

    val previousVideo = upNextVideos.lastOrNull()
    val nextVideo = upNextVideos.firstOrNull()

    val playerContainerModifier = if (isFullscreen || isInPipMode) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(if (!isFullscreen && !isInPipMode) Modifier.statusBarsPadding() else Modifier)
    ) {
        // Video surface + gestures (tap, double-tap ±10s, press-and-hold temporary 2x on both sides)
        Box(
            modifier = playerContainerModifier.background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        player = exoPlayer
                    }
                },
                update = { playerView ->
                    playerView.player = exoPlayer
                },
                modifier = Modifier.fillMaxSize()
            )

            // Unified gesture layer preventing conflicts between tap, double-tap, and press-and-hold 2x
            if (!isInPipMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(video.id, durationMs) {
                            detectTapGestures(
                                onTap = {
                                    if (!isHoldingFor2x) {
                                        controlsVisible = !controlsVisible
                                        if (controlsVisible) interactionTick++
                                    }
                                },
                                onDoubleTap = { offset ->
                                    if (!isHoldingFor2x) {
                                        val isRightSide = offset.x >= size.width / 2f
                                        performRelativeSeek(isRightSide)
                                    }
                                },
                                onLongPress = { offset ->
                                    // Feature 2: Hold LEFT side = 2x reverse, RIGHT side = 2x forward
                                    val isRightSide = offset.x >= size.width / 2f
                                    savedSpeedBeforeHold = latestPlaybackSpeed
                                    if (isRightSide) {
                                        holdMode = HoldMode.FORWARD_2X
                                        exoPlayer.playbackParameters =
                                            PlaybackParameters(VideoPlayerFactory.HOLD_BOOST_SPEED)
                                    } else {
                                        wasPlayingBeforeReverse = exoPlayer.isPlaying
                                        exoPlayer.pause()
                                        holdMode = HoldMode.REVERSE_2X
                                    }
                                },
                                onPress = {
                                    try {
                                        awaitRelease()
                                    } finally {
                                        // Always restore previous speed & playback state on release/cancel
                                        restoreFromTempHold()
                                    }
                                }
                            )
                        }
                )
            }

            // Feature 2 indicator pill while holding for 2x reverse (left) or 2x forward (right)
            androidx.compose.animation.AnimatedVisibility(
                visible = isHoldingFor2x && !isInPipMode,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp)
            ) {
                val isReverse = holdMode == HoldMode.REVERSE_2X
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isReverse) {
                        Icon(
                            imageVector = Icons.Rounded.FastRewind,
                            contentDescription = null,
                            tint = YouTubeRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "2x reverse • ${FormatUtils.formatDuration(currentPositionMs)}",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text(
                            text = "2x speed",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = null,
                            tint = YouTubeRed,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Double-tap seek feedback badges
            androidx.compose.animation.AnimatedVisibility(
                visible = !isInPipMode && seekFeedbackSide == SeekSide.LEFT,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 36.dp)
            ) {
                SeekFeedbackPill(isForward = false, seconds = seekFeedbackSeconds)
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = !isInPipMode && seekFeedbackSide == SeekSide.RIGHT,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 36.dp)
            ) {
                SeekFeedbackPill(isForward = true, seconds = seekFeedbackSeconds)
            }

            // Custom YouTube-style overlay controls
            androidx.compose.animation.AnimatedVisibility(
                visible = controlsVisible && !isInPipMode && !isHoldingFor2x,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    PlayerOverlayScrim,
                                    Color.Black.copy(alpha = 0.28f),
                                    PlayerOverlayScrim
                                )
                            )
                        )
                ) {
                    // Top bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    bumpInteraction()
                                    if (isFullscreen) {
                                        toggleFullscreenOrientation()
                                    } else {
                                        restoreFromTempHold()
                                        val dur = exoPlayer.duration
                                            .takeIf { it != C.TIME_UNSET && it > 0L }
                                            ?: durationMs
                                        onSaveProgress(video.filePath, exoPlayer.currentPosition, dur)
                                        onClose()
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Minimize player",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            if (isFullscreen) {
                                Text(
                                    text = video.title,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.Black.copy(alpha = 0.5f))
                                    .clickable {
                                        bumpInteraction()
                                        showSpeedSheet = true
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = "Playback speed",
                                    tint = if (abs(playbackSpeed - 1f) > 0.01f) YouTubeRed else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = FormatUtils.formatPlaybackSpeed(playbackSpeed),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            IconButton(
                                onClick = {
                                    bumpInteraction()
                                    onEnterPipMode()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PictureInPictureAlt,
                                    contentDescription = "Picture-in-Picture",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    // Center transport controls
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        if (previousVideo != null) {
                            IconButton(
                                onClick = {
                                    bumpInteraction()
                                    onSaveProgress(video.filePath, exoPlayer.currentPosition, durationMs)
                                    onSelectVideo(previousVideo)
                                },
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.35f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = "Previous video",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = { performRelativeSeek(false) },
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.35f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay10,
                                contentDescription = "Rewind 10 seconds",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                bumpInteraction()
                                if (exoPlayer.isPlaying) {
                                    exoPlayer.pause()
                                } else {
                                    if (exoPlayer.playbackState == Player.STATE_ENDED) {
                                        exoPlayer.seekTo(0L)
                                    }
                                    exoPlayer.play()
                                }
                            },
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.58f))
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp)
                            )
                        }

                        IconButton(
                            onClick = { performRelativeSeek(true) },
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.35f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Forward10,
                                contentDescription = "Forward 10 seconds",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        if (nextVideo != null) {
                            IconButton(
                                onClick = {
                                    bumpInteraction()
                                    onSaveProgress(video.filePath, exoPlayer.currentPosition, durationMs)
                                    onSelectVideo(nextVideo)
                                },
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.35f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Next video",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    // Bottom bar: timestamps, custom upgraded seek bar, fullscreen toggle
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        val displayPos = if (isSeeking) sliderPositionMs else currentPositionMs
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = FormatUtils.formatDuration(displayPos),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = " / ${FormatUtils.formatDuration(durationMs)}",
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 12.sp
                                )
                            }

                            IconButton(
                                onClick = toggleFullscreenOrientation,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) {
                                        Icons.Rounded.FullscreenExit
                                    } else {
                                        Icons.Rounded.Fullscreen
                                    },
                                    contentDescription = if (isFullscreen) {
                                        "Exit fullscreen"
                                    } else {
                                        "Enter fullscreen"
                                    },
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        // Feature 7: Custom YouTube-style draggable seek bar with preview tooltip
                        CustomVideoSeekBar(
                            positionMs = displayPos,
                            bufferedMs = bufferedPositionMs,
                            durationMs = durationMs,
                            isDragging = isSeeking,
                            onSeekStart = { targetMs ->
                                isSeeking = true
                                sliderPositionMs = targetMs
                                interactionTick++
                            },
                            onSeekChange = { targetMs ->
                                sliderPositionMs = targetMs
                                interactionTick++
                            },
                            onSeekEnd = { targetMs ->
                                exoPlayer.seekTo(targetMs)
                                currentPositionMs = targetMs
                                isSeeking = false
                                interactionTick++
                            }
                        )
                    }
                }
            }
        }

        // Portrait metadata, action chips, and Up Next queue
        if (!isFullscreen && !isInPipMode) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(YouTubeBackground)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item(key = "active_video_details") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                            color = YouTubeTextPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${video.folderName} • ${video.formattedDuration} • ${video.formattedSize}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = YouTubeTextSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tip: Hold left side for 2x reverse • Hold right side for 2x forward",
                            style = MaterialTheme.typography.labelSmall,
                            color = YouTubeTextSecondary.copy(alpha = 0.75f)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            QuickControlChip(
                                icon = Icons.Rounded.Speed,
                                label = "Speed ${FormatUtils.formatPlaybackSpeed(playbackSpeed)}",
                                onClick = { showSpeedSheet = true }
                            )
                            QuickControlChip(
                                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                label = "Playlist",
                                onClick = { onAddToPlaylist(video) }
                            )
                            QuickControlChip(
                                icon = Icons.Rounded.Compress,
                                label = "Compress",
                                onClick = { onCompressVideo(video) }
                            )
                            QuickControlChip(
                                icon = Icons.Rounded.PictureInPictureAlt,
                                label = "PiP",
                                onClick = onEnterPipMode
                            )
                            QuickControlChip(
                                icon = Icons.Rounded.Fullscreen,
                                label = "Fullscreen",
                                onClick = toggleFullscreenOrientation
                            )
                        }
                    }
                }

                if (upNextVideos.isNotEmpty()) {
                    item(key = "up_next_header") {
                        Text(
                            text = "Up Next (${upNextVideos.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = YouTubeTextPrimary,
                            modifier = Modifier.padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 10.dp
                            )
                        )
                    }

                    items(items = upNextVideos, key = { it.id }) { nextItem ->
                        UpNextVideoRow(
                            video = nextItem,
                            onClick = {
                                val dur = exoPlayer.duration
                                    .takeIf { it != C.TIME_UNSET && it > 0L }
                                    ?: durationMs
                                onSaveProgress(video.filePath, exoPlayer.currentPosition, dur)
                                onSelectVideo(nextItem)
                            }
                        )
                    }
                }
            }
        }
    }

    // Feature 1: Advanced Playback Speed Controller Sheet (0.5x to 4.0x, -/+ buttons, slider, presets)
    if (showSpeedSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                showSpeedSheet = false
                interactionTick++
            },
            sheetState = sheetState,
            containerColor = YouTubeSurfaceElevated
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Playback Speed",
                        style = MaterialTheme.typography.titleLarge,
                        color = YouTubeTextPrimary
                    )
                    TextButton(onClick = { applySpeed(VideoPlayerFactory.DEFAULT_SPEED) }) {
                        Text("Reset (1x)", color = YouTubeRed)
                    }
                }

                // Current speed readout + Minus / Plus step buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = CircleShape,
                        color = YouTubeSurfaceVariant,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                applySpeed(playbackSpeed - VideoPlayerFactory.SPEED_STEP)
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "Decrease playback speed",
                                tint = if (playbackSpeed > VideoPlayerFactory.MIN_SPEED) {
                                    YouTubeTextPrimary
                                } else {
                                    YouTubeTextSecondary.copy(alpha = 0.4f)
                                }
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = FormatUtils.formatPlaybackSpeed(playbackSpeed),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 30.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = YouTubeRed
                        )
                        Text(
                            text = if (abs(playbackSpeed - 1f) < 0.01f) "Normal speed" else "Custom speed",
                            style = MaterialTheme.typography.labelSmall,
                            color = YouTubeTextSecondary
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = YouTubeSurfaceVariant,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                applySpeed(playbackSpeed + VideoPlayerFactory.SPEED_STEP)
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Increase playback speed",
                                tint = if (playbackSpeed < VideoPlayerFactory.MAX_SPEED) {
                                    YouTubeTextPrimary
                                } else {
                                    YouTubeTextSecondary.copy(alpha = 0.4f)
                                }
                            )
                        }
                    }
                }

                // Continuous slider 0.5x to 4.0x
                Column {
                    Slider(
                        value = playbackSpeed.coerceIn(
                            VideoPlayerFactory.MIN_SPEED,
                            VideoPlayerFactory.MAX_SPEED
                        ),
                        onValueChange = { value -> applySpeed(value) },
                        valueRange = VideoPlayerFactory.MIN_SPEED..VideoPlayerFactory.MAX_SPEED,
                        colors = SliderDefaults.colors(
                            thumbColor = YouTubeRed,
                            activeTrackColor = YouTubeRed,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("0.5x", style = MaterialTheme.typography.labelSmall, color = YouTubeTextSecondary)
                        Text("1x", style = MaterialTheme.typography.labelSmall, color = YouTubeTextSecondary)
                        Text("2x", style = MaterialTheme.typography.labelSmall, color = YouTubeTextSecondary)
                        Text("3x", style = MaterialTheme.typography.labelSmall, color = YouTubeTextSecondary)
                        Text("4x", style = MaterialTheme.typography.labelSmall, color = YouTubeTextSecondary)
                    }
                }

                // Quick preset chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoPlayerFactory.SPEED_PRESETS.forEach { preset ->
                        val selected = abs(playbackSpeed - preset) < 0.02f
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) YouTubeRed else YouTubeSurfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (selected) YouTubeRed else YouTubeBorder
                            ),
                            modifier = Modifier.clickable { applySpeed(preset) }
                        ) {
                            Text(
                                text = FormatUtils.formatPlaybackSpeed(preset),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class SeekSide { LEFT, RIGHT }
private enum class HoldMode { NONE, REVERSE_2X, FORWARD_2X }

/**
 * Custom YouTube-style seek bar with buffered track, enlarged draggable thumb,
 * floating preview timestamp tooltip, and smooth tap + drag seeking.
 */
@Composable
private fun CustomVideoSeekBar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    isDragging: Boolean,
    onSeekStart: (Long) -> Unit,
    onSeekChange: (Long) -> Unit,
    onSeekEnd: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val playedFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val bufferedFraction = (bufferedMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    var trackWidthPx by remember { mutableIntStateOf(1) }
    val density = LocalDensity.current
    val thumbRadiusDp = if (isDragging) 9.dp else 6.dp
    val trackHeightDp = if (isDragging) 5.dp else 3.dp

    val fractionToMs: (Float) -> Long = { x ->
        val frac = (x / trackWidthPx.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        (frac * safeDuration).toLong()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Floating preview timestamp tooltip above thumb while scrubbing
        if (isDragging) {
            val bubbleOffsetPx = (playedFraction * trackWidthPx - with(density) { 26.dp.toPx() })
                .roundToInt()
                .coerceIn(0, (trackWidthPx - with(density) { 52.dp.toPx() }.roundToInt()).coerceAtLeast(0))
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(bubbleOffsetPx, -with(density) { 10.dp.roundToPx() }) }
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.85f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = FormatUtils.formatDuration(positionMs),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        val target = fractionToMs(offset.x)
                        onSeekStart(target)
                        onSeekEnd(target)
                    }
                }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            onSeekStart(fractionToMs(offset.x))
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            onSeekChange(fractionToMs(change.position.x))
                        },
                        onDragEnd = {
                            onSeekEnd(positionMs)
                        },
                        onDragCancel = {
                            onSeekEnd(positionMs)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
            ) {
                val trackH = trackHeightDp.toPx()
                val centerY = size.height / 2f
                val corner = CornerRadius(trackH / 2f, trackH / 2f)

                // Inactive background track
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.28f),
                    topLeft = Offset(0f, centerY - trackH / 2f),
                    size = Size(size.width, trackH),
                    cornerRadius = corner
                )
                // Buffered track
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.45f),
                    topLeft = Offset(0f, centerY - trackH / 2f),
                    size = Size(size.width * bufferedFraction, trackH),
                    cornerRadius = corner
                )
                // Played red track
                val playedWidth = size.width * playedFraction
                drawRoundRect(
                    color = YouTubeRed,
                    topLeft = Offset(0f, centerY - trackH / 2f),
                    size = Size(playedWidth, trackH),
                    cornerRadius = corner
                )
                // Outer subtle glow when dragging
                if (isDragging) {
                    drawCircle(
                        color = YouTubeRed.copy(alpha = 0.28f),
                        radius = (thumbRadiusDp + 5.dp).toPx(),
                        center = Offset(playedWidth, centerY)
                    )
                }
                // Crisp thumb circle
                drawCircle(
                    color = YouTubeRed,
                    radius = thumbRadiusDp.toPx(),
                    center = Offset(playedWidth, centerY)
                )
            }
        }
    }
}

@Composable
private fun SeekFeedbackPill(isForward: Boolean, seconds: Int) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(28.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = if (isForward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(26.dp)
        )
        Text(
            text = "${seconds}s",
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun QuickControlChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(YouTubeSurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = YouTubeTextPrimary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = YouTubeTextPrimary
        )
    }
}

@Composable
private fun UpNextVideoRow(
    video: VideoItem,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(136.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(YouTubeSurfaceElevated)
        ) {
            VideoThumbnailImage(
                videoPath = video.filePath,
                thumbnailPath = video.thumbnailPath,
                contentDescription = video.title,
                modifier = Modifier.fillMaxSize(),
                fallbackIconSize = 28.dp
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(BadgeScrim)
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = video.formattedDuration,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (video.progressFraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(video.progressFraction)
                            .height(2.dp)
                            .background(YouTubeRed)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleSmall,
                color = YouTubeTextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${video.folderName} • ${video.formattedSize}",
                style = MaterialTheme.typography.bodySmall,
                color = YouTubeTextSecondary
            )
        }
    }
}
