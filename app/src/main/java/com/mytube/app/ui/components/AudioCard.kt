package com.mytube.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mytube.app.data.model.AudioItem
import com.mytube.app.ui.theme.DangerRed
import com.mytube.app.ui.theme.YouTubeBorder
import com.mytube.app.ui.theme.YouTubeRed
import com.mytube.app.ui.theme.YouTubeSurfaceVariant
import com.mytube.app.ui.theme.YouTubeTextPrimary
import com.mytube.app.ui.theme.YouTubeTextSecondary

@Composable
fun AudioCard(
    audio: AudioItem,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onAddToPlaylistClick: () -> Unit,
    onCompressClick: () -> Unit,
    onToggleHideClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (isActive) Color.White.copy(alpha = 0.08f) else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            AudioArtworkImage(
                coverArtPath = audio.coverArtPath,
                albumArtUri = audio.albumArtUri,
                contentDescription = audio.title,
                modifier = Modifier.fillMaxSize()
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
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = audio.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (isActive) YouTubeRed else YouTubeTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "${audio.artist} • ${audio.folderName} • ${audio.formattedDuration} • ${audio.formattedSize}",
                style = MaterialTheme.typography.bodySmall,
                color = YouTubeTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track actions",
                    tint = YouTubeTextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                modifier = Modifier.background(YouTubeSurfaceVariant)
            ) {
                DropdownMenuItem(
                    text = { Text("Add to playlist", color = YouTubeTextPrimary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = null,
                            tint = YouTubeTextPrimary
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onAddToPlaylistClick()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Compress audio", color = YouTubeTextPrimary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Compress,
                            contentDescription = null,
                            tint = YouTubeTextPrimary
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onCompressClick()
                    }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (audio.isHidden) "Unhide track" else "Hide from library",
                            color = YouTubeTextPrimary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (audio.isHidden) {
                                Icons.Rounded.Visibility
                            } else {
                                Icons.Rounded.VisibilityOff
                            },
                            contentDescription = null,
                            tint = YouTubeTextPrimary
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onToggleHideClick()
                    }
                )
                HorizontalDivider(color = YouTubeBorder)
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Delete from device",
                            color = DangerRed,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = DangerRed
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDeleteClick()
                    }
                )
            }
        }
    }
}
