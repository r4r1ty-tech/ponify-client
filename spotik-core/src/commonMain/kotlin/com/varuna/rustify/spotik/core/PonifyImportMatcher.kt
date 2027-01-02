package com.varuna.rustify.spotik.core

import io.ktor.http.Url
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.abs
import kotlin.random.Random

/**
 * Matches imported tracks against the local/synced manifest and builds `WireOp` (`SetAdd`)
 * entries with valid `trk_<ulid26>` IDs for new tracks.
 *
 * Match order:
 * 1. ISRC (`^[A-Z0-9]{12}$`)
 * 2. External IDs (`ids["spotify_track_id"]`, `ids["deezer_id"]`, `ids["yandex_id"]`, aliases)
 * 3. Normalized `title + primaryArtist` with duration tolerance `±7_000 ms` (when both > 0)
 */
object PonifyImportMatcher {
    const val DURATION_TOLERANCE_MS: Long = 7_000L
    private const val CROCKFORD_BASE32 = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    private val parenNoiseRegex = Regex(
        """[\(\[](?:[^\]\)]*\b(?:feat\.?|ft\.?|with|remaster(?:ed)?|deluxe|bonus|radio edit|explicit|clean|version|live|acoustic|mono|stereo)\b[^\]\)]*)[\)\]]""",
        RegexOption.IGNORE_CASE,
    )
    private val dashNoiseRegex = Regex(
        """\s*[-–—]\s*(?:\d{4}\s+)?(?:remaster(?:ed)?|radio edit|deluxe|bonus track|explicit|clean|mono|stereo).*$""",
        RegexOption.IGNORE_CASE,
    )
    private val nonWordRegex = Regex("""[^\p{L}\p{N}]+""")
    private val multiSpaceRegex = Regex("""\s+""")

    data class MatchResult(
        val imported: ImportedTrackDto,
        val matchedTrack: Track?,
        val assignedTrackId: String,
        val matchKind: String, // "isrc" | "external_id" | "title_artist" | "new"
    )

    data class ImportMatchPlan(
        val results: List<MatchResult>,
        val newTrackOps: List<WireOp>,
        val playlistTrackIds: List<String>,
    )

    /** Normalizes track titles / artist names for fuzzy comparison (keeps Cyrillic/Unicode letters & digits). */
    fun normalizeText(raw: String): String =
        raw.lowercase()
            .replace(parenNoiseRegex, " ")
            .replace(dashNoiseRegex, " ")
            .replace(nonWordRegex, " ")
            .replace(multiSpaceRegex, " ")
            .trim()

    /** Generates a 26-character Crockford Base32 ULID string. */
    fun generateUlid26(nowMs: Long = spotikNowMs(), random: Random = Random.Default): String {
        val chars = CharArray(26)
        var t = nowMs.coerceAtLeast(0L)
        for (i in 9 downTo 0) {
            chars[i] = CROCKFORD_BASE32[(t and 0x1FL).toInt()]
            t = t ushr 5
        }
        val randBytes = ByteArray(10)
        random.nextBytes(randBytes)
        var bitBuf = 0
        var bitsLeft = 0
        var byteIdx = 0
        for (i in 10 until 26) {
            while (bitsLeft < 5) {
                bitBuf = (bitBuf shl 8) or (randBytes[byteIdx++].toInt() and 0xFF)
                bitsLeft += 8
            }
            bitsLeft -= 5
            chars[i] = CROCKFORD_BASE32[(bitBuf ushr bitsLeft) and 0x1F]
        }
        return chars.concatToString()
    }

    /** Generates a protocol-valid track ID (`trk_<ulid26>`). */
    fun generateTrackId(nowMs: Long = spotikNowMs(), random: Random = Random.Default): String =
        "trk_${generateUlid26(nowMs, random)}"

    fun matchTrack(
        candidate: ImportedTrackDto,
        existingTracks: List<Track>,
    ): Pair<Track, String>? {
        val active = existingTracks.filter { !it.deleted }
        // 1) ISRC
        val normIsrc = SpotikValidation.normalizeIsrc(candidate.isrc)
        if (normIsrc != null) {
            active.firstOrNull { SpotikValidation.normalizeIsrc(it.isrc) == normIsrc }
                ?.let { return it to "isrc" }
        }
        // 2) External IDs
        val extId = candidate.externalId?.trim()?.takeIf { it.isNotEmpty() }
        val extKey = externalIdKey(candidate.externalSource)
        if (extId != null) {
            val byExt = active.firstOrNull { t ->
                (extKey != null && t.ids[extKey] == extId) ||
                    (extKey == "spotify_track_id" && t.aliases.any { it.spotifyTrackId == extId }) ||
                    (extKey == null && (
                        t.ids["spotify_track_id"] == extId ||
                            t.ids["deezer_id"] == extId ||
                            t.ids["yandex_id"] == extId
                        ))
            }
            if (byExt != null) return byExt to "external_id"
        }
        // 3) Normalized title + primary artist (±7s if both durations > 0)
        val candTitle = normalizeText(candidate.title)
        val candArtist = candidate.artists.firstOrNull()?.let(::normalizeText).orEmpty()
        if (candTitle.isNotEmpty()) {
            val candDur = candidate.durationMs?.takeIf { it > 0L }
            val byMeta = active.firstOrNull { t ->
                val tTitle = t.title?.let(::normalizeText).orEmpty()
                if (tTitle != candTitle) return@firstOrNull false
                if (candArtist.isNotEmpty()) {
                    val artistOk = t.artists.any { a ->
                        val normA = normalizeText(a)
                        normA == candArtist || normA.contains(candArtist) || candArtist.contains(normA)
                    }
                    if (!artistOk) return@firstOrNull false
                }
                val tDur = t.durationMs?.takeIf { it > 0L }
                if (candDur != null && tDur != null) {
                    abs(candDur - tDur) <= DURATION_TOLERANCE_MS
                } else {
                    true
                }
            }
            if (byMeta != null) return byMeta to "title_artist"
        }
        return null
    }

    /** Matches a batch of imported tracks against [existingTracks] and creates `SetAdd` ops for new tracks. */
    fun buildMatchPlan(
        imported: List<ImportedTrackDto>,
        existingTracks: List<Track>,
        deviceId: String,
        hlc: HlcClock,
        nowMs: Long = spotikNowMs(),
        random: Random = Random.Default,
    ): ImportMatchPlan {
        val safeDevice = deviceId.trim().replace(Regex("[^A-Za-z0-9_.:-]"), "_").ifEmpty { "device" }
        val activePool = existingTracks.filter { !it.deleted }.toMutableList()
        val results = ArrayList<MatchResult>(imported.size)
        val newOps = ArrayList<WireOp>()
        val playlistIds = ArrayList<String>(imported.size)
        val nowIso = Hlc.format(nowMs)

        for (item in imported) {
            val title = item.title.trim()
            if (title.isEmpty()) continue
            val match = matchTrack(item, activePool)
            if (match != null) {
                val (track, kind) = match
                results += MatchResult(
                    imported = item,
                    matchedTrack = track,
                    assignedTrackId = track.id,
                    matchKind = kind,
                )
                playlistIds += track.id
            } else {
                val newId = generateTrackId(nowMs, random)
                val ts = hlc.next()
                val opId = "${safeDevice}_$ts".take(128)
                val normIsrc = SpotikValidation.normalizeIsrc(item.isrc)
                val extKey = externalIdKey(item.externalSource)
                val extId = item.externalId?.trim()?.takeIf { it.isNotEmpty() }
                val idsMap = if (extKey != null && extId != null) mapOf(extKey to extId) else emptyMap()
                val cleanArtwork = item.artworkUrl?.trim()?.takeIf { rawArt ->
                    if (!rawArt.startsWith("https://", ignoreCase = true) && !rawArt.startsWith("http://", ignoreCase = true)) {
                        return@takeIf false
                    }
                    val authority = rawArt.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
                    if (authority.isEmpty() || '@' in authority) return@takeIf false
                    val parsed = runCatching { Url(rawArt) }.getOrNull() ?: return@takeIf false
                    parsed.host.isNotBlank() && parsed.user.isNullOrEmpty() && parsed.password.isNullOrEmpty()
                }

                val fields: JsonObject = buildJsonObject {
                    put("title", title)
                    if (item.artists.isNotEmpty()) {
                        put("artists", JsonArray(item.artists.map { JsonPrimitive(it.trim()) }))
                    }
                    item.album?.trim()?.takeIf { it.isNotEmpty() }?.let { put("album", it) }
                    item.durationMs?.takeIf { it > 0L }?.let { put("duration_ms", it) }
                    normIsrc?.let { put("isrc", it) }
                    cleanArtwork?.let { put("artwork_url", it) }
                    if (idsMap.isNotEmpty()) {
                        put("ids", buildJsonObject {
                            idsMap.forEach { (k, v) -> put(k, v) }
                        })
                    }
                    put("added_at", nowIso)
                }
                val op = WireOp(
                    opId = opId,
                    deviceId = safeDevice,
                    trackId = newId,
                    ts = ts,
                    set = Sets.add(fields),
                )
                newOps += op
                val synthetic = Track(
                    id = newId,
                    isrc = normIsrc,
                    title = title,
                    artists = item.artists.map { it.trim() }.filter { it.isNotEmpty() },
                    album = item.album?.trim()?.takeIf { it.isNotEmpty() },
                    durationMs = item.durationMs?.takeIf { it > 0L },
                    ids = idsMap,
                    artworkUrl = cleanArtwork,
                    addedAt = nowIso,
                    updatedAt = ts,
                    updatedBy = safeDevice,
                )
                activePool += synthetic
                results += MatchResult(
                    imported = item,
                    matchedTrack = null,
                    assignedTrackId = newId,
                    matchKind = "new",
                )
                playlistIds += newId
            }
        }
        return ImportMatchPlan(
            results = results,
            newTrackOps = newOps,
            playlistTrackIds = playlistIds,
        )
    }

    private fun externalIdKey(source: String?): String? = when (source?.trim()?.lowercase()) {
        "spotify" -> "spotify_track_id"
        "deezer" -> "deezer_id"
        "yandex" -> "yandex_id"
        else -> null
    }
}
