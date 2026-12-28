package com.mytube.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.mytube.app.data.local.SubscribedChannelEntity
import com.mytube.app.data.model.DownloadFormat
import com.mytube.app.data.model.OnlineSubTab
import com.mytube.app.data.model.OnlineUiState
import com.mytube.app.data.model.OnlineVideoItem
import com.mytube.app.ui.components.OnlineVideoCard
import com.mytube.app.ui.theme.YouTubeBorder
import com.mytube.app.ui.theme.YouTubeRed
import com.mytube.app.ui.theme.YouTubeSurfaceElevated
import com.mytube.app.ui.theme.YouTubeSurfaceVariant
import com.mytube.app.ui.theme.YouTubeTextPrimary
import com.mytube.app.ui.theme.YouTubeTextSecondary

@Composable
fun OnlineScreen(
    state: OnlineUiState,
    onSelectSubTab: (OnlineSubTab) -> Unit,
    onRefreshTrending: () -> Unit,
    onMusicQueryChange: (String) -> Unit,
    onSubmitMusicSearch: (String) -> Unit,
    onMusicTrackClick: (OnlineVideoItem) -> Unit,
    onRefreshSubscriptions: () -> Unit,
    onUnsubscribeChannel: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onVideoClick: (OnlineVideoItem) -> Unit,
    onDownloadClick: (OnlineVideoItem, DownloadFormat) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        // 4 Clean Sub-tabs: Trending | Music | Subs | Search
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OnlineSubTab.entries.forEach { subTab ->
                val selected = state.selectedSubTab == subTab
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (selected) YouTubeRed else YouTubeSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectSubTab(subTab) }
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (subTab == OnlineSubTab.SUBSCRIPTIONS && state.subscribedChannels.isNotEmpty()) {
                                "Subs (${state.subscribedChannels.size})"
                            } else {
                                subTab.label
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) Color.White else YouTubeTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Active download progress banner (non-blocking)
        state.activeDownload?.let { dl ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YouTubeSurfaceElevated)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (dl.errorMessage != null) {
                            "Download failed: ${dl.errorMessage}"
                        } else {
                            "Downloading: ${dl.title}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (dl.errorMessage != null) Color(0xFFFF4E45) else YouTubeTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (dl.isRunning) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${(dl.progressFraction * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = YouTubeRed
                        )
                    }
                }
                if (dl.isRunning) {
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { dl.progressFraction.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = YouTubeRed,
                        trackColor = Color.White.copy(alpha = 0.16f)
                    )
                }
            }
        }

        when (state.selectedSubTab) {
            OnlineSubTab.TRENDING -> TrendingSubTab(
                videos = state.trendingVideos,
                isLoading = state.isLoadingTrending,
                error = state.trendingError,
                onRefresh = onRefreshTrending,
                onVideoClick = onVideoClick,
                onDownloadClick = onDownloadClick,
                modifier = Modifier.weight(1f)
            )

            OnlineSubTab.MUSIC -> MusicOnlineSubTab(
                query = state.musicQuery,
                tracks = state.musicTracks,
                isLoading = state.isLoadingMusic,
                error = state.musicError,
                onQueryChange = onMusicQueryChange,
                onSubmitSearch = onSubmitMusicSearch,
                onTrackClick = onMusicTrackClick,
                onDownloadAudio = { track -> onDownloadClick(track, DownloadFormat.AUDIO_ONLY) },
                modifier = Modifier.weight(1f)
            )

            OnlineSubTab.SUBSCRIPTIONS -> SubscriptionsSubTab(
                channels = state.subscribedChannels,
                videos = state.subscriptionVideos,
                isLoading = state.isLoadingSubscriptions,
                error = state.subscriptionsError,
                onRefresh = onRefreshSubscriptions,
                onUnsubscribe = onUnsubscribeChannel,
                onVideoClick = onVideoClick,
                onDownloadClick = onDownloadClick,
                modifier = Modifier.weight(1f)
            )

            OnlineSubTab.SEARCH -> SearchSubTab(
                query = state.searchQuery,
                suggestions = state.searchSuggestions,
                results = state.searchResults,
                isSearching = state.isSearching,
                error = state.searchError,
                onQueryChange = onSearchQueryChange,
                onSubmitSearch = onSubmitSearch,
                onVideoClick = onVideoClick,
                onDownloadClick = onDownloadClick,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MusicOnlineSubTab(
    query: String,
    tracks: List<OnlineVideoItem>,
    isLoading: Boolean,
    error: String?,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onTrackClick: (OnlineVideoItem) -> Unit,
    onDownloadAudio: (OnlineVideoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val context = LocalContext.current

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(YouTubeSurfaceVariant)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = YouTubeTextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search YT Music songs (audio-only)...",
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
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            keyboardController?.hide()
                            onSubmitSearch(query)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.Close, "Clear", tint = YouTubeTextSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }

        when {
            isLoading && tracks.isEmpty() -> LoadingCenter("Loading YT Music...", Modifier.weight(1f))
            error != null && tracks.isEmpty() -> ErrorCenter(error, { onSubmitSearch(query) }, Modifier.weight(1f))
            tracks.isEmpty() -> ErrorCenter("No songs found. Try another search.", { onSubmitSearch(query) }, Modifier.weight(1f))
            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)
                ) {
                    item(key = "yt_music_hdr") {
                        Text(
                            text = "YT Music • Audio Stream • Background Play",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = YouTubeTextSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                    items(items = tracks, key = { "music_${it.url}" }) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTrackClick(track) }
                                .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(YouTubeSurfaceElevated)
                            ) {
                                if (!track.thumbnailUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(track.thumbnailUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = track.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = YouTubeTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${track.channelName} • ${track.formattedDuration}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = YouTubeTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDownloadAudio(track) }) {
                                Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Rounded.Download,
                                    contentDescription = "Download audio",
                                    tint = YouTubeTextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendingSubTab(
    videos: List<OnlineVideoItem>,
    isLoading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onVideoClick: (OnlineVideoItem) -> Unit,
    onDownloadClick: (OnlineVideoItem, DownloadFormat) -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        isLoading && videos.isEmpty() -> LoadingCenter("Loading India Trending...", modifier)
        error != null && videos.isEmpty() -> ErrorCenter(error, onRefresh, modifier)
        videos.isEmpty() -> ErrorCenter("No trending videos available.", onRefresh, modifier)
        else -> {
            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)
            ) {
                item(key = "trending_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Trending • India (IN) • Ad-Free",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = YouTubeTextSecondary
                        )
                        IconButton(onClick = onRefresh, modifier = Modifier.size(30.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh trending",
                                tint = YouTubeTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                if (isLoading) {
                    item(key = "trending_refresh_bar") {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = YouTubeRed,
                            trackColor = Color.Transparent
                        )
                    }
                }
                items(items = videos, key = { it.url }) { video ->
                    OnlineVideoCard(
                        video = video,
                        onClick = { onVideoClick(video) },
                        onDownloadClick = { format -> onDownloadClick(video, format) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SubscriptionsSubTab(
    channels: List<SubscribedChannelEntity>,
    videos: List<OnlineVideoItem>,
    isLoading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onUnsubscribe: (String) -> Unit,
    onVideoClick: (OnlineVideoItem) -> Unit,
    onDownloadClick: (OnlineVideoItem, DownloadFormat) -> Unit,
    modifier: Modifier = Modifier
) {
    if (channels.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Rounded.Subscriptions,
                    contentDescription = null,
                    tint = YouTubeTextSecondary.copy(alpha = 0.65f),
                    modifier = Modifier.size(56.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "No Subscriptions Yet",
                    style = MaterialTheme.typography.titleLarge,
                    color = YouTubeTextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Tap Subscribe on any online video to follow channels locally in Room without Google login.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = YouTubeTextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    val context = LocalContext.current
    Column(modifier = modifier.fillMaxSize()) {
        // Horizontal subscribed channels bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            channels.forEach { ch ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(68.dp)
                ) {
                    Box(modifier = Modifier.size(50.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(YouTubeSurfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!ch.avatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(ch.avatarUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = ch.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = ch.name.take(1).uppercase(),
                                    color = YouTubeTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .align(Alignment.TopEnd)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.78f))
                                .clickable { onUnsubscribe(ch.channelUrl) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Unsubscribe ${ch.name}",
                                tint = YouTubeTextSecondary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = ch.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = YouTubeTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        HorizontalDivider(color = YouTubeBorder, thickness = 0.5.dp)

        when {
            isLoading && videos.isEmpty() -> LoadingCenter("Loading subscribed uploads...", Modifier.weight(1f))
            error != null && videos.isEmpty() -> ErrorCenter(error, onRefresh, Modifier.weight(1f))
            videos.isEmpty() -> ErrorCenter("No recent uploads found. Pull to retry.", onRefresh, Modifier.weight(1f))
            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp)
                ) {
                    if (isLoading) {
                        item(key = "subs_loading_bar") {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(2.dp),
                                color = YouTubeRed,
                                trackColor = Color.Transparent
                            )
                        }
                    }
                    items(items = videos, key = { it.url }) { video ->
                        OnlineVideoCard(
                            video = video,
                            onClick = { onVideoClick(video) },
                            onDownloadClick = { format -> onDownloadClick(video, format) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSubTab(
    query: String,
    suggestions: List<String>,
    results: List<OnlineVideoItem>,
    isSearching: Boolean,
    error: String?,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onVideoClick: (OnlineVideoItem) -> Unit,
    onDownloadClick: (OnlineVideoItem, DownloadFormat) -> Unit,
    modifier: Modifier = Modifier
) {
    val keyboardController = LocalSoftwareKeyboardController.current

    Column(modifier = modifier.fillMaxSize()) {
        // Inline YouTube Search Box
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(YouTubeSurfaceVariant)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = YouTubeTextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search YouTube ad-free...",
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
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            keyboardController?.hide()
                            onSubmitSearch(query)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = YouTubeTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Autocomplete suggestions when typing & before results dominate
        if (suggestions.isNotEmpty() && !isSearching && results.isEmpty()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(items = suggestions, key = { it }) { suggestion ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                keyboardController?.hide()
                                onSubmitSearch(suggestion)
                            }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = YouTubeTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = suggestion,
                            style = MaterialTheme.typography.bodyMedium,
                            color = YouTubeTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else {
            when {
                isSearching -> LoadingCenter("Searching YouTube...", Modifier.weight(1f))
                error != null -> ErrorCenter(error, { onSubmitSearch(query) }, Modifier.weight(1f))
                results.isNotEmpty() -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp)
                    ) {
                        items(items = results, key = { it.url }) { video ->
                            OnlineVideoCard(
                                video = video,
                                onClick = { onVideoClick(video) },
                                onDownloadClick = { format -> onDownloadClick(video, format) }
                            )
                        }
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Type a video, song, or channel name to search and stream 100% ad-free.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = YouTubeTextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingCenter(label: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = YouTubeRed)
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = YouTubeTextSecondary)
        }
    }
}

@Composable
private fun ErrorCenter(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize().padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = YouTubeTextSecondary.copy(alpha = 0.7f),
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = YouTubeTextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed, contentColor = Color.White)
            ) {
                Text("Retry")
            }
        }
    }
}
