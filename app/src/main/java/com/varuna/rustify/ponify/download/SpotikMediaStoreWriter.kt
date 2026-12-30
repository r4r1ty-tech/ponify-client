package com.varuna.rustify.ponify.download

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.varuna.rustify.spotik.core.Track
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SpotikPublishPlan(
    val relativeDir: String,
    val displayName: String,
    val relativePath: String,
    val mimeType: String,
    val format: String,
)

data class SpotikPublishedFile(
    val trackId: String,
    val relativePath: String,
    val relativeDir: String,
    val displayName: String,
    val absolutePath: String,
    val contentUri: String?,
    val mediaStoreId: Long?,
    val volumeName: String,
    val sizeBytes: Long,
)

sealed interface SpotikPublishOutcome {
    data class Written(val file: SpotikPublishedFile) : SpotikPublishOutcome
    data object PermissionRequired : SpotikPublishOutcome
    data class Failed(val reason: String) : SpotikPublishOutcome
}

interface SpotikMediaStoreWriter {
    suspend fun cleanupPending()
    suspend fun publish(
        track: Track,
        stagingFile: File,
        format: String,
        volumeName: String = DEFAULT_VOLUME,
    ): SpotikPublishOutcome
    suspend fun deleteOwnedTrack(localUri: String?): Boolean

    companion object {
        const val DEFAULT_VOLUME = "external_primary"
    }
}

/** Pure ownership check for MediaStore rows. */
object SpotikMediaStorePolicy {
    fun isOwned(owner: String?, packageName: String): Boolean =
        !owner.isNullOrBlank() && owner == packageName
}

/** One cleanup per process/worker batch; avoids deleting a parallel worker's active pending row. */
internal class SpotikPendingCleanupGate {
    @Volatile
    private var claimed = false

    @Synchronized
    fun claim(): Boolean {
        if (claimed) return false
        claimed = true
        return true
    }
}

/** Pure path/name/mime planning for `Music/Ponify/<album_artist>/<album>/<file>`. */
object SpotikMediaStorePlanner {
    const val MUSIC_PONIFY_DIR = "Music/Ponify/"

    fun plan(track: Track, format: String): SpotikPublishPlan {
        val ext = normalizeExtension(format).ifEmpty { "bin" }
        val artist = SpotikPaths.sanitizePathSegment(
            track.albumArtist?.takeIf { it.isNotBlank() }
                ?: track.artists.firstOrNull { it.isNotBlank() }
                ?: SPOTIK_UNKNOWN
        )
        val album = SpotikPaths.sanitizePathSegment(track.album?.takeIf { it.isNotBlank() } ?: SPOTIK_UNKNOWN)
        val title = SpotikPaths.sanitizePathSegment(track.title?.takeIf { it.isNotBlank() } ?: SPOTIK_UNKNOWN)
        val extensionBytes = ext.toByteArray(Charsets.UTF_8).size + 1
        val maxBaseBytes = (SpotikPaths.MAX_SEGMENT_BYTES - extensionBytes).coerceAtLeast(1)
        val base = SpotikPaths.truncateUtf8(title, maxBaseBytes).trim().trim('.').ifEmpty { SPOTIK_UNKNOWN }
        val displayName = "$base.$ext"
        val relativeDir = "$MUSIC_PONIFY_DIR$artist/$album/"
        val relativePath = SpotikPaths.joinPath(artist, album, displayName)
        return SpotikPublishPlan(
            relativeDir = relativeDir,
            displayName = displayName,
            relativePath = relativePath,
            mimeType = mimeTypeFor(ext),
            format = ext,
        )
    }

    fun normalizeExtension(format: String): String =
        format.trim().lowercase(Locale.ROOT).removePrefix(".")
            .let {
                when (it) {
                    "wave" -> "wav"
                    "alac" -> "m4a"
                    else -> it
                }
            }

    fun mimeTypeFor(format: String): String = when (normalizeExtension(format)) {
        "flac" -> "audio/flac"
        "mp3" -> "audio/mpeg"
        "opus", "ogg", "oga", "vorbis" -> "audio/ogg"
        "m4a", "mp4", "aac", "alac" -> "audio/mp4"
        "wav" -> "audio/wav"
        "aiff", "aif" -> "audio/aiff"
        else -> "audio/${normalizeExtension(format).ifEmpty { "mpeg" }}"
    }

    private const val SPOTIK_UNKNOWN = "Unknown"
}

class AndroidSpotikMediaStoreWriter(
    private val context: Context,
) : SpotikMediaStoreWriter {
    private val appContext = context.applicationContext
    private val cleanupGate = SpotikPendingCleanupGate()

    override suspend fun cleanupPending() = withContext(Dispatchers.IO) {
        if (!cleanupGate.claim()) return@withContext
        val volumes = runCatching { MediaStore.getExternalVolumeNames(appContext) }
            .getOrDefault(emptySet())
            .ifEmpty { setOf(MediaStore.VOLUME_EXTERNAL_PRIMARY) }
        for (volume in volumes) {
            try {
                val collection = MediaStore.Audio.Media.getContentUri(volume)
                val selection = "${MediaStore.MediaColumns.IS_PENDING} = 1 AND " +
                    "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND " +
                    "${MediaStore.MediaColumns.OWNER_PACKAGE_NAME} = ?"
                appContext.contentResolver.delete(
                    collection,
                    selection,
                    arrayOf("${SpotikMediaStorePlanner.MUSIC_PONIFY_DIR}%", appContext.packageName),
                )
            } catch (error: Exception) {
                Log.w(TAG, "could not clean pending MediaStore rows", error)
            }
        }
        Unit
    }

    override suspend fun publish(
        track: Track,
        stagingFile: File,
        format: String,
        volumeName: String,
    ): SpotikPublishOutcome = withContext(Dispatchers.IO) {
        if (!stagingFile.isFile || stagingFile.length() <= 0L) {
            return@withContext SpotikPublishOutcome.Failed("empty_file")
        }
        val plan = SpotikMediaStorePlanner.plan(track, format)
        val targetVolume = volumeName.takeIf { it.isNotBlank() } ?: MediaStore.VOLUME_EXTERNAL_PRIMARY
        val collection = MediaStore.Audio.Media.getContentUri(targetVolume)
        val resolver = appContext.contentResolver
        var existingId: Long? = null
        var owned = false
        try {
            resolver.query(
                collection,
                arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.MediaColumns.OWNER_PACKAGE_NAME,
                ),
                "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
                arrayOf(plan.relativeDir, plan.displayName),
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    existingId = cursor.getLong(0)
                    val owner = cursor.getString(1)
                    owned = SpotikMediaStorePolicy.isOwned(owner, appContext.packageName)
                }
            }
        } catch (error: Exception) {
            Log.w(TAG, "MediaStore lookup failed", error)
            return@withContext SpotikPublishOutcome.Failed("media_store_lookup_failed")
        }
        if (existingId != null && !owned) {
            return@withContext SpotikPublishOutcome.PermissionRequired
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, plan.displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, plan.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, plan.relativeDir)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            put(MediaStore.Audio.Media.TITLE, track.title.orEmpty())
            put(MediaStore.Audio.Media.ARTIST, track.artists.joinToString(", "))
            put(MediaStore.Audio.Media.ALBUM, track.album.orEmpty())
            put(MediaStore.Audio.Media.ALBUM_ARTIST, track.albumArtist ?: track.artists.firstOrNull().orEmpty())
            track.trackNo?.let { put(MediaStore.Audio.Media.TRACK, it) }
            track.releaseDate?.take(4)?.toIntOrNull()?.let { put(MediaStore.Audio.Media.YEAR, it) }
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
        }
        var inserted = false
        val uri: Uri? = try {
            val id = existingId
            if (id != null) {
                val target = ContentUris.withAppendedId(collection, id)
                resolver.update(target, values, null, null)
                target
            } else {
                inserted = true
                resolver.insert(collection, values)
            }
        } catch (error: Exception) {
            Log.w(TAG, "MediaStore insert/update failed", error)
            null
        }
        if (uri == null) {
            return@withContext SpotikPublishOutcome.Failed("media_store_write_failed")
        }
        try {
            val stream = resolver.openOutputStream(uri, "w")
                ?: throw IllegalStateException("no output stream")
            stream.use { output ->
                stagingFile.inputStream().use { input -> input.copyTo(output, 64 * 1024) }
                output.flush()
            }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
        } catch (error: Exception) {
            Log.w(TAG, "writing MediaStore file failed", error)
            try {
                if (inserted) {
                    resolver.delete(uri, null, null)
                } else {
                    resolver.update(
                        uri,
                        ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                        null,
                        null,
                    )
                }
            } catch (_: Exception) {
                // Best effort cleanup of the failed publication.
            }
            return@withContext SpotikPublishOutcome.Failed("media_store_write_failed")
        }
        val id = existingId ?: runCatching { ContentUris.parseId(uri) }.getOrNull()
        val root = if (targetVolume == MediaStore.VOLUME_EXTERNAL_PRIMARY) {
            Environment.getExternalStorageDirectory()?.absolutePath ?: "/storage/emulated/0"
        } else {
            "/storage/$targetVolume"
        }
        return@withContext SpotikPublishOutcome.Written(
            SpotikPublishedFile(
                trackId = track.id,
                relativePath = plan.relativePath,
                relativeDir = plan.relativeDir,
                displayName = plan.displayName,
                absolutePath = "$root/${plan.relativeDir}${plan.displayName}",
                contentUri = uri.toString(),
                mediaStoreId = id,
                volumeName = targetVolume,
                sizeBytes = stagingFile.length(),
            )
        )
    }

    override suspend fun deleteOwnedTrack(localUri: String?): Boolean = withContext(Dispatchers.IO) {
        if (localUri.isNullOrBlank()) return@withContext false
        try {
            val uri = Uri.parse(localUri)
            val owner = appContext.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.OWNER_PACKAGE_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
            if (!SpotikMediaStorePolicy.isOwned(owner, appContext.packageName)) {
                Log.w(TAG, "refusing to delete a foreign MediaStore row")
                return@withContext false
            }
            appContext.contentResolver.delete(uri, null, null) > 0
        } catch (error: Exception) {
            Log.w(TAG, "could not delete old owned track", error)
            false
        }
    }

    private companion object {
        const val TAG = "PonifyDownload"
    }
}
