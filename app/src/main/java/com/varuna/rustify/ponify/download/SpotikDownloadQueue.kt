package com.varuna.rustify.ponify.download

import com.varuna.rustify.spotik.core.SpotikJson
import com.varuna.rustify.spotik.core.Track
import com.varuna.rustify.spotik.core.WantedRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Live snapshot of the FIFO download queue. */
data class SpotikDownloadQueueSnapshot(
    val pendingIds: List<String> = emptyList(),
    val activeTrackId: String? = null,
    val progress: Map<String, SpotikDownloadProgress> = emptyMap(),
    val cancelledIds: Set<String> = emptySet(),
)

/**
 * FIFO in-memory coordinator for active/queued downloads with addressable cancellation and
 * `StateFlow` progress/queue observation, plus pure ordering helpers for `WantedRow` queues.
 */
class SpotikDownloadQueueController {
    private val lock = Any()
    private val fifoOrder = ArrayDeque<String>()
    private val cancelled = LinkedHashSet<String>()
    private val _snapshot = MutableStateFlow(SpotikDownloadQueueSnapshot())
    val snapshot: StateFlow<SpotikDownloadQueueSnapshot> = _snapshot.asStateFlow()

    fun enqueue(trackId: String) = synchronized(lock) {
        cancelled.remove(trackId)
        if (trackId !in fifoOrder && _snapshot.value.activeTrackId != trackId) {
            fifoOrder.addLast(trackId)
        }
        publishLocked()
    }

    fun enqueueAll(trackIds: List<String>) = synchronized(lock) {
        for (trackId in trackIds) {
            cancelled.remove(trackId)
            if (trackId !in fifoOrder && _snapshot.value.activeTrackId != trackId) {
                fifoOrder.addLast(trackId)
            }
        }
        publishLocked()
    }

    /** Pops the next non-cancelled track ID in FIFO order, or null when empty. */
    fun pollNext(): String? = synchronized(lock) {
        while (fifoOrder.isNotEmpty()) {
            val next = fifoOrder.removeFirst()
            if (next in cancelled) {
                cancelled.remove(next)
                continue
            }
            _snapshot.update { it.copy(activeTrackId = next, pendingIds = fifoOrder.toList()) }
            return next
        }
        _snapshot.update { it.copy(activeTrackId = null, pendingIds = emptyList()) }
        return null
    }

    fun updateProgress(trackId: String, progress: SpotikDownloadProgress) {
        _snapshot.update { current -> current.copy(progress = current.progress + (trackId to progress)) }
    }

    fun finish(trackId: String) = synchronized(lock) {
        fifoOrder.remove(trackId)
        cancelled.remove(trackId)
        _snapshot.update { current ->
            current.copy(
                pendingIds = fifoOrder.toList(),
                activeTrackId = if (current.activeTrackId == trackId) null else current.activeTrackId,
                progress = current.progress - trackId,
                cancelledIds = cancelled.toSet(),
            )
        }
    }

    fun cancel(trackId: String): Boolean = synchronized(lock) {
        val removedFromQueue = fifoOrder.remove(trackId)
        val isActive = _snapshot.value.activeTrackId == trackId
        if (isActive) {
            cancelled.add(trackId)
        }
        publishLocked()
        removedFromQueue || isActive
    }

    fun isCancelled(trackId: String): Boolean = synchronized(lock) {
        trackId in cancelled
    }

    fun cancelAll() = synchronized(lock) {
        fifoOrder.clear()
        _snapshot.value.activeTrackId?.let { cancelled.add(it) }
        publishLocked()
    }

    private fun publishLocked() {
        _snapshot.update { current ->
            current.copy(
                pendingIds = fifoOrder.toList(),
                cancelledIds = cancelled.toSet(),
            )
        }
    }
}

/** Pure queue ordering/filtering for the single foreground download queue worker. */
object SpotikDownloadQueue {
    fun isTorrentRecipe(recipeJson: String?): Boolean {
        if (recipeJson.isNullOrBlank()) return false
        val parsed = runCatching {
            SpotikJson.decodeFromString(RecipeDto.serializer(), recipeJson)
        }.getOrNull()
        if (parsed != null) return parsed.normalize().type == "torrent"
        return recipeJson.contains("\"type\":\"torrent\"") || recipeJson.contains("\"type\": \"torrent\"")
    }

    fun hasNonTorrentAlternative(row: WantedRow, track: Track?): Boolean {
        if (!isTorrentRecipe(row.recipeJson)) return true
        if (track == null) return false
        val all = listOfNotNull(track.source) + track.altSources
        return all.any { rec ->
            runCatching { RecipeDto.fromJsonObject(rec)?.normalize()?.type != "torrent" }.getOrDefault(false)
        }
    }

    fun shouldDeferForMetered(
        row: WantedRow,
        metered: Boolean,
        track: Track? = null,
    ): Boolean = metered && isTorrentRecipe(row.recipeJson) && !hasNonTorrentAlternative(row, track)

    /**
     * Pending rows ready to run now in FIFO order (preserving incoming order), skipping future
     * retries and deferring torrent-only recipes on metered networks.
     */
    fun orderPending(
        wanted: List<WantedRow>,
        nowMs: Long,
        metered: Boolean,
        tracksById: Map<String, Track> = emptyMap(),
    ): List<WantedRow> = wanted.asSequence()
        .mapIndexed { index, row -> index to row }
        .filter { (_, row) -> row.state == SpotikWantedStates.PENDING }
        .filter { (_, row) ->
            val nextAt = SpotikTimeCodec.parseNextAtMs(row.nextAt)
            nextAt == null || nextAt <= nowMs
        }
        .filterNot { (_, row) -> shouldDeferForMetered(row, metered, tracksById[row.trackId]) }
        .sortedWith(
            compareBy<Pair<Int, WantedRow>> { (_, row) -> SpotikTimeCodec.parseNextAtMs(row.nextAt) ?: 0L }
                .thenBy { (index, _) -> index }
        )
        .map { (_, row) -> row }
        .toList()

    fun hasRunnablePending(
        wanted: List<WantedRow>,
        nowMs: Long,
        metered: Boolean,
        tracksById: Map<String, Track> = emptyMap(),
    ): Boolean = wanted.any { row ->
        val nextAt = SpotikTimeCodec.parseNextAtMs(row.nextAt)
        row.state == SpotikWantedStates.PENDING &&
            (nextAt == null || nextAt <= nowMs) &&
            !shouldDeferForMetered(row, metered, tracksById[row.trackId])
    }

    fun hasAnyPending(
        wanted: List<WantedRow>,
        metered: Boolean,
        tracksById: Map<String, Track> = emptyMap(),
    ): Boolean = wanted.any {
        it.state == SpotikWantedStates.PENDING && !shouldDeferForMetered(it, metered, tracksById[it.trackId])
    }

    /** Torrents without non-torrent alternatives left untouched on a metered network need a follow-up UNMETERED queue work. */
    fun needsUnmeteredFollowUp(
        wanted: List<WantedRow>,
        metered: Boolean,
        tracksById: Map<String, Track> = emptyMap(),
    ): Boolean =
        metered && wanted.any {
            it.state == SpotikWantedStates.PENDING && shouldDeferForMetered(it, metered, tracksById[it.trackId])
        }

    data class RunStats(
        val processed: Int,
        val retry: Boolean,
        val failure: String?,
        val stoppedNoSpace: Boolean = false,
    )

    /** Processes all candidates sequentially; a Retry/Failed of one track never blocks the rest. */
    suspend fun runPending(
        candidates: List<WantedRow>,
        onStart: (String) -> Unit = {},
        process: suspend (String) -> SpotikDownloadRunResult,
    ): RunStats {
        var processed = 0
        var retry = false
        var failure: String? = null
        var stoppedNoSpace = false
        for (row in candidates) {
            onStart(row.trackId)
            val result = process(row.trackId)
            processed++
            when (result.action) {
                SpotikDownloadRunAction.RETRY -> retry = true
                SpotikDownloadRunAction.FAILED -> failure = result.errorCode ?: "download_failed"
                SpotikDownloadRunAction.NEEDS_MANUAL,
                SpotikDownloadRunAction.SUCCESS,
                SpotikDownloadRunAction.SKIPPED,
                SpotikDownloadRunAction.CANCELLED -> Unit
            }
            if (result.errorCode == SpotikDownloadEngine.REASON_NO_SPACE) {
                stoppedNoSpace = true
                break
            }
        }
        return RunStats(processed, retry, failure, stoppedNoSpace)
    }
}
