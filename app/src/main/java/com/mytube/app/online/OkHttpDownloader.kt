package com.mytube.app.online

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Singleton OkHttp-backed implementation of NewPipeExtractor's [Downloader].
 * Uses the exact same browser User-Agent and timeout configuration shared with
 * ExoPlayer's DefaultHttpDataSource.Factory to prevent HTTP 403 mismatches.
 */
class OkHttpDownloader private constructor(
    val okHttpClient: OkHttpClient
) : Downloader() {

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val requestBody = when {
            dataToSend != null -> dataToSend.toRequestBody(null)
            httpMethod.equals("POST", ignoreCase = true) -> ByteArray(0).toRequestBody(null)
            else -> null
        }

        val okRequestBuilder = okhttp3.Request.Builder()
            .url(url)
            .method(httpMethod, requestBody)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", ACCEPT_LANGUAGE)

        headers.forEach { (headerName, headerValues) ->
            // Keep our unified browser User-Agent consistent across extraction & playback
            if (headerName.equals("User-Agent", ignoreCase = true)) return@forEach
            if (headerValues.size > 1) {
                okRequestBuilder.removeHeader(headerName)
                headerValues.forEach { value ->
                    okRequestBuilder.addHeader(headerName, value)
                }
            } else if (headerValues.size == 1) {
                okRequestBuilder.header(headerName, headerValues[0])
            }
        }

        okHttpClient.newCall(okRequestBuilder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", url)
            }
            val bodyString = response.body?.string()
            val latestUrl = response.request.url.toString()
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                bodyString,
                latestUrl
            )
        }
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        const val ACCEPT_LANGUAGE = "en-IN,en;q=0.9"
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 15_000

        /**
         * Shared HTTP headers applied to both OkHttpDownloader and ExoPlayer's
         * DefaultHttpDataSource.Factory so stream CDN tokens match extraction headers.
         */
        val DEFAULT_HTTP_HEADERS: Map<String, String> = mapOf(
            "User-Agent" to USER_AGENT,
            "Accept-Language" to ACCEPT_LANGUAGE,
            "Origin" to "https://www.youtube.com",
            "Referer" to "https://www.youtube.com/"
        )

        @Volatile
        private var instance: OkHttpDownloader? = null

        fun getInstance(): OkHttpDownloader {
            return instance ?: synchronized(this) {
                instance ?: OkHttpDownloader(
                    OkHttpClient.Builder()
                        .connectTimeout(CONNECT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                        .readTimeout(READ_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                        .writeTimeout(READ_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                        .followRedirects(true)
                        .followSslRedirects(true)
                        .build()
                ).also { instance = it }
            }
        }
    }
}
