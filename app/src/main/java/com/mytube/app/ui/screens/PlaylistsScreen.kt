package com.mytube.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mytube.app.data.model.AudioItem
import com.mytube.app.data.model.MediaType
import com.mytube.app.data.model.Playlist
import com.mytube.app.data.model.PlaylistMediaRef
import com.mytube.app.data.model.VideoItem
import com.mytube.app.ui.components.AudioArtworkImage
import com.mytube.app.ui.components.VideoThumbnailImage
import com.mytube.app.ui.theme.DangerRed
import com.mytube.app.ui.theme.YouTubeRed
import com.mytube.app.ui.theme.YouTubeSurfaceElevated
import com.mytube.app.ui.theme.YouTubeSurfaceVariant
import com.mytube.app.ui.theme.YouTubeTextPrimary
import com.mytube.app.ui.theme.YouTubeTextSecondary

@Composable
fun PlaylistsScreen(
    playlists: List<Playlist>,
    selectedPlaylist: Playlist?,
    allVideos: List<VideoItem>,
    allAudios: List<AudioItem>,
    onCreatePlaylistClick: () -> Unit,
    onSelectPlaylist: (String?) -> Unit,
    onRenamePlaylistClick: (Playlist) -> Unit,
    onDeletePlaylistClick: (Playlist) -> Unit,
    onPlayPlaylist: (Playlist, PlaylistMediaRef?) -> Unit,
    onRemoveRefFromPlaylist: (playlistId: String, mediaPath: String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedPlaylist != null) {
        BackHandler { onSelectPlaylist(null) }
        PlaylistDetailView(
            playlist = selectedPlaylist,
            allVideos = allVideos,
            allAudios = allAudios,
            onBack = { onSelectPlaylist(null) },
            onRename = { onRenamePlaylistClick(selectedPlaylist) },
            onDelete = { onDeletePlaylistClick(selectedPlaylist) },
            onPlayAll = { onPlayPlaylist(selectedPlaylist, null) },
            onPlayItem = { ref -> onPlayPlaylist(selectedPlaylist, ref) },
            onRemoveItem = { path -> onRemoveRefFromPlaylist(selectedPlaylist.id, path) },
            modifier = modifier
        )
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Custom Playlists",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = YouTubeTextPrimary
            )
            Button(
                onClick = onCreatePlaylistClick,
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = YouTubeRed,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("New Playlist", fontWeight = FontWeight.SemiBold)
            }
        }

        if (playlists.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        contentDescription = null,
                        tint = YouTubeTextSecondary.copy(alpha = 0.65f),
                        modifier = Modifier.size(60.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "No playlists yet",
                        style = MaterialTheme.typography.titleLarge,
                        color = YouTubeTextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Create playlists to organize both videos and audio tracks without copying any files.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = YouTubeTextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items = playlists, key = { it.id }) { playlist ->
                    PlaylistRowCard(
                        playlist = playlist,
                        firstVideo = playlist.items.firstOrNull { it.mediaType == MediaType.VIDEO }
                            ?.let { ref -> allVideos.firstOrNull { it.filePath == ref.mediaPath } },
                        firstAudio = playlist.items.firstOrNull { it.mediaType == MediaType.AUDIO }
                            ?.let { ref -> allAudios.firstOrNull { it.filePath == ref.mediaPath } },
                        onClick = { onSelectPlaylist(playlist.id) },
                        onRename = { onRenamePlaylistClick(playlist) },
                        onDelete = { onDeletePlaylistClick(playlist) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistRowCard(
    playlist: Playlist,
    firstVideo: VideoItem?,
    firstAudio: AudioItem?,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(YouTubeSurfaceElevated)
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(YouTubeSurfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            when {
                firstVideo != null -> VideoThumbnailImage(
                    videoPath = firstVideo.filePath,
                    thumbnailPath = firstVideo.thumbnailPath,
                    contentDescription = playlist.name,
                    modifier = Modifier.fillMaxSize(),
                    fallbackIconSize = 26.dp
                )
                firstAudio != null -> AudioArtworkImage(
                    coverArtPath = firstAudio.coverArtPath,
                    albumArtUri = firstAudio.albumArtUri,
                    contentDescription = playlist.name,
                    modifier = Modifier.fillMaxSize(),
                    fallbackIconSize = 26.dp
                )
                else -> Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    contentDescription = null,
                    tint = YouTubeTextSecondary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = YouTubeTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "${playlist.videoCount} video${if (playlist.videoCount == 1) "" else "s"} • ${playlist.audioCount} audio",
                style = MaterialTheme.typography.bodySmall,
                color = YouTubeTextSecondary
            )
        }

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Playlist options",
                    tint = YouTubeTextSecondary
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                modifier = Modifier.background(YouTubeSurfaceVariant)
            ) {
                DropdownMenuItem(
                    text = { Text("Rename", color = YouTubeTextPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, tint = YouTubeTextPrimary) },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Delete playlist", color = DangerRed) },
                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = DangerRed) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun PlaylistDetailView(
    playlist: Playlist,
    allVideos: List<VideoItem>,
    allAudios: List<AudioItem>,
    onBack: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onPlayAll: () -> Unit,
    onPlayItem: (PlaylistMediaRef) -> Unit,
    onRemoveItem: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to playlists",
                    tint = YouTubeTextPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = YouTubeTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${playlist.items.size} item${if (playlist.items.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = YouTubeTextSecondary
                )
            }
            IconButton(onClick = onRename) {
                Icon(Icons.Rounded.Edit, contentDescription = "Rename", tint = YouTubeTextSecondary)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = DangerRed)
            }
        }

        if (playlist.items.isNotEmpty()) {
            Button(
                onClick = onPlayAll,
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Play Playlist", fontWeight = FontWeight.SemiBold)
            }
        }

        if (playlist.items.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "This playlist is empty. Tap the three-dot menu on any video or track to add it here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = YouTubeTextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(items = playlist.items, key = { "${it.mediaType}_${it.mediaPath}" }) { ref ->
                    val resolvedVideo = if (ref.mediaType == MediaType.VIDEO) {
                        allVideos.firstOrNull { it.filePath == ref.mediaPath }
                    } else {
                        null
                    }
                    val resolvedAudio = if (ref.mediaType == MediaType.AUDIO) {
                        allAudios.firstOrNull { it.filePath == ref.mediaPath }
                    } else {
                        null
                    }
                    val available = resolvedVideo != null || resolvedAudio != null

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = available) { onPlayItem(ref) }
                            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = if (ref.mediaType == MediaType.VIDEO) 78.dp else 54.dp, height = 54.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(YouTubeSurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                resolvedVideo != null -> VideoThumbnailImage(
                                    videoPath = resolvedVideo.filePath,
                                    thumbnailPath = resolvedVideo.thumbnailPath,
                                    contentDescription = resolvedVideo.title,
                                    modifier = Modifier.fillMaxSize(),
                                    fallbackIconSize = 22.dp
                                )
                                resolvedAudio != null -> AudioArtworkImage(
                                    coverArtPath = resolvedAudio.coverArtPath,
                                    albumArtUri = resolvedAudio.albumArtUri,
                                    contentDescription = resolvedAudio.title,
                                    modifier = Modifier.fillMaxSize(),
                                    fallbackIconSize = 22.dp
                                )
                                else -> Icon(
                                    imageVector = Icons.Rounded.BrokenImage,
                                    contentDescription = "Unavailable",
                                    tint = DangerRed.copy(alpha = 0.8f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = resolvedVideo?.title
                                    ?: resolvedAudio?.title
                                    ?: ref.fallbackTitle.ifBlank { ref.mediaPath.substringAfterLast('/') },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (available) YouTubeTextPrimary else DangerRed,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    resolvedVideo != null -> "Video • ${resolvedVideo.formattedDuration} • ${resolvedVideo.formattedSize}"
                                    resolvedAudio != null -> "Audio • ${resolvedAudio.artist} • ${resolvedAudio.formattedDuration}"
                                    else -> "File unavailable or deleted from storage"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = YouTubeTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(onClick = { onRemoveItem(ref.mediaPath) }) {
                            Icon(
                                imageVector = Icons.Rounded.RemoveCircleOutline,
                                contentDescription = "Remove from playlist",
                                tint = YouTubeTextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
