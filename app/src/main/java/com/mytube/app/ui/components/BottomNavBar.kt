package com.mytube.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mytube.app.ui.state.MainTab
import com.mytube.app.ui.theme.YouTubeBorder
import com.mytube.app.ui.theme.YouTubeRed
import com.mytube.app.ui.theme.YouTubeSurface
import com.mytube.app.ui.theme.YouTubeTextPrimary
import com.mytube.app.ui.theme.YouTubeTextSecondary

@Composable
fun MyTubeBottomNavBar(
    selectedTab: MainTab,
    videoCount: Int,
    musicCount: Int,
    hiddenCount: Int,
    playlistCount: Int,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(YouTubeSurface)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 0.5.dp, color = YouTubeBorder)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomNavItem(
                label = "Online",
                selected = selectedTab == MainTab.ONLINE,
                selectedIcon = Icons.Rounded.Explore,
                unselectedIcon = Icons.Outlined.Explore,
                selectedTint = YouTubeRed,
                onClick = { onSelectTab(MainTab.ONLINE) },
                modifier = Modifier.weight(1f)
            )
            BottomNavItem(
                label = if (videoCount > 0) "Videos ($videoCount)" else "Videos",
                selected = selectedTab == MainTab.SYSTEM_VIDEOS,
                selectedIcon = Icons.Rounded.PlayCircle,
                unselectedIcon = Icons.Outlined.PlayCircle,
                selectedTint = YouTubeRed,
                onClick = { onSelectTab(MainTab.SYSTEM_VIDEOS) },
                modifier = Modifier.weight(1f)
            )
            BottomNavItem(
                label = if (musicCount > 0) "Music ($musicCount)" else "Music",
                selected = selectedTab == MainTab.SYSTEM_AUDIO,
                selectedIcon = Icons.Rounded.MusicNote,
                unselectedIcon = Icons.Outlined.MusicNote,
                selectedTint = YouTubeRed,
                onClick = { onSelectTab(MainTab.SYSTEM_AUDIO) },
                modifier = Modifier.weight(1f)
            )
            BottomNavItem(
                label = if (hiddenCount > 0) "Hidden ($hiddenCount)" else "Hidden",
                selected = selectedTab == MainTab.HIDDEN_MEDIA,
                selectedIcon = Icons.Rounded.VisibilityOff,
                unselectedIcon = Icons.Outlined.VisibilityOff,
                selectedTint = YouTubeRed,
                onClick = { onSelectTab(MainTab.HIDDEN_MEDIA) },
                modifier = Modifier.weight(1f)
            )
            BottomNavItem(
                label = if (playlistCount > 0) "Lists ($playlistCount)" else "Lists",
                selected = selectedTab == MainTab.MY_PLAYLISTS,
                selectedIcon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                unselectedIcon = Icons.AutoMirrored.Outlined.PlaylistPlay,
                selectedTint = YouTubeRed,
                onClick = { onSelectTab(MainTab.MY_PLAYLISTS) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    selected: Boolean,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    selectedTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentColor = if (selected) YouTubeTextPrimary else YouTubeTextSecondary
    val iconTint = if (selected) selectedTint else YouTubeTextSecondary
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 6.dp, horizontal = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
