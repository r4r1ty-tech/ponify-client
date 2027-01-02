package com.varuna.rustify.ui.spotik

import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.player.PlayerController
import com.varuna.rustify.player.RepeatMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Local playback command payload mirror (commonMain-safe). */
data class PonifyConnectTransferPayload(
    val trackId: String,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = true,
    val queueTrackIds: List<String> = emptyList(),
    val queueIndex: Int = 0,
    val shuffle: Boolean = false,
    val repeatMode: String? = null,
)

/** Incoming remote command payload mirror (commonMain-safe). */
data class PonifyConnectCommandPayload(
    val type: String,
    val fromDeviceId: String? = null,
    val payloadJson: String? = null,
)

/** Outcome of resolving a `transfer` or `play_track` request on the receiving device. */
sealed interface PonifyTransferResolution {
    data class PlayTrack(
        val trackId: String,
        val positionMs: Long,
        val isPlaying: Boolean,
        val queue: List<FullTrack>,
        val startIndex: Int,
    ) : PonifyTransferResolution

    data class MissingAndSkipped(
        val missingTrackId: String,
        val missingTitle: String,
        val skippedToTrackId: String?,
        val skippedToTitle: String?,
        val prompt: PonifyMissingTrackPrompt,
    ) : PonifyTransferResolution
}

/**
 * Coordinates incoming Ponify Connect commands and transfers against a [PlayerController]
 * and the local library snapshot.
 *
 * Implements the missing-track contract strictly:
 * when a target device receives `transfer` or `play_track` for a track that is not locally
 * available (`onDevice == false` or absent from local files), it:
 * 1. Finds the next locally available track in the queue and starts playing it (or pauses if none exist).
 * 2. Reports `track_missing` to the server.
 * 3. Raises a [PonifyMissingTrackPrompt] so both devices can offer Download / Not now.
 */
class PonifyConnectController(
    private val localDeviceName: () -> String,
    private val localDeviceId: () -> String,
    private val manifestTracksProvider: () -> List<PonifyTrackInfo>,
    private val localTracksProvider: () -> List<FullTrack>,
    private val onReportTrackMissing: suspend (trackId: String, title: String, skippedToTrackId: String?) -> Unit,
    private val onMissingPrompt: (PonifyMissingTrackPrompt) -> Unit,
    private val onDownloadTrack: (String) -> Unit = {},
    private val onStateMutated: () -> Unit = {},
) {
    /** Finds a locally playable [FullTrack] for [trackId] if it is present on this device. */
    fun resolveLocalPlayable(
        trackId: String,
        fallbackState: PonifyConnectPlaybackState? = null,
    ): FullTrack? {
        val manifest = manifestTracksProvider()
        val locals = localTracksProvider()
        if (trackId.isNotBlank()) {
            val manifestMatch = manifest.firstOrNull {
                it.id == trackId || it.isrc?.equals(trackId, ignoreCase = true) == true ||
                    it.id.equals("trk_$trackId", ignoreCase = true)
            }
            if (manifestMatch != null) {
                return if (!manifestMatch.onDevice) null else findLocalForManifest(manifestMatch, locals)
            }
            val directLocal = locals.firstOrNull {
                it.id == trackId || it.id?.equals("trk_$trackId", ignoreCase = true) == true
            }
            if (directLocal != null) return directLocal
        }
        if (fallbackState != null) {
            val fbTitle = normalizeText(fallbackState.title.orEmpty())
            val fbArtist = fallbackState.artists.firstOrNull()?.let(::normalizeText).orEmpty()
            if (fbTitle.isNotEmpty()) {
                val manifestByMeta = manifest.firstOrNull { m ->
                    normalizeText(m.title) == fbTitle &&
                        (fbArtist.isEmpty() || m.artists.any { a ->
                            val na = normalizeText(a)
                            na == fbArtist || na.contains(fbArtist) || fbArtist.contains(na)
                        })
                }
                if (manifestByMeta != null) {
                    return if (!manifestByMeta.onDevice) null else findLocalForManifest(manifestByMeta, locals)
                }
                return locals.firstOrNull { t ->
                    normalizeText(t.name) == fbTitle &&
                        (fbArtist.isEmpty() || t.artists.any { a ->
                            val na = normalizeText(a.name)
                            na == fbArtist || na.contains(fbArtist) || fbArtist.contains(na)
                        })
                }
            }
        }
        return null
    }

    private fun findLocalForManifest(manifestTrack: PonifyTrackInfo, locals: List<FullTrack>): FullTrack? {
        localFor(manifestTrack, locals)?.let { return it }
        val uri = manifestTrack.playbackUri?.trim().orEmpty()
        val path = manifestTrack.localPath?.trim().orEmpty()
        if (uri.isNotEmpty() || path.isNotEmpty()) {
            locals.firstOrNull { local ->
                val raw = local.id?.removePrefix("local:")?.trim().orEmpty()
                val rawNoScheme = raw.removePrefix("file://")
                (uri.isNotEmpty() && (raw == uri || rawNoScheme == uri.removePrefix("file://"))) ||
                    (path.isNotEmpty() && (raw == path || rawNoScheme == path))
            }?.let { return it }
        }
        val mTitle = normalizeText(manifestTrack.title)
        val mArtist = manifestTrack.artists.firstOrNull()?.let(::normalizeText).orEmpty()
        if (mTitle.isNotEmpty()) {
            return locals.firstOrNull { local ->
                normalizeText(local.name) == mTitle &&
                    (mArtist.isEmpty() || local.artists.any { a ->
                        val na = normalizeText(a.name)
                        na == mArtist || na.contains(mArtist) || mArtist.contains(na)
                    })
            }
        }
        return null
    }

    /** Resolves a local/queue [FullTrack] to its canonical manifest `trk_...` ID. */
    fun resolveManifestTrackId(track: FullTrack): String? =
        Companion.resolveManifestTrackId(track, manifestTracksProvider())

    companion object {
        private val parenNoiseRegex = Regex("""[\(\[](?:[^\]\)]*\b(?:feat\.?|ft\.?|with|remaster(?:ed)?|deluxe|radio edit|explicit|clean)\b[^\]\)]*)[\)\]]""", RegexOption.IGNORE_CASE)
        private val nonWordRegex = Regex("""[^\p{L}\p{N}]+""")
        private val multiSpaceRegex = Regex("""\s+""")

        internal fun normalizeText(raw: String): String =
            raw.lowercase()
                .replace(parenNoiseRegex, " ")
                .replace(nonWordRegex, " ")
                .replace(multiSpaceRegex, " ")
                .trim()

        /**
         * Resolves a [FullTrack] to its manifest track ID (`trk_...`):
         * 1. If `track.id` already starts with `trk_` → return it.
         * 2. Compare `track.id` (with optional `"local:"` prefix stripped) against
         *    `manifestTrack.playbackUri` / `manifestTrack.localPath`.
         * 3. Match by normalized `title` + first artist.
         * 4. Otherwise fall back to `track.id`.
         */
        fun resolveManifestTrackId(
            track: FullTrack,
            manifestTracks: List<PonifyTrackInfo>,
        ): String? {
            val rawId = track.id?.trim()?.takeIf { it.isNotEmpty() }
            if (rawId != null && rawId.startsWith("trk_")) return rawId

            if (rawId != null) {
                val stripped = rawId.removePrefix("local:").trim()
                val strippedNoScheme = stripped.removePrefix("file://")
                val byPath = manifestTracks.firstOrNull { m ->
                    val uri = m.playbackUri?.trim().orEmpty()
                    val path = m.localPath?.trim().orEmpty()
                    (uri.isNotEmpty() && (uri == stripped || uri == rawId || uri.removePrefix("file://") == strippedNoScheme)) ||
                        (path.isNotEmpty() && (path == stripped || path == strippedNoScheme))
                }
                if (byPath != null) return byPath.id
            }

            val normTitle = normalizeText(track.name)
            val normArtist = track.artists.firstOrNull()?.name?.let(::normalizeText).orEmpty()
            if (normTitle.isNotEmpty()) {
                val byMeta = manifestTracks.firstOrNull { m ->
                    normalizeText(m.title) == normTitle &&
                        (normArtist.isEmpty() || m.artists.firstOrNull()?.let(::normalizeText)?.let { ma ->
                            ma == normArtist || ma.contains(normArtist) || normArtist.contains(ma)
                        } == true)
                }
                if (byMeta != null) return byMeta.id
            }

            return rawId
        }
    }

    private fun titleFor(trackId: String): String {
        val manifestMatch = manifestTracksProvider().firstOrNull {
            it.id == trackId || it.isrc?.equals(trackId, ignoreCase = true) == true ||
                it.id.equals("trk_$trackId", ignoreCase = true)
        }
        if (!manifestMatch?.title.isNullOrBlank()) return manifestMatch!!.title
        val localMatch = localTracksProvider().firstOrNull { it.id == trackId }
        return localMatch?.name?.takeIf { it.isNotBlank() } ?: trackId
    }

    /** Handles an incoming playback transfer from another device. */
    suspend fun handleTransfer(
        transfer: PonifyConnectTransferPayload,
        player: PlayerController,
    ): PonifyTransferResolution {
        val queueIds = transfer.queueTrackIds.ifEmpty { listOf(transfer.trackId) }
        val resolvedEntries = queueIds.map { id -> id to resolveLocalPlayable(id) }
        val targetIndex = resolvedEntries.indexOfFirst { it.first == transfer.trackId }
            .takeIf { it >= 0 } ?: transfer.queueIndex.coerceIn(0, (resolvedEntries.size - 1).coerceAtLeast(0))
        val targetTrack = resolvedEntries.getOrNull(targetIndex)?.second

        if (targetTrack != null) {
            val playableQueue = resolvedEntries.mapNotNull { it.second }
            val startIndex = playableQueue.indexOfFirst { it.id == targetTrack.id }.coerceAtLeast(0)
            player.loadPlaylist(
                tracks = playableQueue,
                initialIndex = startIndex,
                keepShuffle = transfer.shuffle,
                startPositionMs = transfer.positionMs.coerceAtLeast(0L),
            )
            if (!transfer.isPlaying) {
                player.pause(immediate = true)
            }
            onStateMutated()
            return PonifyTransferResolution.PlayTrack(
                trackId = transfer.trackId,
                positionMs = transfer.positionMs,
                isPlaying = transfer.isPlaying,
                queue = playableQueue,
                startIndex = startIndex,
            )
        }

        // Missing track on this device: find next locally available track in queue (after target, then wrap).
        val after = resolvedEntries.drop(targetIndex + 1).firstOrNull { it.second != null }
        val fallback = after ?: resolvedEntries.firstOrNull { it.second != null }
        val playableQueue = resolvedEntries.mapNotNull { it.second }

        val skippedToTrackId: String?
        val skippedToTitle: String?
        if (fallback != null && fallback.second != null) {
            val nextFull = fallback.second!!
            val nextStartIdx = playableQueue.indexOfFirst { it.id == nextFull.id }.coerceAtLeast(0)
            skippedToTrackId = fallback.first
            skippedToTitle = nextFull.name
            player.loadPlaylist(
                tracks = playableQueue,
                initialIndex = nextStartIdx,
                keepShuffle = transfer.shuffle,
                startPositionMs = 0L,
            )
            if (!transfer.isPlaying) {
                player.pause(immediate = true)
            }
        } else {
            skippedToTrackId = null
            skippedToTitle = null
            player.pause(immediate = true)
        }

        val missingTitle = titleFor(transfer.trackId)
        onReportTrackMissing(transfer.trackId, missingTitle, skippedToTrackId)
        val prompt = PonifyMissingTrackPrompt(
            trackId = transfer.trackId,
            title = missingTitle,
            deviceName = localDeviceName().ifBlank { localDeviceId() },
            deviceId = localDeviceId(),
            skippedToTrackId = skippedToTrackId,
            skippedToTitle = skippedToTitle,
            fromRemote = false,
        )
        onMissingPrompt(prompt)
        onStateMutated()
        return PonifyTransferResolution.MissingAndSkipped(
            missingTrackId = transfer.trackId,
            missingTitle = missingTitle,
            skippedToTrackId = skippedToTrackId,
            skippedToTitle = skippedToTitle,
            prompt = prompt,
        )
    }

    /**
     * Handles a remote control command (`play`, `pause`, `toggle`, `next`, `prev`, `seek`, `volume`,
     * `shuffle`, `set_shuffle`, `repeat`, `set_repeat`, `add_to_queue`, `skip_to_index`,
     * `download_track`, `play_track`).
     */
    suspend fun handleCommand(
        command: PonifyConnectCommandPayload,
        player: PlayerController,
    ) {
        val payloadObj = command.payloadJson?.let { raw ->
            runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        }
        when (command.type.trim().lowercase()) {
            "play" -> {
                player.play()
                onStateMutated()
            }
            "pause" -> {
                val reason = payloadObj.stringOrNull("reason")?.trim()?.lowercase()
                val preempted = reason == "preempted" || reason == "transferred"
                val immediate = preempted || payloadObj.boolOrNull("immediate") == true
                player.pause(immediate = immediate)
                if (!preempted) onStateMutated()
            }
            "toggle", "toggle_play_pause" -> {
                player.togglePlayPause()
                onStateMutated()
            }
            "next" -> {
                player.skipToNext()
                onStateMutated()
            }
            "prev", "previous" -> {
                player.skipToPrevious()
                onStateMutated()
            }
            "seek" -> {
                val posMs = payloadObj.longOrNull("position_ms") ?: payloadObj.longOrNull("pos_ms")
                if (posMs != null) {
                    player.seekTo(posMs.coerceAtLeast(0L))
                    onStateMutated()
                }
            }
            "volume" -> {
                val level = payloadObj.doubleOrNull("level") ?: payloadObj.doubleOrNull("volume")
                if (level != null && level.isFinite()) {
                    player.setVolume(level.toFloat().coerceIn(0f, 1f))
                    onStateMutated()
                }
            }
            "shuffle" -> {
                player.toggleShuffle()
                onStateMutated()
            }
            "set_shuffle" -> {
                val enabled = payloadObj.boolOrNull("enabled")
                if (enabled != null) {
                    player.setShuffle(enabled)
                    onStateMutated()
                }
            }
            "repeat" -> {
                player.cycleRepeatMode()
                onStateMutated()
            }
            "set_repeat" -> {
                val mode = when (payloadObj.stringOrNull("mode")?.trim()?.lowercase()) {
                    "off" -> RepeatMode.OFF
                    "all" -> RepeatMode.ALL
                    "one" -> RepeatMode.ONE
                    else -> null
                }
                if (mode != null) {
                    player.setRepeatMode(mode)
                    onStateMutated()
                }
            }
            "add_to_queue" -> {
                val trackId = payloadObj.stringOrNull("track_id")?.trim().orEmpty()
                if (trackId.isNotEmpty()) {
                    val track = resolveLocalPlayable(trackId)
                    if (track != null) {
                        player.enqueue(track)
                        onStateMutated()
                    } else {
                        onReportTrackMissing(trackId, titleFor(trackId), null)
                    }
                }
            }
            "skip_to_index" -> {
                val index = payloadObj.intOrNull("index")
                val queue = player.state.value.queue
                if (index != null && index in queue.indices) {
                    val target = queue[index]
                    player.playSpecificTrackInQueue(trackId = target.id.orEmpty(), queueIndex = index)
                    onStateMutated()
                }
            }
            "download_track" -> {
                val trackId = payloadObj.stringOrNull("track_id")?.trim().orEmpty()
                if (trackId.isNotEmpty()) {
                    onDownloadTrack(trackId)
                    onStateMutated()
                }
            }
            "play_track" -> {
                val trackId = payloadObj.stringOrNull("track_id")?.trim().orEmpty()
                val posMs = payloadObj.longOrNull("position_ms") ?: 0L
                val payloadQueueIds = payloadObj.stringListOrNull("queue_track_ids")
                val payloadQueueIndex = payloadObj.intOrNull("queue_index")
                val queueIds = if (!payloadQueueIds.isNullOrEmpty()) {
                    payloadQueueIds
                } else {
                    val currentQueueIds = player.state.value.queue.mapNotNull { it.id }
                    if (trackId in currentQueueIds) currentQueueIds else listOf(trackId) + currentQueueIds
                }
                val resolvedIdx = payloadQueueIndex?.coerceIn(0, (queueIds.size - 1).coerceAtLeast(0))
                    ?: queueIds.indexOfFirst { it == trackId }.coerceAtLeast(0)
                if (trackId.isNotEmpty()) {
                    handleTransfer(
                        PonifyConnectTransferPayload(
                            trackId = trackId,
                            positionMs = posMs,
                            isPlaying = true,
                            queueTrackIds = queueIds,
                            queueIndex = resolvedIdx,
                        ),
                        player = player,
                    )
                }
            }
            else -> Unit
        }
    }

    private fun JsonObject?.stringOrNull(key: String): String? =
        runCatching { this?.get(key)?.jsonPrimitive?.contentOrNull }.getOrNull()

    private fun JsonObject?.longOrNull(key: String): Long? =
        runCatching { this?.get(key)?.jsonPrimitive?.longOrNull }.getOrNull()

    private fun JsonObject?.intOrNull(key: String): Int? =
        runCatching { this?.get(key)?.jsonPrimitive?.intOrNull }.getOrNull()

    private fun JsonObject?.boolOrNull(key: String): Boolean? =
        runCatching { this?.get(key)?.jsonPrimitive?.booleanOrNull }.getOrNull()

    private fun JsonObject?.doubleOrNull(key: String): Double? =
        runCatching { this?.get(key)?.jsonPrimitive?.doubleOrNull }.getOrNull()

    private fun JsonObject?.stringListOrNull(key: String): List<String>? =
        runCatching {
            (this?.get(key) as? JsonArray)?.mapNotNull { el ->
                el.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty)
            }
        }.getOrNull()

    /** Raises a prompt when another device reports a missing track over SSE. */
    fun handleRemoteTrackMissing(
        trackId: String?,
        title: String?,
        fromDeviceId: String?,
        fromDeviceName: String?,
        skippedToTrackId: String?,
    ) {
        val id = trackId?.takeIf { it.isNotBlank() } ?: return
        val resolvedTitle = title?.takeIf { it.isNotBlank() } ?: titleFor(id)
        val deviceLabel = fromDeviceName?.takeIf { it.isNotBlank() }
            ?: fromDeviceId?.takeIf { it.isNotBlank() }
            ?: "Ponify"
        onMissingPrompt(
            PonifyMissingTrackPrompt(
                trackId = id,
                title = resolvedTitle,
                deviceName = deviceLabel,
                deviceId = fromDeviceId,
                skippedToTrackId = skippedToTrackId,
                skippedToTitle = skippedToTrackId?.let(::titleFor),
                fromRemote = true,
            ),
        )
    }
}
