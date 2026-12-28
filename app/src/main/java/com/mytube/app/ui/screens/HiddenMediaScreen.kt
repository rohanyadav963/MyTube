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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mytube.app.data.model.AudioItem
import com.mytube.app.data.model.VideoItem
import com.mytube.app.ui.components.AudioCard
import com.mytube.app.ui.components.VideoCard
import com.mytube.app.ui.state.HiddenFilter
import com.mytube.app.ui.theme.YouTubeTextPrimary
import com.mytube.app.ui.theme.YouTubeTextSecondary

@Composable
fun HiddenMediaScreen(
    hiddenVideos: List<VideoItem>,
    hiddenAudios: List<AudioItem>,
    selectedFilter: HiddenFilter,
    activeAudioId: String?,
    isAudioPlaying: Boolean,
    searchQuery: String,
    onSelectFilter: (HiddenFilter) -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onAudioClick: (AudioItem) -> Unit,
    onAddVideoToPlaylist: (VideoItem) -> Unit,
    onAddAudioToPlaylist: (AudioItem) -> Unit,
    onCompressVideo: (VideoItem) -> Unit,
    onCompressAudio: (AudioItem) -> Unit,
    onUnhideVideo: (VideoItem) -> Unit,
    onUnhideAudio: (AudioItem) -> Unit,
    onDeleteVideo: (VideoItem) -> Unit,
    onDeleteAudio: (AudioItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChipPill(
                label = "All",
                selected = selectedFilter == HiddenFilter.ALL,
                onClick = { onSelectFilter(HiddenFilter.ALL) }
            )
            FilterChipPill(
                label = "Videos",
                selected = selectedFilter == HiddenFilter.VIDEOS,
                onClick = { onSelectFilter(HiddenFilter.VIDEOS) }
            )
            FilterChipPill(
                label = "Audio",
                selected = selectedFilter == HiddenFilter.AUDIO,
                onClick = { onSelectFilter(HiddenFilter.AUDIO) }
            )
        }

        if (hiddenVideos.isEmpty() && hiddenAudios.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.VisibilityOff,
                        contentDescription = null,
                        tint = YouTubeTextSecondary.copy(alpha = 0.65f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (searchQuery.isNotBlank()) "No matching hidden media" else "No hidden media",
                        style = MaterialTheme.typography.titleLarge,
                        color = YouTubeTextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Use the three-dot menu on any video or track to hide it from normal library sections. Original files are never deleted or moved.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = YouTubeTextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)
            ) {
                if (hiddenVideos.isNotEmpty()) {
                    item(key = "hidden_videos_header") {
                        Text(
                            text = "Hidden Videos (${hiddenVideos.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = YouTubeTextPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    items(items = hiddenVideos, key = { "hv_${it.id}" }) { video ->
                        VideoCard(
                            video = video,
                            onClick = { onVideoClick(video) },
                            onAddToPlaylistClick = { onAddVideoToPlaylist(video) },
                            onCompressClick = { onCompressVideo(video) },
                            onToggleHideClick = { onUnhideVideo(video) },
                            onDeleteClick = { onDeleteVideo(video) }
                        )
                    }
                }

                if (hiddenAudios.isNotEmpty()) {
                    item(key = "hidden_audio_header") {
                        Text(
                            text = "Hidden Audio (${hiddenAudios.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = YouTubeTextPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    items(items = hiddenAudios, key = { "ha_${it.id}" }) { audio ->
                        AudioCard(
                            audio = audio,
                            isActive = audio.id == activeAudioId,
                            isPlaying = isAudioPlaying && audio.id == activeAudioId,
                            onClick = { onAudioClick(audio) },
                            onAddToPlaylistClick = { onAddAudioToPlaylist(audio) },
                            onCompressClick = { onCompressAudio(audio) },
                            onToggleHideClick = { onUnhideAudio(audio) },
                            onDeleteClick = { onDeleteAudio(audio) }
                        )
                    }
                }
            }
        }
    }
}
