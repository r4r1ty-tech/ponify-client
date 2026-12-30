package com.varuna.rustify.ponify.download

import android.os.ParcelFileDescriptor
import android.util.Log
import com.kyant.taglib.Picture
import com.kyant.taglib.TagLib
import com.varuna.rustify.spotik.core.Track
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SpotikTagCover(val bytes: ByteArray, val mimeType: String) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SpotikTagCover) return false
        return mimeType == other.mimeType && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = 31 * bytes.contentHashCode() + mimeType.hashCode()
}

interface SpotikTagWriter {
    suspend fun writeTags(file: File, track: Track, cover: SpotikTagCover? = null): Boolean
}

object SpotikTagPlan {
    /**
     * TagLib property map written into the staging file before MediaStore publication:
     * `TITLE`, `ARTIST`, `ALBUM`, `ALBUMARTIST`, `ISRC`, `TRACKNUMBER`, `DISCNUMBER`,
     * `DATE`, `GENRE`, `LYRICS`.
     */
    fun build(track: Track): Map<String, Array<String>> = buildMap {
        track.title?.takeIf { it.isNotBlank() }?.let { put("TITLE", arrayOf(it)) }
        track.artists.filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let {
            put("ARTIST", it.toTypedArray())
        }
        track.album?.takeIf { it.isNotBlank() }?.let { put("ALBUM", arrayOf(it)) }
        (track.albumArtist?.takeIf { it.isNotBlank() } ?: track.artists.firstOrNull { it.isNotBlank() })
            ?.let { put("ALBUMARTIST", arrayOf(it)) }
        track.isrc?.takeIf { it.isNotBlank() }?.let { put("ISRC", arrayOf(it)) }
        track.trackNo?.takeIf { it > 0 }?.let { put("TRACKNUMBER", arrayOf(it.toString())) }
        track.discNo?.takeIf { it > 0 }?.let { put("DISCNUMBER", arrayOf(it.toString())) }
        track.releaseDate?.takeIf { it.isNotBlank() }?.let { put("DATE", arrayOf(it)) }
        track.genres?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }?.let {
            put("GENRE", it.toTypedArray())
        }
        track.lyrics?.takeIf { it.isNotBlank() }?.let { put("LYRICS", arrayOf(it)) }
    }
}

class AndroidSpotikTagWriter : SpotikTagWriter {
    override suspend fun writeTags(file: File, track: Track, cover: SpotikTagCover?): Boolean =
        withContext(Dispatchers.IO) {
            if (!file.isFile) return@withContext false
            try {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE).use { fd ->
                    val existing = TagLib.getMetadata(fd.duplicateAtStart(), readPictures = false)
                        ?.propertyMap
                        ?.let { HashMap(it) }
                        ?: HashMap()
                    for ((key, values) in SpotikTagPlan.build(track)) {
                        existing.keys.removeAll { it.equals(key, ignoreCase = true) }
                        existing[key] = values
                    }
                    if (!TagLib.savePropertyMap(fd.duplicateAtStart(), existing)) {
                        Log.w(TAG, "TagLib could not save metadata for ${file.name}")
                        return@use false
                    }
                    if (cover != null) {
                        val pictures = TagLib.getPictures(fd.duplicateAtStart()).filterNotNull()
                            .filterNot { it.pictureType == "Front Cover" }
                            .toMutableList()
                        pictures += Picture(cover.bytes, "Ponify cover", "Front Cover", cover.mimeType)
                        if (!TagLib.savePictures(fd.duplicateAtStart(), pictures.toTypedArray())) {
                            Log.w(TAG, "TagLib could not save cover for ${file.name}")
                            return@use false
                        }
                    }
                    true
                }
            } catch (error: Exception) {
                Log.w(TAG, "tag writer failed for ${file.name}", error)
                false
            }
        }

    private companion object {
        const val TAG = "PonifyDownload"
    }
}
