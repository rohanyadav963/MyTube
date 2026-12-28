package com.mytube.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mytube.app.ui.state.MainTab
import com.mytube.app.ui.theme.YouTubeBackground
import com.mytube.app.ui.theme.YouTubeRed
import com.mytube.app.ui.theme.YouTubeSurfaceVariant
import com.mytube.app.ui.theme.YouTubeTextPrimary
import com.mytube.app.ui.theme.YouTubeTextSecondary

@Composable
fun AppTopBar(
    selectedTab: MainTab,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isRefreshing: Boolean,
    onSearchExpandedChange: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor = if (selectedTab == MainTab.SYSTEM_AUDIO) Color.Transparent else YouTubeBackground

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(backgroundColor)
            .statusBarsPadding()
            .height(58.dp)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = isSearchExpanded,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
            label = "TopBarSearchTransition"
        ) { expanded ->
            if (expanded) {
                ExpandedSearchBar(
                    query = searchQuery,
                    placeholder = when (selectedTab) {
                        MainTab.ONLINE -> "Search YouTube..."
                        MainTab.SYSTEM_VIDEOS -> "Search videos by name or folder..."
                        MainTab.SYSTEM_AUDIO -> "Search music, artist, folder..."
                        MainTab.HIDDEN_MEDIA -> "Search hidden media..."
                        MainTab.MY_PLAYLISTS -> "Search playlists..."
                    },
                    onQueryChange = onSearchQueryChange,
                    onClose = { onSearchExpandedChange(false) }
                )
            } else {
                StandardTopBarContent(
                    selectedTab = selectedTab,
                    isRefreshing = isRefreshing,
                    onSearchClick = { onSearchExpandedChange(true) },
                    onRefreshClick = onRefreshClick
                )
            }
        }
    }
}

@Composable
private fun StandardTopBarContent(
    selectedTab: MainTab,
    isRefreshing: Boolean,
    onSearchClick: () -> Unit,
    onRefreshClick: () -> Unit
) {
    val isMusic = selectedTab == MainTab.SYSTEM_AUDIO
    val title = when (selectedTab) {
        MainTab.ONLINE -> "MyTube Online"
        MainTab.SYSTEM_VIDEOS -> "MyTube"
        MainTab.SYSTEM_AUDIO -> "MyTube Music"
        MainTab.HIDDEN_MEDIA -> "Hidden Media"
        MainTab.MY_PLAYLISTS -> "My Playlists"
    }

    val rotation = if (isRefreshing) {
        val infiniteTransition = rememberInfiniteTransition(label = "RefreshSpin")
        val angle by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "RefreshAngle"
        )
        angle
    } else {
        0f
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MyTubeLogo(isMusicMode = isMusic, size = 28.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.ExtraBold
                ),
                color = YouTubeTextPrimary
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onRefreshClick, enabled = !isRefreshing) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = if (selectedTab == MainTab.ONLINE) "Refresh online feed" else "Scan device media",
                    tint = YouTubeTextPrimary,
                    modifier = Modifier.rotate(rotation)
                )
            }
            if (selectedTab != MainTab.MY_PLAYLISTS && selectedTab != MainTab.ONLINE) {
                IconButton(onClick = onSearchClick) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = YouTubeTextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = {
            keyboardController?.hide()
            onClose()
        }) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Close search",
                tint = YouTubeTextPrimary
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(YouTubeSurfaceVariant)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = YouTubeTextSecondary
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.titleSmall.copy(color = YouTubeTextPrimary),
                cursorBrush = SolidColor(YouTubeRed),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
        }

        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear search",
                    tint = YouTubeTextPrimary
                )
            }
        } else {
            Spacer(modifier = Modifier.width(8.dp))
        }
    }
}
