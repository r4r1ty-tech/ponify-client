package com.varuna.rustify.spotik.core

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.TimeSource

/** Persistent/snapshot state contract shared by [InMemorySpotikStore] and SQLite stores. */
interface SyncStateStore {
    var cursor: Long
    var initialized: Boolean
    val tracks: Map<String, Track>
    fun fieldClocks(): List<FieldClock>

    /** First sync / rebuild: replace tracks+clocks+cursor atomically and mark initialized. */
    fun saveSnapshot(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long) {
        replaceState(tracks, clocks, cursor, true)
    }

    /** Incremental pull: replace materialized state+clocks+cursor atomically. */
    fun saveOps(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long) {
        replaceState(tracks, clocks, cursor, true)
    }

    fun replaceState(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long, initialized: Boolean)
}

/** In-memory store for tests and legacy in-memory engine callers. */
class InMemorySpotikStore : SyncStateStore {
    override var cursor: Long = 0L
    override var initialized: Boolean = false
    override val tracks: LinkedHashMap<String, Track> = LinkedHashMap()
    private var snapshot: Snapshot = Snapshot(seq = 0, tracks = emptyList())
    private var clocks: List<FieldClock> = emptyList()

    fun applySnapshot(incoming: Snapshot) {
        snapshot = incoming
        clocks = emptyList()
        tracks.clear()
        for (track in incoming.tracks) tracks[track.id] = track
        cursor = maxOf(cursor, incoming.seq)
        initialized = true
    }

    fun applyOps(ops: List<StoredOp>) {
        if (ops.isEmpty()) return
        val state = ReducerState.fromSnapshot(snapshot, clocks)
        state.applyAll(ops)
        val updated = state.snapshot()
        snapshot = updated.copy(seq = maxOf(snapshot.seq, ops.maxOf { it.seq }))
        clocks = state.fieldClocks()
        tracks.clear()
        for (track in updated.tracks) tracks[track.id] = track
        cursor = maxOf(cursor, snapshot.seq)
    }

    override fun fieldClocks(): List<FieldClock> = clocks

    override fun replaceState(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long, initialized: Boolean) {
        val ordered = tracks.sortedWith { a, b -> CanonicalJson.compareUtf8(a.id, b.id) }
        snapshot = Snapshot(seq = cursor, tracks = ordered)
        this.clocks = clocks.sortedWith(clockOrder)
        this.tracks.clear()
        for (track in ordered) this.tracks[track.id] = track
        this.cursor = cursor
        if (initialized) this.initialized = true
    }

    private companion object {
        val clockOrder = Comparator<FieldClock> { a, b ->
            val byTrack = CanonicalJson.compareUtf8(a.trackId, b.trackId)
            if (byTrack != 0) byTrack else CanonicalJson.compareUtf8(a.field, b.field)
        }
    }
}

/** Result of one sync pass (`docs/protocol.md` §6, sync cycle in `06-LINUX-APP.md`). */
data class SyncReport(
    val protocol: Int,
    val serverTime: TimeResponse,
    val firstSync: Boolean,
    val snapshotTracks: Int,
    val tombstones: Int,
    val accepted: Int,
    val duplicates: Int,
    val pulledOps: Int,
    val cursor: Long,
    val warnings: List<String> = emptyList(),
    val clockSource: String = "replayed",
)

data class FirstSyncResult(
    val snapshotTracks: Int,
    val tombstones: Int,
    val clockSource: String,
    val clocksExact: Boolean,
    val replayOps: Int,
    val warnings: List<String>,
)

data class PullResult(val pulledOps: Int, val cursor: Long, val pages: Int)

private class ReplayLimitException(message: String) : Exception(message)

/**
 * Production sync engine: `/healthz` protocol v1/v2, server-time HLC, mandatory first
 * `snapshot?include_deleted=1` followed by exact per-field clock replay (`/v1/ops?since=0` up to
 * snapshot seq) with seeded fallback, incremental pull and legacy one-shot sync.
 */
class SpotikSyncEngine(
    private val api: SpotikApi,
    private val store: SyncStateStore,
    private val deviceId: String,
    private val clockMs: () -> Long = ::spotikNowMs,
    val hlc: HlcClock = HlcClock(clockMs),
    private val maxReplayPages: Int = 200,
    private val maxReplayOps: Int = 50_000,
    private val onWarn: (String) -> Unit = {},
) {
    private var lastProtocol: Int = 1

    fun nextHlc(): String = hlc.next()

    fun observeRemote(ts: String?) = hlc.observe(ts)

    fun restoreClock(lastTs: String?, offsetMs: Long) = hlc.restore(lastTs, offsetMs)

    fun clockState(): Pair<String?, Long> = hlc.lastTs to hlc.offsetMs

    fun adoptServerTime(serverTime: TimeResponse, rttMs: Long = 0L) {
        hlc.adoptServerTime(serverTime.unixMs, rttMs, clockMs())
        hlc.observe(serverTime.time)
    }

    /** `/healthz` + `/v1/time` with RTT-based offset (`offset = server + rtt/2 - local`). */
    suspend fun handshake(): Pair<HealthResponse, TimeResponse> {
        val health = api.healthz()
        lastProtocol = health.protocolVersion
        val mark = TimeSource.Monotonic.markNow()
        val time = api.time()
        val rtt = mark.elapsedNow().inWholeMilliseconds.coerceAtLeast(0L)
        adoptServerTime(time, rtt)
        return health to time
    }

    /**
     * Strict first sync. Requests `GET /v1/snapshot?include_deleted=1`, re-materializes the exact
     * per-field clocks from `GET /v1/ops?since=0` up to the snapshot seq and verifies the result
     * against the snapshot. On replay failure/limit/mismatch falls back to seeded clocks based on
     * `updated_at` with a warning. Tracks+clocks+cursor are committed in one transaction.
     */
    suspend fun ensureFirstSync(protocol: Int = lastProtocol): FirstSyncResult? {
        if (store.initialized) return null
        val snapshot = api.snapshot(includeDeleted = true)
        for (track in snapshot.tracks) {
            hlc.observe(track.updatedAt)
            hlc.observe(track.deletedAt)
        }
        val warnings = ArrayList<String>()
        var exactClocks: List<FieldClock>? = null
        var replayOps = 0
        try {
            val replay = ReducerState()
            var since = 0L
            var pages = 0
            var done = snapshot.seq <= 0L
            while (!done) {
                if (pages >= maxReplayPages) {
                    throw ReplayLimitException("replay exceeded $maxReplayPages pages")
                }
                val page = api.ops(since = since, limit = 500)
                pages += 1
                var pageMaxSeq = since
                var beyondSnapshot = false
                for (op in page.ops) {
                    if (op.seq > snapshot.seq) {
                        beyondSnapshot = true
                        continue
                    }
                    if (replayOps >= maxReplayOps) {
                        throw ReplayLimitException("replay exceeded $maxReplayOps ops")
                    }
                    replay.apply(op)
                    replayOps += 1
                    pageMaxSeq = maxOf(pageMaxSeq, op.seq)
                    hlc.observe(op.ts)
                }
                if (page.nextSeq >= snapshot.seq || beyondSnapshot || page.nextSeq >= snapshot.seq) {
                    done = true
                } else if (!page.hasMore || page.ops.isEmpty()) {
                    done = true
                } else {
                    if (page.nextSeq <= since) {
                        throw IllegalStateException("replay page made no progress at seq=$since")
                    }
                    since = page.nextSeq
                }
            }
            val reduced = replay.snapshot()
            val normalized = Snapshot(seq = snapshot.seq, tracks = reduced.tracks)
            if (!snapshotsEqual(normalized, snapshot)) {
                throw IllegalStateException("replayed reducer state does not match snapshot")
            }
            exactClocks = replay.fieldClocks()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SpotikApiException) {
            if (e.status == 401 || e.status == 403) throw e
            val msg = "clock_replay_fallback: ${e.message ?: e.code ?: "api error"}"
            warnings += msg
            onWarn(msg)
            exactClocks = null
        } catch (e: Exception) {
            val msg = "clock_replay_fallback: ${e.message ?: e::class.simpleName ?: "error"}"
            warnings += msg
            onWarn(msg)
            exactClocks = null
        }
        val clocks = exactClocks ?: seedClocksFromSnapshot(snapshot)
        val source = if (exactClocks != null) "replayed" else "seeded"
        store.saveSnapshot(snapshot.tracks, clocks, snapshot.seq)
        return FirstSyncResult(
            snapshotTracks = snapshot.tracks.size,
            tombstones = snapshot.tracks.count { it.deleted },
            clockSource = source,
            clocksExact = exactClocks != null,
            replayOps = replayOps,
            warnings = warnings,
        )
    }

    /** Pull `GET /v1/ops?since=cursor&limit=500` until `has_more=false`, saving each page atomically. */
    suspend fun pull(): PullResult {
        if (!store.initialized) throw IllegalStateException("pull requires completed first sync")
        val orderedCurrent = store.tracks.values.sortedWith { a, b -> CanonicalJson.compareUtf8(a.id, b.id) }
        val state = ReducerState.fromSnapshot(Snapshot(store.cursor, orderedCurrent), store.fieldClocks())
        var pulled = 0
        var pages = 0
        while (true) {
            val since = store.cursor
            val page = api.ops(since = since, limit = 500)
            pages += 1
            for (op in page.ops) {
                hlc.observe(op.ts)
                state.apply(op)
                pulled += 1
            }
            val next = maxOf(since, page.nextSeq, page.ops.maxOfOrNull { it.seq } ?: 0L)
            val snap = state.snapshot()
            store.saveOps(snap.tracks, state.fieldClocks(), next)
            if (!page.hasMore || page.ops.isEmpty()) break
            if (next <= since) break
        }
        return PullResult(pulled, store.cursor, pages)
    }

    /**
     * Legacy one-shot sync used by live-contract tests: handshake, first snapshot (+replay),
     * push explicit outbox list, pull. Production CLI uses [handshake]/[ensureFirstSync]/[pull]
     * plus persistent outbox and scanner orchestration.
     */
    suspend fun syncNow(outbox: List<WireOp> = emptyList()): SyncReport {
        val (health, serverTime) = handshake()
        val first = ensureFirstSync(health.protocolVersion)
        var accepted = 0
        var duplicates = 0
        val warnings = ArrayList<String>()
        if (outbox.isNotEmpty()) {
            val pusher = OutboxPusher(api)
            val summary = pusher.push(
                ops = outbox.map { PushOp(it.opId, it.trackId, it.ts, it.set, it.deviceId) },
                protocol = health.protocolVersion,
                onAcked = { },
                onQuarantined = { op, reason -> warnings += "quarantined ${op.opId}: $reason" },
            )
            accepted += summary.accepted
            duplicates += summary.duplicates
            warnings += summary.quarantined.map { "quarantined ${it.first.opId}: ${it.second}" }
        }
        val pulled = pull()
        return SyncReport(
            protocol = health.protocolVersion,
            serverTime = serverTime,
            firstSync = first != null,
            snapshotTracks = first?.snapshotTracks ?: 0,
            tombstones = first?.tombstones ?: 0,
            accepted = accepted,
            duplicates = duplicates,
            pulledOps = pulled.pulledOps,
            cursor = store.cursor,
            warnings = warnings + (first?.warnings ?: emptyList()),
            clockSource = first?.clockSource ?: "existing",
        )
    }

    /** Read-modify-write for `contexts` (v1 LWW of the whole array on the server). */
    fun contextOp(track: Track, contexts: List<String>): WireOp {
        val ts = nextHlc()
        val fields = buildJsonObject {
            put("contexts", JsonArray(contexts.sortedWith(CanonicalJson::compareUtf8).distinct().map { JsonPrimitive(it) }))
        }
        return WireOp(
            opId = "op-$deviceId-$ts",
            deviceId = deviceId,
            trackId = track.id,
            ts = ts,
            set = Sets.update(fields),
        )
    }

    fun toggleContextOp(track: Track, context: String, add: Boolean): WireOp {
        val next = if (add) track.contexts + context else track.contexts.filter { it != context }
        return contextOp(track, next)
    }

    companion object {
        fun snapshotsEqual(a: Snapshot, b: Snapshot): Boolean {
            if (a.seq != b.seq) return false
            return canonicalSnapshot(a) == canonicalSnapshot(b)
        }

        private fun canonicalSnapshot(snapshot: Snapshot): String =
            CanonicalJson.compact(SpotikJson.encodeToJsonElement(Snapshot.serializer(), snapshot))

        /** Fallback clocks: every field seeded with `(updated_at, updated_by, "")`. */
        fun seedClocksFromSnapshot(snapshot: Snapshot): List<FieldClock> {
            val out = ArrayList<FieldClock>()
            for (track in snapshot.tracks) {
                val ts = track.updatedAt.ifEmpty { "0000-01-01T00:00:00.000Z" }
                val dev = track.updatedBy
                for (field in MODEL_FIELDS) out += FieldClock(track.id, field, ts, dev, "")
                for (alias in track.aliases) {
                    for (name in ALIAS_FIELDS) {
                        out += FieldClock(track.id, "aliases:${alias.spotifyUri}:$name", ts, dev, "")
                    }
                }
            }
            return out.sortedWith { a, b ->
                val byTrack = CanonicalJson.compareUtf8(a.trackId, b.trackId)
                if (byTrack != 0) byTrack else CanonicalJson.compareUtf8(a.field, b.field)
            }
        }

        val MODEL_FIELDS = listOf(
            "isrc", "title", "artists", "album", "album_artist", "release_date", "duration_ms",
            "track_no", "disc_no", "label", "path", "format", "size_bytes", "sha256", "source",
            "ids", "contexts", "top_rank", "added_at", "album_completion", "artwork_url", "lyrics",
            "synced_lyrics", "deleted", "deleted_at",
        )
        val ALIAS_FIELDS = listOf(
            "spotify_track_id", "title", "artists", "album", "duration_ms", "top_rank",
        )
    }
}

data class PushOp(
    val opId: String,
    val trackId: String,
    val ts: String,
    val set: JsonObject,
    val deviceId: String? = null,
)

data class PushSummary(
    val accepted: Int,
    val duplicates: Int,
    val quarantined: List<Pair<PushOp, String>>,
    val batches: Int,
)

/**
 * Outbox batch pusher: packs batches ≤500 ops / ≤1 MiB, splits on 413/`too_many_ops`/batch-level
 * 400, quarantines individual invalid ops without blocking the rest, never retries 401/403.
 */
class OutboxPusher(
    private val api: SpotikApi,
    private val maxBatchOps: Int = SpotikApi.MAX_BATCH_OPS,
    private val maxBatchBytes: Int = SpotikApi.MAX_BODY_BYTES,
) {
    suspend fun push(
        ops: List<PushOp>,
        protocol: Int,
        onAcked: suspend (List<String>) -> Unit,
        onQuarantined: suspend (PushOp, String) -> Unit,
        onAttempt: suspend (List<String>) -> Unit = {},
    ): PushSummary {
        var accepted = 0
        var duplicates = 0
        var batches = 0
        val quarantined = ArrayList<Pair<PushOp, String>>()
        val wireOps = ops.map { op ->
            PushOp(op.opId, op.trackId, op.ts, SpotikValidation.stripV2Fields(op.set, protocol), op.deviceId)
        }
        var index = 0
        while (index < wireOps.size) {
            val slice = ArrayList<PushOp>()
            var bytes = 2 // "{}"? exact envelope computed below
            val limit = minOf(maxBatchOps, wireOps.size - index)
            for (j in 0 until limit) {
                val candidate = slice + wireOps[index + j]
                val size = SpotikApi.postOpsPayloadSize(candidate.map { it.toWire() })
                if (candidate.size > 1 && size > maxBatchBytes) break
                if (size > maxBatchBytes) break
                slice += wireOps[index + j]
                bytes = size
            }
            if (slice.isEmpty()) {
                val single = wireOps[index]
                val reason = "payload_too_large: single op exceeds $maxBatchBytes bytes"
                quarantined += single to reason
                onQuarantined(single, reason)
                index += 1
                continue
            }
            val outcome = sendBatch(slice, onAttempt, onAcked, onQuarantined)
            accepted += outcome.accepted
            duplicates += outcome.duplicates
            batches += outcome.batches
            quarantined += outcome.quarantined
            index += slice.size
        }
        return PushSummary(accepted, duplicates, quarantined, batches)
    }

    private data class BatchOutcome(
        val accepted: Int,
        val duplicates: Int,
        val batches: Int,
        val quarantined: List<Pair<PushOp, String>>,
    )

    private suspend fun sendBatch(
        batch: List<PushOp>,
        onAttempt: suspend (List<String>) -> Unit,
        onAcked: suspend (List<String>) -> Unit,
        onQuarantined: suspend (PushOp, String) -> Unit,
    ): BatchOutcome {
        try {
            onAttempt(batch.map { it.opId })
            val response = api.postOps(batch.map { it.toWire() })
            val batchIds = batch.map { it.opId }.toSet()
            val acked = (response.accepted + response.duplicates).filter { it in batchIds }.distinct()
            if (acked.isEmpty() && batch.isNotEmpty()) {
                throw SpotikApiException(200, "no_progress", "POST /v1/ops acked none of the sent operations")
            }
            onAcked(acked)
            return BatchOutcome(
                accepted = response.accepted.count { it in batchIds },
                duplicates = response.duplicates.count { it in batchIds },
                batches = 1,
                quarantined = emptyList(),
            )
        } catch (e: SpotikApiException) {
            val split = when {
                e.status == 413 -> true
                e.status == 400 && e.code == "too_many_ops" -> true
                e.status == 400 && (e.code == "invalid_op" || e.code == "invalid_json" || e.code == "bad_request") -> true
                e.status == 400 && batch.size > 1 && e.code != "invalid_query" -> true
                else -> false
            }
            if (split) {
                if (batch.size == 1) {
                    val reason = "HTTP ${e.status} ${e.code ?: "error"}: ${e.message ?: ""}".trim()
                    onQuarantined(batch[0], reason.take(400))
                    return BatchOutcome(0, 0, 0, listOf(batch[0] to reason.take(400)))
                }
                val mid = batch.size / 2
                val left = sendBatch(batch.subList(0, mid), onAttempt, onAcked, onQuarantined)
                val right = sendBatch(batch.subList(mid, batch.size), onAttempt, onAcked, onQuarantined)
                return BatchOutcome(
                    accepted = left.accepted + right.accepted,
                    duplicates = left.duplicates + right.duplicates,
                    batches = left.batches + right.batches + 1,
                    quarantined = left.quarantined + right.quarantined,
                )
            }
            if (e.status == 400 && batch.size == 1) {
                val reason = "HTTP 400 ${e.code ?: "error"}: ${e.message ?: ""}".trim()
                onQuarantined(batch[0], reason.take(400))
                return BatchOutcome(0, 0, 0, listOf(batch[0] to reason.take(400)))
            }
            throw e
        }
    }

    private fun PushOp.toWire(): WireOp = WireOp(opId, deviceId, trackId, ts, set)
}

/** Local library scan result as the scanner sees it (path relative to library root + optional ISRC). */
data class LocalFile(val relPath: String, val isrc: String? = null, val sizeBytes: Long? = null)

/**
 * Minimal scanner diff kept for the P0/L2 contract tests. The production scanner lives in
 * desktopMain (`SpotikScanner`): metadata, hashing cache, grace deletes, trash and wanted.
 */
object ScannerDiff {
    sealed interface Result {
        data class Add(val trackId: String, val relPath: String) : Result
        data class UpdatePath(val trackId: String, val relPath: String) : Result
        data class SkippedTombstone(val trackId: String, val relPath: String) : Result
        data class Unchanged(val trackId: String) : Result
    }

    fun diff(tracks: List<Track>, files: List<LocalFile>): List<Result> {
        val byId = tracks.associateBy { it.id }
        val output = ArrayList<Result>()
        for (file in files) {
            val idFromIsrc = file.isrc?.let { "trk_$it" }
            val known = idFromIsrc?.let { byId[it] } ?: tracks.firstOrNull { it.path == file.relPath }
            when {
                known == null -> {
                    val newId = idFromIsrc ?: "trk_local_${file.relPath.hashCode().toUInt()}"
                    output += Result.Add(newId, file.relPath)
                }
                known.deleted -> output += Result.SkippedTombstone(known.id, file.relPath)
                known.path == file.relPath -> output += Result.Unchanged(known.id)
                else -> output += Result.UpdatePath(known.id, file.relPath)
            }
        }
        return output
    }
}
