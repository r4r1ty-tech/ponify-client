package com.varuna.rustify.spotik.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.random.Random

/**
 * Planned playlist ready to be saved locally in SQLite and pushed to `POST /v1/playlists`.
 */
data class PlannedPlaylist(
    val name: String,
    val description: String? = null,
    val coverUrl: String? = null,
    val sourceKind: String,
    val sourceUrl: String? = null,
    val trackIds: List<String>,
    val newTrackIds: List<String>,
)

/**
 * Output of [ExternalBatchImportPlanner.plan]: deduplicated track ops plus planned playlists.
 */
data class BatchImportPlan(
    val ops: List<WireOp>,
    val playlistItems: List<PlannedPlaylist>,
)

/**
 * Plans a batch import of multiple playlists from an external music service.
 *
 * Uses [PonifyImportMatcher.buildMatchPlan] sequentially while maintaining a shared `activePool`,
 * so identical tracks appearing in multiple playlists within the same batch reuse a single
 * `trk_<ulid26>` instead of emitting duplicate `SetAdd` ops.
 *
 * When a playlist has [ExternalPlaylistSummary.isLiked] == `true` and `addLikedToFavorites` is
 * enabled, `"liked"` is added to `contexts` both for newly created tracks (inside `SetAdd`) and
 * for existing/previously created tracks (via `Sets.update`).
 */
object ExternalBatchImportPlanner {

    fun plan(
        playlists: List<ExternalPlaylistTracks>,
        existingTracks: List<Track>,
        deviceId: String,
        hlc: HlcClock,
        sourceKind: String,
        addLikedToFavorites: Boolean = true,
        nowMs: Long = spotikNowMs(),
        random: Random = Random.Default,
    ): BatchImportPlan {
        val safeDevice = deviceId.trim().replace(Regex("[^A-Za-z0-9_.:-]"), "_").ifEmpty { "device" }
        val activePool = existingTracks.filter { !it.deleted }.toMutableList()
        val indexById = HashMap<String, Int>(activePool.size * 2 + 16)
        activePool.forEachIndexed { idx, track -> indexById[track.id] = idx }

        val allOps = ArrayList<WireOp>()
        val plannedPlaylists = ArrayList<PlannedPlaylist>(playlists.size)
        val nowIso = Hlc.format(nowMs)

        for (playlist in playlists) {
            val markLiked = playlist.summary.isLiked && addLikedToFavorites
            val matchPlan = PonifyImportMatcher.buildMatchPlan(
                imported = playlist.tracks,
                existingTracks = activePool,
                deviceId = safeDevice,
                hlc = hlc,
                nowMs = nowMs,
                random = random,
            )

            val newOpsByTrackId = matchPlan.newTrackOps.associateBy { it.trackId }
            val playlistNewTrackIds = ArrayList<String>(matchPlan.newTrackOps.size)

            for (result in matchPlan.results) {
                val trackId = result.assignedTrackId
                if (result.matchKind == "new") {
                    val rawOp = newOpsByTrackId[trackId] ?: continue
                    val addFields = (rawOp.set["add"] as? JsonObject) ?: JsonObject(emptyMap())
                    val finalContexts = if (markLiked) listOf("liked") else emptyList()
                    val finalOp = if (markLiked) {
                        val enrichedFields = buildJsonObject {
                            addFields.forEach { (k, v) -> put(k, v) }
                            put("contexts", JsonArray(finalContexts.map(::JsonPrimitive)))
                        }
                        rawOp.copy(set = Sets.add(enrichedFields))
                    } else {
                        rawOp
                    }

                    allOps += finalOp
                    playlistNewTrackIds += trackId

                    if (trackId !in indexById) {
                        val synthetic = syntheticTrackFromAddFields(
                            trackId = trackId,
                            fields = addFields,
                            contexts = finalContexts,
                            fallbackAddedAt = nowIso,
                            updatedAt = finalOp.ts,
                            updatedBy = safeDevice,
                        )
                        indexById[trackId] = activePool.size
                        activePool += synthetic
                    }
                } else if (markLiked) {
                    val poolIdx = indexById[trackId] ?: continue
                    val current = activePool[poolIdx]
                    if ("liked" !in current.contexts) {
                        val mergedContexts = (current.contexts + "liked")
                            .sortedWith(CanonicalJson::compareUtf8)
                            .distinct()
                        val ts = hlc.next()
                        val opId = "${safeDevice}_$ts".take(128)
                        val updateOp = WireOp(
                            opId = opId,
                            deviceId = safeDevice,
                            trackId = trackId,
                            ts = ts,
                            set = Sets.update(
                                buildJsonObject {
                                    put("contexts", JsonArray(mergedContexts.map(::JsonPrimitive)))
                                },
                            ),
                        )
                        allOps += updateOp
                        activePool[poolIdx] = current.copy(
                            contexts = mergedContexts,
                            updatedAt = ts,
                            updatedBy = safeDevice,
                        )
                    }
                }
            }

            plannedPlaylists += PlannedPlaylist(
                name = playlist.summary.name.trim().ifBlank { "Imported Playlist" },
                description = playlist.summary.description?.trim()?.takeIf { it.isNotEmpty() },
                coverUrl = playlist.summary.coverUrl?.trim()?.takeIf { it.isNotEmpty() },
                sourceKind = sourceKind.trim().lowercase(),
                sourceUrl = playlist.summary.sourceUrl?.trim()?.takeIf { it.isNotEmpty() },
                trackIds = matchPlan.playlistTrackIds,
                newTrackIds = playlistNewTrackIds,
            )
        }

        return BatchImportPlan(
            ops = allOps,
            playlistItems = plannedPlaylists,
        )
    }

    private fun syntheticTrackFromAddFields(
        trackId: String,
        fields: JsonObject,
        contexts: List<String>,
        fallbackAddedAt: String,
        updatedAt: String,
        updatedBy: String,
    ): Track {
        val artists = fields["artists"]
            ?.let { elem -> runCatching { elem.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull } }.getOrNull() }
            .orEmpty()
        val ids = fields["ids"]
            ?.let { elem ->
                runCatching {
                    elem.jsonObject.mapNotNull { (k, v) ->
                        v.jsonPrimitive.contentOrNull?.let { k to it }
                    }.toMap()
                }.getOrNull()
            }
            .orEmpty()
        return Track(
            id = trackId,
            isrc = fields["isrc"]?.jsonPrimitive?.contentOrNull,
            title = fields["title"]?.jsonPrimitive?.contentOrNull,
            artists = artists,
            album = fields["album"]?.jsonPrimitive?.contentOrNull,
            durationMs = fields["duration_ms"]?.jsonPrimitive?.longOrNull,
            ids = ids,
            contexts = contexts,
            artworkUrl = fields["artwork_url"]?.jsonPrimitive?.contentOrNull,
            addedAt = fields["added_at"]?.jsonPrimitive?.contentOrNull ?: fallbackAddedAt,
            updatedAt = updatedAt,
            updatedBy = updatedBy,
        )
    }
}
