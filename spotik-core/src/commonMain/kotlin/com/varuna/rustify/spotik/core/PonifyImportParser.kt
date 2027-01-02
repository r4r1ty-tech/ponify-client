package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.decodeURLPart
import io.ktor.http.encodeURLParameter
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Kind of playlist import input detected before routing to client/server parsers. */
enum class ImportInputKind {
    YANDEX_URL,
    DEEZER_URL,
    SPOTIFY_URL,
    CSV,
    M3U,
    PLAIN_TEXT,
}

sealed interface YandexPlaylistTarget {
    data class UserPlaylist(val owner: String, val kinds: String) : YandexPlaylistTarget
    data class UuidPlaylist(val uuid: String) : YandexPlaylistTarget
}

data class DeezerTarget(
    val kind: String, // "playlist" | "album"
    val id: String,
)

/**
 * Pure KMP client-side playlist importer:
 * - Yandex Music (`music.yandex.(ru|com)/users/{owner}/playlists/{kind}` and `/playlists/{uuid}`)
 * - Deezer fallback (`api.deezer.com/{playlist|album}/{id}` with safe pagination)
 * - CSV (RFC 4180, UTF-8 BOM, `,`/`;`/`\t`, Exportify / TuneMyMusic / Soundiiz column mappings)
 * - M3U / M3U8 (`#EXTINF` + `#PLAYLIST:`)
 * - Plain text (`Artist - Title`)
 */
object PonifyImportParser {
    private const val MAX_DEEZER_PAGES = 20
    private val yandexUserRegex = Regex("""^/users/([^/]+)/playlists/(\d+)/?$""")
    private val yandexUuidRegex = Regex("""^/playlists/([A-Za-z0-9._-]+)/?$""")
    private val deezerRegex = Regex("""^/(?:[a-z]{2}/)?(playlist|album)/(\d+)/?$""", RegexOption.IGNORE_CASE)
    private val spotifyTrackUriRegex = Regex("""(?:spotify:track:|open\.spotify\.com/track/)([A-Za-z0-9]{10,})""")
    private val listPrefixRegex = Regex("""^\s*(?:\d+[.)]\s+|[-*•]\s+)""")
    private val extInfRegex = Regex("""^#EXTINF:\s*(-?\d+(?:\.\d+)?)\s*(?:[^,]*)?,\s*(.*)$""", RegexOption.IGNORE_CASE)
    private val audioExtRegex = Regex("""\.(?:flac|mp3|m4a|aac|opus|ogg|wav|alac|wma|aiff?)$""", RegexOption.IGNORE_CASE)
    private val durationColonRegex = Regex("""^(\d+):(\d{2})(?::(\d{2}))?$""")

    fun detectInputKind(input: String, sourceHint: String? = null): ImportInputKind {
        val hint = sourceHint?.trim()?.lowercase().orEmpty()
        val trimmed = input.trim().removePrefix("\uFEFF")
        if (hint == "csv") return ImportInputKind.CSV
        if (hint == "m3u" || hint == "m3u8") return ImportInputKind.M3U
        if (hint == "text" || hint == "plain") return ImportInputKind.PLAIN_TEXT
        if (trimmed.lines().size == 1 && !trimmed.contains('\n')) {
            if (parseYandexUrl(trimmed) != null) return ImportInputKind.YANDEX_URL
            if (parseDeezerUrl(trimmed) != null) return ImportInputKind.DEEZER_URL
            if (isSpotifyUrl(trimmed)) return ImportInputKind.SPOTIFY_URL
        }
        val firstNonBlank = trimmed.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
        if (firstNonBlank.startsWith("#EXTM3U", ignoreCase = true) ||
            firstNonBlank.startsWith("#EXTINF", ignoreCase = true) ||
            firstNonBlank.startsWith("#PLAYLIST:", ignoreCase = true)
        ) {
            return ImportInputKind.M3U
        }
        if (looksLikeCsv(trimmed)) return ImportInputKind.CSV
        return ImportInputKind.PLAIN_TEXT
    }

    fun parseYandexUrl(raw: String): YandexPlaylistTarget? {
        val url = parseHttpUrl(raw.trim()) ?: return null
        val host = url.host.lowercase()
        if (host != "music.yandex.ru" && host != "music.yandex.com") return null
        val path = url.encodedPath
        yandexUserRegex.matchEntire(path)?.let { m ->
            val owner = runCatching { m.groupValues[1].decodeURLPart() }.getOrDefault(m.groupValues[1])
            val kinds = m.groupValues[2]
            if (owner.isNotBlank() && !owner.contains("..") && kinds.isNotBlank()) {
                return YandexPlaylistTarget.UserPlaylist(owner = owner, kinds = kinds)
            }
        }
        yandexUuidRegex.matchEntire(path)?.let { m ->
            val uuid = runCatching { m.groupValues[1].decodeURLPart() }.getOrDefault(m.groupValues[1])
            if (uuid.isNotBlank() && !uuid.contains("..")) {
                return YandexPlaylistTarget.UuidPlaylist(uuid = uuid)
            }
        }
        return null
    }

    fun parseDeezerUrl(raw: String): DeezerTarget? {
        val url = parseHttpUrl(raw.trim()) ?: return null
        val host = url.host.lowercase()
        if (host != "deezer.com" && host != "www.deezer.com" && host != "api.deezer.com") return null
        val match = deezerRegex.matchEntire(url.encodedPath) ?: return null
        return DeezerTarget(kind = match.groupValues[1].lowercase(), id = match.groupValues[2])
    }

    fun isSpotifyUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.startsWith("spotify:playlist:", ignoreCase = true) ||
            trimmed.startsWith("spotify:album:", ignoreCase = true) ||
            trimmed.startsWith("spotify:track:", ignoreCase = true)
        ) {
            return true
        }
        val url = parseHttpUrl(trimmed) ?: return false
        return url.host.lowercase() == "open.spotify.com"
    }

    /** Fetch & parse a Yandex Music playlist directly from Yandex public endpoints. */
    suspend fun fetchYandexPlaylist(client: HttpClient, rawUrl: String): ImportParseResponse {
        val target = parseYandexUrl(rawUrl)
            ?: throw IllegalArgumentException("Unsupported Yandex Music URL")
        val text = when (target) {
            is YandexPlaylistTarget.UserPlaylist -> {
                val owner = target.owner.encodeURLParameter()
                val kinds = target.kinds.encodeURLParameter()
                val apiUrl = "https://music.yandex.ru/handlers/playlist.jsx?owner=$owner&kinds=$kinds&light=false"
                val resp = client.get(apiUrl) {
                    header(HttpHeaders.Accept, "application/json")
                    header(HttpHeaders.Referrer, "https://music.yandex.ru/")
                    header("X-Retpath-Y", "https://music.yandex.ru/")
                }
                if (resp.status.value !in 200..299) {
                    throw SpotikApiException(resp.status.value, "yandex_http_${resp.status.value}", "Yandex Music returned HTTP ${resp.status.value}")
                }
                resp.bodyAsText()
            }
            is YandexPlaylistTarget.UuidPlaylist -> {
                val apiUrl = "https://api.music.yandex.net/playlist/${target.uuid.encodeURLParameter()}"
                val resp = client.get(apiUrl) {
                    header(HttpHeaders.Accept, "application/json")
                }
                if (resp.status.value !in 200..299) {
                    throw SpotikApiException(resp.status.value, "yandex_http_${resp.status.value}", "Yandex Music API returned HTTP ${resp.status.value}")
                }
                resp.bodyAsText()
            }
        }
        return parseYandexPlaylistJson(text)
    }

    /** Parse JSON payload from either `music.yandex.ru/handlers/playlist.jsx` or `api.music.yandex.net/playlist/{uuid}`. */
    fun parseYandexPlaylistJson(jsonText: String): ImportParseResponse {
        val root = SpotikJson.parseToJsonElement(jsonText).jsonObject
        val playlistObj = (root["playlist"] as? JsonObject)
            ?: (root["result"] as? JsonObject)
            ?: root
        val name = playlistObj.str("title") ?: playlistObj.str("name") ?: "Yandex Music"
        val description = playlistObj.str("description")
        val coverUrl = normalizeYandexCover(
            (playlistObj["cover"] as? JsonObject)?.str("uri")
                ?: playlistObj.str("ogImage")
                ?: (playlistObj["cover"] as? JsonObject)?.str("itemsUri"),
        )
        val rawTracks = (playlistObj["tracks"] as? JsonArray).orEmpty()
        val tracks = ArrayList<ImportedTrackDto>(rawTracks.size)
        val warnings = ArrayList<String>()
        for (item in rawTracks) {
            val outer = item as? JsonObject ?: continue
            val t = (outer["track"] as? JsonObject) ?: outer
            val title = t.str("title")?.trim().orEmpty()
            if (title.isEmpty()) continue
            val artists = (t["artists"] as? JsonArray).orEmpty().mapNotNull { artistEl ->
                (artistEl as? JsonObject)?.str("name")?.trim()?.takeIf { it.isNotEmpty() }
            }
            val firstAlbum = (t["albums"] as? JsonArray)?.firstOrNull() as? JsonObject
            val albumTitle = firstAlbum?.str("title")?.trim()?.takeIf { it.isNotEmpty() }
            val artwork = normalizeYandexCover(t.str("coverUri") ?: firstAlbum?.str("coverUri") ?: t.str("ogImage"))
            val durationMs = t.long("durationMs") ?: t.long("duration_ms")
            val yandexId = t.str("id") ?: t.long("id")?.toString()
            tracks += ImportedTrackDto(
                title = title,
                artists = artists,
                album = albumTitle,
                durationMs = durationMs?.takeIf { it > 0L },
                isrc = null,
                artworkUrl = artwork,
                externalId = yandexId,
                externalSource = if (yandexId != null) "yandex" else null,
            )
        }
        if (tracks.isEmpty()) warnings += "empty_playlist"
        return ImportParseResponse(
            source = "yandex",
            name = name,
            description = description,
            coverUrl = coverUrl,
            tracks = tracks,
            warnings = warnings,
        )
    }

    /** Fetch & parse a Deezer playlist/album directly from `api.deezer.com` with safe pagination. */
    suspend fun fetchDeezerPlaylist(client: HttpClient, rawUrl: String): ImportParseResponse {
        val target = parseDeezerUrl(rawUrl)
            ?: throw IllegalArgumentException("Unsupported Deezer URL")
        val initialUrl = "https://api.deezer.com/${target.kind}/${target.id}"
        val tracks = ArrayList<ImportedTrackDto>()
        val warnings = ArrayList<String>()
        var name = "Deezer"
        var description: String? = null
        var coverUrl: String? = null
        var nextUrl: String? = initialUrl
        var page = 0
        val isAlbum = target.kind == "album"

        while (nextUrl != null && page < MAX_DEEZER_PAGES) {
            val safe = validateDeezerApiUrl(nextUrl) ?: break
            val resp = client.get(safe) { header(HttpHeaders.Accept, "application/json") }
            if (resp.status.value !in 200..299) {
                throw SpotikApiException(resp.status.value, "deezer_http_${resp.status.value}", "Deezer API returned HTTP ${resp.status.value}")
            }
            val parsed = parseDeezerJson(resp.bodyAsText(), isAlbum = isAlbum, defaultAlbum = if (isAlbum && page > 0) name else null, defaultCover = if (isAlbum && page > 0) coverUrl else null)
            if (page == 0) {
                name = parsed.name.ifBlank { name }
                description = parsed.description
                coverUrl = parsed.coverUrl
            }
            tracks += parsed.tracks
            nextUrl = parsed.nextUrl
            page += 1
        }
        if (nextUrl != null) warnings += "pagination_truncated"
        if (tracks.isEmpty()) warnings += "empty_playlist"
        return ImportParseResponse(
            source = "deezer",
            name = name,
            description = description,
            coverUrl = coverUrl,
            tracks = tracks,
            warnings = warnings,
        )
    }

    data class DeezerPage(
        val name: String,
        val description: String?,
        val coverUrl: String?,
        val tracks: List<ImportedTrackDto>,
        val nextUrl: String?,
    )

    fun parseDeezerJson(
        jsonText: String,
        isAlbum: Boolean = false,
        defaultAlbum: String? = null,
        defaultCover: String? = null,
    ): DeezerPage {
        val root = SpotikJson.parseToJsonElement(jsonText).jsonObject
        val name = root.str("title") ?: defaultAlbum ?: ""
        val description = root.str("description")
        val coverUrl = root.str("picture_big")
            ?: root.str("cover_big")
            ?: root.str("picture_medium")
            ?: root.str("cover_medium")
            ?: defaultCover
        val tracksNode = root["tracks"] as? JsonObject
        val dataArr = (tracksNode?.get("data") as? JsonArray) ?: (root["data"] as? JsonArray).orEmpty()
        val nextUrl = tracksNode?.str("next") ?: root.str("next")
        val tracks = ArrayList<ImportedTrackDto>(dataArr.size)
        for (el in dataArr) {
            val obj = el as? JsonObject ?: continue
            val title = obj.str("title")?.trim().orEmpty()
            if (title.isEmpty()) continue
            val artistName = (obj["artist"] as? JsonObject)?.str("name")?.trim()?.takeIf { it.isNotEmpty() }
            val albumObj = obj["album"] as? JsonObject
            val albumTitle = albumObj?.str("title")?.trim()?.takeIf { it.isNotEmpty() } ?: defaultAlbum ?: if (isAlbum) name.takeIf { it.isNotBlank() } else null
            val artwork = albumObj?.str("cover_big") ?: albumObj?.str("cover_medium") ?: coverUrl
            val durationSec = obj.long("duration")
            val isrc = SpotikValidation.normalizeIsrc(obj.str("isrc"))
            val deezerId = obj.str("id") ?: obj.long("id")?.toString()
            tracks += ImportedTrackDto(
                title = title,
                artists = listOfNotNull(artistName),
                album = albumTitle,
                durationMs = durationSec?.takeIf { it > 0L }?.times(1000L),
                isrc = isrc,
                artworkUrl = safeCoverUrl(artwork),
                externalId = deezerId,
                externalSource = if (deezerId != null) "deezer" else null,
            )
        }
        return DeezerPage(name = name, description = description, coverUrl = safeCoverUrl(coverUrl), tracks = tracks, nextUrl = nextUrl)
    }

    /** RFC 4180 CSV parser supporting UTF-8 BOM, `,`/`;`/`\t`, and Exportify / TuneMyMusic / Soundiiz headers. */
    fun parseCsv(text: String, defaultName: String = "Imported CSV"): ImportParseResponse {
        val cleaned = text.removePrefix("\uFEFF")
        val firstLine = cleaned.lineSequence().firstOrNull { it.isNotBlank() }
            ?: return ImportParseResponse(source = "csv", name = defaultName, warnings = listOf("empty_input"))
        val delimiter = detectCsvDelimiter(firstLine)
        val rows = parseRfc4180(cleaned, delimiter)
        if (rows.isEmpty()) {
            return ImportParseResponse(source = "csv", name = defaultName, warnings = listOf("empty_input"))
        }
        val header = rows.first().map { it.trim().lowercase().removePrefix("\uFEFF") }
        val titleIdx = findColumn(header, listOf("track name", "track title", "title", "name", "song name", "song", "название"))
        val artistIdx = findColumn(header, listOf("artist name(s)", "artist(s)", "artist name", "artists", "artist", "исполнитель", "артист"))
        val albumIdx = findColumn(header, listOf("album name", "album", "альбом"))
        val durationIdx = findColumn(header, listOf("duration (ms)", "track duration (ms)", "duration_ms", "duration ms", "duration", "length", "длительность"))
        val isrcIdx = findColumn(header, listOf("isrc", "track isrc"))
        val extIdIdx = findColumn(header, listOf("track uri", "spotify uri", "track id", "spotify id", "uri", "id"))
        val artworkIdx = findColumn(header, listOf("artwork url", "cover url", "album image url", "image"))
        val playlistNameIdx = findColumn(header, listOf("playlist name", "playlist"))

        if (titleIdx < 0) {
            return parsePlainText(cleaned, defaultName = defaultName).copy(
                warnings = listOf("csv_header_missing_fallback_text"),
            )
        }

        val tracks = ArrayList<ImportedTrackDto>()
        var detectedName: String? = null
        for (row in rows.drop(1)) {
            val title = row.getOrNull(titleIdx)?.trim().orEmpty()
            if (title.isEmpty()) continue
            if (detectedName == null && playlistNameIdx >= 0) {
                detectedName = row.getOrNull(playlistNameIdx)?.trim()?.takeIf { it.isNotEmpty() }
            }
            val rawArtists = artistIdx.takeIf { it >= 0 }?.let { row.getOrNull(it)?.trim() }.orEmpty()
            val artists = splitArtists(rawArtists)
            val album = albumIdx.takeIf { it >= 0 }?.let { row.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            val durationMs = durationIdx.takeIf { it >= 0 }?.let { parseDurationMs(row.getOrNull(it), header[it]) }
            val isrc = isrcIdx.takeIf { it >= 0 }?.let { SpotikValidation.normalizeIsrc(row.getOrNull(it)) }
            val rawExt = extIdIdx.takeIf { it >= 0 }?.let { row.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            val spotifyId = rawExt?.let { spotifyTrackUriRegex.find(it)?.groupValues?.get(1) }
            val externalSource = when {
                spotifyId != null -> "spotify"
                rawExt != null -> "csv"
                else -> null
            }
            val externalId = spotifyId ?: rawExt
            val artwork = artworkIdx.takeIf { it >= 0 }?.let { safeCoverUrl(row.getOrNull(it)) }
            tracks += ImportedTrackDto(
                title = title,
                artists = artists,
                album = album,
                durationMs = durationMs,
                isrc = isrc,
                artworkUrl = artwork,
                externalId = externalId,
                externalSource = externalSource,
            )
        }
        val warnings = if (tracks.isEmpty()) listOf("no_tracks_parsed") else emptyList()
        return ImportParseResponse(
            source = "csv",
            name = detectedName ?: defaultName,
            tracks = tracks,
            warnings = warnings,
        )
    }

    /** M3U / M3U8 parser (`#PLAYLIST:`, `#EXTINF:<sec>,<Artist> - <Title>`, fallback to filename). */
    fun parseM3u(text: String, defaultName: String = "Imported M3U"): ImportParseResponse {
        val cleaned = text.removePrefix("\uFEFF")
        var playlistName = defaultName
        val tracks = ArrayList<ImportedTrackDto>()
        var pendingDurationMs: Long? = null
        var pendingLabel: String? = null

        fun flushPending(fallbackPath: String?) {
            val label = pendingLabel?.trim()?.takeIf { it.isNotEmpty() }
                ?: fallbackPath?.let { path ->
                    path.substringAfterLast('/').substringAfterLast('\\')
                        .replace(audioExtRegex, "")
                        .replace('_', ' ')
                        .trim()
                }
                ?.takeIf { it.isNotEmpty() }
            if (label != null) {
                val (artists, title) = splitArtistAndTitle(label)
                tracks += ImportedTrackDto(
                    title = title,
                    artists = artists,
                    durationMs = pendingDurationMs,
                )
            }
            pendingDurationMs = null
            pendingLabel = null
        }

        for (rawLine in cleaned.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                    line.substringAfter(':').trim().takeIf { it.isNotEmpty() }?.let { playlistName = it }
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val m = extInfRegex.matchEntire(line)
                    if (m != null) {
                        val sec = m.groupValues[1].toDoubleOrNull()
                        pendingDurationMs = if (sec != null && sec > 0) (sec * 1000.0).toLong() else null
                        pendingLabel = m.groupValues[2].trim()
                    } else {
                        pendingDurationMs = null
                        pendingLabel = line.substringAfter(',', "").trim()
                    }
                }
                line.startsWith("#") -> Unit
                else -> flushPending(line)
            }
        }
        if (pendingLabel != null) flushPending(null)

        val warnings = if (tracks.isEmpty()) listOf("no_tracks_parsed") else emptyList()
        return ImportParseResponse(
            source = "m3u",
            name = playlistName,
            tracks = tracks,
            warnings = warnings,
        )
    }

    /** Plain text parser: one track per line, `Artist - Title` (supports `-`, `–`, `—`, `|`, numbering). */
    fun parsePlainText(text: String, defaultName: String = "Imported Playlist"): ImportParseResponse {
        val cleaned = text.removePrefix("\uFEFF")
        val tracks = ArrayList<ImportedTrackDto>()
        for (rawLine in cleaned.lineSequence()) {
            val line = rawLine.trim().replace(listPrefixRegex, "").trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val (artists, title) = splitArtistAndTitle(line)
            if (title.isNotEmpty()) {
                tracks += ImportedTrackDto(title = title, artists = artists)
            }
        }
        val warnings = if (tracks.isEmpty()) listOf("no_tracks_parsed") else emptyList()
        return ImportParseResponse(
            source = "text",
            name = defaultName,
            tracks = tracks,
            warnings = warnings,
        )
    }

    private fun looksLikeCsv(text: String): Boolean {
        val first = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return false
        val lower = first.lowercase()
        val hasDelim = ',' in first || ';' in first || '\t' in first
        if (!hasDelim) return false
        return listOf("track name", "artist name", "track title", "isrc", "duration (ms)", "album name", "spotify uri", "song name")
            .any { it in lower } || (lower.contains("title") && lower.contains("artist")) ||
            (lower.contains("название") && lower.contains("исполнитель"))
    }

    private fun detectCsvDelimiter(firstLine: String): Char {
        var inQuotes = false
        var commas = 0
        var semis = 0
        var tabs = 0
        for (ch in firstLine) {
            when (ch) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) commas++
                ';' -> if (!inQuotes) semis++
                '\t' -> if (!inQuotes) tabs++
            }
        }
        return when {
            tabs >= commas && tabs >= semis && tabs > 0 -> '\t'
            semis > commas && semis > 0 -> ';'
            else -> ','
        }
    }

    private fun parseRfc4180(input: String, delimiter: Char): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < input.length && input[i + 1] == '"') {
                        field.append('"')
                        i += 1
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> if (field.isEmpty()) inQuotes = true else field.append(ch)
                    delimiter -> {
                        row.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < input.length && input[i + 1] == '\n') i += 1
                        row.add(field.toString())
                        field.setLength(0)
                        if (row.any { it.isNotEmpty() }) rows.add(row)
                        row = ArrayList()
                    }
                    '\n' -> {
                        row.add(field.toString())
                        field.setLength(0)
                        if (row.any { it.isNotEmpty() }) rows.add(row)
                        row = ArrayList()
                    }
                    else -> field.append(ch)
                }
            }
            i += 1
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            if (row.any { it.isNotEmpty() }) rows.add(row)
        }
        return rows
    }

    private fun findColumn(header: List<String>, candidates: List<String>): Int {
        for (c in candidates) {
            val exact = header.indexOfFirst { it == c }
            if (exact >= 0) return exact
        }
        for (c in candidates) {
            val partial = header.indexOfFirst { it.contains(c) }
            if (partial >= 0) return partial
        }
        return -1
    }

    private fun splitArtists(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val parts = when {
            ';' in raw -> raw.split(';')
            ',' in raw -> raw.split(',')
            else -> listOf(raw)
        }
        return parts.map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun splitArtistAndTitle(line: String): Pair<List<String>, String> {
        val separators = listOf(" - ", " – ", " — ", " | ")
        for (sep in separators) {
            val idx = line.indexOf(sep)
            if (idx > 0) {
                val artistPart = line.substring(0, idx).trim()
                val titlePart = line.substring(idx + sep.length).trim()
                if (titlePart.isNotEmpty()) {
                    return splitArtists(artistPart) to titlePart
                }
            }
        }
        return emptyList<String>() to line.trim()
    }

    internal fun parseDurationMs(raw: String?, headerName: String): Long? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        durationColonRegex.matchEntire(value)?.let { m ->
            val p1 = m.groupValues[1].toLongOrNull() ?: return null
            val p2 = m.groupValues[2].toLongOrNull() ?: return null
            val p3 = m.groupValues[3].takeIf { it.isNotEmpty() }?.toLongOrNull()
            val totalSec = if (p3 != null) p1 * 3600 + p2 * 60 + p3 else p1 * 60 + p2
            return (totalSec * 1000L).takeIf { it > 0L }
        }
        val num = value.toDoubleOrNull() ?: return null
        if (num <= 0.0) return null
        return if ("ms" in headerName || num >= 10_000.0) {
            num.toLong()
        } else {
            (num * 1000.0).toLong()
        }
    }

    private fun normalizeYandexCover(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val withSize = trimmed.replace("%%", "400x400")
        val full = if (withSize.startsWith("http://") || withSize.startsWith("https://")) {
            withSize
        } else {
            "https://$withSize"
        }
        return safeCoverUrl(full)
    }

    private fun safeCoverUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val url = parseHttpUrl(trimmed) ?: return null
        return if (url.protocol.name.lowercase() == "https" || url.protocol.name.lowercase() == "http") {
            trimmed
        } else null
    }

    private fun validateDeezerApiUrl(raw: String): String? {
        val url = parseHttpUrl(raw.trim()) ?: return null
        if (url.protocol.name.lowercase() != "https") return null
        if (url.host.lowercase() != "api.deezer.com") return null
        if (url.port != 443) return null
        return raw.trim()
    }

    private fun parseHttpUrl(raw: String): Url? {
        if (!raw.startsWith("https://", ignoreCase = true) && !raw.startsWith("http://", ignoreCase = true)) {
            return null
        }
        val schemeEnd = raw.indexOf("://")
        if (schemeEnd <= 0) return null
        val authority = raw.substring(schemeEnd + 3).substringBefore('/').substringBefore('?').substringBefore('#')
        if (authority.isEmpty() || '@' in authority) return null
        val parsed = runCatching { Url(raw) }.getOrNull() ?: return null
        if (!parsed.user.isNullOrEmpty() || !parsed.password.isNullOrEmpty()) return null
        if (parsed.host.isBlank()) return null
        return parsed
    }

    private fun JsonObject.str(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()

    private fun JsonObject.long(key: String): Long? =
        runCatching { this[key]?.jsonPrimitive?.longOrNull }.getOrNull()
}
