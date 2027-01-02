package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.concurrent.Volatile

/**
 * Pure KMP client-side Deezer GW importer (`ajax/gw-light.php`).
 *
 * All requests go directly from the client device; `arl`, `sid`, and CSRF `api_token` values are
 * never logged and are registered with [SpotikLog] for redaction.
 */
class DeezerImportClient(
    private val gwUrl: String = "https://www.deezer.com/ajax/gw-light.php",
) : ExternalServiceClient {

    override val service: ExternalMusicService = ExternalMusicService.DEEZER

    @Volatile
    private var cachedSession: DeezerSession? = null

    private data class DeezerSession(
        val arl: String,
        val sid: String?,
        val apiToken: String,
        val userId: String,
        val displayName: String,
        val lovedTracksId: String?,
    )

    private data class GwCallResult(
        val body: JsonObject,
        val setCookies: List<String>,
        val errorText: String?,
    )

    override suspend fun fetchAccountAndPlaylists(
        client: HttpClient,
        credential: ExternalAuthCredential,
    ): Pair<ExternalAccountInfo, List<ExternalPlaylistSummary>> {
        registerExternalCredentialSecrets(credential)
        val arl = extractArl(credential)
        var session = initSession(client, arl)
        cachedSession = session

        val account = ExternalAccountInfo(
            service = ExternalMusicService.DEEZER,
            userId = session.userId,
            displayName = session.displayName,
        )

        val requestBody = buildJsonObject {
            put("user_id", session.userId)
            put("tab", "playlists")
            put("nb", PROFILE_PLAYLISTS_PAGE_SIZE)
            put("start", 0)
        }

        val (finalSession, response) = callWithSessionRefresh(
            client = client,
            initialSession = session,
            method = "deezer.pageProfile",
            body = requestBody,
        )
        session = finalSession
        cachedSession = session

        if (response.errorText != null) {
            throw ExternalImportException(
                code = "deezer_gw_error",
                message = "Не удалось загрузить плейлисты Deezer (${response.errorText}).",
            )
        }

        val results = response.body["results"] as? JsonObject
        val tab = results?.get("TAB") as? JsonObject
        val playlistsObj = tab?.get("playlists") as? JsonObject
        val data = playlistsObj?.get("data") as? JsonArray ?: JsonArray(emptyList())

        val lovedId = session.lovedTracksId
        var lovedFound = false
        val playlists = ArrayList<ExternalPlaylistSummary>(data.size + 1)

        for (element in data) {
            val obj = element as? JsonObject ?: continue
            val id = obj.flexString("PLAYLIST_ID") ?: continue
            val title = obj.flexString("TITLE") ?: "Playlist $id"
            val songCount = obj.flexLong("NB_SONG")?.toInt()?.takeIf { it >= 0 }
            val status = obj.flexLong("STATUS") ?: 0L
            val ownerName = obj.flexString("PARENT_USERNAME")
            val picHash = obj.flexString("PLAYLIST_PICTURE")
            val picType = obj.flexString("PICTURE_TYPE") ?: "playlist"
            val coverUrl = if (picHash != null) dzcdnImageUrl(picType, picHash) else null
            val isLiked = lovedId != null && id == lovedId
            if (isLiked) lovedFound = true

            playlists += ExternalPlaylistSummary(
                id = id,
                name = title,
                coverUrl = coverUrl,
                trackCount = songCount,
                isPrivate = status != 0L,
                isLiked = isLiked,
                ownerName = ownerName,
                sourceUrl = "https://www.deezer.com/playlist/$id",
            )
        }

        if (lovedId != null && !lovedFound) {
            playlists.add(
                0,
                ExternalPlaylistSummary(
                    id = lovedId,
                    name = LOVED_TRACKS_TITLE,
                    isPrivate = true,
                    isLiked = true,
                    ownerName = session.displayName,
                    sourceUrl = "https://www.deezer.com/playlist/$lovedId",
                ),
            )
        }

        return account to playlists
    }

    override suspend fun fetchPlaylistTracks(
        client: HttpClient,
        credential: ExternalAuthCredential,
        playlist: ExternalPlaylistSummary,
        onProgress: (loaded: Int, total: Int?) -> Unit,
    ): ExternalPlaylistTracks {
        registerExternalCredentialSecrets(credential)
        val arl = extractArl(credential)
        var session = cachedSession?.takeIf { it.arl == arl } ?: initSession(client, arl).also {
            cachedSession = it
        }

        val warnings = ArrayList<String>()
        val tracks = ArrayList<ImportedTrackDto>()

        val pagePlaylistBody = buildJsonObject {
            put("playlist_id", playlist.id)
            put("lang", "en")
            put("nb", INITIAL_PLAYLIST_PAGE_SIZE)
            put("start", 0)
            put("tab", 0)
            put("tags", true)
            put("header", true)
        }

        val (afterPageSession, pageResp) = callWithSessionRefresh(
            client = client,
            initialSession = session,
            method = "deezer.pagePlaylist",
            body = pagePlaylistBody,
        )
        session = afterPageSession
        cachedSession = session

        val pageResults = pageResp.body["results"] as? JsonObject
        val songsObj = pageResults?.get("SONGS") as? JsonObject
        val initialData = songsObj?.get("data") as? JsonArray
        val initialSongs = parseSongs(initialData)

        var usedFavoriteFallback = false
        var total: Int? = songsObj?.flexLong("total")?.toInt()?.takeIf { it >= 0 }
            ?: (pageResults?.get("DATA") as? JsonObject)?.flexLong("NB_SONG")?.toInt()?.takeIf { it >= 0 }
            ?: playlist.trackCount

        if (playlist.isLiked && (pageResp.errorText != null || initialSongs.isEmpty())) {
            usedFavoriteFallback = true
            val favResult = fetchFavoriteSongs(
                client = client,
                initialSession = session,
                tracks = tracks,
                onProgress = onProgress,
            )
            session = favResult.first
            cachedSession = session
            total = favResult.second
        } else if (pageResp.errorText != null) {
            throw ExternalImportException(
                code = "deezer_gw_error",
                message = "Не удалось загрузить треки плейлиста Deezer (${pageResp.errorText}).",
            )
        } else {
            val cappedInitial = if (initialSongs.size > MAX_TRACKS) {
                warnings += "pagination_truncated"
                initialSongs.take(MAX_TRACKS)
            } else {
                initialSongs
            }
            tracks += cappedInitial
            onProgress(tracks.size, total)
        }

        if (!usedFavoriteFallback) {
            var expectedTotal = total ?: tracks.size
            while (tracks.size < expectedTotal && tracks.size < MAX_TRACKS) {
                val offset = tracks.size
                val nb = minOf(SONGS_PAGE_SIZE, MAX_TRACKS - offset)
                val nextBody = buildJsonObject {
                    put("playlist_id", playlist.id)
                    put("start", offset)
                    put("nb", nb)
                }
                val (nextSession, nextResp) = callWithSessionRefresh(
                    client = client,
                    initialSession = session,
                    method = "playlist.getSongs",
                    body = nextBody,
                )
                session = nextSession
                cachedSession = session
                if (nextResp.errorText != null) {
                    warnings += "pagination_failed"
                    break
                }
                val res = nextResp.body["results"] as? JsonObject
                res?.flexLong("total")?.toInt()?.takeIf { it > 0 }?.let {
                    expectedTotal = it
                    total = it
                }
                val pageTracks = parseSongs(res?.get("data") as? JsonArray)
                if (pageTracks.isEmpty()) break
                val remaining = MAX_TRACKS - tracks.size
                tracks += if (pageTracks.size > remaining) pageTracks.take(remaining) else pageTracks
                onProgress(tracks.size, total)
            }
            if ((total ?: 0) > MAX_TRACKS || (expectedTotal > tracks.size && tracks.size >= MAX_TRACKS)) {
                if ("pagination_truncated" !in warnings) warnings += "pagination_truncated"
            }
        } else if ((total ?: 0) > MAX_TRACKS) {
            if ("pagination_truncated" !in warnings) warnings += "pagination_truncated"
        }

        if (tracks.isEmpty()) {
            warnings += "empty_playlist"
        }

        return ExternalPlaylistTracks(
            summary = playlist,
            tracks = tracks,
            warnings = warnings,
        )
    }

    private suspend fun fetchFavoriteSongs(
        client: HttpClient,
        initialSession: DeezerSession,
        tracks: MutableList<ImportedTrackDto>,
        onProgress: (loaded: Int, total: Int?) -> Unit,
    ): Pair<DeezerSession, Int?> {
        var session = initialSession
        var total: Int? = null
        var offset = 0
        while (offset < MAX_TRACKS) {
            val nb = minOf(SONGS_PAGE_SIZE, MAX_TRACKS - offset)
            val body = buildJsonObject {
                put("user_id", session.userId)
                put("nb", nb)
                put("start", offset)
            }
            val (nextSession, resp) = callWithSessionRefresh(
                client = client,
                initialSession = session,
                method = "favorite_song.getList",
                body = body,
            )
            session = nextSession
            if (resp.errorText != null) {
                throw ExternalImportException(
                    code = "deezer_gw_error",
                    message = "Не удалось загрузить «Любимые треки» Deezer (${resp.errorText}).",
                )
            }
            val res = resp.body["results"] as? JsonObject
            val reportedTotal = res?.flexLong("total")?.toInt()?.takeIf { it >= 0 }
                ?: res?.flexLong("filtered_count")?.toInt()?.takeIf { it >= 0 }
            if (reportedTotal != null) {
                total = reportedTotal
            }
            val pageSongs = parseSongs(res?.get("data") as? JsonArray)
            if (pageSongs.isEmpty()) break
            val remaining = MAX_TRACKS - tracks.size
            tracks += if (pageSongs.size > remaining) pageSongs.take(remaining) else pageSongs
            offset = tracks.size
            onProgress(tracks.size, total)
            if (total != null && tracks.size >= total) break
            if (pageSongs.size < nb) break
        }
        return session to (total ?: tracks.size)
    }

    private suspend fun callWithSessionRefresh(
        client: HttpClient,
        initialSession: DeezerSession,
        method: String,
        body: JsonObject,
    ): Pair<DeezerSession, GwCallResult> {
        var session = initialSession
        var resp = gwPost(
            client = client,
            method = method,
            apiToken = session.apiToken,
            cookieHeader = buildCookieHeader(session.arl, session.sid),
            body = body,
        )
        if (resp.errorText != null) {
            cachedSession = null
            session = initSession(client, session.arl)
            cachedSession = session
            resp = gwPost(
                client = client,
                method = method,
                apiToken = session.apiToken,
                cookieHeader = buildCookieHeader(session.arl, session.sid),
                body = body,
            )
        }
        return session to resp
    }

    private suspend fun initSession(client: HttpClient, arl: String): DeezerSession {
        SpotikLog.registerSecret(arl)
        val resp = gwPost(
            client = client,
            method = "deezer.getUserData",
            apiToken = null,
            cookieHeader = "arl=$arl",
            body = buildJsonObject {},
        )
        if (resp.errorText != null) {
            throw ExternalImportException(
                code = "auth_expired",
                message = "Не удалось открыть сессию Deezer (${resp.errorText}). Войдите снова или обновите cookie arl.",
            )
        }

        val sid = extractCookieValue(resp.setCookies, "sid")
        if (sid != null) SpotikLog.registerSecret(sid)

        val results = resp.body["results"] as? JsonObject
            ?: throw ExternalImportException(
                code = "auth_expired",
                message = "Deezer вернул пустой ответ сессии. Проверьте cookie arl.",
            )

        val user = results["USER"] as? JsonObject
        val userIdNum = user?.flexLong("USER_ID")
        if (userIdNum == null || userIdNum <= 0L) {
            throw ExternalImportException(
                code = "auth_expired",
                message = "Сессия Deezer истекла или cookie arl недействителен.",
                recoverableHint = "Войдите в Deezer заново или вставьте актуальный cookie arl.",
            )
        }

        val apiToken = results.flexString("checkForm")
            ?: throw ExternalImportException(
                code = "auth_expired",
                message = "Deezer не вернул токен сессии (checkForm). Войдите снова.",
            )
        SpotikLog.registerSecret(apiToken)

        val displayName = user.flexString("BLOG_NAME") ?: "Deezer"
        val lovedTracksId = user.flexString("LOVEDTRACKS_ID")?.takeIf { it != "0" }

        return DeezerSession(
            arl = arl,
            sid = sid,
            apiToken = apiToken,
            userId = userIdNum.toString(),
            displayName = displayName,
            lovedTracksId = lovedTracksId,
        )
    }

    private suspend fun gwPost(
        client: HttpClient,
        method: String,
        apiToken: String?,
        cookieHeader: String,
        body: JsonObject,
    ): GwCallResult {
        val separator = if ('?' in gwUrl) '&' else '?'
        val encodedMethod = method.encodeURLParameter()
        val encodedToken = (apiToken ?: "null").encodeURLParameter()
        val url = "$gwUrl${separator}method=$encodedMethod&input=3&api_version=1.0&api_token=$encodedToken"

        val response = try {
            client.post(url) {
                header(HttpHeaders.Cookie, cookieHeader)
                header(HttpHeaders.Accept, "application/json")
                header(HttpHeaders.UserAgent, CHROME_USER_AGENT)
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            throw ExternalImportException(
                code = "vpn_required",
                message = VPN_REQUIRED_MESSAGE,
                cause = t,
            )
        }

        val setCookies = response.headers.getAll(HttpHeaders.SetCookie).orEmpty()
        val text = try {
            response.bodyAsText()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            throw ExternalImportException(
                code = "vpn_required",
                message = VPN_REQUIRED_MESSAGE,
                cause = t,
            )
        }

        val status = response.status.value
        if (status == 403 || status == 503 || looksLikeHtmlOrCloudflare(text)) {
            throw ExternalImportException(
                code = "vpn_required",
                message = VPN_REQUIRED_MESSAGE,
            )
        }
        if (status !in 200..299) {
            throw ExternalImportException(
                code = "deezer_http_$status",
                message = "Deezer вернул HTTP $status.",
            )
        }

        val root = try {
            SpotikJson.parseToJsonElement(text).jsonObject
        } catch (t: Throwable) {
            if (looksLikeHtmlOrCloudflare(text)) {
                throw ExternalImportException(
                    code = "vpn_required",
                    message = VPN_REQUIRED_MESSAGE,
                    cause = t,
                )
            }
            throw ExternalImportException(
                code = "invalid_response",
                message = "Не удалось разобрать ответ Deezer.",
                cause = t,
            )
        }

        return GwCallResult(
            body = root,
            setCookies = setCookies,
            errorText = extractGwError(root),
        )
    }

    private fun parseSongs(data: JsonArray?): List<ImportedTrackDto> {
        if (data == null || data.isEmpty()) return emptyList()
        val tracks = ArrayList<ImportedTrackDto>(data.size)
        for (element in data) {
            val obj = element as? JsonObject ?: continue
            val baseTitle = obj.flexString("SNG_TITLE") ?: continue
            val version = obj.flexString("VERSION")
            val title = if (!version.isNullOrBlank() && !baseTitle.contains(version, ignoreCase = true)) {
                "$baseTitle $version"
            } else {
                baseTitle
            }
            val artists = (obj["ARTISTS"] as? JsonArray)
                ?.mapNotNull { artistEl -> (artistEl as? JsonObject)?.flexString("ART_NAME") }
                ?.takeIf { it.isNotEmpty() }
                ?: listOfNotNull(obj.flexString("ART_NAME"))
            val album = obj.flexString("ALB_TITLE")
            val durationMs = obj.flexLong("DURATION")?.takeIf { it > 0L }?.times(1000L)
            val isrc = SpotikValidation.normalizeIsrc(obj.flexString("ISRC"))
            val albPicture = obj.flexString("ALB_PICTURE")
            val artworkUrl = if (albPicture != null) dzcdnImageUrl("cover", albPicture) else null
            val sngId = obj.flexString("SNG_ID")

            tracks += ImportedTrackDto(
                title = title,
                artists = artists,
                album = album,
                durationMs = durationMs,
                isrc = isrc,
                artworkUrl = artworkUrl,
                externalId = sngId,
                externalSource = if (sngId != null) "deezer" else null,
            )
        }
        return tracks
    }

    private fun extractArl(credential: ExternalAuthCredential): String {
        val arl = (credential as? ExternalAuthCredential.DeezerArl)?.arl?.trim()
        if (arl.isNullOrBlank()) {
            throw ExternalImportException(
                code = "auth_expired",
                message = "Отсутствует cookie arl для Deezer.",
            )
        }
        return arl
    }

    private fun buildCookieHeader(arl: String, sid: String?): String =
        if (!sid.isNullOrBlank()) "arl=$arl; sid=$sid" else "arl=$arl"

    private fun extractCookieValue(setCookies: List<String>, targetName: String): String? {
        for (header in setCookies) {
            val pair = header.substringBefore(';').trim()
            val eqIdx = pair.indexOf('=')
            if (eqIdx <= 0) continue
            val name = pair.substring(0, eqIdx).trim()
            if (!name.equals(targetName, ignoreCase = true)) continue
            val value = pair.substring(eqIdx + 1).trim()
            if (value.isNotEmpty() &&
                !value.equals("deleted", ignoreCase = true) &&
                !value.equals("null", ignoreCase = true)
            ) {
                return value
            }
        }
        return null
    }

    private fun extractGwError(root: JsonObject): String? {
        val err = root["error"] ?: return null
        return when (err) {
            is JsonObject -> if (err.isNotEmpty()) err.keys.joinToString(",") else null
            is JsonArray -> if (err.isNotEmpty()) err.joinToString(",") { el ->
                (el as? JsonPrimitive)?.contentOrNull ?: el.toString()
            } else null
            is JsonPrimitive -> err.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            is JsonNull -> null
        }
    }

    private fun looksLikeHtmlOrCloudflare(body: String): Boolean {
        val head = body.take(2048).lowercase()
        return "<!doctype" in head ||
            "<html" in head ||
            "just a moment" in head ||
            "cf-browser-verification" in head
    }

    private fun dzcdnImageUrl(type: String, hash: String): String? {
        val safeType = type.trim().lowercase()
        val safeHash = hash.trim()
        if (!IMAGE_TYPE_REGEX.matches(safeType) || !IMAGE_HASH_REGEX.matches(safeHash)) {
            return null
        }
        return "https://e-cdn-images.dzcdn.net/images/$safeType/$safeHash/500x500-000000-80-0-0.jpg"
    }

    private fun JsonObject.flexString(key: String): String? {
        val el = this[key] ?: return null
        if (el is JsonNull) return null
        return (el as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun JsonObject.flexLong(key: String): Long? {
        val el = this[key] ?: return null
        if (el is JsonNull) return null
        val prim = el as? JsonPrimitive ?: return null
        return prim.longOrNull ?: prim.contentOrNull?.trim()?.toLongOrNull()
    }

    companion object {
        const val VPN_REQUIRED_MESSAGE =
            "Deezer недоступен из текущей сети (возможна региональная блокировка или Cloudflare). Включите VPN или используйте CSV."

        private const val CHROME_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private const val LOVED_TRACKS_TITLE = "Любимые треки"
        private const val PROFILE_PLAYLISTS_PAGE_SIZE = 200
        private const val INITIAL_PLAYLIST_PAGE_SIZE = 2000
        private const val SONGS_PAGE_SIZE = 500
        private const val MAX_TRACKS = 10_000
        private val IMAGE_TYPE_REGEX = Regex("^[a-z0-9_-]{1,32}$")
        private val IMAGE_HASH_REGEX = Regex("^[A-Za-z0-9_-]{1,128}$")
    }
}
