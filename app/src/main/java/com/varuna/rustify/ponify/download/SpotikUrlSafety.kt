package com.varuna.rustify.ponify.download

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Host/scheme checks and log sanitization for download recipes and diagnostics. */
object SpotikUrlSafety {
    fun isLocalHost(rawUrl: String): Boolean {
        val url = rawUrl.trim().toHttpUrlOrNull() ?: return false
        return SpotikLocalHosts.isLocalDebugHttpHost(url.host)
    }

    fun isLocalOrPrivateUrl(rawUrl: String): Boolean = isLocalHost(rawUrl)

    fun sanitizedForLog(rawUrl: String?): String {
        if (rawUrl.isNullOrBlank()) return ""
        val trimmed = rawUrl.trim()
        if (trimmed.startsWith("magnet:", ignoreCase = true)) return "magnet:<hidden>"
        val http = trimmed.toHttpUrlOrNull() ?: return trimmed.substringBefore('?').take(256)
        return http.newBuilder().username("").password("").query(null).fragment(null).build().toString()
    }
}
