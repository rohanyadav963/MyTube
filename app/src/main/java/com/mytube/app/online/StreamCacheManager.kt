package com.mytube.app.online

import android.util.LruCache
import com.mytube.app.data.model.OnlineStreamData
import com.mytube.app.data.model.OnlineVideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe in-memory LruCache for extracted [OnlineStreamData] URLs with TTL expiration
 * and bounded background pre-fetching so tapping videos starts playback nearly instantly.
 */
object StreamCacheManager {

    private const val MAX_CACHE_ENTRIES = 40
    private const val STREAM_TTL_MS = 45L * 60L * 1000L // 45 min (YouTube CDN URLs expire ~6h)
    private const val MAX_CONCURRENT_PREFETCH = 2

    private data class CachedEntry(
        val streamData: OnlineStreamData,
        val cachedAtMs: Long
    ) {
        fun isFresh(): Boolean = (System.currentTimeMillis() - cachedAtMs) < STREAM_TTL_MS
    }

    private val cache = object : LruCache<String, CachedEntry>(MAX_CACHE_ENTRIES) {}
    private val inFlightUrls = ConcurrentHashMap.newKeySet<String>()
    private val prefetchSemaphore = Semaphore(MAX_CONCURRENT_PREFETCH)

    fun get(videoUrl: String): OnlineStreamData? {
        val entry = synchronized(cache) { cache.get(videoUrl) } ?: return null
        if (!entry.isFresh()) {
            synchronized(cache) { cache.remove(videoUrl) }
            return null
        }
        return entry.streamData
    }

    fun put(videoUrl: String, streamData: OnlineStreamData) {
        synchronized(cache) {
            cache.put(videoUrl, CachedEntry(streamData, System.currentTimeMillis()))
        }
    }

    fun invalidate(videoUrl: String) {
        synchronized(cache) {
            cache.remove(videoUrl)
        }
    }

    fun clear() {
        synchronized(cache) {
            cache.evictAll()
        }
    }

    /**
     * Silently pre-fetches stream URLs for the top visible items on [Dispatchers.IO]
     * without blocking the UI or issuing duplicate parallel extractions for the same URL.
     */
    fun prefetchTopItems(
        scope: CoroutineScope,
        items: List<OnlineVideoItem>,
        maxCount: Int = 5,
        extractor: suspend (String) -> OnlineStreamData
    ) {
        items.take(maxCount).forEach { item ->
            val url = item.url
            if (url.isBlank() || get(url) != null || !inFlightUrls.add(url)) return@forEach
            scope.launch(Dispatchers.IO) {
                try {
                    prefetchSemaphore.withPermit {
                        if (get(url) == null) {
                            val data = extractor(url)
                            put(url, data)
                        }
                    }
                } catch (_: Exception) {
                    // Best-effort prefetch; errors are silently ignored until user taps the item
                } finally {
                    inFlightUrls.remove(url)
                }
            }
        }
    }
}
