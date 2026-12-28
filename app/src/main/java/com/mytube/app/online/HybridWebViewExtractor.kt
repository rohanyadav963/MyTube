package com.mytube.app.online

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.mytube.app.data.model.OnlineStreamData
import com.mytube.app.data.model.OnlineStreamSource
import com.mytube.app.data.model.OnlineVideoItem
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

/**
 * Invisible Hybrid Fallback Engine:
 * Runs an off-screen 1x1 WebView equipped with [AdShieldInterceptor] when NewPipeExtractor
 * fails or gets throttled, sniffs clean direct `googlevideo.com/videoplayback` URLs from
 * network requests, tears down the WebView immediately, and returns native [OnlineStreamData]
 * for seamless ad-free playback inside ExoPlayer (the user NEVER sees a webpage).
 */
class HybridWebViewExtractor(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())

    suspend fun extractStreamFallback(
        videoUrl: String,
        fallbackMeta: OnlineVideoItem? = null
    ): OnlineStreamData? {
        val watchUrl = normalizeToMobileWatchUrl(videoUrl) ?: return null
        AdShieldInterceptor.initFromCache(context)

        return withTimeoutOrNull(EXTRACTION_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val completed = AtomicBoolean(false)
                val capturedVideoUrl = AtomicReference<String?>(null)
                val capturedAudioUrl = AtomicReference<String?>(null)
                val webViewRef = AtomicReference<WebView?>(null)

                fun cleanupAndResume(result: OnlineStreamData?) {
                    if (!completed.compareAndSet(false, true)) return
                    mainHandler.post {
                        runCatching {
                            webViewRef.getAndSet(null)?.apply {
                                stopLoading()
                                loadUrl("about:blank")
                                clearHistory()
                                removeAllViews()
                                destroy()
                            }
                        }
                    }
                    if (continuation.isActive) {
                        continuation.resume(result)
                    }
                }

                continuation.invokeOnCancellation {
                    cleanupAndResume(null)
                }

                mainHandler.post {
                    if (completed.get()) return@post
                    try {
                        val wv = createInvisibleWebView(
                            watchUrl = watchUrl,
                            originalVideoUrl = videoUrl,
                            fallbackMeta = fallbackMeta,
                            capturedVideoUrl = capturedVideoUrl,
                            capturedAudioUrl = capturedAudioUrl,
                            onCaptured = { streamData -> cleanupAndResume(streamData) },
                            continuation = continuation
                        )
                        webViewRef.set(wv)
                        wv.loadUrl(watchUrl)
                    } catch (_: Exception) {
                        cleanupAndResume(null)
                    }
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createInvisibleWebView(
        watchUrl: String,
        originalVideoUrl: String,
        fallbackMeta: OnlineVideoItem?,
        capturedVideoUrl: AtomicReference<String?>,
        capturedAudioUrl: AtomicReference<String?>,
        onCaptured: (OnlineStreamData) -> Unit,
        continuation: CancellableContinuation<OnlineStreamData?>
    ): WebView {
        return WebView(context.applicationContext).apply {
            visibility = View.INVISIBLE
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = ViewGroup.LayoutParams(1, 1)
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                userAgentString = OkHttpDownloader.USER_AGENT
                cacheMode = WebSettings.LOAD_DEFAULT
                blockNetworkImage = true // Faster load — we only sniff stream URLs
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }

            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val reqUrl = request?.url?.toString() ?: return null

                    // 1. Brave-style ad shield blocks all ad domains & tracking URLs
                    if (AdShieldInterceptor.shouldBlock(reqUrl)) {
                        return AdShieldInterceptor.emptyBlockedResponse()
                    }

                    // 2. Sniff clean googlevideo.com/videoplayback stream URLs
                    if (reqUrl.contains("googlevideo.com/videoplayback") &&
                        !AdShieldInterceptor.isAdVideoPlaybackUrl(reqUrl)
                    ) {
                        val cleanedUrl = stripRangeParams(reqUrl)
                        val lower = cleanedUrl.lowercase()

                        when {
                            lower.contains("mime=audio") || lower.contains("mime%3daudio") -> {
                                capturedAudioUrl.compareAndSet(null, cleanedUrl)
                            }
                            lower.contains("mime=video") || lower.contains("mime%3dvideo") -> {
                                capturedVideoUrl.compareAndSet(null, cleanedUrl)
                            }
                        }

                        val vUrl = capturedVideoUrl.get()
                        val aUrl = capturedAudioUrl.get()
                        if (vUrl != null && aUrl != null && continuation.isActive) {
                            onCaptured(
                                buildStreamData(
                                    videoUrl = originalVideoUrl,
                                    fallbackMeta = fallbackMeta,
                                    videoStreamUrl = vUrl,
                                    audioStreamUrl = aUrl
                                )
                            )
                        } else if (vUrl != null && isLikelyMuxedUrl(vUrl) && continuation.isActive) {
                            onCaptured(
                                buildStreamData(
                                    videoUrl = originalVideoUrl,
                                    fallbackMeta = fallbackMeta,
                                    videoStreamUrl = vUrl,
                                    audioStreamUrl = aUrl
                                )
                            )
                        }
                    }

                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    // Nudge the HTML5 player to start buffering so googlevideo requests fire promptly
                    view?.evaluateJavascript(
                        """
                        (function() {
                          var v = document.querySelector('video');
                          if (v) { v.muted = true; v.play().catch(function(){}); }
                        })();
                        """.trimIndent(),
                        null
                    )
                    // If only one stream arrived after a brief grace period, emit what we captured
                    mainHandler.postDelayed({
                        val vUrl = capturedVideoUrl.get()
                        val aUrl = capturedAudioUrl.get()
                        if ((vUrl != null || aUrl != null) && continuation.isActive) {
                            onCaptured(
                                buildStreamData(
                                    videoUrl = originalVideoUrl,
                                    fallbackMeta = fallbackMeta,
                                    videoStreamUrl = vUrl,
                                    audioStreamUrl = aUrl
                                )
                            )
                        }
                    }, 3_500L)
                }
            }
        }
    }

    private fun buildStreamData(
        videoUrl: String,
        fallbackMeta: OnlineVideoItem?,
        videoStreamUrl: String?,
        audioStreamUrl: String?
    ): OnlineStreamData {
        val muxed = if (videoStreamUrl != null && isLikelyMuxedUrl(videoStreamUrl)) videoStreamUrl else null
        val adaptiveVideo = if (videoStreamUrl != null && muxed == null) {
            OnlineStreamSource(
                url = videoStreamUrl,
                height = 720,
                qualityLabel = "Auto (Shield)",
                mimeType = "video/mp4",
                isVideoOnly = true
            )
        } else {
            null
        }
        val audioSource = audioStreamUrl?.let {
            OnlineStreamSource(
                url = it,
                height = 0,
                qualityLabel = "Audio",
                mimeType = "audio/mp4",
                isVideoOnly = false
            )
        }
        val qualities = buildList {
            adaptiveVideo?.let(::add)
            muxed?.let {
                add(OnlineStreamSource(it, 360, "Auto Muxed", "video/mp4", isVideoOnly = false))
            }
        }
        return OnlineStreamData(
            videoUrl = videoUrl,
            title = fallbackMeta?.title ?: "Online Video",
            channelName = fallbackMeta?.channelName ?: "YouTube",
            channelUrl = fallbackMeta?.channelUrl,
            channelAvatarUrl = fallbackMeta?.channelAvatarUrl,
            thumbnailUrl = fallbackMeta?.thumbnailUrl,
            durationMs = (fallbackMeta?.durationSec ?: 0L) * 1000L,
            formattedDuration = fallbackMeta?.formattedDuration ?: "0:00",
            viewCountText = fallbackMeta?.formattedViews ?: "",
            uploadDateText = fallbackMeta?.uploadDateText ?: "",
            selectedQualityLabel = if (adaptiveVideo != null) "Auto (Shield)" else "Auto Muxed",
            muxedStreamUrl = muxed ?: if (audioSource == null) videoStreamUrl else null,
            adaptiveVideoStream = adaptiveVideo,
            audioStream = audioSource,
            availableVideoQualities = qualities,
            relatedVideos = emptyList()
        )
    }

    /**
     * Strips chunked byte-range parameters so ExoPlayer receives the full seekable stream URL.
     */
    private fun stripRangeParams(rawUrl: String): String {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return rawUrl
        val builder = uri.buildUpon().clearQuery()
        for (name in uri.queryParameterNames) {
            if (name == "range" || name == "rn" || name == "rbuf" || name == "alr") continue
            uri.getQueryParameters(name).forEach { value ->
                builder.appendQueryParameter(name, value)
            }
        }
        return builder.build().toString()
    }

    private fun isLikelyMuxedUrl(url: String): Boolean {
        val lower = url.lowercase()
        // Common YouTube progressive muxed itags: 18 (360p), 22 (720p)
        return lower.contains("itag=18") || lower.contains("itag=22") ||
            lower.contains("itag%3d18") || lower.contains("itag%3d22")
    }

    private fun normalizeToMobileWatchUrl(rawUrl: String): String? {
        if (rawUrl.isBlank()) return null
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return rawUrl
        val videoId = when {
            uri.host?.contains("youtu.be") == true -> uri.lastPathSegment
            uri.path?.startsWith("/shorts/") == true -> uri.lastPathSegment
            else -> uri.getQueryParameter("v")
        }
        return if (!videoId.isNullOrBlank()) {
            "https://m.youtube.com/watch?v=$videoId&hl=en&gl=IN"
        } else {
            rawUrl
        }
    }

    companion object {
        private const val EXTRACTION_TIMEOUT_MS = 16_000L
    }
}
