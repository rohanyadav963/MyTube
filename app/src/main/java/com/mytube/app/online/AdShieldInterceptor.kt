package com.mytube.app.online

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Brave-style network shield used by the invisible [HybridWebViewExtractor].
 *
 * Combines:
 * 1. A bundled offline fallback blocklist for YouTube/Google ad domains & URL patterns.
 * 2. Auto-synced public EasyList/host filter rules cached locally every 24 hours without app rebuilds.
 */
object AdShieldInterceptor {

    private const val PREFS_NAME = "mytube_adshield"
    private const val KEY_LAST_SYNC_MS = "last_sync_ms"
    private const val RULES_FILE_NAME = "adshield_rules.txt"
    private const val SYNC_INTERVAL_MS = 24L * 60L * 60L * 1000L // 24 hours
    private const val MAX_RULES_BYTES = 1_500_000L // Cap cache cleanly at ~1.5 MB
    private const val MAX_PARSED_DOMAINS = 25_000

    private val FILTER_LIST_URLS = listOf(
        "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=hosts&showintro=0&mimetype=plaintext",
        "https://easylist.to/easylist/easylist.txt"
    )

    // Core domains required for YouTube playback & thumbnails — never block these hosts directly
    private val PROTECTED_CORE_HOSTS = setOf(
        "youtube.com",
        "m.youtube.com",
        "www.youtube.com",
        "music.youtube.com",
        "googlevideo.com",
        "ytimg.com",
        "i.ytimg.com",
        "ggpht.com",
        "youtu.be"
    )

    private val BUNDLED_BLOCKED_DOMAINS = setOf(
        "doubleclick.net",
        "googleadservices.com",
        "googlesyndication.com",
        "adservice.google.com",
        "adservice.google.co.in",
        "imasdk.googleapis.com",
        "pagead2.googlesyndication.com",
        "pubads.g.doubleclick.net",
        "securepubads.g.doubleclick.net",
        "googleads.g.doubleclick.net",
        "static.doubleclick.net",
        "stats.g.doubleclick.net",
        "ad.doubleclick.net",
        "analytics.google.com",
        "www.googletagmanager.com",
        "www.google-analytics.com",
        "fundingchoicesmessages.google.com",
        "tpc.googlesyndication.com"
    )

    private val BUNDLED_BLOCKED_PATTERNS = listOf(
        "/pagead/",
        "/api/stats/ads",
        "/api/stats/atr",
        "/ptracking",
        "/youtubei/v1/log_event",
        "get_midroll_info",
        "ad_break",
        "adformat=",
        "ctier=l",
        "&oad=",
        "ad_type=",
        "doubleclick",
        "googlesyndication"
    )

    private val dynamicBlockedDomains = CopyOnWriteArraySet<String>()
    private val initialized = AtomicBoolean(false)

    fun initFromCache(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val cacheFile = File(context.applicationContext.filesDir, RULES_FILE_NAME)
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            runCatching {
                parseAndStoreRules(cacheFile.readLines())
            }
        }
    }

    /**
     * Auto-syncs lightweight filter rules from public EasyList / host sources once every 24 hours.
     * Safe to invoke from Application startup on [Dispatchers.IO].
     */
    suspend fun syncRulesIfNeeded(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        initFromCache(appContext)

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSync = prefs.getLong(KEY_LAST_SYNC_MS, 0L)
        if (System.currentTimeMillis() - lastSync < SYNC_INTERVAL_MS && dynamicBlockedDomains.isNotEmpty()) {
            return@withContext
        }

        val collectedDomains = LinkedHashSet<String>()
        val client = OkHttpDownloader.getInstance().okHttpClient

        for (listUrl in FILTER_LIST_URLS) {
            try {
                val request = Request.Builder()
                    .url(listUrl)
                    .header("User-Agent", OkHttpDownloader.USER_AGENT)
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body ?: return@use
                    val content = body.string()
                    if (content.length > MAX_RULES_BYTES) {
                        parseDomainsInto(content.lineSequence().take(30_000), collectedDomains)
                    } else {
                        parseDomainsInto(content.lineSequence(), collectedDomains)
                    }
                }
                if (collectedDomains.size >= MAX_PARSED_DOMAINS) break
            } catch (_: Exception) {
                // Continue gracefully with next list or bundled fallback rules
            }
        }

        if (collectedDomains.isNotEmpty()) {
            dynamicBlockedDomains.clear()
            dynamicBlockedDomains.addAll(collectedDomains)
            runCatching {
                val cacheFile = File(appContext.filesDir, RULES_FILE_NAME)
                cacheFile.writeText(collectedDomains.joinToString("\n"))
                prefs.edit().putLong(KEY_LAST_SYNC_MS, System.currentTimeMillis()).apply()
            }
        }
    }

    /**
     * Returns true when a WebView request URL belongs to a known ad tracker or YouTube ad slot.
     */
    fun shouldBlock(url: String): Boolean {
        if (url.isBlank()) return false
        val lowerUrl = url.lowercase()

        // Always inspect URL ad patterns even on youtube.com / googlevideo.com
        for (pattern in BUNDLED_BLOCKED_PATTERNS) {
            if (lowerUrl.contains(pattern)) return true
        }

        val host = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull() ?: return false
        if (isProtectedHost(host)) return false

        // Match exact host or any parent subdomain suffix
        var candidate = host
        while (candidate.contains('.')) {
            if (candidate in BUNDLED_BLOCKED_DOMAINS || candidate in dynamicBlockedDomains) {
                return true
            }
            candidate = candidate.substringAfter('.')
        }
        return false
    }

    fun isAdVideoPlaybackUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("adformat=") ||
            lower.contains("ctier=l") ||
            lower.contains("&oad=") ||
            lower.contains("ad_type=") ||
            lower.contains("/pagead/")
    }

    fun emptyBlockedResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            ByteArrayInputStream(ByteArray(0))
        )
    }

    fun loadedRuleCount(): Int = BUNDLED_BLOCKED_DOMAINS.size + dynamicBlockedDomains.size

    private fun isProtectedHost(host: String): Boolean {
        if (host in PROTECTED_CORE_HOSTS) return true
        return PROTECTED_CORE_HOSTS.any { core -> host.endsWith(".$core") }
    }

    private fun parseAndStoreRules(lines: List<String>) {
        val parsed = LinkedHashSet<String>()
        parseDomainsInto(lines.asSequence(), parsed)
        if (parsed.isNotEmpty()) {
            dynamicBlockedDomains.clear()
            dynamicBlockedDomains.addAll(parsed)
        }
    }

    private fun parseDomainsInto(lines: Sequence<String>, target: MutableSet<String>) {
        for (rawLine in lines) {
            if (target.size >= MAX_PARSED_DOMAINS) break
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("#") || line.startsWith("[")) {
                continue
            }
            val domain = when {
                // AdBlock / EasyList domain syntax: ||example.com^
                line.startsWith("||") && line.contains('^') && !line.contains('/') && !line.contains('$') -> {
                    line.removePrefix("||").substringBefore('^').lowercase()
                }
                // Hosts file syntax: 127.0.0.1 ads.example.com
                line.startsWith("127.0.0.1 ") || line.startsWith("0.0.0.0 ") -> {
                    line.substringAfter(' ').substringBefore('#').trim().lowercase()
                }
                // Plain cached domain list
                !line.contains(' ') && !line.contains('/') && !line.contains('$') && line.contains('.') -> {
                    line.lowercase()
                }
                else -> null
            } ?: continue

            if (domain.length in 4..120 &&
                !domain.startsWith('.') &&
                !domain.contains('*') &&
                !isProtectedHost(domain)
            ) {
                target.add(domain)
            }
        }
    }
}
