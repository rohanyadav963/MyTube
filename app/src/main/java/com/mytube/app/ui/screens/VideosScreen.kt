package com.mytube.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mytube.app.data.model.VideoItem
import com.mytube.app.ui.components.VideoCard
import com.mytube.app.ui.theme.YouTubeBorder
import com.mytube.app.ui.theme.YouTubeRed
import com.mytube.app.ui.theme.YouTubeSurfaceVariant
import com.mytube.app.ui.theme.YouTubeTextPrimary
import com.mytube.app.ui.theme.YouTubeTextSecondary

@Composable
fun VideosScreen(
    videos: List<VideoItem>,
    folders: List<String>,
    selectedFolder: String?,
    searchQuery: String,
    videosFolderPath: String,
    onSelectFolder: (String?) -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onAddToPlaylist: (VideoItem) -> Unit,
    onCompressVideo: (VideoItem) -> Unit,
    onHideVideo: (VideoItem) -> Unit,
    onDeleteVideo: (VideoItem) -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        if (folders.size > 1) {
            FolderFilterRow(
                folders = folders,
                selectedFolder = selectedFolder,
                onSelectFolder = onSelectFolder
            )
        }

        if (videos.isEmpty()) {
            EmptyVideosState(
                isSearching = searchQuery.isNotBlank() || selectedFolder != null,
                searchQuery = searchQuery,
                folderPath = videosFolderPath,
                onClearFilters = { onSelectFolder(null) },
                onRefreshClick = onRefreshClick,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)
            ) {
                items(items = videos, key = { it.id }) { video ->
                    VideoCard(
                        video = video,
                        onClick = { onVideoClick(video) },
                        onAddToPlaylistClick = { onAddToPlaylist(video) },
                        onCompressClick = { onCompressVideo(video) },
                        onToggleHideClick = { onHideVideo(video) },
                        onDeleteClick = { onDeleteVideo(video) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun FolderFilterRow(
    folders: List<String>,
    selectedFolder: String?,
    onSelectFolder: (String?) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChipPill(
            label = "All",
            selected = selectedFolder == null,
            onClick = { onSelectFolder(null) }
        )
        folders.forEach { folder ->
            FilterChipPill(
                label = folder,
                selected = folder.equals(selectedFolder, ignoreCase = true),
                onClick = { onSelectFolder(folder) }
            )
        }
    }
}

@Composable
internal fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) Color.White else YouTubeSurfaceVariant.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, if (selected) Color.White else YouTubeBorder),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) Color.Black else YouTubeTextPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun EmptyVideosState(
    isSearching: Boolean,
    searchQuery: String,
    folderPath: String,
    onClearFilters: () -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.VideoLibrary,
                contentDescription = null,
                tint = YouTubeTextSecondary.copy(alpha = 0.65f),
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (isSearching) "No matching videos" else "No videos found",
                style = MaterialTheme.typography.titleLarge,
                color = YouTubeTextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (searchQuery.isNotBlank()) {
                    "No visible videos match \"$searchQuery\"."
                } else if (isSearching) {
                    "No visible videos in the selected folder."
                } else {
                    "Accessible device videos will appear here automatically.\nYou can also store .mp4 + .jpg pairs in:\n$folderPath"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = YouTubeTextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = if (isSearching) onClearFilters else onRefreshClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = YouTubeRed,
                    contentColor = Color.White
                )
            ) {
                Text(if (isSearching) "Show All Folders" else "Scan Again")
            }
        }
    }
}
