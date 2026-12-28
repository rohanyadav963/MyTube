package com.mytube.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.mytube.app.data.model.AudioItem
import com.mytube.app.ui.components.AudioArtworkImage
import com.mytube.app.ui.state.AudioPlaybackState
import com.mytube.app.ui.theme.YouTubeBackground
import com.mytube.app.ui.theme.YouTubeMusicGradientMid
import com.mytube.app.ui.theme.YouTubeMusicGradientTop
import com.mytube.app.ui.theme.YouTubeRed
import com.mytube.app.ui.theme.YouTubeSurfaceElevated
import com.mytube.app.ui.theme.YouTubeTextPrimary
import com.mytube.app.ui.theme.YouTubeTextSecondary
import com.mytube.app.util.FormatUtils
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun NowPlayingSheet(
    playbackState: AudioPlaybackState,
    onCollapse: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSelectQueueItem: (AudioItem) -> Unit,
    onAddToPlaylist: (AudioItem) -> Unit,
    onCompressTrack: (AudioItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playbackState.currentTrack ?: return

    var showQueue by remember { mutableStateOf(false) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekDraftMs by remember { mutableLongStateOf(0L) }

    // Feature 6: Horizontal drag offset for smooth swipe left (Next) / right (Previous)
    var horizontalDragOffset by remember { mutableFloatStateOf(0f) }
    val animatedOffsetX by animateFloatAsState(
        targetValue = horizontalDragOffset,
        animationSpec = spring(stiffness = 500f),
        label = "ArtworkSwipeX"
    )

    // Accumulate vertical drag only when not scrolling the queue
    var verticalDragTotal by remember { mutableFloatStateOf(0f) }

    BackHandler {
        if (showQueue) showQueue = false else onCollapse()
    }

    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val displayedPosition = if (isSeeking) seekDraftMs else playbackState.positionMs.coerceIn(0L, duration)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(YouTubeMusicGradientTop, YouTubeMusicGradientMid, YouTubeBackground)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp)
    ) {
        // Header bar (swipe down to collapse)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onCollapse) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Collapse player",
                    tint = YouTubeTextPrimary,
                    modifier = Modifier.size(30.dp)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (showQueue) "UP NEXT (${playbackState.queue.size})" else "NOW PLAYING",
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.2.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = YouTubeTextSecondary
                )
                Text(
                    text = "MyTube Music",
                    style = MaterialTheme.typography.labelMedium,
                    color = YouTubeTextPrimary
                )
            }

            IconButton(onClick = { showQueue = !showQueue }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = "Toggle queue",
                    tint = if (showQueue) YouTubeRed else YouTubeTextPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Main artwork (horizontal swipe prev/next, upward swipe opens queue) OR scrollable queue
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = showQueue,
                label = "NowPlayingQueueSwitch"
            ) { showingQueue ->
                if (showingQueue) {
                    QueueList(
                        queue = playbackState.queue,
                        activeTrackId = track.id,
                        isPlaying = playbackState.isPlaying,
                        onSelectItem = onSelectQueueItem
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(track.id) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        if (horizontalDragOffset <= -120f) {
                                            onNext()
                                        } else if (horizontalDragOffset >= 120f) {
                                            onPrevious()
                                        }
                                        horizontalDragOffset = 0f
                                    },
                                    onDragCancel = { horizontalDragOffset = 0f },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        horizontalDragOffset = (horizontalDragOffset + dragAmount)
                                            .coerceIn(-280f, 280f)
                                    }
                                )
                            }
                            .pointerInput("swipeUpQueue") {
                                detectVerticalDragGestures(
                                    onDragStart = { verticalDragTotal = 0f },
                                    onDragEnd = {
                                        if (verticalDragTotal <= -110f) {
                                            showQueue = true
                                        } else if (verticalDragTotal >= 140f && abs(horizontalDragOffset) < 40f) {
                                            onCollapse()
                                        }
                                        verticalDragTotal = 0f
                                    },
                                    onDragCancel = { verticalDragTotal = 0f },
                                    onVerticalDrag = { _, dragAmount ->
                                        verticalDragTotal += dragAmount
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.9f)
                                .aspectRatio(1f)
                                .offset { IntOffset(animatedOffsetX.roundToInt(), 0) }
                                .shadow(20.dp, RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp))
                                .background(YouTubeSurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            AudioArtworkImage(
                                coverArtPath = track.coverArtPath,
                                albumArtUri = track.albumArtUri,
                                contentDescription = track.title,
                                modifier = Modifier.fillMaxSize(),
                                fallbackIconSize = 96.dp
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Subtle gesture hint / quick actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = YouTubeTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (track.formattedSize.isNotBlank()) {
                        "${track.artist} • ${track.formattedSize}"
                    } else {
                        track.artist
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = YouTubeTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row {
                IconButton(onClick = { onAddToPlaylist(track) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "Add to playlist",
                        tint = YouTubeTextPrimary
                    )
                }
                IconButton(onClick = { onCompressTrack(track) }) {
                    Icon(
                        imageVector = Icons.Rounded.Compress,
                        contentDescription = "Compress audio",
                        tint = YouTubeTextPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Scrubber slider + timestamps
        Slider(
            value = displayedPosition.toFloat(),
            onValueChange = { value ->
                isSeeking = true
                seekDraftMs = value.toLong()
            },
            onValueChangeFinished = {
                onSeekTo(seekDraftMs)
                isSeeking = false
            },
            valueRange = 0f..duration.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = YouTubeRed,
                activeTrackColor = YouTubeRed,
                inactiveTrackColor = Color.White.copy(alpha = 0.24f)
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = FormatUtils.formatDuration(displayedPosition),
                style = MaterialTheme.typography.labelSmall,
                color = YouTubeTextSecondary
            )
            Text(
                text = FormatUtils.formatDuration(duration),
                style = MaterialTheme.typography.labelSmall,
                color = YouTubeTextSecondary
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Transport controls row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (playbackState.shuffleEnabled) YouTubeRed else YouTubeTextSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }

            IconButton(
                onClick = onPrevious,
                modifier = Modifier.size(52.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous track",
                    tint = YouTubeTextPrimary,
                    modifier = Modifier.size(38.dp)
                )
            }

            IconButton(
                onClick = onPlayPause,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            ) {
                Icon(
                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                    tint = Color.Black,
                    modifier = Modifier.size(40.dp)
                )
            }

            IconButton(
                onClick = onNext,
                modifier = Modifier.size(52.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = YouTubeTextPrimary,
                    modifier = Modifier.size(38.dp)
                )
            }

            IconButton(onClick = onCycleRepeat) {
                val repeatIcon = if (playbackState.repeatMode == Player.REPEAT_MODE_ONE) {
                    Icons.Rounded.RepeatOne
                } else {
                    Icons.Rounded.Repeat
                }
                val repeatTint = if (playbackState.repeatMode != Player.REPEAT_MODE_OFF) {
                    YouTubeRed
                } else {
                    YouTubeTextSecondary
                }
                Icon(
                    imageVector = repeatIcon,
                    contentDescription = "Repeat mode",
                    tint = repeatTint,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Swipe-up handle for Up Next Song List
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .pointerInput("handleSwipe") {
                    detectVerticalDragGestures(
                        onDragStart = { verticalDragTotal = 0f },
                        onDragEnd = {
                            if (verticalDragTotal < -45f) showQueue = true
                            else if (verticalDragTotal > 45f) showQueue = false
                            verticalDragTotal = 0f
                        },
                        onVerticalDrag = { _, dragAmount -> verticalDragTotal += dragAmount }
                    )
                }
                .clickable { showQueue = !showQueue }
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (showQueue) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                contentDescription = null,
                tint = YouTubeTextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (showQueue) "Back to artwork" else "Swipe up for song list • Swipe art prev/next",
                style = MaterialTheme.typography.labelSmall,
                color = YouTubeTextSecondary
            )
        }
    }
}

@Composable
private fun QueueList(
    queue: List<AudioItem>,
    activeTrackId: String,
    isPlaying: Boolean,
    onSelectItem: (AudioItem) -> Unit
) {
    if (queue.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Your queue is empty",
                color = YouTubeTextSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.28f)),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        items(items = queue, key = { it.id }) { item ->
            val isActive = item.id == activeTrackId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isActive) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                    .clickable { onSelectItem(item) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(YouTubeSurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    AudioArtworkImage(
                        coverArtPath = item.coverArtPath,
                        albumArtUri = item.albumArtUri,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        fallbackIconSize = 20.dp
                    )
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = if (isPlaying) "Playing" else "Paused",
                                tint = YouTubeRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isActive) YouTubeRed else YouTubeTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.artist} • ${item.formattedDuration}",
                        style = MaterialTheme.typography.bodySmall,
                        color = YouTubeTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
