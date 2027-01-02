package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.decodeURLPart
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * KMP Spotify importer client backed by Pathfinder GraphQL (`api-partner.spotify.com`) with
 * automatic fallback to REST v1 (`api.spotify.com/v1`) when persisted queries are rejected.
 */
class SpotifyImportClient(
    private val pathfinderUrl: String = DEFAULT_PATHFINDER_URL,
    private val restBaseUrl: String = DEFAULT_REST_BASE_URL,
    private val tokenBaseUrl: String = SPOTIFY_OPEN_BASE_URL,
    private val gistUrl: String = SPOTIFY_NUANCE_GIST_URL,
    private val nowMs: () -> Long = ::spotikNowMs,
) : ExternalServiceClient {

    override val service: ExternalMusicService = ExternalMusicService.SPOTIFY

    companion object {
        const val DEFAULT_PATHFINDER_URL = "https://api-partner.spotify.com/pathfinder/v2/query"
        const val DEFAULT_REST_BASE_URL = "https://api.spotify.com/v1"

        const val HASH_LIBRARY_V3 =
            "2de10199b2441d6e4ae875f27d2db361020c399fb10b03951120223fbed10b08"
        const val HASH_FETCH_LIBRARY_TRACKS =
            "087278b20b743578a6262c2b0b4bcd20d879c503cc359a2285baf083ef944240"
        const val HASH_FETCH_PLAYLIST =
            "63df14979e27306db09b9f71c4c1a792440026e64c39ebc6381df43d46342807"

        const val LIKED_PLAYLIST_ID = "spotify:liked"
        const val MAX_LIBRARY_PAGES = 20
        const val LIBRARY_PAGE_SIZE = 50
        const val LIKED_TRACKS_PAGE_SIZE = 50
        const val PLAYLIST_TRACKS_PAGE_SIZE = 100
        const val MAX_TRACKS_PER_PLAYLIST = 10_000
        const val MAX_TRACK_PAGES = 200
    }

    private class PersistedQueryUnavailableException(message: String) : Exception(message)

    private class AuthRejectedException(val status: Int, message: String) : Exception(message)

    private class RestStatusException(val status: Int, message: String) : Exception(message)

    private class SpotifyAuthSession(
        initialBearer: String?,
        val clientToken: String?,
        val spDc: String?,
    ) {
        var bearerToken: String? = initialBearer
            ?.trim()
            ?.let { raw ->
                if (raw.startsWith("bearer ", ignoreCase = true)) raw.substring(7).trim() else raw
            }
            ?.takeIf { it.isNotEmpty() }
            ?.also { SpotikLog.registerSecret(it) }
        private var refreshedOnce: Boolean = false

        val canRefresh: Boolean get() = !spDc.isNullOrBlank() && !refreshedOnce

        suspend fun ensureToken(
            client: HttpClient,
            tokenBaseUrl: String,
            gistUrl: String,
            nowMs: () -> Long,
        ): String {
            val current = bearerToken
            if (!current.isNullOrBlank()) return current
            return refresh(client, tokenBaseUrl, gistUrl, nowMs)
        }

        suspend fun refresh(
            client: HttpClient,
            tokenBaseUrl: String,
            gistUrl: String,
            nowMs: () -> Long,
        ): String {
            val cookie = spDc?.trim().orEmpty()
            if (cookie.isEmpty() || refreshedOnce) {
                throw ExternalImportException(
                    code = "auth_expired",
                    message = "Spotify session has expired",
                    recoverableHint = "Войдите в Spotify заново.",
                )
            }
            refreshedOnce = true
            val info = exchangeSpDcForAccessToken(
                client = client,
                spDc = cookie,
                tokenBaseUrl = tokenBaseUrl,
                gistUrl = gistUrl,
                nowMs = nowMs,
            )
            bearerToken = info.accessToken
            SpotikLog.registerSecret(info.accessToken)
            return info.accessToken
        }
    }

    private fun openSession(credential: ExternalAuthCredential): SpotifyAuthSession {
        if (credential !is ExternalAuthCredential.SpotifySession) {
            throw ExternalImportException(
                code = "invalid_credential",
                message = "Expected SpotifySession credential",
            )
        }
        registerExternalCredentialSecrets(credential)
        return SpotifyAuthSession(
            initialBearer = credential.bearerToken,
            clientToken = credential.clientToken?.trim()?.takeIf { it.isNotEmpty() },
            spDc = credential.spDc?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    override suspend fun fetchAccountAndPlaylists(
        client: HttpClient,
        credential: ExternalAuthCredential,
    ): Pair<ExternalAccountInfo, List<ExternalPlaylistSummary>> {
        val session = openSession(credential)
        session.ensureToken(client, tokenBaseUrl, gistUrl, nowMs)

        val playlists = try {
            val likedCount = fetchLikedCountGql(client, session)
            val userPlaylists = fetchLibraryPlaylistsGql(client, session)
            buildPlaylistList(likedCount, userPlaylists)
        } catch (e: PersistedQueryUnavailableException) {
            val likedCount = fetchLikedCountRest(client, session)
            val userPlaylists = fetchUserPlaylistsRest(client, session)
            buildPlaylistList(likedCount, userPlaylists)
        }

        val account = fetchAccountBestEffort(client, session)
        return account to playlists
    }

    override suspend fun fetchPlaylistTracks(
        client: HttpClient,
        credential: ExternalAuthCredential,
        playlist: ExternalPlaylistSummary,
        onProgress: (loaded: Int, total: Int?) -> Unit,
    ): ExternalPlaylistTracks {
        val session = openSession(credential)
        session.ensureToken(client, tokenBaseUrl, gistUrl, nowMs)

        val isLiked = playlist.isLiked || playlist.id == LIKED_PLAYLIST_ID
        val (tracks, warnings) = if (isLiked) {
            try {
                fetchLikedTracksGql(client, session, onProgress)
            } catch (e: PersistedQueryUnavailableException) {
                fetchLikedTracksRest(client, session, onProgress)
            }
        } else {
            val playlistId = normalizePlaylistId(playlist.id)
            if (playlistId.isEmpty()) {
                throw ExternalImportException("invalid_playlist_id", "Spotify playlist ID is empty")
            }
            try {
                fetchPlaylistTracksGql(client, session, playlistId, onProgress)
            } catch (e: PersistedQueryUnavailableException) {
                fetchPlaylistTracksRest(client, session, playlistId, onProgress)
            }
        }

        return ExternalPlaylistTracks(
            summary = playlist,
            tracks = tracks,
            warnings = warnings,
        )
    }

    private fun buildPlaylistList(
        likedCount: Int?,
        userPlaylists: List<ExternalPlaylistSummary>,
    ): List<ExternalPlaylistSummary> {
        val out = ArrayList<ExternalPlaylistSummary>(userPlaylists.size + 1)
        out += ExternalPlaylistSummary(
            id = LIKED_PLAYLIST_ID,
            name = "Liked Songs",
            trackCount = likedCount,
            isPrivate = true,
            isLiked = true,
            sourceUrl = "https://open.spotify.com/collection/tracks",
        )
        out += userPlaylists
        return out
    }

    private suspend fun fetchAccountBestEffort(
        client: HttpClient,
        session: SpotifyAuthSession,
    ): ExternalAccountInfo {
        return try {
            val obj = restGetJson(client, session, "/me")
            val id = obj.str("id")?.trim()?.takeIf { it.isNotEmpty() } ?: "me"
            val displayName = obj.str("display_name")?.trim()?.takeIf { it.isNotEmpty() } ?: id
            val avatar = bestImageUrl(obj["images"] as? JsonArray)
            ExternalAccountInfo(
                service = ExternalMusicService.SPOTIFY,
                userId = id,
                displayName = displayName,
                avatarUrl = avatar,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ExternalAccountInfo(
                service = ExternalMusicService.SPOTIFY,
                userId = "me",
                displayName = "Spotify",
            )
        }
    }

    private suspend fun fetchLikedCountGql(
        client: HttpClient,
        session: SpotifyAuthSession,
    ): Int? {
        val vars = buildJsonObject {
            put("offset", 0)
            put("limit", 1)
        }
        val root = gqlPost(client, session, "fetchLibraryTracks", HASH_FETCH_LIBRARY_TRACKS, vars)
        val tracksNode = root.obj("data")?.obj("me")?.obj("library")?.obj("tracks") ?: return null
        return tracksNode.int("totalCount")
    }

    private suspend fun fetchLibraryPlaylistsGql(
        client: HttpClient,
        session: SpotifyAuthSession,
    ): List<ExternalPlaylistSummary> {
        val result = ArrayList<ExternalPlaylistSummary>()
        val seenIds = HashSet<String>()
        var offset = 0

        for (page in 0 until MAX_LIBRARY_PAGES) {
            val vars = buildJsonObject {
                put("filters", buildJsonArray { add("Playlists") })
                put("order", JsonNull)
                put("textFilter", "")
                put(
                    "features",
                    buildJsonArray {
                        add("LIKED_SONGS")
                        add("YOUR_EPISODES_V2")
                        add("PRERELEASES")
                        add("EVENTS")
                    },
                )
                put("limit", LIBRARY_PAGE_SIZE)
                put("offset", offset)
                put("flatten", false)
                put("expandedFolders", buildJsonArray {})
                put("folderUri", JsonNull)
                put("includeFoldersWhenFlattening", true)
            }
            val root = gqlPost(client, session, "libraryV3", HASH_LIBRARY_V3, vars)
            val lib = root.obj("data")?.obj("me")?.obj("libraryV3") ?: break
            val items = lib["items"] as? JsonArray ?: break
            if (items.isEmpty()) break

            val totalCount = lib.int("totalCount")
            for (el in items) {
                val itemObj = (el as? JsonObject)?.obj("item") ?: continue
                if (itemObj.str("__typename") != "PlaylistResponseWrapper") continue
                val data = itemObj.obj("data") ?: continue
                val dataType = data.str("__typename")
                if (dataType != null && dataType != "Playlist") continue

                val uri = itemObj.str("_uri") ?: data.str("uri") ?: continue
                val id = extractIdFromSpotifyUri(uri, expectedKind = "playlist") ?: continue
                if (!seenIds.add(id)) continue

                val name = data.str("name")?.trim().orEmpty()
                if (name.isEmpty()) continue
                val description = data.str("description")?.trim()?.takeIf { it.isNotEmpty() }
                val coverUrl = extractNestedImagesUrl(data.obj("images"))
                val ownerName = data.obj("ownerV2")?.obj("data")?.str("name")?.trim()?.takeIf { it.isNotEmpty() }
                val trackCount = data.obj("content")?.int("totalCount")
                val isPrivate = data.bool("public") == false

                result += ExternalPlaylistSummary(
                    id = id,
                    name = name,
                    description = description,
                    coverUrl = coverUrl,
                    trackCount = trackCount,
                    isPrivate = isPrivate,
                    isLiked = false,
                    ownerName = ownerName,
                    sourceUrl = "https://open.spotify.com/playlist/$id",
                )
            }

            offset += items.size
            if (totalCount != null && offset >= totalCount) break
            if (items.size < LIBRARY_PAGE_SIZE && totalCount == null) break
        }
        return result
    }

    private suspend fun fetchLikedTracksGql(
        client: HttpClient,
        session: SpotifyAuthSession,
        onProgress: (loaded: Int, total: Int?) -> Unit,
    ): Pair<List<ImportedTrackDto>, List<String>> {
        val tracks = ArrayList<ImportedTrackDto>()
        val warnings = ArrayList<String>()
        var offset = 0
        var pageCount = 0
        var totalCount: Int? = null
        var truncated = false
        var skippedLocal = false

        while (tracks.size < MAX_TRACKS_PER_PLAYLIST && pageCount < MAX_TRACK_PAGES) {
            pageCount += 1
            val vars = buildJsonObject {
                put("offset", offset)
                put("limit", LIKED_TRACKS_PAGE_SIZE)
            }
            val root = gqlPost(client, session, "fetchLibraryTracks", HASH_FETCH_LIBRARY_TRACKS, vars)
            val node = root.obj("data")?.obj("me")?.obj("library")?.obj("tracks") ?: break
            if (totalCount == null) totalCount = node.int("totalCount")
            val items = node["items"] as? JsonArray ?: break
            if (items.isEmpty()) break

            for (el in items) {
                if (tracks.size >= MAX_TRACKS_PER_PLAYLIST) {
                    truncated = true
                    break
                }
                val itemObj = el as? JsonObject ?: continue
                val typeName = itemObj.str("__typename")
                if (typeName != null && typeName != "UserLibraryTrackResponse") continue
                val trackNode = itemObj.obj("track") ?: continue
                val parsed = parseGqlTrack(trackNode)
                if (parsed == null) {
                    if (looksLikeLocalUri(trackNode)) skippedLocal = true
                    continue
                }
                tracks += parsed
            }

            onProgress(tracks.size, totalCount)
            offset += items.size
            if (truncated) break
            if (totalCount != null && offset >= totalCount) break
            if (items.size < LIKED_TRACKS_PAGE_SIZE && totalCount == null) break
        }
        if (truncated ||
            (totalCount != null && offset < totalCount && (tracks.size >= MAX_TRACKS_PER_PLAYLIST || pageCount >= MAX_TRACK_PAGES))
        ) {
            warnings += "pagination_truncated"
        }
        if (skippedLocal) warnings += "skipped_local_tracks"
        if (tracks.isEmpty()) warnings += "empty_playlist"
        return tracks to warnings
    }

    private suspend fun fetchPlaylistTracksGql(
        client: HttpClient,
        session: SpotifyAuthSession,
        playlistId: String,
        onProgress: (loaded: Int, total: Int?) -> Unit,
    ): Pair<List<ImportedTrackDto>, List<String>> {
        val tracks = ArrayList<ImportedTrackDto>()
        val warnings = ArrayList<String>()
        var offset = 0
        var pageCount = 0
        var totalCount: Int? = null
        var truncated = false
        var skippedLocal = false
        val uri = "spotify:playlist:$playlistId"

        while (tracks.size < MAX_TRACKS_PER_PLAYLIST && pageCount < MAX_TRACK_PAGES) {
            pageCount += 1
            val vars = buildJsonObject {
                put("uri", uri)
                put("offset", offset)
                put("limit", PLAYLIST_TRACKS_PAGE_SIZE)
                put("enableWatchFeedEntrypoint", false)
            }
            val root = gqlPost(client, session, "fetchPlaylist", HASH_FETCH_PLAYLIST, vars)
            val playlistData = root.obj("data")?.obj("playlistV2")
                ?: throw ExternalImportException("not_found", "Spotify playlist not found")
            val typeName = playlistData.str("__typename")
            if (typeName != null && typeName != "Playlist") {
                throw ExternalImportException("not_found", "Spotify playlist not found")
            }
            val content = playlistData.obj("content") ?: break
            if (totalCount == null) totalCount = content.int("totalCount")
            val items = content["items"] as? JsonArray ?: break
            if (items.isEmpty()) break

            for (el in items) {
                if (tracks.size >= MAX_TRACKS_PER_PLAYLIST) {
                    truncated = true
                    break
                }
                val itemObj = el as? JsonObject ?: continue
                val wrapper = itemObj.obj("itemV2") ?: itemObj.obj("item") ?: continue
                val data = wrapper.obj("data") ?: continue
                val parsed = parseGqlTrack(data)
                if (parsed == null) {
                    if (looksLikeLocalUri(data)) skippedLocal = true
                    continue
                }
                tracks += parsed
            }

            onProgress(tracks.size, totalCount)
            offset += items.size
            if (truncated) break
            if (totalCount != null && offset >= totalCount) break
            if (items.size < PLAYLIST_TRACKS_PAGE_SIZE && totalCount == null) break
        }

        if (truncated ||
            (totalCount != null && offset < totalCount && (tracks.size >= MAX_TRACKS_PER_PLAYLIST || pageCount >= MAX_TRACK_PAGES))
        ) {
            warnings += "pagination_truncated"
        }
        if (skippedLocal) warnings += "skipped_local_tracks"
        if (tracks.isEmpty()) warnings += "empty_playlist"
        return tracks to warnings
    }

    private suspend fun fetchLikedCountRest(
        client: HttpClient,
        session: SpotifyAuthSession,
    ): Int? {
        return try {
            restGetJson(client, session, "/me/tracks?limit=1&offset=0").int("total")
        } catch (e: CancellationException) {
            throw e
        } catch (e: ExternalImportException) {
            if (e.code == "auth_expired") throw e
            null
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun fetchUserPlaylistsRest(
        client: HttpClient,
        session: SpotifyAuthSession,
    ): List<ExternalPlaylistSummary> {
        val result = ArrayList<ExternalPlaylistSummary>()
        val seenIds = HashSet<String>()
        var nextPathOrUrl: String? = "/me/playlists?limit=$LIBRARY_PAGE_SIZE&offset=0"
        var page = 0

        while (nextPathOrUrl != null && page < MAX_LIBRARY_PAGES) {
            val obj = restGetJson(client, session, nextPathOrUrl)
            val items = obj["items"] as? JsonArray ?: break
            for (el in items) {
                val p = el as? JsonObject ?: continue
                val id = p.str("id")?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                if (!seenIds.add(id)) continue
                val name = p.str("name")?.trim().orEmpty()
                if (name.isEmpty()) continue
                val description = p.str("description")?.trim()?.takeIf { it.isNotEmpty() }
                val coverUrl = bestImageUrl(p["images"] as? JsonArray)
                val ownerName = p.obj("owner")?.let { it.str("display_name") ?: it.str("id") }?.trim()?.takeIf { it.isNotEmpty() }
                val trackCount = p.obj("tracks")?.int("total") ?: p.obj("items")?.int("total")
                val isPrivate = p.bool("public") == false

                result += ExternalPlaylistSummary(
                    id = id,
                    name = name,
                    description = description,
                    coverUrl = coverUrl,
                    trackCount = trackCount,
                    isPrivate = isPrivate,
                    isLiked = false,
                    ownerName = ownerName,
                    sourceUrl = "https://open.spotify.com/playlist/$id",
                )
            }
            nextPathOrUrl = validateRestNextUrl(obj.str("next"))
            page += 1
        }
        return result
    }

    private suspend fun fetchLikedTracksRest(
        client: HttpClient,
        session: SpotifyAuthSession,
        onProgress: (loaded: Int, total: Int?) -> Unit,
    ): Pair<List<ImportedTrackDto>, List<String>> =
        fetchTracksPageLoopRest(
            client = client,
            session = session,
            initialPath = "/me/tracks?limit=$LIKED_TRACKS_PAGE_SIZE&offset=0",
            onProgress = onProgress,
        )

    private suspend fun fetchPlaylistTracksRest(
        client: HttpClient,
        session: SpotifyAuthSession,
        playlistId: String,
        onProgress: (loaded: Int, total: Int?) -> Unit,
    ): Pair<List<ImportedTrackDto>, List<String>> {
        val encoded = playlistId.encodeURLPathPart()
        return try {
            fetchTracksPageLoopRest(
                client = client,
                session = session,
                initialPath = "/playlists/$encoded/items?limit=$PLAYLIST_TRACKS_PAGE_SIZE&offset=0",
                onProgress = onProgress,
            )
        } catch (e: RestStatusException) {
            if (e.status == 404 || e.status == 400) {
                try {
                    fetchTracksPageLoopRest(
                        client = client,
                        session = session,
                        initialPath = "/playlists/$encoded/tracks?limit=$PLAYLIST_TRACKS_PAGE_SIZE&offset=0",
                        onProgress = onProgress,
                    )
                } catch (fallbackErr: RestStatusException) {
                    throw ExternalImportException(
                        "spotify_http_${fallbackErr.status}",
                        fallbackErr.message ?: "Spotify REST error",
                        cause = fallbackErr,
                    )
                }
            } else {
                throw ExternalImportException(
                    "spotify_http_${e.status}",
                    e.message ?: "Spotify REST error",
                    cause = e,
                )
            }
        }
    }

    private suspend fun fetchTracksPageLoopRest(
        client: HttpClient,
        session: SpotifyAuthSession,
        initialPath: String,
        onProgress: (loaded: Int, total: Int?) -> Unit,
    ): Pair<List<ImportedTrackDto>, List<String>> {
        val tracks = ArrayList<ImportedTrackDto>()
        val warnings = ArrayList<String>()
        var nextTarget: String? = initialPath
        var pageCount = 0
        val seenNextUrls = HashSet<String>()
        var totalCount: Int? = null
        var truncated = false
        var skippedLocal = false

        while (nextTarget != null && tracks.size < MAX_TRACKS_PER_PLAYLIST && pageCount < MAX_TRACK_PAGES) {
            val canonicalTarget = if (nextTarget.startsWith("http://", ignoreCase = true) ||
                nextTarget.startsWith("https://", ignoreCase = true)
            ) {
                nextTarget
            } else {
                "${restBaseUrl.trimEnd('/')}$nextTarget"
            }
            if (!seenNextUrls.add(canonicalTarget)) break
            pageCount += 1
            val obj = restGetJson(client, session, canonicalTarget)
            if (totalCount == null) totalCount = obj.int("total")
            val items = obj["items"] as? JsonArray ?: break
            if (items.isEmpty()) break

            for (el in items) {
                if (tracks.size >= MAX_TRACKS_PER_PLAYLIST) {
                    truncated = true
                    break
                }
                val itemObj = el as? JsonObject ?: continue
                val trackObj = itemObj.obj("track") ?: itemObj.obj("item") ?: itemObj
                val parsed = parseRestTrack(trackObj)
                if (parsed == null) {
                    if (trackObj.bool("is_local") == true || looksLikeLocalUri(trackObj)) {
                        skippedLocal = true
                    }
                    continue
                }
                tracks += parsed
            }
            onProgress(tracks.size, totalCount)
            nextTarget = validateRestNextUrl(obj.str("next"))
        }

        if (truncated || (nextTarget != null && (tracks.size >= MAX_TRACKS_PER_PLAYLIST || pageCount >= MAX_TRACK_PAGES))) {
            warnings += "pagination_truncated"
        }
        if (skippedLocal) warnings += "skipped_local_tracks"
        if (tracks.isEmpty()) warnings += "empty_playlist"
        return tracks to warnings
    }

    private suspend fun gqlPost(
        client: HttpClient,
        session: SpotifyAuthSession,
        operationName: String,
        sha256Hash: String,
        variables: JsonObject,
    ): JsonObject {
        val bodyText = buildJsonObject {
            put("variables", variables)
            put("operationName", operationName)
            putJsonObject("extensions") {
                putJsonObject("persistedQuery") {
                    put("version", 1)
                    put("sha256Hash", sha256Hash)
                }
            }
        }.toString()

        return withAuthRetry(client, session) { token ->
            val response = client.post(pathfinderUrl) {
                header(HttpHeaders.Authorization, "Bearer $token")
                header("App-Platform", "WebPlayer")
                header(HttpHeaders.UserAgent, SPOTIFY_CHROME_UA)
                header(HttpHeaders.Accept, "application/json")
                session.clientToken?.let { header("client-token", it) }
                contentType(ContentType.Application.Json)
                setBody(bodyText)
            }
            val status = response.status.value
            val text = response.bodyAsText()
            when (status) {
                401, 403 -> throw AuthRejectedException(status, "Spotify Pathfinder returned HTTP $status")
                400, 404 -> throw PersistedQueryUnavailableException("Spotify Pathfinder returned HTTP $status for $operationName")
                429 -> throw ExternalImportException(
                    code = "rate_limited",
                    message = "Spotify rate limit reached (HTTP 429)",
                    recoverableHint = "Подождите немного и повторите попытку.",
                )
                !in 200..299 -> throw ExternalImportException(
                    code = "spotify_http_$status",
                    message = "Spotify Pathfinder returned HTTP $status",
                )
            }

            val json = runCatching {
                SpotikJson.parseToJsonElement(text) as? JsonObject
            }.getOrNull() ?: throw ExternalImportException("spotify_parse_error", "Invalid GraphQL response")

            val errors = json["errors"] as? JsonArray
            if (errors != null && errors.isNotEmpty()) {
                val firstErr = errors.firstOrNull() as? JsonObject
                val msg = firstErr?.str("message").orEmpty()
                val code = firstErr?.obj("extensions")?.str("code").orEmpty()
                if (msg.contains("PersistedQueryNotFound", ignoreCase = true) ||
                    code.equals("PERSISTED_QUERY_NOT_FOUND", ignoreCase = true)
                ) {
                    throw PersistedQueryUnavailableException("PersistedQueryNotFound for $operationName")
                }
                if (json.obj("data") == null) {
                    if (msg.contains("unauthorized", ignoreCase = true) ||
                        msg.contains("expired", ignoreCase = true) ||
                        msg.contains("invalid token", ignoreCase = true)
                    ) {
                        throw AuthRejectedException(401, msg)
                    }
                    throw ExternalImportException(
                        code = "spotify_gql_error",
                        message = msg.ifBlank { "Spotify GraphQL error" },
                    )
                }
            }
            json
        }
    }

    private suspend fun restGetJson(
        client: HttpClient,
        session: SpotifyAuthSession,
        pathOrUrl: String,
    ): JsonObject {
        val targetUrl = if (pathOrUrl.startsWith("http://", ignoreCase = true) ||
            pathOrUrl.startsWith("https://", ignoreCase = true)
        ) {
            validateRestNextUrl(pathOrUrl)
                ?: throw ExternalImportException("invalid_url", "Refused unexpected Spotify REST URL")
        } else {
            "${restBaseUrl.trimEnd('/')}$pathOrUrl"
        }

        return withAuthRetry(client, session) { token ->
            val response = client.get(targetUrl) {
                header(HttpHeaders.Authorization, "Bearer $token")
                header(HttpHeaders.UserAgent, SPOTIFY_CHROME_UA)
                header(HttpHeaders.Accept, "application/json")
            }
            val status = response.status.value
            val text = response.bodyAsText()
            when (status) {
                401, 403 -> throw AuthRejectedException(status, "Spotify REST returned HTTP $status")
                429 -> throw ExternalImportException(
                    code = "rate_limited",
                    message = "Spotify rate limit reached (HTTP 429)",
                    recoverableHint = "Подождите немного и повторите попытку.",
                )
                !in 200..299 -> throw RestStatusException(status, "Spotify REST returned HTTP $status")
            }
            runCatching {
                SpotikJson.parseToJsonElement(text) as? JsonObject
            }.getOrNull() ?: throw ExternalImportException("spotify_parse_error", "Invalid REST response")
        }
    }

    private suspend fun <T> withAuthRetry(
        client: HttpClient,
        session: SpotifyAuthSession,
        block: suspend (token: String) -> T,
    ): T {
        val firstToken = session.ensureToken(client, tokenBaseUrl, gistUrl, nowMs)
        return try {
            block(firstToken)
        } catch (e: AuthRejectedException) {
            if (!session.canRefresh) {
                throw ExternalImportException(
                    code = "auth_expired",
                    message = "Spotify rejected credentials (HTTP ${e.status})",
                    recoverableHint = "Войдите в Spotify заново.",
                    cause = e,
                )
            }
            val refreshedToken = session.refresh(client, tokenBaseUrl, gistUrl, nowMs)
            try {
                block(refreshedToken)
            } catch (retryErr: AuthRejectedException) {
                throw ExternalImportException(
                    code = "auth_expired",
                    message = "Spotify rejected refreshed credentials (HTTP ${retryErr.status})",
                    recoverableHint = "Войдите в Spotify заново.",
                    cause = retryErr,
                )
            }
        }
    }

    private fun validateRestNextUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val candidate = runCatching { Url(trimmed) }.getOrNull() ?: return null
        val base = runCatching { Url(restBaseUrl) }.getOrNull() ?: return null
        if (!candidate.user.isNullOrEmpty() || !candidate.password.isNullOrEmpty()) return null
        val basePath = base.encodedPath.trimEnd('/')
        val candidatePath = candidate.encodedPath
        if (candidatePath.contains("..")) return null
        val pathMatches = basePath.isEmpty() || candidatePath == basePath || candidatePath.startsWith("$basePath/")
        return if (candidate.protocol.name.equals(base.protocol.name, ignoreCase = true) &&
            candidate.host.equals(base.host, ignoreCase = true) &&
            candidate.port == base.port &&
            pathMatches
        ) {
            trimmed
        } else {
            null
        }
    }

    private fun normalizePlaylistId(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("spotify:playlist:", ignoreCase = true) ->
                trimmed.substringAfterLast(':').trim()
            trimmed.contains("/playlist/") ->
                trimmed.substringAfter("/playlist/").substringBefore('?').substringBefore('/').trim()
            else -> trimmed
        }
    }

    private fun extractIdFromSpotifyUri(uri: String, expectedKind: String? = null): String? {
        val parts = uri.split(':')
        if (parts.size < 3 || !parts[0].equals("spotify", ignoreCase = true)) return null
        if (expectedKind != null && !parts[1].equals(expectedKind, ignoreCase = true)) return null
        return parts.lastOrNull()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun looksLikeLocalUri(node: JsonObject): Boolean {
        val inner = node.obj("data") ?: node
        val uri = inner.str("uri") ?: inner.str("_uri") ?: node.str("uri") ?: node.str("_uri")
        return uri?.startsWith("spotify:local:", ignoreCase = true) == true
    }

    private fun parseGqlTrack(trackNode: JsonObject): ImportedTrackDto? {
        val hasNestedData = trackNode.obj("data") != null
        val track = if (hasNestedData) trackNode.obj("data")!! else trackNode
        val typeName = track.str("__typename")
        if (typeName != null && typeName != "Track" && typeName != "LocalTrack") {
            return null
        }
        val uri = (
            track.str("uri")
                ?: track.str("_uri")
                ?: if (hasNestedData) trackNode.str("uri") ?: trackNode.str("_uri") else null
            ) ?: return null

        if (uri.startsWith("spotify:local:", ignoreCase = true)) {
            return parseLocalSpotifyUri(uri)
        }

        val trackId = extractIdFromSpotifyUri(uri, expectedKind = "track")
            ?: return null

        val title = track.str("name")?.trim().orEmpty()
        if (title.isEmpty()) return null

        var artists = parseGqlArtists(track.obj("artists"))
        if (artists.isEmpty()) {
            val first = parseGqlArtists(track.obj("firstArtist"))
            val others = parseGqlArtists(track.obj("otherArtists"))
            artists = first + others
        }

        val albumObj = track.obj("albumOfTrack")
        val albumName = albumObj?.str("name")?.trim()?.takeIf { it.isNotEmpty() }
        val artworkUrl = bestImageUrl(albumObj?.obj("coverArt")?.get("sources") as? JsonArray)

        val durationMs = track.obj("duration")?.long("totalMilliseconds")
            ?: track.obj("trackDuration")?.long("totalMilliseconds")
            ?: track.long("duration_ms")
            ?: track.long("durationMs")

        val isrc = SpotikValidation.normalizeIsrc(track.obj("externalIds")?.str("isrc"))

        return ImportedTrackDto(
            title = title,
            artists = artists,
            album = albumName,
            durationMs = durationMs?.takeIf { it > 0L },
            isrc = isrc,
            artworkUrl = artworkUrl,
            externalId = trackId,
            externalSource = "spotify",
        )
    }

    private fun parseLocalSpotifyUri(uri: String): ImportedTrackDto? {
        val parts = uri.split(':', limit = 6)
        if (parts.size < 5) return null
        fun decode(idx: Int): String = parts.getOrNull(idx)?.let { raw ->
            val withSpaces = raw.replace('+', ' ')
            runCatching { withSpaces.decodeURLPart() }.getOrDefault(withSpaces).trim()
        }.orEmpty()
        val artist = decode(2)
        val album = decode(3).takeIf { it.isNotEmpty() }
        val title = decode(4)
        if (title.isEmpty()) return null
        val durationMs = parts.getOrNull(5)?.toLongOrNull()?.takeIf { it > 0L }?.times(1000L)
        return ImportedTrackDto(
            title = title,
            artists = listOfNotNull(artist.takeIf { it.isNotEmpty() }),
            album = album,
            durationMs = durationMs,
            externalId = null,
            externalSource = "spotify_local",
        )
    }

    private fun parseGqlArtists(artistsObj: JsonObject?): List<String> {
        val items = artistsObj?.get("items") as? JsonArray ?: return emptyList()
        return items.mapNotNull { el ->
            val a = el as? JsonObject ?: return@mapNotNull null
            (a.obj("profile")?.str("name") ?: a.str("name"))?.trim()?.takeIf { it.isNotEmpty() }
        }
    }

    private fun parseRestTrack(obj: JsonObject): ImportedTrackDto? {
        val type = obj.str("type")
        if (type != null && type != "track") return null
        val isLocal = obj.bool("is_local") == true
        val title = obj.str("name")?.trim().orEmpty()
        if (title.isEmpty()) return null

        val artists = (obj["artists"] as? JsonArray).orEmpty().mapNotNull { el ->
            (el as? JsonObject)?.str("name")?.trim()?.takeIf { it.isNotEmpty() }
        }
        val albumObj = obj.obj("album")
        val albumName = albumObj?.str("name")?.trim()?.takeIf { it.isNotEmpty() }
        val artworkUrl = bestImageUrl(albumObj?.get("images") as? JsonArray)
        val durationMs = obj.long("duration_ms")?.takeIf { it > 0L }
        val isrc = SpotikValidation.normalizeIsrc(obj.obj("external_ids")?.str("isrc"))
        val trackId = if (isLocal) null else obj.str("id")?.trim()?.takeIf { it.isNotEmpty() }

        return ImportedTrackDto(
            title = title,
            artists = artists,
            album = albumName,
            durationMs = durationMs,
            isrc = isrc,
            artworkUrl = artworkUrl,
            externalId = trackId,
            externalSource = if (isLocal) "spotify_local" else if (trackId != null) "spotify" else null,
        )
    }

    private fun extractNestedImagesUrl(imagesObj: JsonObject?): String? {
        val items = imagesObj?.get("items") as? JsonArray ?: return null
        for (el in items) {
            val sources = (el as? JsonObject)?.get("sources") as? JsonArray ?: continue
            val url = bestImageUrl(sources)
            if (url != null) return url
        }
        return null
    }

    private fun bestImageUrl(sources: JsonArray?): String? {
        if (sources == null || sources.isEmpty()) return null
        val candidates = sources.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val url = safeCoverUrl(obj.str("url")) ?: return@mapNotNull null
            val width = obj.int("width") ?: 0
            url to width
        }
        return candidates.maxByOrNull { it.second }?.first
    }

    private fun safeCoverUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val parsed = runCatching { Url(trimmed) }.getOrNull() ?: return null
        val scheme = parsed.protocol.name.lowercase()
        if (scheme != "https" && scheme != "http") return null
        if (!parsed.user.isNullOrEmpty() || !parsed.password.isNullOrEmpty()) return null
        if (parsed.host.isBlank()) return null
        return trimmed
    }

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.str(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()
    private fun JsonObject.int(key: String): Int? =
        runCatching { this[key]?.jsonPrimitive?.intOrNull }.getOrNull()
    private fun JsonObject.long(key: String): Long? =
        runCatching { this[key]?.jsonPrimitive?.longOrNull }.getOrNull()
    private fun JsonObject.bool(key: String): Boolean? =
        runCatching { this[key]?.jsonPrimitive?.booleanOrNull }.getOrNull()
}
