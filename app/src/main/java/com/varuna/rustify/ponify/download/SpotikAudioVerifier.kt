package com.varuna.rustify.ponify.download

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.ParcelFileDescriptor
import android.util.Log
import com.kyant.taglib.TagLib
import com.varuna.rustify.spotik.core.Track
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SpotikProbedAudio(
    val format: String,
    val codec: String?,
    val durationMs: Long,
)

interface SpotikAudioProbe {
    suspend fun probe(file: File): SpotikProbedAudio?
}

interface SpotikAudioDecoder {
    suspend fun decodeFully(file: File): Boolean
}

data class SpotikAudioInfo(
    val format: String,
    val codec: String?,
    val durationMs: Long,
    val lossy: Boolean,
    val sha256: String,
    val sizeBytes: Long,
)

data class SpotikVerificationResult(
    val ok: Boolean,
    val info: SpotikAudioInfo? = null,
    val errorCode: String? = null,
) {
    companion object {
        fun failure(code: String, info: SpotikAudioInfo? = null) =
            SpotikVerificationResult(ok = false, info = info, errorCode = code)

        fun success(info: SpotikAudioInfo) = SpotikVerificationResult(ok = true, info = info)
    }
}

/** Verifies downloaded audio with format/duration/decode/sha256 policy before MediaStore publication. */
class SpotikAudioVerifier(
    private val probe: SpotikAudioProbe = AndroidSpotikAudioProbe(),
    private val decoder: SpotikAudioDecoder = AndroidSpotikAudioDecoder(),
) {
    suspend fun verify(
        track: Track,
        recipe: RecipeDto,
        result: DownloadResult,
        pinned: PinnedRecipe? = null,
        quality: PonifyDownloadQuality = PonifyDownloadQuality.LOSSLESS_ONLY,
    ): SpotikVerificationResult = withContext(Dispatchers.IO) {
        val file = result.stagingFile
        if (!file.isFile || file.length() <= 0L) {
            return@withContext SpotikVerificationResult.failure("decode_failed")
        }
        val probed = probe.probe(file)
            ?: return@withContext SpotikVerificationResult.failure("decode_failed")
        if (!decoder.decodeFully(file)) {
            return@withContext SpotikVerificationResult.failure("decode_failed")
        }
        val sha = SpotikDigest.sha256(file)
            ?: return@withContext SpotikVerificationResult.failure("decode_failed")
        val size = file.length()
        val lossy = SpotikDownloadPolicy.isLossyFormat(probed.format) ||
            recipe.normalize().type == "youtube"
        val info = SpotikAudioInfo(
            format = probed.format,
            codec = probed.codec,
            durationMs = probed.durationMs,
            lossy = lossy,
            sha256 = sha,
            sizeBytes = size,
        )
        if (result.format.isNotBlank() &&
            !SpotikDownloadPolicy.formatMatches(result.format, info.format, info.codec)
        ) {
            return@withContext SpotikVerificationResult.failure("format_mismatch", info)
        }
        val policyError = SpotikDownloadPolicy.checkAfterVerify(
            track = track,
            recipe = recipe,
            actualFormat = info.format,
            actualCodec = info.codec,
            actualLossy = info.lossy,
            quality = quality,
        )
        if (policyError != null) {
            return@withContext SpotikVerificationResult.failure(policyError, info)
        }
        val expectedDuration = track.durationMs
        if (expectedDuration != null && expectedDuration > 0L &&
            kotlin.math.abs(info.durationMs - expectedDuration) > DURATION_TOLERANCE_MS
        ) {
            Log.w(
                TAG,
                "duration_mismatch track=${track.id} actualMs=${info.durationMs} expectedMs=$expectedDuration",
            )
            return@withContext SpotikVerificationResult.failure("duration_mismatch", info)
        }
        when (val contract = SpotikDownloadPolicy.expectedContract(track, pinned, info.format, info.codec, quality)) {
            SpotikExpectedContract.RejectFormat ->
                SpotikVerificationResult.failure("format_mismatch", info)
            is SpotikExpectedContract.Strict -> {
                val expectedSize = contract.sizeBytes
                val expectedSha = contract.sha256
                when {
                    expectedSize != null && expectedSize != info.sizeBytes ->
                        SpotikVerificationResult.failure("size_mismatch", info)
                    expectedSha != null && !expectedSha.equals(info.sha256, ignoreCase = true) ->
                        SpotikVerificationResult.failure("sha_mismatch", info)
                    else -> SpotikVerificationResult.success(info)
                }
            }
            SpotikExpectedContract.None -> SpotikVerificationResult.success(info)
        }
    }

    companion object {
        private const val TAG = "PonifyDownload"
        const val DURATION_TOLERANCE_MS = 3_000L
    }
}

/**
 * Android probe: actual container/codec via header magic + MediaExtractor; duration prefers
 * MediaExtractor -> MediaMetadataRetriever -> TagLib.
 *
 * IMPORTANT: `TagLib.getAudioProperties().length` is already in **milliseconds** in `taglib:1.0.6`
 * (do NOT multiply by 1000).
 */
class AndroidSpotikAudioProbe : SpotikAudioProbe {
    override suspend fun probe(file: File): SpotikProbedAudio? = withContext(Dispatchers.IO) {
        if (!file.isFile) return@withContext null
        val magic = SpotikAudioFormatDetector.detectMagic(file)
        val extracted = extractFromContainer(file)
        val format = when {
            magic == "m4a" && extracted?.codec == "alac" -> "alac"
            magic == "m4a" -> "m4a"
            magic != null -> magic
            else -> extracted?.format
        } ?: return@withContext null
        val codec = extracted?.codec ?: codecFor(format, null)
        // TagLib.AudioProperties.length is reported in milliseconds — preserve without * 1000L!
        val taglibDurationMs = runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                val props = TagLib.getAudioProperties(fd.detachFd())
                props?.length?.toLong()?.takeIf { it > 0L }
            }
        }.getOrNull()
        val retrieverDurationMs = retrieverDurationMs(file)
        val durationMs = extracted?.durationMs?.takeIf { it > 0L }
            ?: retrieverDurationMs?.takeIf { it > 0L }
            ?: taglibDurationMs
            ?: return@withContext null
        SpotikProbedAudio(format = format, codec = codec, durationMs = durationMs)
    }

    private fun extractFromContainer(file: File): ContainerProbe? {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            for (index in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(index)
                val mime = candidate.getString(MediaFormat.KEY_MIME).orEmpty()
                if (!mime.startsWith("audio/")) continue
                val codec = codecFromMime(mime)
                val format = formatFromMime(mime, codec)
                val durationUs = if (candidate.containsKey(MediaFormat.KEY_DURATION)) {
                    candidate.getLong(MediaFormat.KEY_DURATION)
                } else 0L
                return ContainerProbe(format, codec, durationUs / 1000L)
            }
        } catch (error: Exception) {
            Log.w(TAG, "MediaExtractor could not identify staged audio", error)
        } finally {
            try {
                extractor.release()
            } catch (_: Exception) {
                // Best effort release.
            }
        }
        return null
    }

    private fun retrieverDurationMs(file: File): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (error: Exception) {
            Log.w(TAG, "MediaMetadataRetriever failed for staged file", error)
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Best effort cleanup of the platform retriever.
            }
        }
    }

    private fun codecFromMime(mime: String): String? =
        when (mime.substringBefore(';').trim().lowercase(Locale.ROOT)) {
            "audio/flac" -> "flac"
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/opus" -> "opus"
            "audio/vorbis" -> "vorbis"
            "audio/mp4a-latm" -> "aac"
            "audio/alac" -> "alac"
            "audio/raw", "audio/pcm" -> "pcm"
            "audio/aac" -> "aac"
            "audio/aiff" -> "aiff"
            else -> null
        }

    private fun formatFromMime(mime: String, codec: String?): String =
        when (mime.substringBefore(';').trim().lowercase(Locale.ROOT)) {
            "audio/flac" -> "flac"
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/opus" -> "opus"
            "audio/vorbis", "audio/ogg" -> "ogg"
            "audio/mp4a-latm", "audio/alac" -> "m4a"
            "audio/aac" -> "aac"
            "audio/raw", "audio/pcm" -> "wav"
            "audio/aiff" -> "aiff"
            else -> codec ?: mime.substringAfter('/', "unknown")
        }

    private fun codecFor(format: String, mime: String?): String? = when (format) {
        "flac", "mp3", "opus", "aac", "alac", "wav", "aiff" -> format
        "ogg", "oga" -> if (mime?.contains("opus", ignoreCase = true) == true) "opus" else "vorbis"
        "m4a", "mp4" -> "aac"
        else -> mime?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
    }

    private data class ContainerProbe(
        val format: String,
        val codec: String?,
        val durationMs: Long,
    )

    private companion object {
        const val TAG = "PonifyDownload"
    }
}

/** Full audio decode pass through Android MediaExtractor/MediaCodec. */
class AndroidSpotikAudioDecoder : SpotikAudioDecoder {
    override suspend fun decodeFully(file: File): Boolean = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(index)
                val mime = candidate.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    trackIndex = index
                    format = candidate
                    break
                }
            }
            if (trackIndex < 0 || format == null) return@withContext false
            extractor.selectTrack(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext false
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var idlePolls = 0
            while (!outputDone) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(10_000L)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                        val sampleSize = if (inputBuffer == null) -1 else extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outputIndex = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outputIndex >= 0 -> {
                        codec.releaseOutputBuffer(outputIndex, false)
                        idlePolls = 0
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> idlePolls = 0
                    else -> {
                        idlePolls++
                        if (idlePolls > MAX_IDLE_POLLS) return@withContext false
                    }
                }
            }
            true
        } catch (error: Exception) {
            Log.w(TAG, "full decode failed", error)
            false
        } finally {
            try {
                codec?.stop()
            } catch (_: Exception) {
                // Decoder may already be stopped after an error.
            }
            try {
                codec?.release()
            } catch (_: Exception) {
                // Best effort release.
            }
            try {
                extractor.release()
            } catch (_: Exception) {
                // Best effort release.
            }
        }
    }

    private companion object {
        const val TAG = "PonifyDownload"
        const val MAX_IDLE_POLLS = 500
    }
}
