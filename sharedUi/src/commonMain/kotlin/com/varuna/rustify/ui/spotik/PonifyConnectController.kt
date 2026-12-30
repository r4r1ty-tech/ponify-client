package com.varuna.rustify.ui.spotik

import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.player.PlayerController
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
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
) {
    /** Finds a locally playable [FullTrack] for [trackId] if it is present on this device. */
    fun resolveLocalPlayable(trackId: String): FullTrack? {
        if (trackId.isBlank()) return null
        val manifest = manifestTracksProvider()
        val locals = localTracksProvider()
        val manifestMatch = manifest.firstOrNull {
            it.id == trackId || it.isrc?.equals(trackId, ignoreCase = true) == true ||
                it.id.equals("trk_$trackId", ignoreCase = true)
        }
        if (manifestMatch != null) {
            if (!manifestMatch.onDevice) return null
            return localFor(manifestMatch, locals)
        }
        return locals.firstOrNull {
            it.id == trackId || it.id?.equals("trk_$trackId", ignoreCase = true) == true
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
        return PonifyTransferResolution.MissingAndSkipped(
            missingTrackId = transfer.trackId,
            missingTitle = missingTitle,
            skippedToTrackId = skippedToTrackId,
            skippedToTitle = skippedToTitle,
            prompt = prompt,
        )
    }

    /** Handles a remote control command (`play`, `pause`, `toggle`, `next`, `prev`, `seek`, `shuffle`, `repeat`, `play_track`). */
    suspend fun handleCommand(
        command: PonifyConnectCommandPayload,
        player: PlayerController,
    ) {
        val payloadObj = command.payloadJson?.let { raw ->
            runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        }
        when (command.type.trim().lowercase()) {
            "play" -> player.play()
            "pause" -> player.pause(immediate = false)
            "toggle", "toggle_play_pause" -> player.togglePlayPause()
            "next" -> player.skipToNext()
            "prev", "previous" -> player.skipToPrevious()
            "seek" -> {
                val posMs = payloadObj?.get("position_ms")?.jsonPrimitive?.longOrNull
                    ?: payloadObj?.get("pos_ms")?.jsonPrimitive?.longOrNull
                if (posMs != null) player.seekTo(posMs.coerceAtLeast(0L))
            }
            "shuffle" -> player.toggleShuffle()
            "repeat" -> player.cycleRepeatMode()
            "play_track" -> {
                val trackId = payloadObj?.get("track_id")?.jsonPrimitive?.content?.trim().orEmpty()
                val posMs = payloadObj?.get("position_ms")?.jsonPrimitive?.longOrNull ?: 0L
                val queueIds = player.state.value.queue.mapNotNull { it.id }
                if (trackId.isNotEmpty()) {
                    handleTransfer(
                        PonifyConnectTransferPayload(
                            trackId = trackId,
                            positionMs = posMs,
                            isPlaying = true,
                            queueTrackIds = if (trackId in queueIds) queueIds else listOf(trackId) + queueIds,
                        ),
                        player = player,
                    )
                }
            }
            else -> Unit
        }
    }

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
