package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.decodeURLQueryComponent
import io.ktor.http.encodeURLParameter
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

private val YANDEX_BARE_TOKEN_REGEX = Regex("""^y[0-9]_[A-Za-z0-9._\-]{4,}$""")
private val YANDEX_FRAGMENT_TOKEN_REGEX = Regex("""^[A-Za-z0-9._\-]{4,}$""")

/**
 * Extracts a Yandex Music OAuth access token from either:
 * - a full redirect URL containing `#access_token=...` (on a Yandex HTTPS host), or
 * - a bare `y0_...` token (trimmed, no whitespace or line breaks).
 *
 * Returns `null` for blank, malformed, or unsupported inputs.
 */
fun extractYandexOAuthToken(rawInput: String): String? {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }) return null

    if ("://" in trimmed) {
        val schemeEnd = trimmed.indexOf("://")
        val authority = trimmed.substring(schemeEnd + 3)
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
        if (authority.isEmpty() || '@' in authority) return null
        val url = runCatching { Url(trimmed) }.getOrNull() ?: return null
        if (!url.protocol.name.equals("https", ignoreCase = true)) return null
        if (!url.user.isNullOrEmpty() || !url.password.isNullOrEmpty()) return null
        if (!isAllowedYandexHost(url.host)) return null
        return extractAccessTokenFromFragment(url.fragment)
    }

    if (trimmed.startsWith("#")) {
        return extractAccessTokenFromFragment(trimmed.removePrefix("#"))
    }

    return trimmed.takeIf { YANDEX_BARE_TOKEN_REGEX.matches(it) }
}

private fun isAllowedYandexHost(rawHost: String): Boolean {
    val host = rawHost.lowercase()
    if (host.isBlank()) return false
    val allowed = listOf("yandex.ru", "yandex.com", "yandex.net")
    return allowed.any { host == it || host.endsWith(".$it") }
}

private fun extractAccessTokenFromFragment(fragment: String): String? {
    if (fragment.isBlank()) return null
    for (part in fragment.split('&')) {
        val eq = part.indexOf('=')
        if (eq <= 0) continue
        val key = runCatching { part.substring(0, eq).decodeURLQueryComponent() }.getOrNull() ?: continue
        if (key != "access_token") continue
        val value = runCatching { part.substring(eq + 1).decodeURLQueryComponent().trim() }.getOrNull()
            ?: return null
        if (value.isEmpty() || value.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }) {
            return null
        }
        return value.takeIf { YANDEX_FRAGMENT_TOKEN_REGEX.matches(it) }
    }
    return null
}

/**
 * KMP Ktor client for Yandex Music library import using an OAuth token.
 *
 * The token is sent exclusively in the `Authorization: OAuth ...` header, registered with
 * [SpotikLog], and never included in exception messages.
 */
class YandexImportClient(
    private val apiBaseUrl: String = DEFAULT_API_BASE_URL,
) : ExternalServiceClient {

    override val service: ExternalMusicService = ExternalMusicService.YANDEX

    private val root: String = validateBaseUrl(apiBaseUrl)

    override suspend fun fetchAccountAndPlaylists(
        client: HttpClient,
        credential: ExternalAuthCredential,
    ): Pair<ExternalAccountInfo, List<ExternalPlaylistSummary>> {
        val token = requireToken(credential)

        val statusObj = getJsonObject(
            client = client,
            url = "$root/account/status",
            token = token,
        )
        val statusResult = statusObj["result"] as? JsonObject
        val accountObj = statusResult?.get("account") as? JsonObject
        val uid = accountObj?.idStr("uid") ?: statusResult?.idStr("uid")
            ?: throw ExternalImportException(
                code = "auth_expired",
                message = "Не удалось определить аккаунт Яндекс Музыки. Войдите снова.",
            )
        val displayName = accountObj?.nonBlankStr("displayName")
            ?: statusResult?.nonBlankStr("displayName")
            ?: accountObj?.nonBlankStr("login")
            ?: "Yandex Music"

        val encodedUid = uid.encodeURLPathPart()
        val playlists = ArrayList<ExternalPlaylistSummary>()

        val likesObj = getJsonObject(
            client = client,
            url = "$root/users/$encodedUid/likes/tracks",
            token = token,
        )
        val likedCount = (((likesObj["result"] as? JsonObject)
            ?.get("library") as? JsonObject)
            ?.get("tracks") as? JsonArray)
            ?.size ?: 0
        playlists += ExternalPlaylistSummary(
            id = "$LIKES_ID_PREFIX$uid",
            name = "Мне нравится",
            trackCount = likedCount,
            isPrivate = true,
            isLiked = true,
        )

        val listObj = getJsonObject(
            client = client,
            url = "$root/users/$encodedUid/playlists/list",
            token = token,
        )
        val rawPlaylists = (listObj["result"] as? JsonArray).orEmpty()
        for (el in rawPlaylists) {
            val p = el as? JsonObject ?: continue
            val kind = p.idStr("kind") ?: continue
            val title = p.nonBlankStr("title") ?: "Playlist $kind"
            val coverObj = p["cover"] as? JsonObject
            val rawCover = coverObj?.nonBlankStr("uri")
                ?: (coverObj?.get("itemsUri") as? JsonArray)
                    ?.firstOrNull()
                    ?.let { runCatching { it.jsonPrimitive.contentOrNull?.trim() }.getOrNull() }
                    ?.takeIf { it.isNotEmpty() }
            val visibility = p.nonBlankStr("visibility")
            playlists += ExternalPlaylistSummary(
                id = "$uid:$kind",
                name = title,
                description = p.nonBlankStr("description"),
                coverUrl = normalizeYandexCover(rawCover),
                trackCount = p.int("trackCount"),
                isPrivate = visibility != "public",
                isLiked = false,
            )
        }

        val account = ExternalAccountInfo(
            service = ExternalMusicService.YANDEX,
            userId = uid,
            displayName = displayName,
        )
        return account to playlists
    }

    override suspend fun fetchPlaylistTracks(
        client: HttpClient,
        credential: ExternalAuthCredential,
        playlist: ExternalPlaylistSummary,
        onProgress: (loaded: Int, total: Int?) -> Unit,
    ): ExternalPlaylistTracks {
        val token = requireToken(credential)
        return if (playlist.isLiked) {
            fetchLikedTracks(client, token, playlist, onProgress)
        } else {
            fetchUserPlaylistTracks(client, token, playlist, onProgress)
        }
    }

    private suspend fun fetchLikedTracks(
        client: HttpClient,
        token: String,
        playlist: ExternalPlaylistSummary,
        onProgress: (loaded: Int, total: Int?) -> Unit,
    ): ExternalPlaylistTracks {
        val uid = parseLikesUid(playlist.id)
        val likesObj = getJsonObject(
            client = client,
            url = "$root/users/${uid.encodeURLPathPart()}/likes/tracks",
            token = token,
        )
        val items = (((likesObj["result"] as? JsonObject)
            ?.get("library") as? JsonObject)
            ?.get("tracks") as? JsonArray).orEmpty()

        data class LikedRef(
            val trackId: String,
            val albumId: String?,
            val queryId: String,
        )

        val refs = ArrayList<LikedRef>(items.size)
        for (el in items) {
            val item = el as? JsonObject ?: continue
            val id = item.idStr("id") ?: continue
            val albumId = item.idStr("albumId")
            refs += LikedRef(
                trackId = id,
                albumId = albumId,
                queryId = if (albumId != null) "$id:$albumId" else id,
            )
        }

        val total = refs.size
        if (total == 0) {
            onProgress(0, 0)
            return ExternalPlaylistTracks(
                summary = playlist,
                tracks = emptyList(),
                warnings = listOf("empty_playlist"),
            )
        }

        val uniqueQueryIds = LinkedHashSet<String>(total)
        for (ref in refs) uniqueQueryIds += ref.queryId

        val byId = HashMap<String, ImportedTrackDto>(uniqueQueryIds.size)
        val byIdAndAlbum = HashMap<String, ImportedTrackDto>(uniqueQueryIds.size)
        val warnings = ArrayList<String>()
        var loaded = 0
        for (chunk in uniqueQueryIds.chunked(TRACK_BATCH_SIZE)) {
            val batch = fetchTracksChunk(client, token, chunk)
            indexFetchedTracks(batch, byId, byIdAndAlbum)
            loaded += chunk.size
            onProgress(loaded.coerceAtMost(total), total)
        }

        val tracks = ArrayList<ImportedTrackDto>(total)
        var unresolved = 0
        for (ref in refs) {
            val resolved = (ref.albumId?.let { byIdAndAlbum["${ref.trackId}:$it"] })
                ?: byId[ref.trackId]
            if (resolved != null) {
                tracks += resolved
            } else {
                unresolved += 1
            }
        }
        if (unresolved > 0) warnings += "some_tracks_unavailable"
        if (tracks.isEmpty()) warnings += "empty_playlist"
        return ExternalPlaylistTracks(summary = playlist, tracks = tracks, warnings = warnings)
    }

    private suspend fun fetchUserPlaylistTracks(
        client: HttpClient,
        token: String,
        playlist: ExternalPlaylistSummary,
        onProgress: (loaded: Int, total: Int?) -> Unit,
    ): ExternalPlaylistTracks {
        val (uid, kind) = parsePlaylistRef(playlist.id)
        val obj = getJsonObject(
            client = client,
            url = "$root/users/${uid.encodeURLPathPart()}/playlists/${kind.encodeURLPathPart()}?rich-tracks=true",
            token = token,
        )
        val rawItems = ((obj["result"] as? JsonObject)?.get("tracks") as? JsonArray).orEmpty()
        val total = rawItems.size
        if (total == 0) {
            onProgress(0, 0)
            return ExternalPlaylistTracks(
                summary = playlist,
                tracks = emptyList(),
                warnings = listOf("empty_playlist"),
            )
        }

        data class MissingSlot(
            val index: Int,
            val trackId: String,
            val albumId: String?,
            val queryId: String,
        )

        val slots = arrayOfNulls<ImportedTrackDto>(total)
        val missing = ArrayList<MissingSlot>()
        var inlineLoaded = 0

        for (i in rawItems.indices) {
            val item = rawItems[i] as? JsonObject ?: continue
            val richTrack = item["track"] as? JsonObject
            if (richTrack != null) {
                val mapped = mapYandexTrack(richTrack)
                if (mapped != null) {
                    slots[i] = mapped
                    inlineLoaded += 1
                }
            } else {
                val id = item.idStr("id") ?: continue
                val albumId = item.idStr("albumId")
                val queryId = if (albumId != null) "$id:$albumId" else id
                missing += MissingSlot(index = i, trackId = id, albumId = albumId, queryId = queryId)
            }
        }

        val warnings = ArrayList<String>()
        if (missing.isNotEmpty()) {
            val uniqueQueryIds = LinkedHashSet<String>(missing.size)
            for (slot in missing) uniqueQueryIds += slot.queryId

            val byId = HashMap<String, ImportedTrackDto>(uniqueQueryIds.size)
            val byIdAndAlbum = HashMap<String, ImportedTrackDto>(uniqueQueryIds.size)
            var loaded = inlineLoaded
            onProgress(loaded, total)

            for (chunk in uniqueQueryIds.chunked(TRACK_BATCH_SIZE)) {
                val batch = fetchTracksChunk(client, token, chunk)
                indexFetchedTracks(batch, byId, byIdAndAlbum)
                loaded = (loaded + chunk.size).coerceAtMost(total)
                onProgress(loaded, total)
            }

            var unresolved = 0
            for (slot in missing) {
                val resolved = (slot.albumId?.let { byIdAndAlbum["${slot.trackId}:$it"] })
                    ?: byId[slot.trackId]
                if (resolved != null) {
                    slots[slot.index] = resolved
                } else {
                    unresolved += 1
                }
            }
            if (unresolved > 0) warnings += "some_tracks_unavailable"
        }

        val finalTracks = slots.filterNotNull()
        if (finalTracks.isEmpty()) warnings += "empty_playlist"
        onProgress(finalTracks.size, total)
        return ExternalPlaylistTracks(summary = playlist, tracks = finalTracks, warnings = warnings)
    }

    private fun indexFetchedTracks(
        batch: List<JsonObject>,
        byId: MutableMap<String, ImportedTrackDto>,
        byIdAndAlbum: MutableMap<String, ImportedTrackDto>,
    ) {
        for (trackObj in batch) {
            val mapped = mapYandexTrack(trackObj) ?: continue
            val id = trackObj.idStr("id") ?: continue
            byId.putIfAbsent(id, mapped)
            val firstAlbumId = ((trackObj["albums"] as? JsonArray)?.firstOrNull() as? JsonObject)
                ?.idStr("id")
            if (firstAlbumId != null) {
                byIdAndAlbum.putIfAbsent("$id:$firstAlbumId", mapped)
            }
        }
    }

    private suspend fun fetchTracksChunk(
        client: HttpClient,
        token: String,
        trackIds: List<String>,
    ): List<JsonObject> {
        val encodedIds = trackIds.joinToString(",").encodeURLParameter()
        val resp = client.post("$root/tracks") {
            applyYandexHeaders(token)
            contentType(ContentType.Application.FormUrlEncoded)
            setBody("track-ids=$encodedIds&with-positions=false")
        }
        val obj = parseJsonResponse(resp)
        return (obj["result"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    }

    private suspend fun getJsonObject(
        client: HttpClient,
        url: String,
        token: String,
    ): JsonObject {
        val resp = client.get(url) {
            applyYandexHeaders(token)
        }
        return parseJsonResponse(resp)
    }

    private fun HttpRequestBuilder.applyYandexHeaders(token: String) {
        header(HttpHeaders.Authorization, "OAuth $token")
        header(HEADER_YANDEX_CLIENT, YANDEX_CLIENT_VALUE)
        header(HttpHeaders.AcceptLanguage, "ru")
        header(HttpHeaders.Accept, ContentType.Application.Json.toString())
    }

    private suspend fun parseJsonResponse(
        resp: HttpResponse,
    ): JsonObject {
        val status = resp.status.value
        val body = resp.bodyAsText()
        when (status) {
            401 -> throw ExternalImportException(
                code = "auth_expired",
                message = "Токен Яндекс Музыки недействителен или истёк. Войдите снова.",
            )
            403 -> throw ExternalImportException(
                code = "captcha_or_blocked",
                message = "Яндекс Музыка заблокировала запрос или требует капчу (HTTP 403).",
            )
        }
        if (status !in 200..299) {
            throw ExternalImportException(
                code = "yandex_http_$status",
                message = "Яндекс Музыка вернула HTTP $status.",
            )
        }
        return try {
            SpotikJson.parseToJsonElement(body) as? JsonObject
                ?: throw ExternalImportException(
                    code = "invalid_response",
                    message = "Некорректный ответ от Яндекс Музыки.",
                )
        } catch (e: ExternalImportException) {
            throw e
        } catch (e: Exception) {
            val lower = body.lowercase()
            if ("captcha" in lower || "smartcaptcha" in lower || lower.startsWith("<!doctype html")) {
                throw ExternalImportException(
                    code = "captcha_or_blocked",
                    message = "Яндекс Музыка вернула капчу вместо данных.",
                    cause = e,
                )
            }
            throw ExternalImportException(
                code = "invalid_response",
                message = "Не удалось разобрать ответ Яндекс Музыки.",
                cause = e,
            )
        }
    }

    private fun mapYandexTrack(track: JsonObject): ImportedTrackDto? {
        val rawTitle = track.nonBlankStr("title") ?: return null
        val version = track.nonBlankStr("version")
        val title = if (version != null && !rawTitle.contains(version, ignoreCase = true)) {
            "$rawTitle ($version)"
        } else {
            rawTitle
        }
        val artists = (track["artists"] as? JsonArray).orEmpty().mapNotNull { el ->
            (el as? JsonObject)?.nonBlankStr("name")
        }
        val firstAlbum = (track["albums"] as? JsonArray)?.firstOrNull() as? JsonObject
        val album = firstAlbum?.nonBlankStr("title")
        val durationMs = track.long("durationMs")?.takeIf { it > 0L }
        val artworkUrl = normalizeYandexCover(
            track.nonBlankStr("coverUri") ?: firstAlbum?.nonBlankStr("coverUri"),
        )
        val trackId = track.idStr("id")
        return ImportedTrackDto(
            title = title,
            artists = artists,
            album = album,
            durationMs = durationMs,
            artworkUrl = artworkUrl,
            externalId = trackId,
            externalSource = if (trackId != null) "yandex" else null,
        )
    }

    private fun requireToken(credential: ExternalAuthCredential): String {
        val yandex = credential as? ExternalAuthCredential.YandexOAuth
            ?: throw ExternalImportException(
                code = "invalid_credential",
                message = "Ожидался OAuth-токен Яндекс Музыки.",
            )
        registerExternalCredentialSecrets(yandex)
        val token = yandex.accessToken.trim()
        if (token.isEmpty()) {
            throw ExternalImportException(
                code = "auth_expired",
                message = "Токен Яндекс Музыки отсутствует. Войдите снова.",
            )
        }
        SpotikLog.registerSecret(token)
        return token
    }

    private fun parseLikesUid(id: String): String {
        val uid = id.removePrefix(LIKES_ID_PREFIX).trim()
        if (uid.isEmpty() || '/' in uid || ".." in uid) {
            throw ExternalImportException(
                code = "invalid_playlist",
                message = "Некорректный идентификатор «Мне нравится».",
            )
        }
        return uid
    }

    private fun parsePlaylistRef(id: String): Pair<String, String> {
        val parts = id.split(':')
        if (parts.size != 2) {
            throw ExternalImportException(
                code = "invalid_playlist",
                message = "Некорректный идентификатор плейлиста Яндекс Музыки.",
            )
        }
        val uid = parts[0].trim()
        val kind = parts[1].trim()
        if (uid.isEmpty() || kind.isEmpty() || '/' in uid || '/' in kind || ".." in uid || ".." in kind) {
            throw ExternalImportException(
                code = "invalid_playlist",
                message = "Некорректный идентификатор плейлиста Яндекс Музыки.",
            )
        }
        return uid to kind
    }

    internal companion object {
        const val DEFAULT_API_BASE_URL = "https://api.music.yandex.net"
        const val HEADER_YANDEX_CLIENT = "X-Yandex-Music-Client"
        const val YANDEX_CLIENT_VALUE = "YandexMusicAndroid/26111171"
        const val LIKES_ID_PREFIX = "yandex:likes:"
        const val TRACK_BATCH_SIZE = 250

        internal fun normalizeYandexCover(raw: String?): String? {
            val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val sized = trimmed.replace("%%", "400x400")
            val full = when {
                sized.startsWith("https://", ignoreCase = true) ||
                    sized.startsWith("http://", ignoreCase = true) -> sized
                sized.startsWith("//") -> "https:$sized"
                "://" in sized -> return null
                sized.startsWith("javascript:", ignoreCase = true) ||
                    sized.startsWith("data:", ignoreCase = true) ||
                    sized.startsWith("file:", ignoreCase = true) -> return null
                else -> "https://$sized"
            }
            val parsed = runCatching { Url(full) }.getOrNull() ?: return null
            val scheme = parsed.protocol.name.lowercase()
            if (scheme != "https" && scheme != "http") return null
            if (!parsed.user.isNullOrEmpty() || !parsed.password.isNullOrEmpty()) return null
            if (parsed.host.isBlank()) return null
            return full
        }

        private fun validateBaseUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            require(
                trimmed.startsWith("https://", ignoreCase = true) ||
                    trimmed.startsWith("http://", ignoreCase = true),
            ) { "YandexImportClient apiBaseUrl must use http or https" }
            val schemeEnd = trimmed.indexOf("://")
            val authority = trimmed.substring(schemeEnd + 3)
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
            require(authority.isNotEmpty() && '@' !in authority) {
                "YandexImportClient apiBaseUrl must not contain credentials"
            }
            val parsed = Url(trimmed)
            require(parsed.host.isNotBlank()) { "YandexImportClient apiBaseUrl must have a host" }
            return trimmed
        }

        private fun JsonObject.nonBlankStr(key: String): String? =
            runCatching { this[key]?.jsonPrimitive?.contentOrNull?.trim() }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }

        private fun JsonObject.idStr(key: String): String? {
            val primitive = runCatching { this[key]?.jsonPrimitive }.getOrNull() ?: return null
            val raw = primitive.contentOrNull?.trim()
                ?: primitive.longOrNull?.toString()
                ?: return null
            return raw.takeIf { it.isNotEmpty() }
        }

        private fun JsonObject.long(key: String): Long? =
            runCatching { this[key]?.jsonPrimitive?.longOrNull }.getOrNull()

        private fun JsonObject.int(key: String): Int? =
            runCatching { this[key]?.jsonPrimitive?.intOrNull }.getOrNull()
    }
}
