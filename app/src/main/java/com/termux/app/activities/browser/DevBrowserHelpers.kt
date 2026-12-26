package com.termux.app.activities.browser

import java.net.URI
import java.util.Locale

internal const val MAX_CONSOLE_LOGS = 500

internal enum class ConsoleLogSeverity {
    TIP,
    LOG,
    WARNING,
    ERROR,
    DEBUG,
}

internal data class ConsoleLogEntry(
    val id: Long,
    val level: ConsoleLogSeverity,
    val message: String,
    val sourceId: String,
    val lineNumber: Int,
)

/**
 * Bounded newest-first console log buffer with strictly monotonic IDs suitable for Compose
 * `LazyColumn` keys. Callers must synchronize access if used from multiple threads.
 */
internal class ConsoleLogBuffer(
    private val maxEntries: Int = MAX_CONSOLE_LOGS,
) {
    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    private var nextId: Long = 1L
    private val backing = ArrayDeque<ConsoleLogEntry>(minOf(maxEntries, 64))

    val size: Int
        get() = backing.size

    fun add(
        level: ConsoleLogSeverity,
        message: String,
        sourceId: String = "",
        lineNumber: Int = 0,
    ): ConsoleLogEntry {
        val entry = ConsoleLogEntry(
            id = nextId++,
            level = level,
            message = message,
            sourceId = sourceId,
            lineNumber = lineNumber,
        )
        backing.addFirst(entry)
        while (backing.size > maxEntries) {
            backing.removeLast()
        }
        return entry
    }

    fun clear() {
        backing.clear()
    }

    fun snapshot(): List<ConsoleLogEntry> = backing.toList()
}

/**
 * Only allow `file://` access when explicitly opening a local `file://` preview URL.
 */
internal fun shouldAllowFileAccess(urlStr: String?): Boolean {
    if (urlStr.isNullOrBlank()) return false
    return try {
        URI(urlStr.trim()).scheme?.lowercase(Locale.ROOT) == "file"
    } catch (_: Exception) {
        false
    }
}

/**
 * Restrict `DevToolsBridge` exposure to when JavaScript is enabled AND either Inspect Mode or the
 * DevTools panel is active.
 */
internal fun shouldAttachDevToolsBridge(
    jsEnabled: Boolean,
    inspectMode: Boolean,
    devToolsOpen: Boolean,
): Boolean = jsEnabled && (inspectMode || devToolsOpen)

/**
 * Only allow `http://` or `https://` URLs as `browser_fallback_url` targets from `intent://` URIs.
 */
internal fun sanitizeIntentFallbackUrl(rawUrl: String?): String? {
    if (rawUrl.isNullOrBlank()) return null
    val trimmed = rawUrl.trim()
    return try {
        val scheme = URI(trimmed).scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme == "http" || scheme == "https") trimmed else null
    } catch (_: Exception) {
        null
    }
}

/**
 * Pure-JVM check identifying whether an arbitrary scheme is safe to launch externally via
 * `ACTION_VIEW` with `CATEGORY_BROWSABLE`. Explicitly rejects `file:` and `javascript:`.
 */
internal fun isAllowedExternalScheme(urlStr: String?): Boolean {
    if (urlStr.isNullOrBlank()) return false
    val scheme = try {
        URI(urlStr.trim()).scheme?.lowercase(Locale.ROOT)
    } catch (_: Exception) {
        urlStr.trim().substringBefore(':').lowercase(Locale.ROOT)
    } ?: return false
    if (scheme.isBlank() || scheme == "file" || scheme == "javascript" ||
        scheme == "about" || scheme == "data" || scheme == "blob" ||
        scheme == "content" || scheme == "http" || scheme == "https"
    ) {
        return false
    }
    return true
}

/**
 * Pure-JVM check for whether [host] is a strict IPv4 literal in RFC 1918 private or loopback space.
 */
internal fun isPrivateOrLoopbackIpv4(host: String): Boolean {
    val parts = host.split('.')
    if (parts.size != 4) return false
    val octets = IntArray(4)
    for (i in 0 until 4) {
        val p = parts[i]
        if (p.isEmpty() || p.length > 3 || !p.all { it in '0'..'9' }) return false
        val value = p.toIntOrNull() ?: return false
        if (value !in 0..255) return false
        octets[i] = value
    }
    val (a, b) = octets[0] to octets[1]
    return a == 127 ||
        a == 10 ||
        (a == 192 && b == 168) ||
        (a == 172 && b in 16..31)
}
