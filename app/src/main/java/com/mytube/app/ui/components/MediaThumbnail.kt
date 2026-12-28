package com.mytube.app.ui.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.mytube.app.ui.theme.YouTubeSurfaceElevated
import com.mytube.app.ui.theme.YouTubeTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private object VideoFrameCache {
    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024 / 16).toInt().coerceIn(4_096, 24_576)
    val cache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
}

/**
 * Loads companion .jpg thumbnail via Coil when present, otherwise extracts & caches a lightweight
 * video frame off the main thread via MediaMetadataRetriever so all device videos show real previews.
 */
@Composable
fun VideoThumbnailImage(
    videoPath: String,
    thumbnailPath: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    fallbackIconSize: Dp = 44.dp
) {
    val context = LocalContext.current
    val companionFile = remember(thumbnailPath) {
        thumbnailPath?.let(::File)?.takeIf { it.exists() }
    }

    if (companionFile != null) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(companionFile)
                .crossfade(true)
                .build(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
        return
    }

    var extractedBitmap by remember(videoPath) {
        mutableStateOf(VideoFrameCache.cache.get(videoPath))
    }

    LaunchedEffect(videoPath) {
        if (extractedBitmap != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            val file = File(videoPath)
            if (!file.exists()) return@withContext null
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(videoPath)
                retriever.getScaledFrameAtTime(
                    1_000_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    480,
                    270
                ) ?: retriever.frameAtTime
            } catch (_: Exception) {
                null
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                    // Ignore
                }
            }
        }
        if (loaded != null) {
            VideoFrameCache.cache.put(videoPath, loaded)
            extractedBitmap = loaded
        }
    }

    if (extractedBitmap != null) {
        Image(
            bitmap = extractedBitmap!!.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(YouTubeSurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = YouTubeTextSecondary.copy(alpha = 0.6f),
                modifier = Modifier.size(fallbackIconSize)
            )
        }
    }
}

@Composable
fun AudioArtworkImage(
    coverArtPath: String?,
    albumArtUri: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    fallbackIconSize: Dp = 26.dp
) {
    val context = LocalContext.current
    val coverFile = remember(coverArtPath) {
        coverArtPath?.let(::File)?.takeIf { it.exists() }
    }
    val modelData: Any? = remember(coverFile, albumArtUri) {
        coverFile ?: albumArtUri?.let(Uri::parse)
    }

    if (modelData != null) {
        Box(
            modifier = modifier.background(YouTubeSurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = YouTubeTextSecondary.copy(alpha = 0.5f),
                modifier = Modifier.size(fallbackIconSize)
            )
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(modelData)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        Box(
            modifier = modifier.background(YouTubeSurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = YouTubeTextSecondary,
                modifier = Modifier.size(fallbackIconSize)
            )
        }
    }
}
