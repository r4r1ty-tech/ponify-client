package com.varuna.rustify.spotik.core

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Wire and snapshot models from `docs/protocol.md` §3–4.
 *
 * `source`/`alt_sources` stay as raw JSON: recipes are opaque to the reducer and only need
 * canonical-JSON set semantics. `album_completion` is v2; v1 servers/clients omit it.
 */
@OptIn(ExperimentalSerializationApi::class)
val SpotikJson: Json = Json {
    encodeDefaults = true
    explicitNulls = false
    ignoreUnknownKeys = true
    isLenient = false
}

/** Local persistence JSON keeps explicit nulls so canonical snapshots round-trip exactly. */
@OptIn(ExperimentalSerializationApi::class)
val SpotikStorageJson: Json = Json {
    encodeDefaults = true
    explicitNulls = true
    ignoreUnknownKeys = true
    isLenient = false
}

/** Protocol v2 `album_completion` object (`docs/protocol.md` §10). */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class AlbumCompletion(
    val album: String,
    @SerialName("album_artist") val albumArtist: String? = null,
    val complete: Boolean,
    @SerialName("expected_total") val expectedTotal: Int,
    @SerialName("expected_track_ids") val expectedTrackIds: List<String>,
)

@Serializable
data class Alias(
    @SerialName("spotify_uri") val spotifyUri: String,
    @SerialName("spotify_track_id") val spotifyTrackId: String? = null,
    val title: String? = null,
    val artists: List<String> = emptyList(),
    val album: String? = null,
    @SerialName("duration_ms") val durationMs: Long? = null,
    val contexts: List<String> = emptyList(),
    @SerialName("top_rank") val topRank: Long? = null,
)

@Serializable
data class Track(
    val id: String,
    val isrc: String? = null,
    val title: String? = null,
    val artists: List<String> = emptyList(),
    val album: String? = null,
    @SerialName("album_artist") val albumArtist: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("duration_ms") val durationMs: Long? = null,
    @SerialName("track_no") val trackNo: Long? = null,
    @SerialName("disc_no") val discNo: Long? = null,
    val label: String? = null,
    val path: String? = null,
    val format: String? = null,
    @SerialName("size_bytes") val sizeBytes: Long? = null,
    val sha256: String? = null,
    val source: JsonObject? = null,
    @SerialName("alt_sources") val altSources: List<JsonObject> = emptyList(),
    val ids: Map<String, String?> = emptyMap(),
    val contexts: List<String> = emptyList(),
    @SerialName("top_rank") val topRank: Long? = null,
    @SerialName("added_at") val addedAt: String? = null,
    val aliases: List<Alias> = emptyList(),
    @SerialName("album_completion") val albumCompletion: AlbumCompletion? = null,
    @SerialName("artwork_url") val artworkUrl: String? = null,
    val lyrics: String? = null,
    @SerialName("synced_lyrics") val syncedLyrics: String? = null,
    val genres: List<String>? = null,
    val deleted: Boolean = false,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("updated_by") val updatedBy: String = "",
) {
    val isLiked: Boolean get() = "liked" in contexts
}

@Serializable
data class StoredOp(
    val seq: Long = 0,
    @SerialName("op_id") val opId: String,
    @SerialName("device_id") val deviceId: String = "",
    @SerialName("track_id") val trackId: String,
    val ts: String,
    val set: JsonObject,
    @SerialName("received_at") val receivedAt: String? = null,
)

@Serializable
data class WireOp(
    @SerialName("op_id") val opId: String,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("track_id") val trackId: String,
    val ts: String,
    val set: JsonObject,
)

@Serializable
data class Snapshot(
    val seq: Long,
    val tracks: List<Track>,
)

@Serializable
data class OpsPage(
    val ops: List<StoredOp>,
    @SerialName("next_seq") val nextSeq: Long,
    @SerialName("has_more") val hasMore: Boolean,
)

@Serializable
data class PostOpsResponse(
    val accepted: List<String>,
    val duplicates: List<String>,
    @SerialName("max_seq") val maxSeq: Long,
)

@Serializable
data class HealthResponse(
    val status: String,
    val version: String,
    @SerialName("max_seq") val maxSeq: Long? = null,
    val protocol: Int? = null,
    val features: List<String> = emptyList(),
) {
    /** v1 servers omit `protocol`; absence means protocol 1 (`docs/protocol.md` §10). */
    val protocolVersion: Int get() = protocol ?: 1
}

@Serializable
data class TimeResponse(
    val time: String,
    @SerialName("unix_ms") val unixMs: Long,
)

@Serializable
data class ApiErrorBody(val error: ApiErrorDetail)

@Serializable
data class ApiErrorDetail(val code: String, val message: String)

/** Builders for the four `set` shapes; output is strict (exactly one action per object). */
object Sets {
    fun add(fields: JsonObject): JsonObject = buildJsonObject { put("add", fields) }
    fun update(fields: JsonObject): JsonObject = buildJsonObject { put("update", fields) }
    fun delete(deletedAt: String? = null): JsonObject = buildJsonObject {
        put("deleted", true)
        if (deletedAt != null) put("deleted_at", deletedAt)
    }
    fun restore(): JsonObject = buildJsonObject { put("restore", true) }
}

/** Recursively key-sorted JSON and its compact text, matching Go's `encoding/json` canonical output. */
object CanonicalJson {
    fun compareUtf8(a: String, b: String): Int {
        val ab = a.encodeToByteArray(); val bb = b.encodeToByteArray()
        val n = minOf(ab.size, bb.size)
        for (i in 0 until n) {
            val d = (ab[i].toInt() and 0xff) - (bb[i].toInt() and 0xff)
            if (d != 0) return d
        }
        return ab.size - bb.size
    }

    fun sortKeys(element: JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonObject(
            element.entries.sortedWith { a, b -> compareUtf8(a.key, b.key) }
                .associate { (k, v) -> k to sortKeys(v) }
        )
        is JsonArray -> JsonArray(element.map(::sortKeys))
        else -> element
    }

    /** Go-compatible canonical JSON: sorted keys, no spaces, HTML chars and U+2028/2029 escaped. */
    fun compact(element: JsonElement): String = buildString { writeJson(element, this) }

    private fun writeJson(element: JsonElement, out: StringBuilder) {
        when (element) {
            is JsonNull -> out.append("null")
            is JsonPrimitive -> {
                if (element.isString) writeJsonString(element.content, out)
                else out.append(element.content)
            }
            is JsonArray -> {
                out.append('[')
                element.forEachIndexed { i, item ->
                    if (i > 0) out.append(',')
                    writeJson(item, out)
                }
                out.append(']')
            }
            is JsonObject -> {
                out.append('{')
                element.entries.sortedWith { a, b -> compareUtf8(a.key, b.key) }
                    .forEachIndexed { i, (k, v) ->
                        if (i > 0) out.append(',')
                        writeJsonString(k, out)
                        out.append(':')
                        writeJson(v, out)
                    }
                out.append('}')
            }
        }
    }

    private fun writeJsonString(value: String, out: StringBuilder) {
        out.append('"')
        var i = 0
        while (i < value.length) {
            val c = value[i]
            when (c) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\b' -> out.append("\\b")
                '\u000c' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                '<' -> out.append("\\u003c")
                '>' -> out.append("\\u003e")
                '&' -> out.append("\\u0026")
                '\u2028' -> out.append("\\u2028")
                '\u2029' -> out.append("\\u2029")
                else -> {
                    if (c.code < 0x20) {
                        out.append("\\u")
                        out.append(c.code.toString(16).padStart(4, '0'))
                    } else {
                        out.append(c)
                    }
                }
            }
            i++
        }
        out.append('"')
    }

    /** Set semantics for `alt_sources`: unique by canonical JSON, sorted by that JSON. */
    fun canonicalRecipeList(sources: List<JsonObject>): List<JsonObject> {
        val unique = LinkedHashMap<String, JsonObject>()
        for (source in sources) {
            val key = compact(source)
            unique.putIfAbsent(key, sortKeys(source) as JsonObject)
        }
        return unique.keys.sortedWith(::compareUtf8).map { unique.getValue(it) }
    }

    fun parseObject(element: JsonElement?): JsonObject? = element as? JsonObject
    fun parseStringArray(element: JsonElement?): List<String> =
        (element as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content } ?: emptyList()

    fun objOf(vararg pairs: Pair<String, JsonElement?>): JsonObject = buildJsonObject {
        for ((k, v) in pairs) {
            when (v) {
                null -> put(k, JsonNull)
                else -> put(k, v)
            }
        }
    }
}
