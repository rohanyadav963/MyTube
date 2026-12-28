package com.mytube.app.media

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.view.Surface
import com.mytube.app.data.model.CompressionQuality
import com.mytube.app.data.model.CompressionResult
import com.mytube.app.data.model.CompressionTarget
import com.mytube.app.data.model.MediaType
import com.mytube.app.data.repository.LocalMediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.roundToInt

/**
 * Real on-device video and audio compression engine built strictly on Android SDK APIs
 * (MediaExtractor, MediaCodec, MediaMuxer, EGL14/GLES20) with zero extra dependencies.
 *
 * Original files are NEVER overwritten or deleted.
 */
class MediaCompressor(private val context: Context) {

    suspend fun compress(
        target: CompressionTarget,
        quality: CompressionQuality,
        customOutputTreeUri: Uri?,
        customOutputFolderLabel: String?,
        onProgress: (Float, String) -> Unit
    ): CompressionResult = withContext(Dispatchers.IO) {
        val sourceFile = File(target.mediaPath)
        if (!sourceFile.exists() || !sourceFile.isFile) {
            throw IllegalStateException("Original file is no longer accessible.")
        }

        val defaultDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            LocalMediaRepository.COMPRESSED_FOLDER_NAME
        )
        if (!defaultDir.exists()) defaultDir.mkdirs()

        // Verify available disk space before starting
        val requiredBytes = if (quality.isLossless) {
            sourceFile.length() + MIN_FREE_BUFFER_BYTES
        } else {
            (sourceFile.length() / 2L).coerceAtLeast(25L * 1024L * 1024L) + MIN_FREE_BUFFER_BYTES
        }
        val checkDir = if (customOutputTreeUri != null) context.cacheDir else defaultDir
        val availableBytes = availableBytesIn(checkDir)
        if (availableBytes < requiredBytes) {
            throw IllegalStateException(
                "Insufficient storage space. Please free up space and try again."
            )
        }

        val extension = if (target.mediaType == MediaType.VIDEO) "mp4" else "m4a"
        val baseName = sourceFile.nameWithoutExtension
        val outputFileName = if (customOutputTreeUri != null) {
            "${baseName}_${quality.fileSuffix}_${System.currentTimeMillis() % 10000}.$extension"
        } else {
            uniqueFile(defaultDir, "${baseName}_${quality.fileSuffix}", extension).name
        }

        val workingOutputFile = if (customOutputTreeUri != null) {
            File(context.cacheDir, "tmp_$outputFileName")
        } else {
            File(defaultDir, outputFileName)
        }

        if (workingOutputFile.exists()) workingOutputFile.delete()

        var note: String? = null
        var wasStreamCopied = false

        try {
            when (target.mediaType) {
                MediaType.VIDEO -> {
                    if (quality == CompressionQuality.LOSSLESS_REMUX) {
                        onProgress(0.05f, "Remuxing video stream losslessly...")
                        remuxMediaLosslessly(
                            sourcePath = sourceFile.absolutePath,
                            outputPath = workingOutputFile.absolutePath,
                            totalDurationMs = target.durationMs,
                            includeVideo = true,
                            onProgress = onProgress
                        )
                        wasStreamCopied = true
                        note = "Stream-copied without re-encoding (original video/audio quality preserved)."
                    } else {
                        onProgress(0.04f, "Preparing H.264 encoder...")
                        transcodeVideo(
                            sourcePath = sourceFile.absolutePath,
                            outputPath = workingOutputFile.absolutePath,
                            totalDurationMs = target.durationMs,
                            quality = quality,
                            onProgress = onProgress
                        )
                        note = "Re-encoded video with H.264 (${quality.displayName}). Audio stream preserved."
                    }
                }

                MediaType.AUDIO -> {
                    if (quality == CompressionQuality.LOSSLESS_REMUX) {
                        val audioMime = detectFirstTrackMime(sourceFile.absolutePath, "audio/")
                        if (audioMime != "audio/mp4a-latm") {
                            throw IllegalStateException(
                                "Lossless MP4 remux is only supported for AAC/M4A audio. " +
                                    "For already-lossy ${sourceFile.extension.uppercase()} files, choose High, Balanced, or Compact AAC."
                            )
                        }
                        onProgress(0.05f, "Remuxing audio stream losslessly...")
                        remuxMediaLosslessly(
                            sourcePath = sourceFile.absolutePath,
                            outputPath = workingOutputFile.absolutePath,
                            totalDurationMs = target.durationMs,
                            includeVideo = false,
                            onProgress = onProgress
                        )
                        wasStreamCopied = true
                        note = "Stream-copied AAC audio losslessly without re-encoding."
                    } else {
                        onProgress(0.05f, "Preparing AAC-LC encoder...")
                        transcodeAudioToAac(
                            sourcePath = sourceFile.absolutePath,
                            outputPath = workingOutputFile.absolutePath,
                            totalDurationMs = target.durationMs,
                            targetBitrateBps = quality.audioBitrateBps,
                            onProgress = onProgress
                        )
                        note = "Compressed to AAC-LC (${quality.audioBitrateBps / 1000} kbps) .m4a."
                    }
                }
            }

            if (!workingOutputFile.exists() || workingOutputFile.length() == 0L) {
                throw IllegalStateException("Compression produced an empty file.")
            }

            // If user selected a custom SAF directory, copy the completed file there
            var finalPath: String? = workingOutputFile.absolutePath
            var finalUri: Uri? = Uri.fromFile(workingOutputFile)
            var finalFolderLabel = "Download/${LocalMediaRepository.COMPRESSED_FOLDER_NAME}"
            val finalSize = workingOutputFile.length()

            if (customOutputTreeUri != null) {
                onProgress(0.97f, "Saving to selected folder...")
                val mime = if (target.mediaType == MediaType.VIDEO) "video/mp4" else "audio/mp4"
                val docUri = createAndCopyToTreeUri(
                    treeUri = customOutputTreeUri,
                    sourceFile = workingOutputFile,
                    displayName = outputFileName,
                    mimeType = mime
                )
                workingOutputFile.delete()
                finalPath = null
                finalUri = docUri
                finalFolderLabel = customOutputFolderLabel ?: "Selected folder"
            } else {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(workingOutputFile.absolutePath),
                    null,
                    null
                )
            }

            onProgress(1f, "Complete")

            CompressionResult(
                originalPath = sourceFile.absolutePath,
                outputPath = finalPath,
                outputUri = finalUri,
                outputFileName = outputFileName,
                outputFolderLabel = finalFolderLabel,
                mediaType = target.mediaType,
                quality = quality,
                originalSizeBytes = sourceFile.length(),
                compressedSizeBytes = finalSize,
                wasStreamCopied = wasStreamCopied,
                note = note
            )
        } catch (t: Throwable) {
            if (workingOutputFile.exists()) {
                workingOutputFile.delete()
            }
            throw t
        }
    }

    private suspend fun remuxMediaLosslessly(
        sourcePath: String,
        outputPath: String,
        totalDurationMs: Long,
        includeVideo: Boolean,
        onProgress: (Float, String) -> Unit
    ) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(sourcePath)
            muxer = MediaMuxer(outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val trackIndexMap = mutableMapOf<Int, Int>()
            var maxBufferSize = 256 * 1024
            var rotation = 0

            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                val isVideoTrack = mime.startsWith("video/")
                val isAudioTrack = mime.startsWith("audio/")

                val supported = when {
                    includeVideo && isVideoTrack -> mime in MP4_COMPATIBLE_VIDEO_MIMES
                    isAudioTrack -> mime in MP4_COMPATIBLE_AUDIO_MIMES
                    else -> false
                }
                if (!supported) continue

                if (isVideoTrack && format.containsKey(MediaFormat.KEY_ROTATION)) {
                    rotation = format.getInteger(MediaFormat.KEY_ROTATION)
                }
                if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    maxBufferSize = maxOf(maxBufferSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                }
                extractor.selectTrack(i)
                trackIndexMap[i] = muxer.addTrack(format)
            }

            if (trackIndexMap.isEmpty()) {
                throw IllegalStateException("This file's codec cannot be losslessly remuxed into MP4.")
            }
            if (rotation != 0) {
                muxer.setOrientationHint(rotation)
            }

            muxer.start()

            val buffer = ByteBuffer.allocate(maxBufferSize.coerceAtLeast(256 * 1024))
            val bufferInfo = MediaCodec.BufferInfo()
            val durationUs = (totalDurationMs * 1000L).coerceAtLeast(1L)
            var lastReport = 0f

            while (true) {
                currentCoroutineContext().ensureActive()
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) break

                bufferInfo.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                bufferInfo.flags = extractor.sampleFlags
                val sourceTrack = extractor.sampleTrackIndex
                val destTrack = trackIndexMap[sourceTrack]
                if (destTrack != null) {
                    muxer.writeSampleData(destTrack, buffer, bufferInfo)
                    if (totalDurationMs > 0L) {
                        val p = (bufferInfo.presentationTimeUs.toFloat() / durationUs.toFloat())
                            .coerceIn(0.05f, 0.96f)
                        if (p - lastReport >= 0.02f) {
                            lastReport = p
                            onProgress(p, "Remuxing ${(p * 100).roundToInt()}%...")
                        }
                    }
                }
                extractor.advance()
            }
        } finally {
            try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private suspend fun transcodeVideo(
        sourcePath: String,
        outputPath: String,
        totalDurationMs: Long,
        quality: CompressionQuality,
        onProgress: (Float, String) -> Unit
    ) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: CodecInputSurface? = null
        var outputSurface: CodecOutputSurface? = null

        try {
            videoExtractor.setDataSource(sourcePath)
            val videoTrackIndex = findTrackIndex(videoExtractor, "video/")
                ?: throw IllegalStateException("No supported video track found in this file.")
            val srcVideoFormat = videoExtractor.getTrackFormat(videoTrackIndex)
            val srcVideoMime = srcVideoFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalStateException("Unknown video format.")

            val srcWidth = srcVideoFormat.getInteger(MediaFormat.KEY_WIDTH)
            val srcHeight = srcVideoFormat.getInteger(MediaFormat.KEY_HEIGHT)
            val rotation = if (srcVideoFormat.containsKey(MediaFormat.KEY_ROTATION)) {
                srcVideoFormat.getInteger(MediaFormat.KEY_ROTATION)
            } else {
                0
            }
            val srcFps = if (srcVideoFormat.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                srcVideoFormat.getInteger(MediaFormat.KEY_FRAME_RATE).coerceIn(15, 60)
            } else {
                30
            }
            val durationUs = if (srcVideoFormat.containsKey(MediaFormat.KEY_DURATION)) {
                srcVideoFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                (totalDurationMs * 1000L).coerceAtLeast(1L)
            }

            val (outWidth, outHeight) = computeTargetDimensions(srcWidth, srcHeight, quality.videoMaxDimension)
            val targetBitrate = if (srcVideoFormat.containsKey(MediaFormat.KEY_BIT_RATE)) {
                val srcBitrate = srcVideoFormat.getInteger(MediaFormat.KEY_BIT_RATE)
                if (srcBitrate > 0) minOf(srcBitrate, quality.videoBitrateBps) else quality.videoBitrateBps
            } else {
                quality.videoBitrateBps
            }

            val encFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outWidth, outHeight).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, srcFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }

            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = CodecInputSurface(encoder.createInputSurface())
            inputSurface.makeCurrent()
            encoder.start()

            outputSurface = CodecOutputSurface()
            decoder = MediaCodec.createDecoderByType(srcVideoMime)
            decoder.configure(srcVideoFormat, outputSurface.surface, null, 0)
            decoder.start()

            videoExtractor.selectTrack(videoTrackIndex)

            // Prepare optional audio stream copy track
            audioExtractor.setDataSource(sourcePath)
            val audioTrackIndex = findTrackIndex(audioExtractor, "audio/")
            var audioFormatToMux: MediaFormat? = null
            if (audioTrackIndex != null) {
                val fmt = audioExtractor.getTrackFormat(audioTrackIndex)
                val mime = fmt.getString(MediaFormat.KEY_MIME)
                if (mime != null && mime in MP4_COMPATIBLE_AUDIO_MIMES) {
                    audioExtractor.selectTrack(audioTrackIndex)
                    audioFormatToMux = fmt
                }
            }

            muxer = MediaMuxer(outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (rotation != 0) muxer.setOrientationHint(rotation)

            var muxerStarted = false
            var outVideoTrack = -1
            var outAudioTrack = -1

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var decoderDone = false
            var encoderDone = false
            var lastProgressReported = 0f

            while (!encoderDone) {
                currentCoroutineContext().ensureActive()

                // Feed decoder input
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = videoExtractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(
                                    inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(
                                    inIdx, 0, sampleSize, videoExtractor.sampleTime, 0
                                )
                                videoExtractor.advance()
                            }
                        }
                    }
                }

                // Drain decoder -> render onto encoder Surface
                if (!decoderDone) {
                    val outIdx = decoder.dequeueOutputBuffer(decInfo, TIMEOUT_US)
                    if (outIdx >= 0) {
                        val doRender = decInfo.size != 0
                        decoder.releaseOutputBuffer(outIdx, doRender)
                        if (doRender) {
                            outputSurface.awaitNewImage()
                            outputSurface.drawImage()
                            inputSurface.setPresentationTime(decInfo.presentationTimeUs * 1000L)
                            inputSurface.swapBuffers()
                        }
                        if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            encoder.signalEndOfInputStream()
                            decoderDone = true
                        }
                    }
                }

                // Drain encoder -> muxer
                var encOutIdx = encoder.dequeueOutputBuffer(encInfo, TIMEOUT_US)
                while (encOutIdx != MediaCodec.INFO_TRY_AGAIN_LATER) {
                    when {
                        encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) {
                                throw IllegalStateException("Encoder output format changed twice.")
                            }
                            outVideoTrack = muxer.addTrack(encoder.outputFormat)
                            if (audioFormatToMux != null) {
                                outAudioTrack = muxer.addTrack(audioFormatToMux)
                            }
                            muxer.start()
                            muxerStarted = true
                        }

                        encOutIdx >= 0 -> {
                            val encodedData = encoder.getOutputBuffer(encOutIdx)
                            if (encodedData != null && encInfo.size > 0 &&
                                (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                                muxerStarted
                            ) {
                                encodedData.position(encInfo.offset)
                                encodedData.limit(encInfo.offset + encInfo.size)
                                muxer.writeSampleData(outVideoTrack, encodedData, encInfo)

                                val p = (encInfo.presentationTimeUs.toFloat() / durationUs.toFloat())
                                    .coerceIn(0.05f, 0.90f)
                                if (p - lastProgressReported >= 0.02f) {
                                    lastProgressReported = p
                                    onProgress(p, "Compressing video ${(p * 100).roundToInt()}%...")
                                }
                            }
                            encoder.releaseOutputBuffer(encOutIdx, false)
                            if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                encoderDone = true
                                break
                            }
                        }
                    }
                    encOutIdx = encoder.dequeueOutputBuffer(encInfo, 0L)
                }
            }

            // Stream-copy audio samples after video so A/V presentation timestamps align seamlessly
            if (muxerStarted && outAudioTrack >= 0) {
                onProgress(0.92f, "Copying audio track...")
                val audioBuffer = ByteBuffer.allocate(256 * 1024)
                val audioInfo = MediaCodec.BufferInfo()
                while (true) {
                    currentCoroutineContext().ensureActive()
                    audioInfo.offset = 0
                    audioInfo.size = audioExtractor.readSampleData(audioBuffer, 0)
                    if (audioInfo.size < 0) break
                    audioInfo.presentationTimeUs = audioExtractor.sampleTime.coerceAtLeast(0L)
                    audioInfo.flags = audioExtractor.sampleFlags
                    muxer.writeSampleData(outAudioTrack, audioBuffer, audioInfo)
                    audioExtractor.advance()
                }
            }
        } finally {
            try { outputSurface?.release() } catch (_: Exception) {}
            try { inputSurface?.release() } catch (_: Exception) {}
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { videoExtractor.release() } catch (_: Exception) {}
            try { audioExtractor.release() } catch (_: Exception) {}
        }
    }

    private suspend fun transcodeAudioToAac(
        sourcePath: String,
        outputPath: String,
        totalDurationMs: Long,
        targetBitrateBps: Int,
        onProgress: (Float, String) -> Unit
    ) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null

        try {
            extractor.setDataSource(sourcePath)
            val audioTrackIndex = findTrackIndex(extractor, "audio/")
                ?: throw IllegalStateException("No supported audio track found.")
            val srcFormat = extractor.getTrackFormat(audioTrackIndex)
            val srcMime = srcFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalStateException("Unknown audio format.")
            val sampleRate = if (srcFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                srcFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8_000, 48_000)
            } else {
                44_100
            }
            val channels = if (srcFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                srcFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else {
                2
            }
            val durationUs = if (srcFormat.containsKey(MediaFormat.KEY_DURATION)) {
                srcFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                (totalDurationMs * 1000L).coerceAtLeast(1L)
            }

            extractor.selectTrack(audioTrackIndex)

            decoder = MediaCodec.createDecoderByType(srcMime)
            decoder.configure(srcFormat, null, null, 0)
            decoder.start()

            val encFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, targetBitrateBps)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            muxer = MediaMuxer(outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var muxerTrack = -1
            var muxerStarted = false

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var decoderDone = false
            var encoderDone = false
            var lastProgress = 0f

            while (!encoderDone) {
                currentCoroutineContext().ensureActive()

                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val buf = decoder.getInputBuffer(inIdx)
                        if (buf != null) {
                            val size = extractor.readSampleData(buf, 0)
                            if (size < 0) {
                                decoder.queueInputBuffer(
                                    inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                // Feed encoder from decoder PCM output
                if (!decoderDone) {
                    val decOutIdx = decoder.dequeueOutputBuffer(decInfo, TIMEOUT_US)
                    if (decOutIdx >= 0) {
                        val pcmBuf = decoder.getOutputBuffer(decOutIdx)
                        val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0

                        if (pcmBuf != null && decInfo.size > 0) {
                            pcmBuf.position(decInfo.offset)
                            pcmBuf.limit(decInfo.offset + decInfo.size)
                            val remainingData = ByteArray(decInfo.size)
                            pcmBuf.get(remainingData)

                            var chunkOffset = 0
                            while (chunkOffset < remainingData.size) {
                                val encInIdx = encoder.dequeueInputBuffer(TIMEOUT_US)
                                if (encInIdx >= 0) {
                                    val encInBuf = encoder.getInputBuffer(encInIdx)
                                    if (encInBuf != null) {
                                        encInBuf.clear()
                                        val copyLen = minOf(encInBuf.remaining(), remainingData.size - chunkOffset)
                                        encInBuf.put(remainingData, chunkOffset, copyLen)
                                        encoder.queueInputBuffer(
                                            encInIdx, 0, copyLen, decInfo.presentationTimeUs, 0
                                        )
                                        chunkOffset += copyLen
                                    }
                                }
                                drainAudioEncoder(
                                    encoder = encoder,
                                    muxer = muxer,
                                    encInfo = encInfo,
                                    durationUs = durationUs,
                                    getMuxerStarted = { muxerStarted },
                                    onTrackReady = { format ->
                                        muxerTrack = muxer.addTrack(format)
                                        muxer.start()
                                        muxerStarted = true
                                    },
                                    getTrackIndex = { muxerTrack },
                                    onEos = { encoderDone = true },
                                    onProgressUpdate = { p ->
                                        if (p - lastProgress >= 0.02f) {
                                            lastProgress = p
                                            onProgress(p, "Compressing audio ${(p * 100).roundToInt()}%...")
                                        }
                                    }
                                )
                            }
                        }

                        decoder.releaseOutputBuffer(decOutIdx, false)
                        if (isEos) {
                            var queuedEos = false
                            while (!queuedEos) {
                                val encInIdx = encoder.dequeueInputBuffer(TIMEOUT_US)
                                if (encInIdx >= 0) {
                                    encoder.queueInputBuffer(
                                        encInIdx, 0, 0, decInfo.presentationTimeUs,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    queuedEos = true
                                }
                            }
                            decoderDone = true
                        }
                    }
                }

                drainAudioEncoder(
                    encoder = encoder,
                    muxer = muxer,
                    encInfo = encInfo,
                    durationUs = durationUs,
                    getMuxerStarted = { muxerStarted },
                    onTrackReady = { format ->
                        muxerTrack = muxer.addTrack(format)
                        muxer.start()
                        muxerStarted = true
                    },
                    getTrackIndex = { muxerTrack },
                    onEos = { encoderDone = true },
                    onProgressUpdate = { p ->
                        if (p - lastProgress >= 0.02f) {
                            lastProgress = p
                            onProgress(p, "Compressing audio ${(p * 100).roundToInt()}%...")
                        }
                    }
                )
            }
        } finally {
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun drainAudioEncoder(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        encInfo: MediaCodec.BufferInfo,
        durationUs: Long,
        getMuxerStarted: () -> Boolean,
        onTrackReady: (MediaFormat) -> Unit,
        getTrackIndex: () -> Int,
        onEos: () -> Unit,
        onProgressUpdate: (Float) -> Unit
    ) {
        var encOutIdx = encoder.dequeueOutputBuffer(encInfo, 0L)
        while (encOutIdx != MediaCodec.INFO_TRY_AGAIN_LATER) {
            when {
                encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!getMuxerStarted()) {
                        onTrackReady(encoder.outputFormat)
                    }
                }
                encOutIdx >= 0 -> {
                    val outBuf = encoder.getOutputBuffer(encOutIdx)
                    if (outBuf != null && encInfo.size > 0 &&
                        (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                        getMuxerStarted()
                    ) {
                        outBuf.position(encInfo.offset)
                        outBuf.limit(encInfo.offset + encInfo.size)
                        muxer.writeSampleData(getTrackIndex(), outBuf, encInfo)
                        val p = (encInfo.presentationTimeUs.toFloat() / durationUs.toFloat())
                            .coerceIn(0.05f, 0.96f)
                        onProgressUpdate(p)
                    }
                    encoder.releaseOutputBuffer(encOutIdx, false)
                    if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        onEos()
                        return
                    }
                }
            }
            encOutIdx = encoder.dequeueOutputBuffer(encInfo, 0L)
        }
    }

    private fun createAndCopyToTreeUri(
        treeUri: Uri,
        sourceFile: File,
        displayName: String,
        mimeType: String
    ): Uri {
        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        val createdUri = DocumentsContract.createDocument(
            context.contentResolver,
            parentDocUri,
            mimeType,
            displayName
        ) ?: throw IllegalStateException("Could not create output file in selected folder.")

        context.contentResolver.openOutputStream(createdUri)?.use { out ->
            FileInputStream(sourceFile).use { input ->
                input.copyTo(out, bufferSize = 64 * 1024)
            }
        } ?: throw IllegalStateException("Could not open output stream for selected folder.")

        return createdUri
    }

    private fun computeTargetDimensions(srcWidth: Int, srcHeight: Int, maxDim: Int): Pair<Int, Int> {
        if (maxDim <= 0) return makeEven(srcWidth) to makeEven(srcHeight)
        val longest = maxOf(srcWidth, srcHeight)
        if (longest <= maxDim) return makeEven(srcWidth) to makeEven(srcHeight)
        val scale = maxDim.toFloat() / longest.toFloat()
        return makeEven((srcWidth * scale).roundToInt()) to makeEven((srcHeight * scale).roundToInt())
    }

    private fun makeEven(value: Int): Int {
        val even = if (value % 2 == 0) value else value - 1
        return even.coerceAtLeast(16)
    }

    private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(mimePrefix)) return i
        }
        return null
    }

    private fun detectFirstTrackMime(path: String, mimePrefix: String): String? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(path)
            val idx = findTrackIndex(extractor, mimePrefix) ?: return null
            extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME)
        } catch (_: Exception) {
            null
        } finally {
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun uniqueFile(dir: File, baseName: String, extension: String): File {
        var candidate = File(dir, "$baseName.$extension")
        var counter = 2
        while (candidate.exists()) {
            candidate = File(dir, "${baseName}_$counter.$extension")
            counter++
        }
        return candidate
    }

    private fun availableBytesIn(dir: File): Long {
        return try {
            StatFs(dir.absolutePath).availableBytes
        } catch (_: Exception) {
            Long.MAX_VALUE
        }
    }

    /**
     * Lightweight EGL14 wrapper around MediaCodec's input Surface.
     */
    private class CodecInputSurface(private var surface: Surface?) {
        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

        init {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(eglDisplay != EGL14.EGL_NO_DISPLAY) { "Unable to get EGL14 display." }
            val version = IntArray(2)
            check(EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
                "Unable to initialize EGL14."
            }
            val attribList = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            check(EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, configs.size, numConfigs, 0)) {
                "Unable to find RGB888+recordable ES2 EGL config."
            }
            val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            check(EGL14.eglGetError() == EGL14.EGL_SUCCESS) { "eglCreateContext failed." }
            val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], surface, surfaceAttribs, 0)
            check(EGL14.eglGetError() == EGL14.EGL_SUCCESS) { "eglCreateWindowSurface failed." }
        }

        fun makeCurrent() {
            check(EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                "eglMakeCurrent failed."
            }
        }

        fun swapBuffers(): Boolean = EGL14.eglSwapBuffers(eglDisplay, eglSurface)

        fun setPresentationTime(nsecs: Long) {
            EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, nsecs)
        }

        fun release() {
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                EGL14.eglDestroySurface(eglDisplay, eglSurface)
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                EGL14.eglReleaseThread()
                EGL14.eglTerminate(eglDisplay)
            }
            surface?.release()
            surface = null
            eglDisplay = EGL14.EGL_NO_DISPLAY
            eglContext = EGL14.EGL_NO_CONTEXT
            eglSurface = EGL14.EGL_NO_SURFACE
        }

        companion object {
            private const val EGL_RECORDABLE_ANDROID = 0x3142
        }
    }

    /**
     * Minimal GLES20 SurfaceTexture renderer copying decoded video frames onto the encoder Surface.
     */
    private class CodecOutputSurface : SurfaceTexture.OnFrameAvailableListener {
        private val frameSync = Object()
        private var frameAvailable = false

        private val mvpMatrix = FloatArray(16)
        private val stMatrix = FloatArray(16)
        private val triangleVertices: FloatBuffer
        private var program = 0
        private var textureId = 0
        private var mvpHandle = 0
        private var stHandle = 0
        private var posHandle = 0
        private var texHandle = 0

        private var surfaceTexture: SurfaceTexture
        var surface: Surface
            private set

        init {
            triangleVertices = ByteBuffer.allocateDirect(VERTICES.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(VERTICES)
                    position(0)
                }
            Matrix.setIdentityM(stMatrix, 0)
            Matrix.setIdentityM(mvpMatrix, 0)
            setupGl()
            surfaceTexture = SurfaceTexture(textureId)
            surfaceTexture.setOnFrameAvailableListener(this)
            surface = Surface(surfaceTexture)
        }

        private fun setupGl() {
            val vertexShader = loadShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
            val fragmentShader = loadShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
            program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, vertexShader)
            GLES20.glAttachShader(program, fragmentShader)
            GLES20.glLinkProgram(program)
            posHandle = GLES20.glGetAttribLocation(program, "aPosition")
            texHandle = GLES20.glGetAttribLocation(program, "aTextureCoord")
            mvpHandle = GLES20.glGetUniformLocation(program, "uMVPMatrix")
            stHandle = GLES20.glGetUniformLocation(program, "uSTMatrix")

            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            textureId = textures[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
            GLES20.glTexParameterf(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR.toFloat())
            GLES20.glTexParameterf(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR.toFloat())
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }

        private fun loadShader(type: Int, code: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, code)
            GLES20.glCompileShader(shader)
            return shader
        }

        override fun onFrameAvailable(st: SurfaceTexture?) {
            synchronized(frameSync) {
                frameAvailable = true
                frameSync.notifyAll()
            }
        }

        fun awaitNewImage() {
            synchronized(frameSync) {
                val deadline = System.currentTimeMillis() + 2_500L
                while (!frameAvailable) {
                    val remaining = deadline - System.currentTimeMillis()
                    if (remaining <= 0L) break
                    frameSync.wait(remaining)
                }
                frameAvailable = false
            }
            surfaceTexture.updateTexImage()
        }

        fun drawImage() {
            surfaceTexture.getTransformMatrix(stMatrix)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glUseProgram(program)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)

            triangleVertices.position(0)
            GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, 20, triangleVertices)
            GLES20.glEnableVertexAttribArray(posHandle)

            triangleVertices.position(3)
            GLES20.glVertexAttribPointer(texHandle, 2, GLES20.GL_FLOAT, false, 20, triangleVertices)
            GLES20.glEnableVertexAttribArray(texHandle)

            Matrix.setIdentityM(mvpMatrix, 0)
            GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
            GLES20.glUniformMatrix4fv(stHandle, 1, false, stMatrix, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }

        fun release() {
            surface.release()
            surfaceTexture.release()
            if (program != 0) GLES20.glDeleteProgram(program)
        }

        companion object {
            private val VERTICES = floatArrayOf(
                -1f, -1f, 0f, 0f, 0f,
                1f, -1f, 0f, 1f, 0f,
                -1f, 1f, 0f, 0f, 1f,
                1f, 1f, 0f, 1f, 1f
            )

            private const val VERTEX_SHADER = """
                uniform mat4 uMVPMatrix;
                uniform mat4 uSTMatrix;
                attribute vec4 aPosition;
                attribute vec4 aTextureCoord;
                varying vec2 vTextureCoord;
                void main() {
                    gl_Position = uMVPMatrix * aPosition;
                    vTextureCoord = (uSTMatrix * aTextureCoord).xy;
                }
            """

            private const val FRAGMENT_SHADER = """
                #extension GL_OES_EGL_image_external : require
                precision mediump float;
                varying vec2 vTextureCoord;
                uniform samplerExternalOES sTexture;
                void main() {
                    gl_FragColor = texture2D(sTexture, vTextureCoord);
                }
            """
        }
    }

    companion object {
        private const val TIMEOUT_US = 10_000L
        private const val MIN_FREE_BUFFER_BYTES = 10L * 1024L * 1024L
        private val MP4_COMPATIBLE_VIDEO_MIMES = setOf("video/avc", "video/hevc", "video/mp4v-es")
        private val MP4_COMPATIBLE_AUDIO_MIMES = setOf("audio/mp4a-latm")
    }
}
