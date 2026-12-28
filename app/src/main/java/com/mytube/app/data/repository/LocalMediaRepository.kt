package com.mytube.app.data.repository

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.mytube.app.data.model.AudioItem
import com.mytube.app.data.model.VideoItem
import com.mytube.app.data.preferences.HiddenMediaStore
import com.mytube.app.data.preferences.PlaybackProgressStore
import com.mytube.app.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class ScannedMediaLibrary(
    val allVideos: List<VideoItem>,
    val allAudios: List<AudioItem>,
    val videosFolderPath: String,
    val audioFolderPath: String,
    val compressedFolderPath: String
)

data class DeleteMediaResult(
    val deletedMedia: Boolean,
    val deletedArtwork: Boolean
) {
    val isSuccess: Boolean get() = deletedMedia
}

class LocalMediaRepository(
    private val context: Context,
    private val progressStore: PlaybackProgressStore,
    private val hiddenMediaStore: HiddenMediaStore
) {
    private val downloadRoot: File
        get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    private val videosDir: File
        get() = File(downloadRoot, VIDEOS_FOLDER_NAME)

    private val audioDir: File
        get() = File(downloadRoot, AUDIO_FOLDER_NAME)

    val compressedDir: File
        get() = File(downloadRoot, COMPRESSED_FOLDER_NAME)

    val videosFolderPath: String get() = videosDir.absolutePath
    val audioFolderPath: String get() = audioDir.absolutePath
    val compressedFolderPath: String get() = compressedDir.absolutePath

    suspend fun scanMediaLibrary(): ScannedMediaLibrary = withContext(Dispatchers.IO) {
        val progressMap = progressStore.getAllProgress()
        val hiddenPaths = hiddenMediaStore.getHiddenPaths()

        // LinkedHashMap keyed by canonical path prevents duplicate entries for the same physical file
        val videosByPath = LinkedHashMap<String, VideoItem>()
        val audiosByPath = LinkedHashMap<String, AudioItem>()

        // Cache sibling .jpg/.jpeg indices per folder so pairing is fast even on large libraries
        val imageIndexCache = mutableMapOf<String, Map<String, File>>()

        fun findCompanionArtwork(file: File): File? {
            val parent = file.parentFile ?: return null
            val parentKey = parent.absolutePath
            val index = imageIndexCache.getOrPut(parentKey) { buildImageIndex(parent) }
            return index[file.nameWithoutExtension.lowercase()]
        }

        // 1. Scan dedicated Download subfolders first (immediate visibility + companion .jpg support)
        scanDirectVideoFolder(videosDir, progressMap, hiddenPaths, ::findCompanionArtwork, videosByPath)
        scanDirectVideoFolder(compressedDir, progressMap, hiddenPaths, ::findCompanionArtwork, videosByPath)
        scanDirectAudioFolder(audioDir, hiddenPaths, ::findCompanionArtwork, audiosByPath)
        scanDirectAudioFolder(compressedDir, hiddenPaths, ::findCompanionArtwork, audiosByPath)

        // 2. Scan ALL accessible device videos via MediaStore (respects OS storage permissions)
        scanMediaStoreVideos(progressMap, hiddenPaths, ::findCompanionArtwork, videosByPath)

        // 3. Scan ALL accessible device audio via MediaStore (respects OS storage permissions)
        scanMediaStoreAudios(hiddenPaths, ::findCompanionArtwork, audiosByPath)

        val sortedVideos = videosByPath.values.sortedByDescending { it.lastModifiedMs }
        val sortedAudios = audiosByPath.values.sortedByDescending { it.lastModifiedMs }

        ScannedMediaLibrary(
            allVideos = sortedVideos,
            allAudios = sortedAudios,
            videosFolderPath = videosDir.absolutePath,
            audioFolderPath = audioDir.absolutePath,
            compressedFolderPath = compressedDir.absolutePath
        )
    }

    private fun scanDirectVideoFolder(
        folder: File,
        progressMap: Map<String, Long>,
        hiddenPaths: Set<String>,
        findArtwork: (File) -> File?,
        destination: MutableMap<String, VideoItem>
    ) {
        if (!folder.exists() || !folder.isDirectory) return
        val files = folder.listFiles() ?: return

        for (file in files) {
            if (!file.isFile) continue
            val ext = file.extension.lowercase()
            if (ext !in SUPPORTED_VIDEO_EXTENSIONS) continue

            val canonical = safeCanonicalPath(file)
            if (destination.containsKey(canonical)) continue

            val durationMs = extractDurationMs(file)
            val sizeBytes = file.length()
            val savedProgress = progressMap[canonical] ?: progressMap[file.absolutePath] ?: 0L
            val art = findArtwork(file)
            val parent = file.parentFile

            destination[canonical] = VideoItem(
                id = canonical,
                title = FormatUtils.cleanTitle(file.nameWithoutExtension),
                fileName = file.name,
                filePath = canonical,
                thumbnailPath = art?.absolutePath,
                durationMs = durationMs,
                formattedDuration = FormatUtils.formatDuration(durationMs),
                fileSizeBytes = sizeBytes,
                formattedSize = FormatUtils.formatFileSizeMb(sizeBytes),
                lastModifiedMs = file.lastModified(),
                watchProgressMs = savedProgress.coerceIn(0L, durationMs.coerceAtLeast(savedProgress)),
                folderName = parent?.name ?: "Videos",
                parentFolderPath = parent?.absolutePath ?: "",
                mimeType = mimeTypeForExtension(ext, isVideo = true),
                isHidden = canonical in hiddenPaths || file.absolutePath in hiddenPaths
            )
        }
    }

    private fun scanDirectAudioFolder(
        folder: File,
        hiddenPaths: Set<String>,
        findArtwork: (File) -> File?,
        destination: MutableMap<String, AudioItem>
    ) {
        if (!folder.exists() || !folder.isDirectory) return
        val files = folder.listFiles() ?: return

        for (file in files) {
            if (!file.isFile) continue
            val ext = file.extension.lowercase()
            if (ext !in SUPPORTED_AUDIO_EXTENSIONS) continue

            val canonical = safeCanonicalPath(file)
            if (destination.containsKey(canonical)) continue

            val metadata = extractAudioMetadata(file)
            val sizeBytes = file.length()
            val art = findArtwork(file)
            val parent = file.parentFile

            destination[canonical] = AudioItem(
                id = canonical,
                title = FormatUtils.cleanTitle(file.nameWithoutExtension),
                fileName = file.name,
                filePath = canonical,
                coverArtPath = art?.absolutePath,
                durationMs = metadata.durationMs,
                formattedDuration = FormatUtils.formatDuration(metadata.durationMs),
                fileSizeBytes = sizeBytes,
                formattedSize = FormatUtils.formatFileSizeMb(sizeBytes),
                lastModifiedMs = file.lastModified(),
                artist = metadata.artist,
                album = metadata.album,
                folderName = parent?.name ?: "Audio",
                parentFolderPath = parent?.absolutePath ?: "",
                mimeType = mimeTypeForExtension(ext, isVideo = false),
                isHidden = canonical in hiddenPaths || file.absolutePath in hiddenPaths
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun scanMediaStoreVideos(
        progressMap: Map<String, Long>,
        hiddenPaths: Set<String>,
        findArtwork: (File) -> File?,
        destination: MutableMap<String, VideoItem>
    ) {
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME
        )

        try {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
                val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val modifiedCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val path = if (dataCol >= 0) cursor.getString(dataCol) else null
                    if (path.isNullOrBlank()) continue

                    val file = File(path)
                    if (!file.exists() || !file.isFile || file.length() <= 0L) continue

                    val canonical = safeCanonicalPath(file)
                    if (destination.containsKey(canonical)) {
                        // Enrich existing entry with MediaStore ID if missing
                        val existing = destination[canonical]
                        if (existing != null && existing.mediaStoreId == null) {
                            destination[canonical] = existing.copy(mediaStoreId = mediaId)
                        }
                        continue
                    }

                    val rawDuration = if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                    val durationMs = if (rawDuration > 0L) rawDuration else extractDurationMs(file)
                    val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol).takeIf { it > 0L } ?: file.length() else file.length()
                    val modifiedMs = if (modifiedCol >= 0) cursor.getLong(modifiedCol) * 1000L else file.lastModified()
                    val displayName = (if (nameCol >= 0) cursor.getString(nameCol) else null) ?: file.name
                    val rawTitle = (if (titleCol >= 0) cursor.getString(titleCol) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: file.nameWithoutExtension
                    val bucket = (if (bucketCol >= 0) cursor.getString(bucketCol) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: file.parentFile?.name
                        ?: "Videos"
                    val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null)
                        ?: mimeTypeForExtension(file.extension.lowercase(), isVideo = true)

                    val savedProgress = progressMap[canonical] ?: progressMap[file.absolutePath] ?: 0L
                    val companionArt = findArtwork(file)

                    destination[canonical] = VideoItem(
                        id = canonical,
                        title = FormatUtils.cleanTitle(rawTitle),
                        fileName = displayName,
                        filePath = canonical,
                        thumbnailPath = companionArt?.absolutePath,
                        durationMs = durationMs,
                        formattedDuration = FormatUtils.formatDuration(durationMs),
                        fileSizeBytes = sizeBytes,
                        formattedSize = FormatUtils.formatFileSizeMb(sizeBytes),
                        lastModifiedMs = modifiedMs,
                        watchProgressMs = savedProgress.coerceIn(0L, durationMs.coerceAtLeast(savedProgress)),
                        folderName = bucket,
                        parentFolderPath = file.parentFile?.absolutePath ?: "",
                        mediaStoreId = mediaId,
                        mimeType = mime,
                        isHidden = canonical in hiddenPaths || file.absolutePath in hiddenPaths
                    )
                }
            }
        } catch (_: SecurityException) {
            // Respect OS storage permissions strictly
        } catch (_: Exception) {
            // Ignore provider query errors on custom ROMs
        }
    }

    @Suppress("DEPRECATION")
    private fun scanMediaStoreAudios(
        hiddenPaths: Set<String>,
        findArtwork: (File) -> File?,
        destination: MutableMap<String, AudioItem>
    ) {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.MIME_TYPE
        )

        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val modifiedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val path = if (dataCol >= 0) cursor.getString(dataCol) else null
                    if (path.isNullOrBlank()) continue

                    val file = File(path)
                    if (!file.exists() || !file.isFile || file.length() <= 0L) continue

                    // Filter out tiny system notification sounds/ringtones (< 15 KB & < 2s)
                    val rawDuration = if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                    val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol).takeIf { it > 0L } ?: file.length() else file.length()
                    if (rawDuration in 1L..1_500L && sizeBytes < 16_384L) continue

                    val canonical = safeCanonicalPath(file)
                    val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else -1L
                    val albumArtUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(ALBUM_ART_BASE_URI, albumId).toString()
                    } else {
                        null
                    }

                    if (destination.containsKey(canonical)) {
                        val existing = destination[canonical]
                        if (existing != null && (existing.mediaStoreId == null || existing.albumArtUri == null)) {
                            destination[canonical] = existing.copy(
                                mediaStoreId = existing.mediaStoreId ?: mediaId,
                                albumArtUri = existing.albumArtUri ?: albumArtUri
                            )
                        }
                        continue
                    }

                    val durationMs = if (rawDuration > 0L) rawDuration else extractDurationMs(file)
                    val modifiedMs = if (modifiedCol >= 0) cursor.getLong(modifiedCol) * 1000L else file.lastModified()
                    val displayName = (if (nameCol >= 0) cursor.getString(nameCol) else null) ?: file.name
                    val rawTitle = (if (titleCol >= 0) cursor.getString(titleCol) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: file.nameWithoutExtension
                    val artistRaw = if (artistCol >= 0) cursor.getString(artistCol) else null
                    val artist = artistRaw
                        ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                        ?: "Local Audio"
                    val albumRaw = if (albumCol >= 0) cursor.getString(albumCol) else null
                    val album = albumRaw
                        ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                        ?: ""
                    val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null)
                        ?: mimeTypeForExtension(file.extension.lowercase(), isVideo = false)
                    val companionArt = findArtwork(file)
                    val parent = file.parentFile

                    destination[canonical] = AudioItem(
                        id = canonical,
                        title = FormatUtils.cleanTitle(rawTitle),
                        fileName = displayName,
                        filePath = canonical,
                        coverArtPath = companionArt?.absolutePath,
                        durationMs = durationMs,
                        formattedDuration = FormatUtils.formatDuration(durationMs),
                        fileSizeBytes = sizeBytes,
                        formattedSize = FormatUtils.formatFileSizeMb(sizeBytes),
                        lastModifiedMs = modifiedMs,
                        artist = artist,
                        album = album,
                        folderName = parent?.name ?: "Audio",
                        parentFolderPath = parent?.absolutePath ?: "",
                        albumArtUri = albumArtUri,
                        mediaStoreId = mediaId,
                        mimeType = mime,
                        isHidden = canonical in hiddenPaths || file.absolutePath in hiddenPaths
                    )
                }
            }
        } catch (_: SecurityException) {
            // Respect OS storage permissions strictly
        } catch (_: Exception) {
            // Ignore provider query errors on custom ROMs
        }
    }

    private fun buildImageIndex(folder: File): Map<String, File> {
        if (!folder.exists() || !folder.isDirectory) return emptyMap()
        val files = folder.listFiles() ?: return emptyMap()
        val index = mutableMapOf<String, File>()
        for (file in files) {
            if (!file.isFile) continue
            val ext = file.extension.lowercase()
            if (ext == "jpg" || ext == "jpeg") {
                val key = file.nameWithoutExtension.lowercase()
                if (key !in index || ext == "jpg") {
                    index[key] = file
                }
            }
        }
        return index
    }

    private fun extractDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    private data class AudioMetadata(val durationMs: Long, val artist: String, val album: String)

    private fun extractAudioMetadata(file: File): AudioMetadata {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val duration = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
            val artist = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
                ?: "Local Audio"
            val album = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.takeIf { it.isNotBlank() }
                ?: ""
            AudioMetadata(durationMs = duration, artist = artist, album = album)
        } catch (_: Exception) {
            AudioMetadata(durationMs = 0L, artist = "Local Audio", album = "")
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    fun hideMedia(filePath: String) {
        hiddenMediaStore.hide(filePath)
    }

    fun unhideMedia(filePath: String) {
        hiddenMediaStore.unhide(filePath)
    }

    /**
     * Deletes both the media file and its companion .jpg thumbnail/cover art (if present).
     * Never called automatically when hiding or modifying playlists.
     */
    suspend fun deleteMediaAndArtwork(
        mediaPath: String,
        artworkPath: String?
    ): DeleteMediaResult = withContext(Dispatchers.IO) {
        val mediaFile = File(mediaPath)
        val pathsToRescan = mutableListOf(mediaPath)

        val deletedMedia = if (mediaFile.exists()) mediaFile.delete() else true
        var deletedArtwork = false

        if (artworkPath != null) {
            val artFile = File(artworkPath)
            if (artFile.exists()) {
                deletedArtwork = artFile.delete()
                pathsToRescan.add(artworkPath)
            }
        } else if (mediaFile.parentFile != null) {
            val siblingJpg = File(mediaFile.parentFile, "${mediaFile.nameWithoutExtension}.jpg")
            if (siblingJpg.exists()) {
                deletedArtwork = siblingJpg.delete()
                pathsToRescan.add(siblingJpg.absolutePath)
            }
        }

        if (deletedMedia) {
            progressStore.clearProgress(mediaPath)
            hiddenMediaStore.removeIfDeleted(mediaPath)
        }

        MediaScannerConnection.scanFile(
            context,
            pathsToRescan.toTypedArray(),
            null,
            null
        )

        DeleteMediaResult(
            deletedMedia = deletedMedia,
            deletedArtwork = deletedArtwork
        )
    }

    fun notifyMediaScanner(path: String) {
        MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
    }

    fun getAvailableBytes(dir: File = downloadRoot): Long {
        return try {
            if (!dir.exists()) dir.mkdirs()
            val stat = StatFs(dir.absolutePath)
            stat.availableBytes
        } catch (_: Exception) {
            Long.MAX_VALUE
        }
    }

    fun getVideoProgress(filePath: String): Long = progressStore.getProgress(filePath)

    fun saveVideoProgress(filePath: String, positionMs: Long, durationMs: Long) {
        progressStore.saveProgress(filePath, positionMs, durationMs)
    }

    private fun safeCanonicalPath(file: File): String {
        return try {
            file.canonicalPath
        } catch (_: Exception) {
            file.absolutePath
        }
    }

    private fun mimeTypeForExtension(ext: String, isVideo: Boolean): String {
        return if (isVideo) {
            when (ext) {
                "mp4", "m4v" -> "video/mp4"
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                "mov" -> "video/quicktime"
                "3gp" -> "video/3gpp"
                "avi" -> "video/x-msvideo"
                else -> "video/*"
            }
        } else {
            when (ext) {
                "mp3" -> "audio/mpeg"
                "m4a" -> "audio/mp4"
                "aac" -> "audio/aac"
                "wav" -> "audio/wav"
                "flac" -> "audio/flac"
                "ogg", "opus" -> "audio/ogg"
                else -> "audio/*"
            }
        }
    }

    companion object {
        const val VIDEOS_FOLDER_NAME = "YouTube_Videos"
        const val AUDIO_FOLDER_NAME = "YouTube_Audio"
        const val COMPRESSED_FOLDER_NAME = "MyTube_Compressed"
        private val ALBUM_ART_BASE_URI: Uri = Uri.parse("content://media/external/audio/albumart")
        private val SUPPORTED_VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "3gp", "m4v", "avi")
        private val SUPPORTED_AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus")
    }
}
