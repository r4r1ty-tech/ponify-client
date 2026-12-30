package com.varuna.rustify.spotik.core

import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * Tombstone trash manager: moves files under `AppDirs.data/ponify/trash/<track_id>/<basename>`
 * (strictly outside the library), records 30-day expiry in `trash_index` and restores/cleans up.
 */
class TrashManager(
    libraryRoot: Path,
    trashDir: Path,
    private val log: (String) -> Unit = {},
) {
    val libraryRoot: Path = libraryRoot.toAbsolutePath().normalize()
    val trashDir: Path = trashDir.toAbsolutePath().normalize()

    init {
        require(!trashDir.startsWith(libraryRoot)) {
            "trash directory must be outside the library root (trash=$trashDir library=$libraryRoot)"
        }
    }

    fun safeLibraryPath(relPath: String): Path? {
        val rel = try {
            SpotikValidation.validateRelPath(relPath)
        } catch (e: IllegalArgumentException) {
            return null
        }
        val abs = libraryRoot.resolve(rel).normalize()
        if (!abs.startsWith(libraryRoot)) return null
        return abs
    }

    data class MoveResult(val row: TrashRow, val source: Path, val destination: Path)

    /** Move a library file into trash. Returns null when source is missing (best-effort). */
    fun moveToTrash(trackId: String, relPath: String, nowMs: Long, reason: String = "tombstone"): MoveResult? {
        if (!SpotikValidation.isValidTrackId(trackId)) {
            log("trash_refused_invalid_track_id")
            return null
        }
        val src = safeLibraryPath(relPath) ?: run {
            log("trash_refused_invalid_path track=$trackId")
            return null
        }
        if (!Files.isRegularFile(src)) return null
        val trackDir = trashDir.resolve(trackId).normalize()
        if (!trackDir.startsWith(trashDir) || trackDir == trashDir) {
            log("trash_refused_invalid_track_id")
            return null
        }
        Files.createDirectories(trackDir)
        var dest = trackDir.resolve(src.fileName.toString())
        if (Files.exists(dest)) {
            var n = 1
            while (Files.exists(dest)) {
                dest = trackDir.resolve("${n}-${src.fileName}")
                n += 1
            }
        }
        try {
            try {
                Files.move(src, dest, StandardCopyOption.ATOMIC_MOVE)
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(src, dest)
            }
        } catch (e: Exception) {
            log("trash_move_failed track=$trackId rel=$relPath error=${e.javaClass.simpleName}: ${e.message}")
            return null
        }
        val nowIso = Hlc.format(nowMs)
        val expiresIso = Hlc.format(nowMs + TRASH_TTL_MS)
        val row = TrashRow(
            relPath = relPath,
            trackId = trackId,
            trashPath = dest.toString(),
            state = "trashed",
            trashedAt = nowIso,
            expiresAt = expiresIso,
        )
        log("file_trashed track=$trackId rel=$relPath reason=$reason trash=${dest.fileName}")
        return MoveResult(row, src, dest)
    }

    /**
     * Apply tombstones from materialized tracks: move local files to trash, record trash_index,
     * delete their local_tracks rows. Failed moves keep the local row and set `last_error`.
     */
    fun applyTombstones(
        store: SqliteSpotikStore,
        nowMs: Long,
        only: String? = null,
    ): Int {
        var moved = 0
        val local = store.loadLocalTracks()
        val tracks = store.loadTracks()
        for (track in tracks) {
            if (!track.deleted) continue
            if (only != null && !matchesTrackKey(track, only)) continue
            if (!SpotikValidation.isValidTrackId(track.id)) {
                log("trash_refused_invalid_track_id")
                continue
            }
            val localRows = local.values.filter { it.trackId == track.id }
            val candidateRels = LinkedHashSet<String>()
            localRows.forEach { candidateRels += it.relPath }
            track.path?.let { candidateRels += it }
            var didMove = false
            for (rel in candidateRels) {
                val result = moveToTrash(track.id, rel, nowMs, "tombstone") ?: continue
                store.atomic {
                    insertTrashUnsafe(result.row)
                    localRows.forEach { deleteLocalTrackUnsafe(it.relPath) }
                    // Also remove any stale row pointing at the same path.
                    deleteLocalTrackUnsafe(rel)
                }
                moved += 1
                didMove = true
                break
            }
            if (!didMove) {
                val stillThere = candidateRels.any { rel -> safeLibraryPath(rel)?.let { Files.exists(it) } == true }
                if (stillThere) {
                    // File exists but could not be moved (permissions/busy): keep the row, do not lose it.
                    if (localRows.isNotEmpty()) {
                        runCatching { store.setMeta("last_error", SpotikLog.redact("trash_move_failed:${track.id}")) }
                        log("trash_failed track=${track.id}")
                    }
                } else if (localRows.isNotEmpty()) {
                    // The file is already gone: drop stale local rows so the tombstone is clean.
                    store.atomic { deleteLocalTrackByTrackIdUnsafe(track.id) }
                }
            }
        }
        return moved
    }

    /** Restore files whose track was restored on the server; records local_rows + trash state. */
    fun applyRestores(store: SqliteSpotikStore, nowMs: Long): Int {
        var restored = 0
        val tracksById = store.loadTracks().associateBy { it.id }
        for (row in store.loadTrash()) {
            if (row.state != "trashed") continue
            if (!SpotikValidation.isValidTrackId(row.trackId)) {
                log("restore_refused_invalid_track_id")
                continue
            }
            val track = tracksById[row.trackId]
            if (track == null || track.deleted) continue
            val rel = track.path ?: row.relPath
            val dest = safeLibraryPath(rel)
            if (dest == null) {
                log("restore_invalid_path track=${row.trackId} rel=$rel")
                store.setMeta("last_error", SpotikLog.redact("restore_invalid_path:${row.trackId}"))
                continue
            }
            val src = runCatching { Path.of(row.trashPath).toAbsolutePath().normalize() }.getOrNull()
            if (src == null || !src.startsWith(trashDir) || !Files.isRegularFile(src)) {
                log("trash_file_missing track=${row.trackId} path=${row.trashPath}")
                store.deleteTrash(row.relPath)
                continue
            }
            try {
                dest.parent?.let { Files.createDirectories(it) }
                try {
                    Files.move(src, dest, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                } catch (e: AtomicMoveNotSupportedException) {
                    Files.move(src, dest, StandardCopyOption.REPLACE_EXISTING)
                }
            } catch (e: Exception) {
                log("restore_move_failed track=${row.trackId} error=${e.javaClass.simpleName}: ${e.message}")
                store.setMeta("last_error", SpotikLog.redact("restore_move_failed:${row.trackId}"))
                continue
            }
            val sizeBytes = Files.size(dest)
            val mtimeMs = Files.getLastModifiedTime(dest).toMillis()
            val probe = runCatching { AudioMetadataParser.read(dest) }.getOrNull()
            val sha = runCatching { AudioMetadataParser.sha256(dest) }.getOrNull()
            val local = LocalTrackRow(
                relPath = rel,
                trackId = track.id,
                absPath = dest.toString(),
                sizeBytes = sizeBytes,
                mtimeMs = mtimeMs,
                sha256 = sha,
                format = probe?.format ?: track.format,
                durationMs = probe?.durationMs ?: track.durationMs,
                isrc = probe?.isrc ?: track.isrc,
                updatedAt = Hlc.format(nowMs),
                state = "present",
                missingScans = 0,
                missingSince = null,
            )
            store.atomic {
                upsertLocalTrackUnsafe(local)
                deleteLocalTrackByTrackIdUnsafe(track.id, keep = rel)
                updateTrashStateUnsafe(row.relPath, "restored", Hlc.format(nowMs))
            }
            restored += 1
            log("file_restored_from_trash track=${track.id} rel=$rel")
        }
        return restored
    }

    /** Delete trash entries older than 30 days and orphan files/directories under trash/. */
    fun cleanupExpired(store: SqliteSpotikStore, nowMs: Long): Int {
        var removed = 0
        val rows = store.loadTrash()
        val activePaths = HashSet<Path>()
        for (row in rows) {
            val expiresMs = Hlc.parseMs(row.expiresAt) ?: Long.MAX_VALUE
            if (expiresMs <= nowMs) {
                val p = runCatching { Path.of(row.trashPath) }.getOrNull()
                if (p != null && Files.isRegularFile(p)) {
                    runCatching { Files.delete(p) }.onSuccess { removed += 1 }
                }
                store.deleteTrash(row.relPath)
            } else if (row.state == "trashed") {
                activePaths.add(Path.of(row.trashPath).toAbsolutePath().normalize())
            }
        }
        if (Files.isDirectory(trashDir)) {
            Files.walk(trashDir).use { stream ->
                val all = stream.sorted(Comparator.reverseOrder()).toList()
                for (p in all) {
                    if (p == trashDir) continue
                    val abs = p.toAbsolutePath().normalize()
                    if (Files.isRegularFile(p)) {
                        if (abs !in activePaths) {
                            if (runCatching { Files.deleteIfExists(p) }.getOrDefault(false)) removed += 1
                        }
                    } else if (Files.isDirectory(p)) {
                        runCatching {
                            val empty = Files.list(p).use { it.findAny().isEmpty }
                            if (empty) Files.deleteIfExists(p)
                        }
                    }
                }
            }
        }
        return removed
    }

    companion object {
        const val TRASH_TTL_MS: Long = 30L * 24 * 60 * 60 * 1000

        fun matchesTrackKey(track: Track, key: String): Boolean {
            for (part in key.split(',')) {
                val k = part.trim()
                if (k.isEmpty()) continue
                if (track.id == k) return true
                if (track.isrc != null && track.isrc.equals(k, ignoreCase = true)) return true
                if (k.equals(track.id.removePrefix("trk_"), ignoreCase = true)) return true
            }
            return false
        }
    }
}
