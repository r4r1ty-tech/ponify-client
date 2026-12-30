package com.varuna.rustify.ponify.download

import com.varuna.rustify.spotik.core.SpotikJson
import java.util.Locale
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Recipe model 1:1 with `fetcher/internal/model/model.go` (`Recipe`), serialized in snake_case.
 * `quality` lives only inside a recipe; there is no top-level track quality and no sha256 field.
 */
@Serializable
data class RecipeDto(
    val type: String,
    val infohash: String? = null,
    val magnet: String? = null,
    val url: String? = null,
    val files: List<String>? = null,
    val quality: String? = null,
    @SerialName("video_id") val videoId: String? = null,
    val query: String? = null,
    val peer: String? = null,
    @SerialName("remote_path") val remotePath: String? = null,
) {
    /** Lowercase/trim type and infohash, trim other textual fields like the Go model. */
    fun normalize(): RecipeDto = copy(
        type = type.trim().lowercase(Locale.ROOT),
        infohash = normalizeInfoHash(infohash),
        magnet = magnet?.trim()?.takeIf { it.isNotEmpty() },
        url = url?.trim()?.takeIf { it.isNotEmpty() },
        files = files?.map(String::trim)?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() },
        quality = quality?.trim()?.takeIf { it.isNotEmpty() },
        videoId = videoId?.trim()?.takeIf { it.isNotEmpty() },
        query = query?.trim()?.takeIf { it.isNotEmpty() },
        peer = peer?.trim()?.takeIf { it.isNotEmpty() },
        remotePath = remotePath?.trim()?.takeIf { it.isNotEmpty() },
    )

    /**
     * Canonical form for `source`/`alt_sources`/outbox: normalizes, strips credentials, fragments,
     * query parameters and magnet trackers, keeping only protocol fields.
     */
    fun canonical(): RecipeDto {
        val normalized = normalize()
        val resolvedVideoId = normalized.videoId ?: normalized.url
            ?.takeIf { normalized.type == "youtube" }
            ?.toHttpUrlOrNull()
            ?.queryParameter("v")
            ?.takeIf { VIDEO_ID_REGEX.matches(it) }
        return normalized.copy(
            magnet = normalized.magnet?.let(::sanitizeMagnet),
            url = normalized.url?.let(::sanitizeUrl),
            videoId = resolvedVideoId,
            infohash = normalized.infohash,
            quality = normalized.quality,
        )
    }

    fun toCanonicalJson(): JsonObject =
        SpotikJson.encodeToJsonElement(serializer(), canonical()) as JsonObject

    companion object {
        private const val BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        private val HEX40 = Regex("^[0-9a-f]{40}$")
        private val BASE32_32 = Regex("^[A-Z2-7]{32}$")
        private val MAGNET_XT = Regex("""(?i)xt=urn:btih:([A-Za-z0-9]+)""")
        internal val VIDEO_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")

        fun normalizeInfoHash(raw: String?): String? {
            val cleaned = raw?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: return null
            if (HEX40.matches(cleaned)) return cleaned
            val upper = cleaned.uppercase(Locale.ROOT)
            if (BASE32_32.matches(upper)) {
                decodeBase32(upper)?.let { return it }
            }
            return cleaned
        }

        private fun decodeBase32(input: String): String? {
            val out = ByteArray(20)
            var buffer = 0
            var bits = 0
            var index = 0
            for (ch in input) {
                val value = BASE32.indexOf(ch)
                if (value < 0) return null
                buffer = (buffer shl 5) or value
                bits += 5
                if (bits >= 8) {
                    bits -= 8
                    if (index >= out.size) return null
                    out[index++] = ((buffer shr bits) and 0xff).toByte()
                }
            }
            if (index != out.size) return null
            return out.joinToString("") { "%02x".format(it) }
        }

        /** Valid magnet with only `xt=urn:btih:<normalized>`; invalid/extra-only magnets return null. */
        internal fun sanitizeMagnet(raw: String): String? {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("magnet:", ignoreCase = true)) return null
            val match = MAGNET_XT.find(trimmed) ?: return null
            val hash = normalizeInfoHash(match.groupValues[1]) ?: return null
            if (!HEX40.matches(hash)) return null
            return "magnet:?xt=urn:btih:$hash"
        }

        /**
         * Canonical URL: strips userinfo, fragment and every query parameter.
         * Unparseable HTTP-like URLs return null (never a raw substring that could leak
         * `user:pass@` credentials).
         */
        internal fun sanitizeUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            if (trimmed.startsWith("magnet:", ignoreCase = true)) {
                return sanitizeMagnet(trimmed)
            }
            if (trimmed.startsWith("ytsearch", ignoreCase = true)) {
                return trimmed.substringBefore('?').substringBefore('#').take(2048).takeIf { it.isNotEmpty() }
            }
            val http = trimmed.toHttpUrlOrNull() ?: return null
            return http.newBuilder()
                .username("")
                .password("")
                .query(null)
                .fragment(null)
                .build()
                .toString()
        }

        fun fromJsonObject(obj: JsonObject?): RecipeDto? {
            if (obj == null) return null
            return runCatching {
                SpotikJson.decodeFromJsonElement(serializer(), obj)
            }.getOrNull()?.normalize()
        }

        /**
         * Canonical serialized recipe for `wanted.recipe_json`; strips URL query/magnet trackers.
         * Returns null when a present URL cannot be parsed into a canonical recipe.
         */
        fun canonicalJsonString(obj: JsonObject): String? {
            val recipe = fromJsonObject(obj) ?: return null
            val canonical = recipe.canonical()
            val rawUrl = recipe.url
            if (rawUrl != null &&
                !rawUrl.startsWith("magnet:", ignoreCase = true) &&
                !rawUrl.startsWith("ytsearch", ignoreCase = true) &&
                canonical.url == null
            ) {
                return null
            }
            return SpotikJson.encodeToString(serializer(), canonical)
        }

        fun qualityOf(recipeJson: JsonObject?): String? =
            (recipeJson?.get("quality") as? JsonPrimitive)?.contentOrNull
    }
}

/**
 * Runtime-only pinned recipe context (`pinnedSha256`, `pinnedSizeBytes`, allowlisted headers).
 * Never serialized into `source`/`alt_sources`/outbox/SQLite or logs.
 */
data class PinnedRecipe(
    val recipe: RecipeDto? = null,
    val pinnedSha256: String? = null,
    val pinnedSizeBytes: Long? = null,
    val headers: Map<String, String> = emptyMap(),
) {
    init {
        require(headers.keys.all { it.lowercase(Locale.ROOT) in ALLOWED_HEADERS }) {
            "Only User-Agent and Accept headers are allowed"
        }
        require(pinnedSha256 == null || pinnedSha256.matches(Regex("^[0-9a-fA-F]{64}$"))) {
            "pinnedSha256 must be 64 hex characters"
        }
        require(pinnedSizeBytes == null || pinnedSizeBytes >= 0) { "pinnedSizeBytes must be >= 0" }
    }

    companion object {
        private val ALLOWED_HEADERS = setOf("user-agent", "accept")
    }
}
