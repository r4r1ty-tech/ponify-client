package com.varuna.rustify.spotik.core

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.text.Normalizer
import java.util.Locale

data class ScannedAudio(
    val relPath: String,
    val absPath: Path,
    val sizeBytes: Long,
    val mtimeMs: Long,
    val sha256: String,
    val format: String,
    val durationMs: Long?,
    val isrc: String?,
    val title: String?,
    val artists: List<String>,
    val album: String?,
    val albumArtist: String?,
    val releaseDate: String?,
    val trackNo: Long?,
    val discNo: Long?,
    val fromCache: Boolean,
    val titleKnown: Boolean,
    val artistsKnown: Boolean,
    val albumKnown: Boolean,
    val albumArtistKnown: Boolean,
    val releaseDateKnown: Boolean,
    val trackNoKnown: Boolean,
    val discNoKnown: Boolean,
    val label: String? = null,
    val lyrics: String? = null,
    val syncedLyrics: String? = null,
    val labelKnown: Boolean = false,
    val lyricsKnown: Boolean = false,
    val syncedLyricsKnown: Boolean = false,
)

data class TombstoneFile(val trackId: String, val relPath: String, val previous: LocalTrackRow?)

data class ScanStats(
    val filesFound: Int = 0,
    val filesScanned: Int = 0,
    val cacheHits: Int = 0,
    val duplicates: Int = 0,
    val skipped: Int = 0,
    val adds: Int = 0,
    val updates: Int = 0,
    val deletes: Int = 0,
    val missingMarked: Int = 0,
    val tombstoneFiles: Int = 0,
)

data class ScanPlan(
    val upserts: List<LocalTrackRow>,
    val localDeletes: List<String>,
    val outboxOps: List<WireOp>,
    val tombstoneFiles: List<TombstoneFile>,
    val cancelPendingAddForTracks: Set<String>,
    val cancelPendingDeleteForTracks: Set<String>,
    val cancelPendingUpdateForTracks: Set<String> = emptySet(),
    val warnings: List<String>,
    val stats: ScanStats,
)

data class ScanApplySummary(
    val stats: ScanStats,
    val outboxEnqueued: Int,
    val tombstoneMoved: Int,
    val warnings: List<String>,
)

/**
 * Local library scanner + differ (`docs/spec/06-LINUX-APP.md` §4, `03-DATA-AND-SYNC.md` §11).
 *
 * - Reads FLAC/Opus/MP3 tags natively, caches by path/size/mtime.
 * - Streams SHA-256 (128 KiB buffer), picks deterministic `trk_<26 Crockford>` ULID for ISRC-less files.
 * - Deduplicates by path/ISRC (lossless/larger file wins), never auto-adds empty titles.
 * - Generates add/update/delete/restore ops into the persistent outbox in one transaction.
 * - Missing local files get a 24h / 2-scan grace period before delete.
 * - Known tombstones are never resurrected: matching files are moved to trash instead.
 */
class SpotikScanner(
    private val libraryRoot: Path,
    private val trashDir: Path,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val maxMissingScans: Int = 2,
    private val deleteGraceMs: Long = 24L * 60 * 60 * 1000,
    private val log: (String) -> Unit = {},
) {
    private val root: Path = libraryRoot.toAbsolutePath().normalize()
    private val trashAbs: Path = trashDir.toAbsolutePath().normalize()

    fun scanAndApply(
        store: SqliteSpotikStore,
        deviceId: String,
        clock: HlcClock,
        dryRun: Boolean = false,
        only: String? = null,
    ): ScanApplySummary {
        val now = nowMs()
        val prevLocal = store.loadLocalTracks()
        val knownTracks = store.loadTracks()
        val pending = store.pendingOutbox()
        val plan = plan(prevLocal, knownTracks, pending, deviceId, clock, now, dryRun, only)
        if (dryRun) return ScanApplySummary(plan.stats, plan.outboxOps.size, 0, plan.warnings)
        return apply(store, plan, now)
    }

    /** Compute a plan without mutating DB or filesystem. Advances `clock` only when enqueueing is simulated. */
    fun plan(
        prevLocal: Map<String, LocalTrackRow>,
        knownTracks: List<Track>,
        pendingOutbox: List<OutboxRow>,
        deviceId: String,
        clock: HlcClock,
        now: Long = nowMs(),
        dryRun: Boolean = false,
        only: String? = null,
    ): ScanPlan {
        val nowIso = Hlc.format(now)
        val warnings = ArrayList<String>()
        val knownById = knownTracks.associateBy { it.id }
        val knownByIsrc = HashMap<String, Track>()
        val knownByPath = HashMap<String, Track>()
        val knownBySha = HashMap<String, Track>()
        for (t in knownTracks) {
            t.isrc?.let { knownByIsrc.putIfAbsent(it, t) }
            t.path?.let { p ->
                runCatching { Normalizer.normalize(p, Normalizer.Form.NFC) }.getOrNull()?.let { knownByPath.putIfAbsent(it, t) }
            }
            t.sha256?.let { knownBySha.putIfAbsent(it, t) }
        }
        val prevByRel = prevLocal
        val prevBySha = HashMap<String, LocalTrackRow>()
        for (row in prevLocal.values) row.sha256?.let { prevBySha.putIfAbsent(it, row) }
        val pendingByTrack = pendingOutbox.filter { it.state == "pending" }.groupBy { it.trackId }
        fun pendingHas(trackId: String, action: String): Boolean =
            pendingByTrack[trackId].orEmpty().any { actionOf(it.payload) == action }

        val found = walkFiles(warnings)
        val parsed = ArrayList<Pair<Path, ScannedAudio>>()
        for ((rel, abs) in found) {
            val prev = prevByRel[rel]
            try {
                val attrs = Files.readAttributes(abs, BasicFileAttributes::class.java)
                val size = attrs.size()
                val mtime = attrs.lastModifiedTime().toMillis()
                if (prev != null && prev.sizeBytes == size && prev.mtimeMs == mtime &&
                    !prev.sha256.isNullOrBlank() && !prev.format.isNullOrBlank() && prev.durationMs != null
                ) {
                    val audio = ScannedAudio(
                        relPath = rel, absPath = abs, sizeBytes = size, mtimeMs = mtime,
                        sha256 = prev.sha256!!, format = prev.format!!, durationMs = prev.durationMs,
                        isrc = prev.isrc, title = null, artists = emptyList(), album = null,
                        albumArtist = null, releaseDate = null, trackNo = null, discNo = null,
                        fromCache = true, titleKnown = false, artistsKnown = false, albumKnown = false,
                        albumArtistKnown = false, releaseDateKnown = false, trackNoKnown = false,
                        discNoKnown = false,
                    )
                    parsed += abs to audio
                    continue
                }
                val tags = AudioMetadataParser.read(abs)
                val sha = AudioMetadataParser.sha256(abs)
                val isrc = tags.isrc ?: prev?.isrc
                val audio = ScannedAudio(
                    relPath = rel, absPath = abs, sizeBytes = size, mtimeMs = mtime,
                    sha256 = sha, format = tags.format, durationMs = tags.durationMs, isrc = isrc,
                    title = tags.title, artists = tags.artists, album = tags.album,
                    albumArtist = tags.albumArtist, releaseDate = tags.releaseDate,
                    trackNo = tags.trackNo, discNo = tags.discNo,
                    fromCache = false, titleKnown = true, artistsKnown = true, albumKnown = true,
                    albumArtistKnown = true, releaseDateKnown = true, trackNoKnown = true, discNoKnown = true,
                    label = tags.label, lyrics = tags.lyrics, syncedLyrics = tags.syncedLyrics,
                    labelKnown = true, lyricsKnown = true, syncedLyricsKnown = true,
                )
                parsed += abs to audio
            } catch (e: Exception) {
                warnings += "skip ${rel}: ${e.javaClass.simpleName}: ${e.message}"
                log("scan_skip path=$rel error=${e.javaClass.simpleName}")
            }
        }

        // Path duplicates after NFC normalization (keep first deterministic).
        val pathUnique = LinkedHashMap<String, ScannedAudio>()
        var duplicates = 0
        val orderedParsed = parsed.map { it.second }.sortedWith { a, b -> CanonicalJson.compareUtf8(a.relPath, b.relPath) }
        for (audio in orderedParsed) {
            if (pathUnique.containsKey(audio.relPath)) {
                duplicates += 1
                warnings += "duplicate_path ${audio.relPath}"
            } else {
                pathUnique[audio.relPath] = audio
            }
        }

        // Resolve track ids for each candidate.
        val resolved = ArrayList<Pair<String, ScannedAudio>>()
        val seenRel = HashSet<String>()
        val seenTrackIds = HashSet<String>()
        for (audio in pathUnique.values) {
            val prev = prevByRel[audio.relPath]
            val trackId = resolveTrackId(audio, prev, knownByIsrc, knownByPath, knownBySha, prevBySha, knownTracks)
            resolved += trackId to audio
        }

        // Duplicate ISRC / track id: keep one winner (lossless, larger, deterministic path).
        val groups = resolved.groupBy { it.first }
        val winners = ArrayList<Pair<String, ScannedAudio>>()
        for ((trackId, items) in groups) {
            if (items.size > 1) {
                val sorted = items.sortedWith(
                    compareByDescending<Pair<String, ScannedAudio>> { isLossless(it.second.format) }
                        .thenByDescending { it.second.sizeBytes }
                        .thenBy { it.second.relPath },
                )
                winners += sorted.first()
                for (loser in sorted.drop(1)) {
                    duplicates += 1
                    warnings += "duplicate_track_id $trackId path=${loser.second.relPath} kept=${sorted.first().second.relPath}"
                    log("scan_duplicate track=$trackId kept=${sorted.first().second.relPath} skipped=${loser.second.relPath}")
                    // Preserve existing local row (if any) untouched, and don't treat it as missing.
                    seenRel += loser.second.relPath
                }
            } else {
                winners += items[0]
            }
        }

        val upserts = ArrayList<LocalTrackRow>()
        val localDeletes = ArrayList<String>()
        val outboxOps = ArrayList<WireOp>()
        val tombstoneFiles = ArrayList<TombstoneFile>()
        val cancelPendingAdds = HashSet<String>()
        val cancelPendingDeletes = HashSet<String>()
        val cancelPendingUpdates = HashSet<String>()
        var adds = 0
        var updates = 0
        var deletes = 0
        var missingMarked = 0
        var tombstoneCount = 0
        var skipped = 0
        var cacheHits = 0
        var filesScanned = 0

        for ((trackId, audio) in winners.sortedWith { a, b -> CanonicalJson.compareUtf8(a.first, b.first) }) {
            val prev = prevByRel[audio.relPath]
            seenRel += audio.relPath
            if (only != null && !matchesKey(trackId, audio.isrc, only)) continue
            seenTrackIds += trackId
            filesScanned += 1
            if (audio.fromCache) cacheHits += 1
            val known = knownById[trackId] ?: knownByPath[audio.relPath] ?: audio.isrc?.let { knownByIsrc[it] }
            if (known != null && known.deleted) {
                // Known tombstone: never auto-add/restore, move the file to trash.
                tombstoneFiles += TombstoneFile(known.id, audio.relPath, prev)
                seenTrackIds += known.id
                tombstoneCount += 1
                cancelPendingAdds += known.id
                log("tombstone_protect track=${known.id} path=${audio.relPath}")
                continue
            }
            // Cache hits have no metadata; known track supplies what we need for update comparisons.
            val titleUsable = if (audio.titleKnown) !audio.title.isNullOrBlank() else (known != null && !known.title.isNullOrBlank())
            if (known == null && !titleUsable) {
                // Empty title must not produce an add.
                skipped += 1
                warnings += "skip ${audio.relPath}: empty title"
                continue
            }
            val resolvedTrackId = known?.id ?: trackId
            seenTrackIds += resolvedTrackId
            // Pending delete cancellation when a previously missing active file reappears.
            if (pendingHas(resolvedTrackId, "delete") && (prev == null || prev.state == "missing")) {
                cancelPendingDeletes += resolvedTrackId
            }
            val localRow = LocalTrackRow(
                relPath = audio.relPath,
                trackId = resolvedTrackId,
                absPath = audio.absPath.toString(),
                sizeBytes = audio.sizeBytes,
                mtimeMs = audio.mtimeMs,
                sha256 = audio.sha256,
                format = audio.format,
                durationMs = audio.durationMs,
                isrc = audio.isrc ?: known?.isrc,
                updatedAt = nowIso,
                state = "present",
                missingScans = 0,
                missingSince = null,
            )
            upserts += localRow
            // Remove a stale row for the same track at an old path (rename).
            if (prev != null && prev.relPath != audio.relPath) localDeletes += prev.relPath
            val oldRowsForTrack = prevLocal.values.filter { it.trackId == resolvedTrackId && it.relPath != audio.relPath }
            // Deletion of old path rows happens via missing processing as well; avoid duplicate.
            for (old in oldRowsForTrack) localDeletes += old.relPath

            if (known == null) {
                val pendingAdds = pendingByTrack[resolvedTrackId].orEmpty().filter { actionOf(it.payload) == "add" }
                val fields = buildAddFields(audio, known, nowIso, warnings)
                if (fields == null) {
                    skipped += 1
                    upserts.removeAt(upserts.size - 1)
                    continue
                }
                val samePayload = pendingAdds.any { (it.payload["add"] as? JsonObject) == fields }
                if (!samePayload) {
                    val ts = if (dryRun) Hlc.format(now) else clock.next()
                    // Coalesce only into a never-attempted pending op; an attempted op keeps its payload/op_id.
                    val reusable = pendingAdds.lastOrNull { it.attempts == 0 }
                    val op = WireOp(reusable?.opId ?: opId(deviceId, ts), deviceId, resolvedTrackId, ts, Sets.add(fields))
                    outboxOps += op
                    if (reusable == null) adds += 1
                }
            } else {
                val fields = buildUpdateFields(audio, known)
                val pendingUpdates = pendingByTrack[known.id].orEmpty().filter { actionOf(it.payload) == "update" }
                if (fields.isNotEmpty()) {
                    if (!pendingHas(known.id, "add")) {
                        val samePayload = pendingUpdates.any { (it.payload["update"] as? JsonObject) == fields }
                        if (!samePayload) {
                            val ts = if (dryRun) Hlc.format(now) else clock.next()
                            // Never rewrite an attempted op under the same op_id (reply may be lost).
                            val reusable = pendingUpdates.lastOrNull { it.attempts == 0 }
                            val op = WireOp(reusable?.opId ?: opId(deviceId, ts), deviceId, known.id, ts, Sets.update(fields))
                            outboxOps += op
                            if (reusable == null) updates += 1
                        }
                    }
                } else if (pendingUpdates.any { it.attempts == 0 }) {
                    // Only an unattempted stale update can be cancelled safely.
                    cancelPendingUpdates += known.id
                }
            }
        }

        // Missing local files: grace period 24h or 2 scans, then delete.
        for (row in prevLocal.values.sortedBy { CanonicalJson.compareUtf8(it.relPath, "") }) {
            if (row.relPath in seenRel || row.trackId in seenTrackIds) continue
            if (only != null && !matchesKey(row.trackId, row.isrc, only)) continue
            val known = knownById[row.trackId]
            if (known == null) {
                // Disappeared before the add was ever accepted: cancel pending add and forget row.
                localDeletes += row.relPath
                cancelPendingAdds += row.trackId
                cancelPendingUpdates += row.trackId
                continue
            }
            if (known.deleted) {
                localDeletes += row.relPath
                continue
            }
            if (row.state != "missing" || row.missingScans <= 0) {
                upserts += row.copy(
                    state = "missing", missingScans = 1, missingSince = nowIso, updatedAt = nowIso,
                )
                missingMarked += 1
            } else {
                val nextScans = row.missingScans + 1
                val sinceMs = row.missingSince?.let(Hlc::parseMs)
                val expired = nextScans >= maxMissingScans || (sinceMs != null && now - sinceMs >= deleteGraceMs)
                if (expired) {
                    if (!pendingHas(known.id, "delete")) {
                        val ts = if (dryRun) Hlc.format(now) else clock.next()
                        val op = WireOp(opId(deviceId, ts), deviceId, known.id, ts, Sets.delete())
                        outboxOps += op
                    }
                    localDeletes += row.relPath
                    deletes += 1
                } else {
                    upserts += row.copy(state = "missing", missingScans = nextScans, updatedAt = nowIso)
                    missingMarked += 1
                }
            }
        }

        // Deduplicate upserts by relPath (last wins), and remove local deletes that are also upserted.
        val upsertByRel = LinkedHashMap<String, LocalTrackRow>()
        for (row in upserts) upsertByRel[row.relPath] = row
        val deleteRel = localDeletes.filter { it !in upsertByRel.keys }.distinct()
        val stats = ScanStats(
            filesFound = found.size,
            filesScanned = filesScanned,
            cacheHits = cacheHits,
            duplicates = duplicates,
            skipped = skipped,
            adds = adds,
            updates = updates,
            deletes = deletes,
            missingMarked = missingMarked,
            tombstoneFiles = tombstoneCount,
        )
        return ScanPlan(
            upserts = upsertByRel.values.toList(),
            localDeletes = deleteRel,
            outboxOps = outboxOps,
            tombstoneFiles = tombstoneFiles,
            cancelPendingAddForTracks = cancelPendingAdds,
            cancelPendingDeleteForTracks = cancelPendingDeletes,
            cancelPendingUpdateForTracks = cancelPendingUpdates,
            warnings = warnings,
            stats = stats,
        )
    }

    fun apply(store: SqliteSpotikStore, plan: ScanPlan, now: Long = nowMs()): ScanApplySummary {
        val nowIso = Hlc.format(now)
        val warnings = ArrayList(plan.warnings)
        val trashManager = TrashManager(root, trashAbs, log)
        val trashRows = ArrayList<TrashRow>()
        val extraLocalDeletes = ArrayList<String>()
        var moved = 0
        for (candidate in plan.tombstoneFiles) {
            val result = trashManager.moveToTrash(candidate.trackId, candidate.relPath, now, "tombstone-rescan")
            if (result != null) {
                trashRows += result.row
                moved += 1
                extraLocalDeletes += candidate.relPath
                candidate.previous?.let { extraLocalDeletes += it.relPath }
            } else if (!Files.exists(root.resolve(candidate.relPath))) {
                extraLocalDeletes += candidate.relPath
                candidate.previous?.let { extraLocalDeletes += it.relPath }
            } else {
                warnings += "trash_move_failed ${candidate.trackId} ${candidate.relPath}"
                store.setMeta("last_error", SpotikLog.redact("trash_move_failed:${candidate.trackId}"))
            }
        }
        var enqueued = 0
        store.atomic {
            for (row in plan.upserts) upsertLocalTrackUnsafe(row)
            for (rel in (plan.localDeletes + extraLocalDeletes).distinct()) deleteLocalTrackUnsafe(rel)
            for (op in plan.outboxOps) {
                if (upsertPendingOutboxUnsafe(op, nowIso)) enqueued += 1
            }
            for (trackId in plan.cancelPendingAddForTracks) cancelPendingOutboxUnsafe(trackId, "add")
            for (trackId in plan.cancelPendingDeleteForTracks) cancelPendingOutboxUnsafe(trackId, "delete")
            for (trackId in plan.cancelPendingUpdateForTracks) cancelPendingOutboxUnsafe(trackId, "update", onlyUnattempted = true)
            for (row in trashRows) insertTrashUnsafe(row)
        }
        return ScanApplySummary(plan.stats, enqueued, moved, warnings)
    }

    private fun resolveTrackId(
        audio: ScannedAudio,
        prev: LocalTrackRow?,
        knownByIsrc: Map<String, Track>,
        knownByPath: Map<String, Track>,
        knownBySha: Map<String, Track>,
        prevBySha: Map<String, LocalTrackRow>,
        knownTracks: List<Track>,
    ): String {
        audio.isrc?.let { isrc ->
            knownByIsrc[isrc]?.let { return it.id }
            return "trk_$isrc"
        }
        prev?.trackId?.let { return it }
        knownByPath[audio.relPath]?.let { return it.id }
        knownBySha[audio.sha256]?.let { return it.id }
        prevBySha[audio.sha256]?.let { return it.trackId }
        // Fallback manifest match: title + artists (+ album when both known), duration ±3s when
        // both known, size only when the manifest has it; only a unique match is accepted.
        if (audio.titleKnown && !audio.title.isNullOrBlank() && audio.artists.any { it.isNotBlank() }) {
            val titleNorm = norm(audio.title)
            val artistNorms = audio.artists.map(::norm).filter { it.isNotEmpty() }
            val matches = knownTracks.filter { t ->
                if (t.deleted) return@filter false
                if (t.isrc != null) return@filter false
                if (norm(t.title) != titleNorm) return@filter false
                val knownArtists = t.artists.map(::norm).filter { it.isNotEmpty() }
                if (knownArtists != artistNorms) return@filter false
                if (t.album != null && audio.album != null && norm(t.album) != norm(audio.album)) return@filter false
                if (t.sizeBytes != null && t.sizeBytes != audio.sizeBytes) return@filter false
                if (t.durationMs != null && audio.durationMs != null &&
                    kotlin.math.abs(t.durationMs - audio.durationMs) > 3000L
                ) return@filter false
                true
            }
            if (matches.size == 1) return matches[0].id
        }
        return AudioMetadataParser.deterministicUlid(audio.sha256)
    }

    private fun buildAddFields(audio: ScannedAudio, known: Track?, nowIso: String, warnings: MutableList<String>): JsonObject? {
        val title = audio.title?.trim().orEmpty()
        if (title.isEmpty()) return null
        val rel = try {
            SpotikValidation.validateRelPath(Normalizer.normalize(audio.relPath, Normalizer.Form.NFC))
        } catch (e: IllegalArgumentException) {
            warnings += "invalid_path ${audio.relPath}: ${e.message}"
            return null
        }
        val artists = (if (audio.artists.isNotEmpty()) audio.artists else known?.artists ?: emptyList())
            .map { clean(it).take(500) }.filter { it.isNotEmpty() }.take(50)
        val fields = buildJsonObject {
            put("title", clean(title).take(1000))
            put("artists", jsonStrings(artists))
            audio.album?.let { if (it.isNotBlank()) put("album", it.take(1000)) }
            audio.albumArtist?.let { if (it.isNotBlank()) put("album_artist", it.take(1000)) }
            audio.releaseDate?.let { if (it.isNotBlank()) put("release_date", it.take(32)) }
            audio.isrc?.let { put("isrc", it) }
            put("duration_ms", (audio.durationMs ?: 0L).coerceIn(0L, 86_400_000L))
            audio.trackNo?.takeIf { it in 0..10000 }?.let { put("track_no", it) }
            audio.discNo?.takeIf { it in 0..10000 }?.let { put("disc_no", it) }
            if (audio.labelKnown) cleanLabel(audio.label)?.let { put("label", it) }
            if (audio.lyricsKnown) cleanLyrics(audio.lyrics)?.let { put("lyrics", it) }
            if (audio.syncedLyricsKnown) cleanLyrics(audio.syncedLyrics)?.let { put("synced_lyrics", it) }
            put("path", rel)
            put("format", audio.format)
            put("size_bytes", audio.sizeBytes.coerceAtLeast(0L))
            put("sha256", audio.sha256)
            put("source", buildJsonObject { put("type", "local") })
            put("added_at", nowIso)
        }
        if (SpotikValidation.hasSecretKey(fields)) {
            warnings += "secret_key_in_add ${audio.relPath}"
            return null
        }
        return fields
    }

    private fun buildUpdateFields(audio: ScannedAudio, known: Track): JsonObject {
        val fields = buildJsonObject {
            val rel = runCatching { SpotikValidation.validateRelPath(Normalizer.normalize(audio.relPath, Normalizer.Form.NFC)) }.getOrNull()
            if (rel != null && known.path != rel) put("path", rel)
            if (known.format != audio.format) put("format", audio.format)
            if (known.sizeBytes != audio.sizeBytes) put("size_bytes", audio.sizeBytes)
            if (known.sha256 != audio.sha256) put("sha256", audio.sha256)
            if (audio.durationMs != null && known.durationMs != audio.durationMs) put("duration_ms", audio.durationMs)
            // Manifest metadata (lyrics/synced_lyrics/label) must never be cleared by a local
            // file that simply has no such tag: include the field only when the file carries a
            // non-empty value and it differs from the known one. Missing tags = key absent.
            if (audio.lyricsKnown) {
                val next = cleanLyrics(audio.lyrics)
                if (next != null && next != known.lyrics) put("lyrics", next)
            }
            if (audio.syncedLyricsKnown) {
                val next = cleanLyrics(audio.syncedLyrics)
                if (next != null && next != known.syncedLyrics) put("synced_lyrics", next)
            }
            if (audio.labelKnown) {
                val next = cleanLabel(audio.label)
                if (next != null && next != known.label.orEmpty()) put("label", next)
            }
        }
        if (SpotikValidation.hasSecretKey(fields)) return buildJsonObject { }
        return fields
    }

    private fun walkFiles(warnings: MutableList<String>): List<Pair<String, Path>> {
        if (!Files.isDirectory(root)) {
            warnings += "library_missing $root"
            return emptyList()
        }
        val result = ArrayList<Pair<String, Path>>()
        Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (dir == root) return FileVisitResult.CONTINUE
                val abs = dir.toAbsolutePath().normalize()
                if (abs.startsWith(trashAbs)) return FileVisitResult.SKIP_SUBTREE
                val name = dir.fileName?.toString().orEmpty()
                if (name.startsWith(".")) return FileVisitResult.SKIP_SUBTREE
                if (attrs.isSymbolicLink) return FileVisitResult.SKIP_SUBTREE
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                val name = file.fileName?.toString().orEmpty()
                if (name.startsWith(".") || attrs.isSymbolicLink || !attrs.isRegularFile) return FileVisitResult.CONTINUE
                if (!AudioMetadataParser.isSupportedAudio(file)) return FileVisitResult.CONTINUE
                val abs = file.toAbsolutePath().normalize()
                if (abs.startsWith(trashAbs)) return FileVisitResult.CONTINUE
                val rawRel = root.relativize(abs).toString().replace('\\', '/')
                val rel = Normalizer.normalize(rawRel, Normalizer.Form.NFC)
                try {
                    SpotikValidation.validateRelPath(rel)
                } catch (e: IllegalArgumentException) {
                    warnings += "invalid_path $rawRel: ${e.message}"
                    return FileVisitResult.CONTINUE
                }
                if (!rel.startsWith("#")) result += rel to abs else {
                    // Leading '#' would be treated as comment in M3U; server path validation also rejects?
                    // Protocol only forbids leading '/', so keep but normalize M3U later.
                    result += rel to abs
                }
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                warnings += "walk_error $file: ${exc.message}"
                return FileVisitResult.CONTINUE
            }
        })
        return result.sortedWith { a, b -> CanonicalJson.compareUtf8(a.first, b.first) }
    }

    companion object {
        fun actionOf(set: JsonObject): String = when {
            "add" in set -> "add"
            "update" in set -> "update"
            (set["restore"] as? JsonPrimitive)?.content == "true" -> "restore"
            (set["deleted"] as? JsonPrimitive)?.content == "true" -> "delete"
            else -> "unknown"
        }

        fun opId(deviceId: String, ts: String): String = "op-$deviceId-$ts"

        fun isLossless(format: String): Boolean = format.lowercase(Locale.ROOT) in setOf("flac", "alac", "wav", "aiff", "wv")

        fun normalizeKeyForMatch(key: String): String = key.trim().lowercase(Locale.ROOT)

        fun matchesKey(trackId: String?, isrc: String?, key: String): Boolean {
            for (part in key.split(',')) {
                val k = part.trim()
                if (k.isEmpty()) continue
                if (trackId != null && (trackId == k || trackId.equals("trk_$k", ignoreCase = true))) return true
                if (isrc != null && isrc.equals(k, ignoreCase = true)) return true
                if (trackId != null && trackId.removePrefix("trk_").equals(k, ignoreCase = true)) return true
            }
            return false
        }

        private fun norm(s: String?): String = (s ?: "").trim().lowercase(Locale.ROOT)

        private fun clean(s: String): String = s.replace('\r', ' ').replace('\n', ' ').trim()

        internal fun cleanLyrics(raw: String?): String? {
            if (raw == null) return null
            val sb = StringBuilder(raw.length)
            for (c in raw) {
                if (c == '\n' || c == '\r' || c == '\t' || !Character.isISOControl(c)) sb.append(c)
            }
            val out = sb.toString().trim()
            if (out.isEmpty()) return null
            return truncateUtf8(out, 65536).trimEnd().takeIf { it.isNotEmpty() }
        }

        internal fun cleanLabel(raw: String?): String? {
            if (raw == null) return null
            val collapsed = clean(raw)
            val sb = StringBuilder(collapsed.length)
            for (c in collapsed) {
                if (!Character.isISOControl(c)) sb.append(c)
            }
            val out = sb.toString().trim()
            if (out.isEmpty()) return null
            return truncateUtf8(out, 1000).trimEnd().takeIf { it.isNotEmpty() }
        }

        /** Обрезка по UTF-8 байтам без разрезания суррогатной пары / code point. */
        private fun truncateUtf8(s: String, maxBytes: Int): String {
            if (s.encodeToByteArray().size <= maxBytes) return s
            var bytes = 0
            var end = 0
            while (end < s.length) {
                val cp = s.codePointAt(end)
                val chars = Character.charCount(cp)
                val cpBytes = when {
                    cp <= 0x7F -> 1
                    cp <= 0x7FF -> 2
                    cp <= 0xFFFF -> 3
                    else -> 4
                }
                if (bytes + cpBytes > maxBytes) break
                bytes += cpBytes
                end += chars
            }
            return s.substring(0, end)
        }

        private fun jsonStrings(list: List<String>) = kotlinx.serialization.json.JsonArray(list.map { JsonPrimitive(it) })
    }
}
