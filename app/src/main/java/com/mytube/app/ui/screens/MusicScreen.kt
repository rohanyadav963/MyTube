package com.mytube.app.ui.screens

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
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mytube.app.data.model.AudioItem
import com.mytube.app.ui.components.AudioCard
import com.mytube.app.ui.theme.YouTubeRed
import com.mytube.app.ui.theme.YouTubeSurfaceVariant
import com.mytube.app.ui.theme.YouTubeTextPrimary
import com.mytube.app.ui.theme.YouTubeTextSecondary

@Composable
fun MusicScreen(
    audios: List<AudioItem>,
    folders: List<String>,
    selectedFolder: String?,
    activeTrackId: String?,
    isPlaying: Boolean,
    searchQuery: String,
    audioFolderPath: String,
    onSelectFolder: (String?) -> Unit,
    onTrackClick: (AudioItem) -> Unit,
    onAddToPlaylist: (AudioItem) -> Unit,
    onCompressTrack: (AudioItem) -> Unit,
    onHideTrack: (AudioItem) -> Unit,
    onDeleteTrack: (AudioItem) -> Unit,
    onPlayAllClick: () -> Unit,
    onShufflePlayClick: () -> Unit,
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

        if (audios.isEmpty()) {
            EmptyMusicState(
                isSearching = searchQuery.isNotBlank() || selectedFolder != null,
                searchQuery = searchQuery,
                folderPath = audioFolderPath,
                onClearFilters = { onSelectFolder(null) },
                onRefreshClick = onRefreshClick,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp)
            ) {
                item(key = "music_actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = onPlayAllClick,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play all", fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            onClick = onShufflePlayClick,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = YouTubeSurfaceVariant.copy(alpha = 0.85f),
                                contentColor = YouTubeTextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Shuffle", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                item(key = "music_section_header") {
                    Text(
                        text = selectedFolder ?: "System Audio",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = YouTubeTextPrimary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp)
                    )
                }

                items(items = audios, key = { it.id }) { audio ->
                    AudioCard(
                        audio = audio,
                        isActive = audio.id == activeTrackId,
                        isPlaying = isPlaying && audio.id == activeTrackId,
                        onClick = { onTrackClick(audio) },
                        onAddToPlaylistClick = { onAddToPlaylist(audio) },
                        onCompressClick = { onCompressTrack(audio) },
                        onToggleHideClick = { onHideTrack(audio) },
                        onDeleteClick = { onDeleteTrack(audio) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyMusicState(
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
                imageVector = Icons.Rounded.LibraryMusic,
                contentDescription = null,
                tint = YouTubeTextSecondary.copy(alpha = 0.65f),
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (isSearching) "No matching tracks" else "No audio tracks found",
                style = MaterialTheme.typography.titleLarge,
                color = YouTubeTextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (searchQuery.isNotBlank()) {
                    "No visible tracks match \"$searchQuery\"."
                } else if (isSearching) {
                    "No visible tracks in the selected folder."
                } else {
                    "Accessible device audio files will appear here automatically.\nYou can also store .mp3 + .jpg pairs in:\n$folderPath"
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
