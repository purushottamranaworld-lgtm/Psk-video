package com.psk.videoplayer.core.network

import java.net.URI
import java.util.Locale

/**
 * Pure URL scheme validation and strict origin matching helper.
 * Prevents Authorization header leakage via prefix collisions
 * (e.g. https://example.com vs https://example.com.attacker.tld)
 * or cross-origin redirects.
 */
object OriginAuthMatcher {
    private val allowedPlaybackSchemes = setOf("http", "https", "rtsp", "rtsps", "content", "file")
    private val allowedHttpSchemes = setOf("http", "https")

    fun isValidPlaybackUrl(rawUrl: String): Boolean {
        val scheme = runCatching { URI(rawUrl.trim()).scheme?.lowercase(Locale.ROOT) }.getOrNull()
        return scheme != null && scheme in allowedPlaybackSchemes
    }

    fun isValidHttpUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
        return scheme in allowedHttpSchemes && !uri.host.isNullOrBlank()
    }

    fun isCleartextHttpUrl(rawUrl: String): Boolean {
        val scheme = runCatching { URI(rawUrl.trim()).scheme?.lowercase(Locale.ROOT) }.getOrNull()
        return scheme == "http" || scheme == "rtsp"
    }

    fun originKey(rawUrl: String): String? {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme !in allowedHttpSchemes) return null
        val host = uri.host?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: return null
        val port = if (uri.port != -1) {
            uri.port
        } else {
            if (scheme == "https") 443 else 80
        }
        return "$scheme://$host:$port"
    }

    fun isSameOrigin(urlA: String, urlB: String): Boolean {
        val originA = originKey(urlA) ?: return false
        val originB = originKey(urlB) ?: return false
        return originA == originB
    }

    fun findMatchingHeader(targetUrl: String, storedByUrl: Map<String, String>): String? {
        val targetOrigin = originKey(targetUrl) ?: return null
        // Match exact URL first, then exact same origin (scheme + host + effective port).
        storedByUrl[targetUrl]?.let { return it }
        return storedByUrl.entries.firstOrNull { (registeredUrl, _) ->
            originKey(registeredUrl) == targetOrigin
        }?.value
    }
}
