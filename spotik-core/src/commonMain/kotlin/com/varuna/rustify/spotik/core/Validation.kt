package com.varuna.rustify.spotik.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Client-side validation/normalization shared by scanner, outbox and tests. */
object SpotikValidation {
    private val isrcRegex = Regex("^[A-Z0-9]{12}$")
    private val opIdRegex = Regex("^[A-Za-z0-9_.:-]{1,128}$")
    private val trackIdRegex = Regex("^trk_[A-Za-z0-9_-]{1,64}$")
    private val forbiddenKeyParts = listOf("cookie", "token", "authorization", "password", "secret", "session", "arl")

    fun normalizeIsrc(raw: String?): String? {
        val s = raw?.trim()?.uppercase().orEmpty()
        return s.takeIf { isrcRegex.matches(it) }
    }

    fun isValidOpId(id: String): Boolean = opIdRegex.matches(id)
    fun isValidTrackId(id: String): Boolean = trackIdRegex.matches(id)

    /** Validate NFC-relative POSIX path per protocol §4; returns path or throws IllegalArgumentException. */
    fun validateRelPath(path: String): String {
        require(path.isNotEmpty()) { "path must not be empty" }
        require(path.encodeToByteArray().size <= 1024) { "path exceeds 1024 bytes" }
        require(!path.startsWith("/") && !path.endsWith("/")) { "path must be relative" }
        require('\\' !in path && '\u0000' !in path) { "path contains forbidden character" }
        for (ch in path) require(ch.code >= 0x20 && ch.code != 0x7f) { "path contains control character" }
        val segments = path.split('/')
        require(segments.none { it.isEmpty() || it == "." || it == ".." }) { "path contains empty/traversal segment" }
        require(segments.all { it.encodeToByteArray().size <= 255 }) { "path segment exceeds 255 bytes" }
        return path
    }

    /** Recursively reject recipe keys containing secret-like substrings (case-insensitive). */
    fun hasSecretKey(element: JsonElement): Boolean = when (element) {
        is JsonObject -> element.entries.any { (k, v) ->
            val lower = k.lowercase()
            forbiddenKeyParts.any { it in lower } || hasSecretKey(v)
        }
        is JsonArray -> element.any(::hasSecretKey)
        else -> false
    }

    /** Remove v2-only `album_completion` from add/update payloads for protocol v1 servers. */
    fun stripV2Fields(set: JsonObject, protocol: Int): JsonObject {
        if (protocol >= 2) return set
        val kind = set.entries.firstOrNull()?.key ?: return set
        if (kind != "add" && kind != "update") return set
        val fields = set[kind] as? JsonObject ?: return set
        if ("album_completion" !in fields) return set
        val cleaned = JsonObject(fields.filterKeys { it != "album_completion" })
        return JsonObject(mapOf(kind to cleaned))
    }
}
