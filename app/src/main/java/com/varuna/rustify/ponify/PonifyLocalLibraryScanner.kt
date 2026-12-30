package com.varuna.rustify.ponify

import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.varuna.rustify.ponify.download.SpotikLocalTrackState
import com.varuna.rustify.ponify.download.SpotikMediaStorePlanner
import com.varuna.rustify.spotik.core.LocalTrackRow
import com.varuna.rustify.spotik.core.SpotikStore
import com.varuna.rustify.spotik.core.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant

data class PonifyScanSummary(
    val scannedCount: Int,
    val presentCount: Int,
    val missingCount: Int,
)

/**
 * Scans MediaStore `Music/Ponify/` (excluding `filesDir/ponify/trash/`), updates `local_tracks`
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

        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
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
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
        val selectionArgs = arrayOf("$RELATIVE_PREFIX%")

        runCatching {
            app.contentResolver.query(collection, projection, selection, selectionArgs, null)?.use { cursor ->
                val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                val relCol = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                while (cursor.moveToNext()) {
                    val absRaw = if (dataCol >= 0 && !cursor.isNull(dataCol)) cursor.getString(dataCol) else null
                    val relDirRaw = if (relCol >= 0 && !cursor.isNull(relCol)) cursor.getString(relCol) else null
                    val displayName = if (nameCol >= 0 && !cursor.isNull(nameCol)) cursor.getString(nameCol) else null
                    if (relDirRaw.isNullOrBlank() || displayName.isNullOrBlank()) continue
                    val fullRel = (relDirRaw.removePrefix(RELATIVE_PREFIX).trim('/') + "/" + displayName).trim('/')
                    if (!shouldIncludeScannedPath(absRaw, fullRel, trashRoot)) continue
                    val fallbackAbs = File(
                        Environment.getExternalStorageDirectory(),
                        "$RELATIVE_PREFIX$fullRel",
                    ).absolutePath
                    val absPath = absRaw?.takeIf { it.isNotBlank() } ?: fallbackAbs
                    val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                    val mtimeMs = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) * 1000L else 0L
                    val durationMs = if (durCol >= 0 && !cursor.isNull(durCol)) cursor.getLong(durCol).takeIf { it > 0L } else null
                    val ext = displayName.substringAfterLast('.', "").lowercase().takeIf { it.isNotEmpty() }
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
            }
        }.onFailure { err ->
            Log.w(TAG, "MediaStore scan failed: ${err.javaClass.simpleName}: ${err.message}")
        }

        libraryMutex.withLock {
            val existing = store.loadLocalTracks()
            val tracksByPath = store.loadTracks()
                .filter { !it.deleted && !it.path.isNullOrBlank() }
                .associateBy { it.path!! }

            for ((rel, row) in found) {
                val prev = existing[rel]
                if (prev?.state == SpotikLocalTrackState.TRASHED) continue
                val trackId = prev?.trackId?.takeIf { it.isNotBlank() } ?: tracksByPath[rel]?.id.orEmpty()
                store.upsertLocalTrack(
                    row.copy(
                        trackId = trackId,
                        sha256 = prev?.sha256 ?: tracksByPath[rel]?.sha256,
                        isrc = prev?.isrc ?: tracksByPath[rel]?.isrc,
                    )
                )
            }

            var missing = 0
            for ((rel, prev) in existing) {
                if (rel in found || prev.state == SpotikLocalTrackState.TRASHED) continue
                missing++
                store.upsertLocalTrack(
                    prev.copy(
                        state = SpotikLocalTrackState.MISSING,
                        missingScans = prev.missingScans + 1,
                        missingSince = prev.missingSince ?: nowIso,
                        updatedAt = nowIso,
                    )
                )
            }
            PonifyScanSummary(
                scannedCount = found.size,
                presentCount = found.size,
                missingCount = missing,
            )
        }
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
