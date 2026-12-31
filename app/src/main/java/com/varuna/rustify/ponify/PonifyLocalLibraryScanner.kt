package com.varuna.rustify.ponify

import android.content.ContentUris
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.varuna.rustify.ponify.download.SpotikDownloadStateRecord
import com.varuna.rustify.ponify.download.SpotikDownloadStateStore
import com.varuna.rustify.ponify.download.SpotikLocalTrackState
import com.varuna.rustify.ponify.download.SpotikMediaStorePlanner
import com.varuna.rustify.ponify.download.SpotikPaths
import com.varuna.rustify.spotik.core.LocalTrackRow
import com.varuna.rustify.spotik.core.SpotikStore
import com.varuna.rustify.spotik.core.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.util.Locale

data class PonifyScanSummary(
    val scannedCount: Int,
    val presentCount: Int,
    val missingCount: Int,
)

internal data class PonifyReconcileResult(
    val summary: PonifyScanSummary,
    val pathsToRescan: List<String>,
)

/**
 * Scans MediaStore `Music/Ponify/` across all external volumes (no `IS_MUSIC` filter so
 * `.wav`/`.opus`/`.ogg`/`.flac` are always included, excluding `filesDir/ponify/trash/`),
 * verifies missing rows on disk before flipping them to `MISSING` (triggering
 * [MediaScannerConnection.scanFile] if MediaStore lags behind), updates `local_tracks`
 * under the single-writer [libraryMutex], and generates `.m3u8` playlists in app files.
 */
object PonifyLocalLibraryScanner {
    private const val TAG = "PonifyScan"
    private const val RELATIVE_PREFIX = SpotikMediaStorePlanner.MUSIC_PONIFY_DIR

    /**
     * Pure exclusion check ensuring files inside `filesDir/ponify/trash/` are never indexed back
     * into the active library.
     */
    fun shouldIncludeScannedPath(
        absPath: String?,
        relPath: String?,
        trashRoot: String,
    ): Boolean {
        val cleanRel = relPath?.trim().orEmpty()
        if (cleanRel.isEmpty()) return false
        if (cleanRel.contains("/.trash/", ignoreCase = true) ||
            cleanRel.startsWith(".trash/", ignoreCase = true) ||
            cleanRel.contains("/trash/", ignoreCase = true)
        ) {
            return false
        }
        val cleanAbs = absPath?.trim().orEmpty()
        if (cleanAbs.isNotEmpty() && trashRoot.isNotBlank()) {
            val normTrash = trashRoot.trimEnd('/', '\\') + "/"
            val normAbs = cleanAbs.replace('\\', '/')
            if (normAbs.startsWith(normTrash.replace('\\', '/'))) return false
        }
        return true
    }

    /**
     * Derives a library-relative path (`<artist>/<album>/<file>`) from MediaStore `RELATIVE_PATH`
     * + `DISPLAY_NAME`, falling back to `DATA` when `RELATIVE_PATH` is absent/empty.
     */
    fun resolveRelativePath(relDirRaw: String?, displayName: String?, absRaw: String?): String? {
        val cleanName = displayName?.trim()?.takeIf { it.isNotEmpty() }
        val cleanRel = relDirRaw?.replace('\\', '/')?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanRel != null && cleanName != null) {
            val normalizedPrefix = RELATIVE_PREFIX.trimEnd('/')
            val relWithoutPrefix = when {
                cleanRel.equals(normalizedPrefix, ignoreCase = true) -> ""
                cleanRel.startsWith(RELATIVE_PREFIX, ignoreCase = true) -> cleanRel.substring(RELATIVE_PREFIX.length)
                else -> null
            }?.trim('/')
            if (relWithoutPrefix != null) {
                return if (relWithoutPrefix.isEmpty()) cleanName else "$relWithoutPrefix/$cleanName"
            }
        }
        val cleanAbs = absRaw?.replace('\\', '/')?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val marker = "/$RELATIVE_PREFIX"
        val idx = cleanAbs.indexOf(marker, ignoreCase = true)
        if (idx >= 0) {
            return cleanAbs.substring(idx + marker.length).trim('/').takeIf { it.isNotEmpty() }
        }
        return null
    }

    /**
     * Fallback manifest matching when `track.path` does not match [rel] verbatim:
     * 1. Case-insensitive match on `track.path`
     * 2. Case-insensitive match on `SpotikMediaStorePlanner.plan(track, format).relativePath`
     * 3. Normalized basename (`title`) + artist folder (`albumArtist` or `artists`) match
     */
    internal fun findManifestTrackFallback(
        rel: String,
        format: String?,
        activeTracks: List<Track>,
    ): Track? {
        activeTracks.firstOrNull { it.path != null && it.path.equals(rel, ignoreCase = true) }?.let { return it }

        val ext = format?.trim().orEmpty()
        activeTracks.firstOrNull { track ->
            SpotikMediaStorePlanner.plan(track, ext).relativePath.equals(rel, ignoreCase = true)
        }?.let { return it }

        val segments = rel.replace('\\', '/').split('/').filter { it.isNotBlank() }
        val fileName = segments.lastOrNull() ?: return null
        val baseName = fileName.substringBeforeLast('.', fileName).trim()
        if (baseName.isEmpty()) return null
        val artistFolder = if (segments.size >= 2) segments.first().trim() else return null
        if (artistFolder.isEmpty()) return null

        return activeTracks.firstOrNull { track ->
            val titleNorm = track.title?.trim().orEmpty()
            if (titleNorm.isEmpty()) return@firstOrNull false
            val titleMatches = titleNorm.equals(baseName, ignoreCase = true) ||
                SpotikPaths.sanitizePathSegment(titleNorm).equals(baseName, ignoreCase = true)
            if (!titleMatches) return@firstOrNull false

            val artistCandidates = buildList {
                track.albumArtist?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
                track.artists.forEach { a -> a.trim().takeIf { it.isNotEmpty() }?.let(::add) }
            }
            artistCandidates.any { candidate ->
                candidate.equals(artistFolder, ignoreCase = true) ||
                    SpotikPaths.sanitizePathSegment(candidate).equals(artistFolder, ignoreCase = true)
            }
        }
    }

    /**
     * Pure reconciliation helper between discovered MediaStore rows and existing `local_tracks`.
     *
     * - When [mediaStoreQuerySucceeded] is `false`, existing rows are never downgraded to `MISSING`.
     * - When a row is absent from MediaStore but still exists on disk ([fileExistsOnDisk]), it stays
     *   `PRESENT` and is returned in [PonifyReconcileResult.pathsToRescan] for `MediaScannerConnection`.
     */
    internal fun reconcileLocalTracks(
        store: SpotikStore,
        found: Map<String, LocalTrackRow>,
        nowIso: String,
        mediaStoreQuerySucceeded: Boolean,
        fileExistsOnDisk: (absPath: String) -> Boolean,
        contentUris: Map<String, String> = emptyMap(),
    ): PonifyReconcileResult {
        val existing = store.loadLocalTracks()
        val activeTracks = store.loadTracks().filter { !it.deleted }
        val tracksByPath = activeTracks
            .filter { !it.path.isNullOrBlank() }
            .associateBy { it.path!! }

        for ((rel, row) in found) {
            val prev = existing[rel]
            if (prev?.state == SpotikLocalTrackState.TRASHED) continue
            val matchedTrack = tracksByPath[rel] ?: findManifestTrackFallback(rel, row.format, activeTracks)
            val trackId = prev?.trackId?.takeIf { it.isNotBlank() } ?: matchedTrack?.id.orEmpty()
            store.upsertLocalTrack(
                row.copy(
                    trackId = trackId,
                    sha256 = prev?.sha256 ?: matchedTrack?.sha256,
                    isrc = prev?.isrc ?: matchedTrack?.isrc,
                )
            )
            val contentUri = contentUris[rel]
            if (!contentUri.isNullOrBlank() && trackId.isNotBlank()) {
                val dlState = SpotikDownloadStateStore.load(store, trackId)
                if (dlState == null) {
                    val nowMs = System.currentTimeMillis()
                    SpotikDownloadStateStore.save(
                        store,
                        SpotikDownloadStateRecord(
                            trackId = trackId,
                            localUri = contentUri,
                            sha256 = matchedTrack?.sha256 ?: prev?.sha256,
                            format = row.format,
                            sizeBytes = row.sizeBytes.takeIf { it > 0L },
                            createdAt = nowMs,
                            updatedAt = nowMs,
                        ),
                    )
                } else if (dlState.localUri.isNullOrBlank()) {
                    SpotikDownloadStateStore.save(
                        store,
                        dlState.copy(
                            localUri = contentUri,
                            format = dlState.format ?: row.format,
                            sizeBytes = dlState.sizeBytes ?: row.sizeBytes.takeIf { it > 0L },
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
            }
        }

        val pathsToRescan = ArrayList<String>()
        var presentCount = found.size
        var missingCount = 0

        for ((rel, prev) in existing) {
            if (rel in found || prev.state == SpotikLocalTrackState.TRASHED) continue
            val existsOnDisk = prev.absPath.isNotBlank() && fileExistsOnDisk(prev.absPath)
            if (existsOnDisk) {
                presentCount++
                pathsToRescan += prev.absPath
                if (prev.state != SpotikLocalTrackState.PRESENT || prev.missingScans > 0) {
                    store.upsertLocalTrack(
                        prev.copy(
                            state = SpotikLocalTrackState.PRESENT,
                            missingScans = 0,
                            missingSince = null,
                            updatedAt = nowIso,
                        )
                    )
                }
                continue
            }
            if (!mediaStoreQuerySucceeded) continue
            missingCount++
            store.upsertLocalTrack(
                prev.copy(
                    state = SpotikLocalTrackState.MISSING,
                    missingScans = prev.missingScans + 1,
                    missingSince = prev.missingSince ?: nowIso,
                    updatedAt = nowIso,
                )
            )
        }

        return PonifyReconcileResult(
            summary = PonifyScanSummary(
                scannedCount = found.size,
                presentCount = presentCount,
                missingCount = missingCount,
            ),
            pathsToRescan = pathsToRescan,
        )
    }

    /** Generates safe M3U8 playlist content referencing existing local paths or relative paths. */
    fun buildM3u8Content(playlistName: String, tracks: List<Track>, localRows: Map<String, LocalTrackRow>): String {
        val sb = StringBuilder()
        sb.appendLine("#EXTM3U")
        sb.appendLine("#PLAYLIST:${playlistName.replace('\n', ' ').replace('\r', ' ')}")
        for (track in tracks) {
            val rel = track.path?.takeIf { it.isNotBlank() } ?: continue
            val local = localRows[rel] ?: continue
            if (local.state != SpotikLocalTrackState.PRESENT) continue
            val durationSec = ((track.durationMs ?: local.durationMs ?: 0L) / 1000L).coerceAtLeast(-1L)
            val artist = track.artists.joinToString(", ").ifBlank { "Unknown" }
            val title = track.title?.ifBlank { track.id } ?: track.id
            sb.appendLine("#EXTINF:$durationSec,$artist - $title")
            sb.appendLine(local.absPath.ifBlank { rel })
        }
        return sb.toString()
    }

    suspend fun scanAndReconcile(
        context: Context,
        store: SpotikStore,
        libraryMutex: Mutex = PonifyRuntime.libraryMutex,
    ): PonifyScanSummary = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val trashRoot = PonifyRuntime.trashDir(app).absolutePath
        val nowIso = Instant.now().toString()
        val found = LinkedHashMap<String, LocalTrackRow>()
        val contentUris = LinkedHashMap<String, String>()

        val volumes = runCatching { MediaStore.getExternalVolumeNames(app) }
            .getOrDefault(emptySet())
            .ifEmpty { setOf(MediaStore.VOLUME_EXTERNAL_PRIMARY) }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
        )
        // Intentionally omit IS_MUSIC filter so .wav/.opus/.ogg files are always included,
        // and tolerate NULL IS_PENDING values returned by some Android 11 / MediaProvider builds.
        val selection = "((${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?) OR (${MediaStore.MediaColumns.DATA} LIKE ?)) AND " +
            "(${MediaStore.MediaColumns.IS_PENDING} = 0 OR ${MediaStore.MediaColumns.IS_PENDING} IS NULL)"
        val selectionArgs = arrayOf("$RELATIVE_PREFIX%", "%/$RELATIVE_PREFIX%")

        var anyVolumeSucceeded = false
        for (volume in volumes) {
            val collection = MediaStore.Audio.Media.getContentUri(volume)
            val rootDir = if (volume == MediaStore.VOLUME_EXTERNAL_PRIMARY) {
                Environment.getExternalStorageDirectory()
            } else {
                File("/storage/$volume")
            }
            val volumeOk = runCatching {
                app.contentResolver.query(collection, projection, selection, selectionArgs, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                    val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    val relCol = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                    val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                    val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                    val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                    while (cursor.moveToNext()) {
                        val id = if (idCol >= 0 && !cursor.isNull(idCol)) cursor.getLong(idCol) else -1L
                        val absRaw = if (dataCol >= 0 && !cursor.isNull(dataCol)) cursor.getString(dataCol) else null
                        val relDirRaw = if (relCol >= 0 && !cursor.isNull(relCol)) cursor.getString(relCol) else null
                        val displayName = if (nameCol >= 0 && !cursor.isNull(nameCol)) cursor.getString(nameCol) else null
                        val fullRel = resolveRelativePath(relDirRaw, displayName, absRaw) ?: continue
                        if (!shouldIncludeScannedPath(absRaw, fullRel, trashRoot)) continue
                        if (id >= 0L) {
                            contentUris[fullRel] = ContentUris.withAppendedId(collection, id).toString()
                        }
                        val fallbackAbs = File(rootDir, "$RELATIVE_PREFIX$fullRel").absolutePath
                        val absPath = absRaw?.takeIf { it.isNotBlank() } ?: fallbackAbs
                        val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                        val mtimeMs = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) * 1000L else 0L
                        val durationMs = if (durCol >= 0 && !cursor.isNull(durCol)) cursor.getLong(durCol).takeIf { it > 0L } else null
                        val ext = fullRel.substringAfterLast('.', "").lowercase().takeIf { it.isNotEmpty() }
                        found[fullRel] = LocalTrackRow(
                            relPath = fullRel,
                            trackId = "",
                            absPath = absPath,
                            sizeBytes = size,
                            mtimeMs = mtimeMs,
                            sha256 = null,
                            format = ext,
                            durationMs = durationMs,
                            isrc = null,
                            updatedAt = nowIso,
                            state = SpotikLocalTrackState.PRESENT,
                            missingScans = 0,
                            missingSince = null,
                        )
                    }
                    true
                } ?: false
            }.onFailure { err ->
                Log.w(TAG, "MediaStore scan failed volume=$volume: ${err.javaClass.simpleName}: ${err.message}")
            }.getOrDefault(false)
            if (volumeOk) anyVolumeSucceeded = true
        }

        val reconcileResult = libraryMutex.withLock {
            reconcileLocalTracks(
                store = store,
                found = found,
                nowIso = nowIso,
                mediaStoreQuerySucceeded = anyVolumeSucceeded,
                fileExistsOnDisk = { path ->
                    runCatching {
                        val f = File(path)
                        f.isFile && f.length() > 0L
                    }.getOrDefault(false)
                },
                contentUris = contentUris,
            )
        }

        if (reconcileResult.pathsToRescan.isNotEmpty()) {
            Log.i(TAG, "Requesting MediaScannerConnection.scanFile for ${reconcileResult.pathsToRescan.size} file(s)")
            runCatching {
                MediaScannerConnection.scanFile(
                    app,
                    reconcileResult.pathsToRescan.toTypedArray(),
                    null,
                    null,
                )
            }.onFailure { err ->
                Log.w(TAG, "MediaScannerConnection.scanFile failed: ${err.javaClass.simpleName}")
            }
        }

        reconcileResult.summary
    }

    /** Writes `.m3u8` files per manifest context into `filesDir/ponify/playlists/`. */
    suspend fun writeM3uPlaylists(
        context: Context,
        store: SpotikStore,
        libraryMutex: Mutex = PonifyRuntime.libraryMutex,
    ): List<String> = withContext(Dispatchers.IO) {
        val dir = PonifyRuntime.playlistsDir(context.applicationContext)
        val written = ArrayList<String>()
        val (tracks, localRows) = libraryMutex.withLock {
            store.loadTracks().filter { !it.deleted } to store.loadLocalTracks()
        }
        val byContext = LinkedHashMap<String, MutableList<Track>>()
        for (track in tracks) {
            for (ctx in track.contexts) {
                val key = ctx.trim()
                if (key.isNotEmpty()) {
                    byContext.getOrPut(key) { ArrayList() }.add(track)
                }
            }
        }
        runCatching {
            dir.mkdirs()
            for ((ctx, list) in byContext) {
                val safeName = ctx.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "playlist" }
                val file = File(dir, "$safeName.m3u8")
                val tmp = File(dir, ".$safeName.m3u8.tmp")
                tmp.writeText(buildM3u8Content(ctx, list, localRows))
                if (!tmp.renameTo(file)) {
                    tmp.copyTo(file, overwrite = true)
                    tmp.delete()
                }
                written += file.name
            }
        }.onFailure { err ->
            Log.w(TAG, "M3U generation failed: ${err.javaClass.simpleName}: ${err.message}")
        }
        written.sorted()
    }
}
