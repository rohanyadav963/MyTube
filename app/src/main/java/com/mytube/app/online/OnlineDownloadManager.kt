package com.mytube.app.online

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import com.mytube.app.data.model.DownloadFormat
import com.mytube.app.data.model.OnlineStreamData
import com.mytube.app.data.repository.LocalMediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

/**
 * Optional one-tap downloader saving online streams directly into MyTube's existing offline folders:
 * - Video: Download/YouTube_Videos/<Title>.mp4 (+ matching .jpg thumbnail)
 * - Audio: Download/YouTube_Audio/<Title>.m4a/.mp3 (+ matching .jpg cover art)
 */
class OnlineDownloadManager(private val context: Context) {

    private val client get() = OkHttpDownloader.getInstance().okHttpClient

    suspend fun download(
        streamData: OnlineStreamData,
        format: DownloadFormat,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val downloadRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val targetDir = when (format) {
            DownloadFormat.VIDEO_MP4 -> File(downloadRoot, LocalMediaRepository.VIDEOS_FOLDER_NAME)
            DownloadFormat.AUDIO_ONLY -> File(downloadRoot, LocalMediaRepository.AUDIO_FOLDER_NAME)
        }
        if (!targetDir.exists()) targetDir.mkdirs()

        val safeBaseName = sanitizeFileName(streamData.title)
        val (streamUrl, ext) = when (format) {
            DownloadFormat.VIDEO_MP4 -> {
                val url = streamData.muxedStreamUrl
                    ?: streamData.adaptiveVideoStream?.url
                    ?: throw IllegalStateException("No downloadable video stream found.")
                url to "mp4"
            }

            DownloadFormat.AUDIO_ONLY -> {
                val audio = streamData.audioStream
                    ?: throw IllegalStateException("No downloadable audio stream found.")
                val audioExt = when {
                    audio.mimeType.contains("mpeg", ignoreCase = true) -> "mp3"
                    audio.mimeType.contains("webm", ignoreCase = true) -> "webm"
                    else -> "m4a"
                }
                audio.url to audioExt
            }
        }

        val mediaFile = uniqueFile(targetDir, safeBaseName, ext)
        val artworkFile = File(targetDir, "${mediaFile.nameWithoutExtension}.jpg")

        try {
            downloadUrlToFile(streamUrl, mediaFile, onProgress)

            // Download companion .jpg thumbnail / cover art best-effort
            val thumbUrl = streamData.thumbnailUrl
            if (!thumbUrl.isNullOrBlank()) {
                try {
                    downloadUrlToFile(thumbUrl, artworkFile) {}
                } catch (_: Exception) {
                    if (artworkFile.exists()) artworkFile.delete()
                }
            }

            val toScan = buildList {
                add(mediaFile.absolutePath)
                if (artworkFile.exists()) add(artworkFile.absolutePath)
            }.toTypedArray()

            MediaScannerConnection.scanFile(context, toScan, null, null)
            mediaFile
        } catch (t: Throwable) {
            if (mediaFile.exists()) mediaFile.delete()
            if (artworkFile.exists()) artworkFile.delete()
            throw t
        }
    }

    private suspend fun downloadUrlToFile(
        url: String,
        outputFile: File,
        onProgress: (Float) -> Unit
    ) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", OkHttpDownloader.USER_AGENT)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Download failed (HTTP ${response.code})")
            }
            val body = response.body ?: throw IllegalStateException("Empty server response")
            val totalBytes = body.contentLength()
            var copiedBytes = 0L
            var lastReported = 0f

            body.byteStream().use { input ->
                FileOutputStream(outputFile).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copiedBytes += read
                        if (totalBytes > 0L) {
                            val fraction = (copiedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            if (fraction - lastReported >= 0.02f || fraction >= 1f) {
                                lastReported = fraction
                                onProgress(fraction)
                            }
                        }
                    }
                    output.flush()
                }
            }
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|]"), "")
            .replace(Regex("\\s+"), "_")
            .trim('_')
            .take(80)
        return cleaned.ifEmpty { "MyTube_${System.currentTimeMillis()}" }
    }

    private fun uniqueFile(dir: File, baseName: String, extension: String): File {
        var candidate = File(dir, "$baseName.$extension")
        var index = 2
        while (candidate.exists()) {
            candidate = File(dir, "${baseName}_$index.$extension")
            index++
        }
        return candidate
    }
}
