package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Compact artist reference returned by Discover API (`server/internal/discover/provider.go`). */
@Serializable
data class DiscoverArtistRefDto(
    val provider: String = "",
    @SerialName("external_id") val externalId: String = "",
    @SerialName("artist_key") val artistKey: String = "",
    val name: String = "",
    @SerialName("picture_url") val pictureUrl: String? = null,
    @SerialName("deezer_id") val deezerId: String? = null,
    val mbid: String? = null,
    @SerialName("itunes_id") val itunesId: String? = null,
    @SerialName("in_library") val inLibrary: Boolean = false,
    @SerialName("is_followed") val isFollowed: Boolean = false,
)

/** Album or single summary card returned by Discover API. */
@Serializable
data class DiscoverAlbumSummaryDto(
    val provider: String = "",
    @SerialName("external_id") val externalId: String = "",
    val title: String = "",
    val artist: String = "",
    @SerialName("artist_id") val artistId: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("record_type") val recordType: String? = null,
    @SerialName("artwork_url") val artworkUrl: String? = null,
    @SerialName("track_count") val trackCount: Int = 0,
    @SerialName("in_library") val inLibrary: Boolean = false,
    @SerialName("in_library_count") val inLibraryCount: Int = 0,
)

/** Track summary returned in discover search, album tracklists, and top tracks. */
@Serializable
data class DiscoverTrackSummaryDto(
    val provider: String = "",
    @SerialName("external_id") val externalId: String = "",
    @SerialName("track_no") val trackNo: Int = 0,
    @SerialName("disc_no") val discNo: Int = 0,
    val title: String = "",
    val artists: List<String> = emptyList(),
    val album: String? = null,
    @SerialName("duration_ms") val durationMs: Long = 0L,
    val isrc: String? = null,
    @SerialName("artwork_url") val artworkUrl: String? = null,
    @SerialName("in_library") val inLibrary: Boolean = false,
    @SerialName("matched_track_id") val matchedTrackId: String? = null,
)

/** Response of `GET /v1/discover/album/{provider}/{external_id}`. */
@Serializable
data class DiscoverAlbumDetailDto(
    val provider: String = "",
    @SerialName("external_id") val externalId: String = "",
    val title: String = "",
    val artist: String = "",
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("record_type") val recordType: String? = null,
    @SerialName("artwork_url") val artworkUrl: String? = null,
    val tracks: List<DiscoverTrackSummaryDto> = emptyList(),
)

/** Response of `GET /v1/discover/artist/{provider}/{external_id}`. */
@Serializable
data class DiscoverArtistDetailDto(
    val provider: String = "",
    @SerialName("external_id") val externalId: String = "",
    val name: String = "",
    @SerialName("picture_url") val pictureUrl: String? = null,
    @SerialName("is_followed") val isFollowed: Boolean = false,
    val albums: List<DiscoverAlbumSummaryDto> = emptyList(),
    @SerialName("top_tracks") val topTracks: List<DiscoverTrackSummaryDto> = emptyList(),
    @SerialName("related_artists") val relatedArtists: List<DiscoverArtistRefDto> = emptyList(),
)

/** Entry of `DiscoverFeedDto.similarArtists`. */
@Serializable
data class DiscoverSimilarArtistDto(
    val provider: String = "",
    @SerialName("external_id") val externalId: String = "",
    @SerialName("artist_key") val artistKey: String = "",
    val name: String = "",
    @SerialName("picture_url") val pictureUrl: String? = null,
    @SerialName("reason_artist") val reasonArtist: String = "",
    val score: Double = 0.0,
    @SerialName("top_tracks") val topTracks: List<DiscoverTrackSummaryDto> = emptyList(),
)

/** Response of `GET /v1/discover/feed`. */
@Serializable
data class DiscoverFeedDto(
    @SerialName("generated_at") val generatedAt: String = "",
    @SerialName("provider_status") val providerStatus: Map<String, String> = emptyMap(),
    @SerialName("followed_artists") val followedArtists: List<DiscoverArtistRefDto> = emptyList(),
    @SerialName("new_releases") val newReleases: List<DiscoverAlbumSummaryDto> = emptyList(),
    @SerialName("missing_albums") val missingAlbums: List<DiscoverAlbumSummaryDto> = emptyList(),
    @SerialName("similar_artists") val similarArtists: List<DiscoverSimilarArtistDto> = emptyList(),
)

/** Response of `GET /v1/discover/search`. */
@Serializable
data class DiscoverSearchResponseDto(
    val query: String = "",
    val provider: String = "",
    val artists: List<DiscoverArtistRefDto> = emptyList(),
    val albums: List<DiscoverAlbumSummaryDto> = emptyList(),
    val tracks: List<DiscoverTrackSummaryDto> = emptyList(),
)

/** Wire model of `store.FollowedArtist` returned by `/v1/discover/following`. */
@Serializable
data class DiscoverFollowedArtistDto(
    @SerialName("artist_key") val artistKey: String = "",
    @SerialName("artist_name") val artistName: String = "",
    @SerialName("deezer_id") val deezerId: String? = null,
    val mbid: String? = null,
    @SerialName("itunes_id") val itunesId: String? = null,
    @SerialName("picture_url") val pictureUrl: String? = null,
    val source: String = "manual",
    @SerialName("created_at") val createdAt: String = "",
)

/** Response of `GET /v1/discover/following`. */
@Serializable
data class DiscoverFollowingListResponseDto(
    val artists: List<DiscoverFollowedArtistDto> = emptyList(),
)

/** Request body of `POST /v1/discover/following` (strict server decode). */
@Serializable
data class DiscoverFollowRequestDto(
    @SerialName("artist_name") val artistName: String,
    @SerialName("deezer_id") val deezerId: String = "",
    val mbid: String = "",
    @SerialName("itunes_id") val itunesId: String = "",
    @SerialName("picture_url") val pictureUrl: String = "",
)

/** Response of `POST /v1/discover/following`. */
@Serializable
data class DiscoverFollowResponseDto(
    val artist: DiscoverFollowedArtistDto,
)

/** Response of `DELETE /v1/discover/following/{artist_key}`. */
@Serializable
data class DiscoverOkResponseDto(
    val ok: Boolean = false,
)

/** Single cookie-less candidate returned by `GET /v1/sources/search`. */
@Serializable
data class SourceCandidateDto(
    val provider: String = "",
    @SerialName("source_type") val sourceType: String = "",
    val quality: String = "",
    val url: String? = null,
    val infohash: String? = null,
    @SerialName("magnet_uri") val magnetUri: String? = null,
    val query: String? = null,
    val files: List<String>? = null,
    val seeders: Int = 0,
    @SerialName("size_bytes") val sizeBytes: Long = 0L,
    val verified: Boolean = false,
)

/** Response of `GET /v1/sources/search`. */
@Serializable
data class SourcesSearchResponseDto(
    val candidates: List<SourceCandidateDto> = emptyList(),
)

/**
 * Typed Ktor client for Ponify Discover & Cookie-less Sources endpoints
 * matching `server/internal/api/discover.go` and `server/internal/api/sources.go`.
 *
 * Security: validates [baseUrl] via [SpotikApi.validateBaseUrl], registers [token]
 * with [SpotikLog.registerSecret], and redacts all error messages.
 */
class PonifyDiscoverApi(
    private val client: HttpClient,
    private val baseUrl: String,
    private val token: String,
    private val allowInsecureHttp: Boolean = false,
) {
    private val root: String = baseUrl.trimEnd('/').also {
        SpotikApi.validateBaseUrl(it, allowInsecureHttp)
    }

    /** `GET /v1/discover/feed?refresh=0|1` */
    suspend fun fetchFeed(refresh: Boolean = false): DiscoverFeedDto {
        val response = execute {
            client.get("$root/v1/discover/feed") {
                authHeader()
                parameter("refresh", if (refresh) "1" else "0")
            }
        }
        return decode(DiscoverFeedDto.serializer(), response.bodyAsText())
    }

    /** `GET /v1/discover/search?q=&type=all|artist|album|track&limit=20` */
    suspend fun search(
        query: String,
        type: String = "all",
        limit: Int = 20,
    ): DiscoverSearchResponseDto {
        val cleanQuery = query.trim()
        val cleanType = type.trim().lowercase().ifEmpty { "all" }
        val boundedLimit = limit.coerceIn(1, 30)
        val response = execute {
            client.get("$root/v1/discover/search") {
                authHeader()
                parameter("q", cleanQuery)
                parameter("type", cleanType)
                parameter("limit", boundedLimit)
            }
        }
        return decode(DiscoverSearchResponseDto.serializer(), response.bodyAsText())
    }

    /** `GET /v1/discover/album/{provider}/{external_id}` */
    suspend fun fetchAlbum(
        provider: String,
        externalId: String,
    ): DiscoverAlbumDetailDto {
        val safeProvider = provider.trim().lowercase().encodeURLPathPart()
        val safeId = externalId.trim().encodeURLPathPart()
        val response = execute {
            client.get("$root/v1/discover/album/$safeProvider/$safeId") {
                authHeader()
            }
        }
        return decode(DiscoverAlbumDetailDto.serializer(), response.bodyAsText())
    }

    /** `GET /v1/discover/artist/{provider}/{external_id}` */
    suspend fun fetchArtist(
        provider: String,
        externalId: String,
    ): DiscoverArtistDetailDto {
        val safeProvider = provider.trim().lowercase().encodeURLPathPart()
        val safeId = externalId.trim().encodeURLPathPart()
        val response = execute {
            client.get("$root/v1/discover/artist/$safeProvider/$safeId") {
                authHeader()
            }
        }
        return decode(DiscoverArtistDetailDto.serializer(), response.bodyAsText())
    }

    /** `GET /v1/discover/following` */
    suspend fun fetchFollowing(): List<DiscoverFollowedArtistDto> {
        val response = execute {
            client.get("$root/v1/discover/following") {
                authHeader()
            }
        }
        return decode(DiscoverFollowingListResponseDto.serializer(), response.bodyAsText()).artists
    }

    /** `POST /v1/discover/following` */
    suspend fun followArtist(
        artistName: String,
        deezerId: String = "",
        mbid: String = "",
        itunesId: String = "",
        pictureUrl: String = "",
    ): DiscoverFollowedArtistDto {
        val payload = SpotikJson.encodeToString(
            DiscoverFollowRequestDto.serializer(),
            DiscoverFollowRequestDto(
                artistName = artistName.trim(),
                deezerId = deezerId.trim(),
                mbid = mbid.trim(),
                itunesId = itunesId.trim(),
                pictureUrl = pictureUrl.trim(),
            ),
        )
        val response = execute {
            client.post("$root/v1/discover/following") {
                authHeader()
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
        }
        return decode(DiscoverFollowResponseDto.serializer(), response.bodyAsText()).artist
    }

    /** `DELETE /v1/discover/following/{artist_key}` */
    suspend fun unfollowArtist(artistKey: String): Boolean {
        val safeKey = artistKey.trim().encodeURLPathPart()
        val response = execute {
            client.delete("$root/v1/discover/following/$safeKey") {
                authHeader()
            }
        }
        val body = response.bodyAsText().trim()
        if (body.isEmpty()) return true
        return runCatching {
            SpotikJson.decodeFromString(DiscoverOkResponseDto.serializer(), body).ok
        }.getOrDefault(true)
    }

    /** `GET /v1/sources/search?artist=&album=&title=&isrc=&duration_ms=&mode=fast|full` */
    suspend fun searchSources(
        artist: String,
        album: String? = null,
        title: String? = null,
        isrc: String? = null,
        durationMs: Long? = null,
        mode: String = "fast",
    ): List<SourceCandidateDto> {
        val cleanMode = if (mode.equals("full", ignoreCase = true)) "full" else "fast"
        val response = execute {
            client.get("$root/v1/sources/search") {
                authHeader()
                if (artist.isNotBlank()) parameter("artist", artist.trim())
                album?.trim()?.takeIf { it.isNotEmpty() }?.let { parameter("album", it) }
                title?.trim()?.takeIf { it.isNotEmpty() }?.let { parameter("title", it) }
                isrc?.trim()?.takeIf { it.isNotEmpty() }?.let { parameter("isrc", it) }
                durationMs?.takeIf { it in 1L..86_400_000L }?.let { parameter("duration_ms", it) }
                parameter("mode", cleanMode)
            }
        }
        return decode(SourcesSearchResponseDto.serializer(), response.bodyAsText()).candidates
    }

    private fun io.ktor.client.request.HttpRequestBuilder.authHeader() {
        header(HttpHeaders.Authorization, "Bearer $token")
    }

    private fun <T> decode(serializer: kotlinx.serialization.KSerializer<T>, body: String): T =
        try {
            SpotikJson.decodeFromString(serializer, body)
        } catch (e: Exception) {
            throw SpotikApiException(502, "invalid_response", SpotikLog.redact(e.message ?: "invalid json"))
        }

    private suspend fun execute(send: suspend () -> HttpResponse): HttpResponse {
        SpotikLog.registerSecret(token)
        val response = try {
            send()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SpotikApiException) {
            throw e
        } catch (e: Exception) {
            throw SpotikApiException(0, "network", SpotikLog.redact(e.message ?: "network error"))
        }
        val status = response.status.value
        if (status !in 200..299) {
            val text = response.bodyAsText()
            val detail = runCatching {
                SpotikJson.decodeFromString(ApiErrorBody.serializer(), text).error
            }.getOrNull()
            throw SpotikApiException(
                status = status,
                code = detail?.code ?: "http_$status",
                message = SpotikLog.redact(detail?.message ?: text.take(500)),
                retryAfterSeconds = if (status == 429) {
                    SpotikApi.parseRetryAfter(response.headers[HttpHeaders.RetryAfter])
                } else {
                    null
                },
            )
        }
        return response
    }
}

/** Selected primary `source` and remaining `alt_sources` JSON recipes for a manifest track. */
data class DiscoverSourceSelection(
    val primary: JsonObject,
    val alts: List<JsonObject>,
)

/**
 * Pure helper shared by Desktop and Android bridges to turn cookie-less `/v1/sources/search`
 * candidates into canonical protocol `source`/`alt_sources` recipes and `SetAdd` ops.
 */
object DiscoverSourcesPlanner {
    private const val MAX_ALT_SOURCES = 12

    fun selectSources(
        artist: String,
        title: String,
        candidates: List<SourceCandidateDto>,
        albumLevel: Boolean = false,
    ): DiscoverSourceSelection {
        val normTitle = normalizeMatchText(title)
        val verifiedFlacHttp = candidates.firstOrNull { c ->
            c.verified &&
                c.sourceType.equals("http", ignoreCase = true) &&
                c.quality.contains("flac", ignoreCase = true) &&
                isSafeHttpUrl(c.url) &&
                matchesCandidateTitle(normTitle, c, requireExplicitMatch = albumLevel || hasInspectableFilename(c))
        }
        val primaryCandidate = verifiedFlacHttp
        val fallbackQuery = buildYouTubeQuery(artist, title)
        val primaryJson = if (primaryCandidate != null) {
            candidateToRecipe(primaryCandidate)
        } else {
            buildJsonObject {
                put("provider", "youtube")
                put("source_type", "youtube")
                put("quality", "opus")
                put("query", fallbackQuery)
            }
        }
        val alts = candidates.asSequence()
            .filter { it !== primaryCandidate }
            .mapNotNull(::candidateToRecipeOrNull)
            .filter { CanonicalJson.compact(it) != CanonicalJson.compact(primaryJson) }
            .take(MAX_ALT_SOURCES)
            .toList()
        return DiscoverSourceSelection(
            primary = primaryJson,
            alts = CanonicalJson.canonicalRecipeList(alts),
        )
    }

    private fun hasInspectableFilename(c: SourceCandidateDto): Boolean {
        if (!c.files.isNullOrEmpty()) return true
        val rawUrl = c.url?.trim().orEmpty()
        if (rawUrl.isEmpty()) return false
        return extractBasenameWithoutExt(rawUrl).isNotEmpty()
    }

    private fun matchesCandidateTitle(
        normTitle: String,
        c: SourceCandidateDto,
        requireExplicitMatch: Boolean,
    ): Boolean {
        if (normTitle.isEmpty()) return !requireExplicitMatch
        val names = buildList {
            c.files?.forEach { f ->
                val base = extractBasenameWithoutExt(f)
                if (base.isNotEmpty()) add(base)
            }
            c.url?.trim()?.takeIf { it.isNotEmpty() }?.let { u ->
                val base = extractBasenameWithoutExt(u)
                if (base.isNotEmpty()) add(base)
            }
        }
        if (names.isEmpty()) return !requireExplicitMatch
        return names.any { rawName ->
            val normName = normalizeMatchText(percentDecodeBasic(rawName))
            if (normName.isEmpty()) return@any false
            normName == normTitle ||
                " $normName ".contains(" $normTitle ")
        }
    }

    private fun extractBasenameWithoutExt(raw: String): String {
        val noQuery = raw.substringBefore('?').substringBefore('#').trimEnd('/')
        val base = noQuery.substringAfterLast('/').substringAfterLast('\\')
        val dot = base.lastIndexOf('.')
        return if (dot > 0) base.substring(0, dot) else base
    }

    private fun percentDecodeBasic(raw: String): String {
        if ('%' !in raw) return raw
        val out = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '%' && i + 2 < raw.length) {
                val hi = raw[i + 1].digitToIntOrNull(16)
                val lo = raw[i + 2].digitToIntOrNull(16)
                if (hi != null && lo != null) {
                    val b = (hi shl 4) or lo
                    if (b in 0x20..0x7E) {
                        out.append(b.toChar())
                        i += 3
                        continue
                    }
                }
            }
            out.append(ch)
            i++
        }
        return out.toString()
    }

    private fun normalizeMatchText(raw: String): String {
        val sb = StringBuilder(raw.length)
        var lastSpace = true
        for (ch in raw.trim().lowercase()) {
            if (ch.isLetterOrDigit()) {
                sb.append(ch)
                lastSpace = false
            } else if (!lastSpace) {
                sb.append(' ')
                lastSpace = true
            }
        }
        return sb.toString().trim()
    }

    fun buildTrackAddOp(
        trackId: String,
        deviceId: String,
        ts: String,
        nowIso: String,
        title: String,
        artists: List<String>,
        album: String? = null,
        albumArtist: String? = null,
        releaseDate: String? = null,
        trackNo: Int = 0,
        discNo: Int = 0,
        durationMs: Long = 0L,
        isrc: String? = null,
        artworkUrl: String? = null,
        sources: DiscoverSourceSelection,
    ): WireOp {
        val safeDevice = deviceId.trim().replace(Regex("[^A-Za-z0-9_.:-]"), "_").ifEmpty { "device" }
        val opId = "${safeDevice}_$ts".take(128)
        val cleanArtists = artists.map { it.trim() }.filter { it.isNotEmpty() }
        val normIsrc = SpotikValidation.normalizeIsrc(isrc)
        val safeArtwork = artworkUrl?.trim()?.takeIf(::isSafeHttpUrl)
        val fields = buildJsonObject {
            put("title", title.trim())
            if (cleanArtists.isNotEmpty()) {
                put("artists", JsonArray(cleanArtists.map(::JsonPrimitive)))
            }
            album?.trim()?.takeIf { it.isNotEmpty() }?.let { put("album", it) }
            albumArtist?.trim()?.takeIf { it.isNotEmpty() }?.let { put("album_artist", it) }
            releaseDate?.trim()?.takeIf { it.isNotEmpty() }?.let { put("release_date", it) }
            if (trackNo > 0) put("track_no", trackNo.toLong())
            if (discNo > 0) put("disc_no", discNo.toLong())
            if (durationMs > 0L) put("duration_ms", durationMs)
            normIsrc?.let { put("isrc", it) }
            safeArtwork?.let { put("artwork_url", it) }
            put("source", sources.primary)
            if (sources.alts.isNotEmpty()) {
                put("alt_sources", JsonArray(sources.alts))
            }
            put("added_at", nowIso)
        }
        return WireOp(
            opId = opId,
            deviceId = safeDevice,
            trackId = trackId,
            ts = ts,
            set = Sets.add(fields),
        )
    }

    private fun buildYouTubeQuery(artist: String, title: String): String {
        val a = artist.trim()
        val t = title.trim()
        return when {
            a.isNotEmpty() && t.isNotEmpty() -> "$a - $t"
            t.isNotEmpty() -> t
            else -> a
        }
    }

    private fun candidateToRecipe(c: SourceCandidateDto): JsonObject =
        candidateToRecipeOrNull(c) ?: buildJsonObject {
            put("provider", c.provider.ifBlank { "youtube" })
            put("source_type", c.sourceType.ifBlank { "youtube" })
            put("quality", c.quality.ifBlank { "opus" })
        }

    private fun candidateToRecipeOrNull(c: SourceCandidateDto): JsonObject? {
        val st = c.sourceType.trim().lowercase()
        val obj = when (st) {
            "http" -> {
                val safeUrl = c.url?.trim()?.takeIf(::isSafeHttpUrl) ?: return null
                buildJsonObject {
                    put("provider", c.provider.trim().ifEmpty { "http" })
                    put("source_type", "http")
                    if (c.quality.isNotBlank()) put("quality", c.quality.trim())
                    put("url", safeUrl)
                    if (c.verified) put("verified", true)
                    if (c.sizeBytes > 0L) put("size_bytes", c.sizeBytes)
                }
            }
            "torrent" -> {
                val ih = c.infohash?.trim()?.takeIf { it.isNotEmpty() }
                val mag = c.magnetUri?.trim()?.takeIf { it.startsWith("magnet:?", ignoreCase = true) }
                if (ih == null && mag == null) return null
                buildJsonObject {
                    put("provider", c.provider.trim().ifEmpty { "torrent" })
                    put("source_type", "torrent")
                    if (c.quality.isNotBlank()) put("quality", c.quality.trim())
                    ih?.let { put("infohash", it) }
                    mag?.let { put("magnet_uri", it) }
                    if (!c.files.isNullOrEmpty()) {
                        put("files", JsonArray(c.files.map { JsonPrimitive(it) }))
                    }
                    if (c.seeders > 0) put("seeders", c.seeders)
                    if (c.sizeBytes > 0L) put("size_bytes", c.sizeBytes)
                    if (c.verified) put("verified", true)
                }
            }
            "youtube" -> {
                val q = c.query?.trim()?.takeIf { it.isNotEmpty() } ?: return null
                buildJsonObject {
                    put("provider", c.provider.trim().ifEmpty { "youtube" })
                    put("source_type", "youtube")
                    put("quality", c.quality.trim().ifEmpty { "opus" })
                    put("query", q)
                }
            }
            else -> return null
        }
        return if (SpotikValidation.hasSecretKey(obj)) null else obj
    }

    internal fun isSafeHttpUrl(raw: String?): Boolean {
        val s = raw?.trim().orEmpty()
        if (!s.startsWith("https://", ignoreCase = true) && !s.startsWith("http://", ignoreCase = true)) {
            return false
        }
        val authority = s.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        return authority.isNotEmpty() && '@' !in authority
    }
}
