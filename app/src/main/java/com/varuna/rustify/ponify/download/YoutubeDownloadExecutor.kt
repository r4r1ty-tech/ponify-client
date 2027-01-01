package com.varuna.rustify.ponify.download

import android.content.Context
import android.net.Uri
import android.util.Log
import com.varuna.rustify.audio.AudioSourceRegistry
import com.varuna.rustify.audio.DownloadFormat
import com.varuna.rustify.audio.InnertubeAudioSource
import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.bridge.TrackRef
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import androidx.annotation.OptIn
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.muxer.BufferInfo
import androidx.media3.muxer.OggMuxer
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NewPipeRequest
import org.schabi.newpipe.extractor.downloader.Response as NewPipeResponse
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.StreamInfo

/** Pure selection/extraction helpers for YouTube recipes (unit-testable without network). */
object YoutubeRecipeSupport {
    private val VIDEO_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")
    private const val ISO_DURATION_TOLERANCE_MS = 3_000L
    val ITAG_ORDER = listOf(251, 140, 250, 139)

    fun videoId(recipe: RecipeDto): String? {
        val normalized = recipe.normalize()
        normalized.videoId?.takeIf { VIDEO_ID_REGEX.matches(it) }?.let { return it }
        val url = normalized.url?.toHttpUrlOrNull() ?: return null
        if (url.host.endsWith("youtu.be")) {
            return url.pathSegments.firstOrNull()?.takeIf { VIDEO_ID_REGEX.matches(it) }
        }
        if (url.host.lowercase(Locale.ROOT).let { it == "youtube.com" || it.endsWith(".youtube.com") }) {
            url.queryParameter("v")?.takeIf { VIDEO_ID_REGEX.matches(it) }?.let { return it }
            val first = url.pathSegments.firstOrNull()?.lowercase(Locale.ROOT)
            if (first == "shorts" || first == "embed" || first == "v" || first == "live") {
                return url.pathSegments.getOrNull(1)?.takeIf { VIDEO_ID_REGEX.matches(it) }
            }
        }
        return null
    }

    fun watchUrl(videoId: String): String = "https://www.youtube.com/watch?v=$videoId"

    /** Itag 251 (Opus) preferred, then 140 (AAC), then 250/139. */
    fun selectItag(available: Collection<Int>): Int? =
        ITAG_ORDER.firstOrNull { it in available }

    fun durationMatches(expectedMs: Long?, actualMs: Long?): Boolean {
        if (expectedMs == null || expectedMs <= 0L || actualMs == null || actualMs <= 0L) return true
        return kotlin.math.abs(expectedMs - actualMs) <= ISO_DURATION_TOLERANCE_MS
    }

    fun formatForItag(itag: Int): String = if (itag == 251 || itag == 250) "opus" else "m4a"
    fun extensionForItag(itag: Int): String = if (itag == 251 || itag == 250) "opus" else "m4a"
}

/** OkHttp-backed Downloader for NewPipeExtractor with HTTPS-only system-trust client. */
class NewPipeOkHttpDownloader(
    private val client: OkHttpClient,
    private val activeExtractionCalls: ConcurrentHashMap<String, MutableSet<Call>>? = null,
    private val currentJobId: ThreadLocal<String?>? = null,
) : Downloader() {
    override fun execute(request: NewPipeRequest): NewPipeResponse {
        val method = request.httpMethod().uppercase(Locale.ROOT)
        val builder = Request.Builder().url(request.url())
        for ((name, values) in request.headers()) {
            builder.removeHeader(name)
            values.forEach { value -> builder.addHeader(name, value) }
        }
        val contentType = request.headers()["Content-Type"]?.firstOrNull()?.toMediaTypeOrNull()
        if (method == "GET") {
            builder.get()
        } else if (method == "HEAD") {
            builder.head()
        } else {
            val body = request.dataToSend()?.toRequestBody(contentType)
                ?: ByteArray(0).toRequestBody(contentType)
            builder.method(method, body)
        }
        val call = client.newCall(builder.build())
        val jobId = currentJobId?.get()
        val jobCalls = if (jobId != null && activeExtractionCalls != null) {
            activeExtractionCalls.computeIfAbsent(jobId) { ConcurrentHashMap.newKeySet() }.also {
                it.add(call)
            }
        } else {
            null
        }
        return try {
            call.execute().use { response ->
                val headers = response.headers.toMultimap()
                val body = response.body.string()
                NewPipeResponse(
                    response.code,
                    response.message,
                    headers,
                    body,
                    response.request.url.toString(),
                )
            }
        } finally {
            jobCalls?.remove(call)
        }
    }
}

/** @UnstableApi remux of WebM/Opus (itag 251/250) into Ogg/Opus for TagLib/MediaStore/player. */
@OptIn(UnstableApi::class)
object YoutubeOpusRemuxer {
    private const val TAG = "PonifyDownload"

    fun remuxWebmToOgg(webm: File, ogg: File): Boolean {
        if (!webm.isFile || webm.length() <= 0L) return false
        val datasource = FileDataSource()
        var output: FileOutputStream? = null
        var extractor: MatroskaExtractor? = null
        var muxer: OggMuxer? = null
        return try {
            val dataSpec = DataSpec.Builder().setUri(Uri.fromFile(webm)).build()
            datasource.open(dataSpec)
            output = FileOutputStream(ogg)
            val activeMuxer = OggMuxer.Builder(output.channel).setVendorString("Ponify").build()
            muxer = activeMuxer
            val activeExtractor = MatroskaExtractor()
            extractor = activeExtractor
            var input = DefaultExtractorInput(datasource, 0L, webm.length())
            activeExtractor.init(object : ExtractorOutput {
                override fun track(id: Int, type: Int): TrackOutput = object : TrackOutput {
                    private var muxerTrack = -1
                    private var sampleSize = 0
                    private val buffer = ParsableByteArray()

                    override fun format(format: Format) {
                        val mime = format.sampleMimeType
                        if (muxerTrack < 0 && (mime == MimeTypes.AUDIO_OPUS ||
                                mime?.startsWith("audio/") == true)
                        ) {
                            muxerTrack = activeMuxer.addTrack(format)
                        }
                    }

                    override fun sampleData(
                        input: DataReader,
                        length: Int,
                        allowEndOfInput: Boolean,
                        sampleDataPart: Int,
                    ): Int {
                        if (length <= 0) return 0
                        buffer.ensureCapacity(sampleSize + length)
                        val read = input.read(buffer.data, sampleSize, length)
                        if (read > 0) sampleSize += read
                        return read
                    }

                    override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
                        if (length <= 0) return
                        buffer.ensureCapacity(sampleSize + length)
                        data.readBytes(buffer.data, sampleSize, length)
                        sampleSize += length
                    }

                    override fun sampleMetadata(
                        timeUs: Long,
                        flags: Int,
                        size: Int,
                        offset: Int,
                        cryptoData: TrackOutput.CryptoData?,
                    ) {
                        if (muxerTrack >= 0 && size > 0 && offset + size <= buffer.data.size) {
                            val bytes = buffer.data.copyOfRange(offset, offset + size)
                            activeMuxer.writeSampleData(
                                muxerTrack,
                                ByteBuffer.wrap(bytes),
                                BufferInfo(timeUs, size, flags),
                            )
                        }
                        sampleSize = 0
                    }
                }

                override fun endTracks() = Unit
                override fun seekMap(seekMap: SeekMap) = Unit
            })
            val positionHolder = PositionHolder()
            while (true) {
                val result = activeExtractor.read(input, positionHolder)
                if (result == Extractor.RESULT_END_OF_INPUT) break
                if (result == Extractor.RESULT_SEEK) {
                    try {
                        datasource.close()
                    } catch (_: Exception) {
                        // Reopen below.
                    }
                    val seekSpec = DataSpec.Builder()
                        .setUri(Uri.fromFile(webm))
                        .setPosition(positionHolder.position)
                        .build()
                    datasource.open(seekSpec)
                    input = DefaultExtractorInput(datasource, positionHolder.position, webm.length())
                }
            }
            activeExtractor.release()
            extractor = null
            activeMuxer.close()
            muxer = null
            true
        } catch (error: Exception) {
            Log.w(TAG, "YouTube Opus remux failed", error)
            quietly { ogg.delete() }
            false
        } finally {
            quietly { extractor?.release() }
            quietly { muxer?.close() }
            quietly { datasource.close() }
            quietly { output?.close() }
        }
    }

    private inline fun quietly(block: () -> Unit) {
        try {
            block()
        } catch (_: Exception) {
            // Best-effort cleanup.
        }
    }
}

internal data class YoutubeAudioStream(val itag: Int, val url: String)

/** Testable seam over NewPipe stream extraction. */
internal fun interface YoutubeExtractor {
    suspend fun extract(videoId: String): List<YoutubeAudioStream>
}

@Suppress("DEPRECATION")
internal class NewPipeYoutubeExtractor(
    private val client: OkHttpClient,
    private val activeExtractionCalls: ConcurrentHashMap<String, MutableSet<Call>> = ConcurrentHashMap(),
    private val extractionTimeoutMs: Long = DEFAULT_EXTRACTION_TIMEOUT_MS,
) : YoutubeExtractor {
    private val initLock = Any()
    @Volatile
    private var initialized = false
    private val currentJobId = ThreadLocal<String?>()

    private fun ensureInit() {
        if (initialized) return
        synchronized(initLock) {
            if (!initialized) {
                NewPipe.init(
                    NewPipeOkHttpDownloader(client, activeExtractionCalls, currentJobId),
                    Localization("en", "US"),
                )
                initialized = true
            }
        }
    }

    override suspend fun extract(videoId: String): List<YoutubeAudioStream> =
        extractForJob(jobId = videoId, videoId = videoId)

    suspend fun extractForJob(jobId: String, videoId: String): List<YoutubeAudioStream> =
        withTimeout(extractionTimeoutMs) {
            withContext(Dispatchers.IO) {
                ensureInit()
                currentJobId.set(jobId)
                try {
                    val info = StreamInfo.getInfo(ServiceList.YouTube, YoutubeRecipeSupport.watchUrl(videoId))
                    info.audioStreams.orEmpty()
                        .filter { !it.url.isNullOrBlank() }
                        .map { YoutubeAudioStream(it.itag, it.url.orEmpty()) }
                } finally {
                    currentJobId.remove()
                    activeExtractionCalls.remove(jobId)
                }
            }
        }

    fun cancelJob(jobId: String) {
        activeExtractionCalls.remove(jobId)?.forEach { call ->
            runCatching { call.cancel() }
        }
    }

    companion object {
        const val DEFAULT_EXTRACTION_TIMEOUT_MS = 35_000L
    }
}

/** Pure mapping of extraction/media failures into retry/manual outcomes (unit-testable). */
object YoutubeOutcomeMapper {
    fun fromExtractionError(error: Throwable, backoffMs: Long): DownloadOutcome = when (error) {
        is ReCaptchaException -> DownloadOutcome.Retry("youtube_rate_limited", backoffMs)
        is ExtractionException -> {
            val message = error.message.orEmpty().lowercase(Locale.ROOT)
            when {
                error.javaClass.simpleName.contains("Bot", ignoreCase = true) ||
                    "429" in message || "403" in message || "bot" in message || "sign in" in message ->
                    DownloadOutcome.Retry("youtube_rate_limited", backoffMs)
                "not found" in message || "404" in message || "video unavailable" in message ||
                    "does not exist" in message ->
                    DownloadOutcome.NeedsManual("youtube_not_found")
                else -> DownloadOutcome.NeedsManual("youtube_unavailable")
            }
        }
        is IOException -> DownloadOutcome.Retry("network_error", backoffMs)
        else -> DownloadOutcome.NeedsManual("youtube_unavailable")
    }

    fun fromHttpStatus(code: Int, backoffMs: Long): DownloadOutcome = when {
        code == 403 || code == 429 -> DownloadOutcome.Retry("youtube_rate_limited", backoffMs)
        code == 404 || code == 410 -> DownloadOutcome.NeedsManual("youtube_not_found")
        code >= 500 -> DownloadOutcome.Retry("http_$code", backoffMs)
        else -> DownloadOutcome.Failed("http_$code")
    }
}

/**
 * YouTube downloader: NewPipeExtractor v0.27.2 + OkHttp media download +
 * Ogg/Opus remux (Media3 [OggMuxer]) for itag 251/250, with AAC (itag 140) fallback.
 */
@Suppress("DEPRECATION")
class YoutubeDownloadExecutor internal constructor(
    private val client: OkHttpClient,
    private val backoffMs: Long = 30_000L,
    private val extractor: YoutubeExtractor = NewPipeYoutubeExtractor(client),
    private val remuxer: (File, File) -> Boolean = YoutubeOpusRemuxer::remuxWebmToOgg,
    private val context: Context? = null,
) : SpotikDownloadExecutor {
    override val type: String = "youtube"

    constructor() : this(client = buildClient())

    private val activeCalls = ConcurrentHashMap<String, Call>()
    private val cancelledJobs = ConcurrentHashMap.newKeySet<String>()
    private val cooldownUntilMs = AtomicLong(0L)
    private val ytDlpInitLock = Any()
    @Volatile
    private var ytDlpInitialized = false

    override suspend fun download(
        jobId: String,
        recipe: RecipeDto,
        pinned: PinnedRecipe?,
        targetDir: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): DownloadOutcome = withContext(Dispatchers.IO) {
        cancelledJobs.remove(jobId)
        val normalized = recipe.normalize()
        if (normalized.type != "youtube") return@withContext DownloadOutcome.NeedsManual("manual_required")
        val videoId = YoutubeRecipeSupport.videoId(normalized)
            ?: return@withContext DownloadOutcome.NeedsManual("youtube_not_found")
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            return@withContext DownloadOutcome.Failed("no_space")
        }
        val now = System.currentTimeMillis()
        val cooldown = cooldownUntilMs.get()
        if (cooldown > now) {
            if (context != null) {
                tryYoutubeFallbacks(jobId, videoId, normalized, targetDir, onProgress)?.let { return@withContext it }
            }
            return@withContext DownloadOutcome.Retry("youtube_rate_limited", cooldown - now)
        }
        val streams = try {
            if (extractor is NewPipeYoutubeExtractor) {
                extractor.extractForJob(jobId, videoId)
            } else {
                extractor.extract(videoId)
            }
        } catch (_: TimeoutCancellationException) {
            (extractor as? NewPipeYoutubeExtractor)?.cancelJob(jobId)
            if (cancelledJobs.contains(jobId)) throw CancellationException("download cancelled")
            Log.w(TAG, "YouTube extraction timed out for $videoId")
            if (context != null) {
                tryYoutubeFallbacks(jobId, videoId, normalized, targetDir, onProgress)?.let { return@withContext it }
            }
            return@withContext DownloadOutcome.Retry("timeout", backoffMs)
        } catch (error: CancellationException) {
            (extractor as? NewPipeYoutubeExtractor)?.cancelJob(jobId)
            throw error
        } catch (error: Throwable) {
            val outcome = YoutubeOutcomeMapper.fromExtractionError(error, backoffMs)
            if (outcome is DownloadOutcome.Retry && outcome.reason == "youtube_rate_limited") {
                cooldownUntilMs.set(System.currentTimeMillis() + cooldownMs())
            }
            if (outcome is DownloadOutcome.Retry && outcome.reason == "network_error") {
                if (cancelledJobs.contains(jobId) || !currentCoroutineContext().isActive) {
                    throw CancellationException("download cancelled")
                }
                Log.w(TAG, "YouTube network extraction failed for $videoId (${error.javaClass.simpleName}): ${sanitizeErrorMessage(error)}")
            } else {
                Log.w(TAG, "YouTube extraction failed for $videoId (${error.javaClass.simpleName}): ${sanitizeErrorMessage(error)}")
            }
            val shouldFallback = error is ContentNotAvailableException ||
                (outcome is DownloadOutcome.NeedsManual && outcome.reason == "youtube_unavailable") ||
                (outcome is DownloadOutcome.Retry && (outcome.reason == "youtube_rate_limited" || outcome.reason == "network_error"))
            if (shouldFallback && context != null) {
                tryYoutubeFallbacks(jobId, videoId, normalized, targetDir, onProgress)?.let { return@withContext it }
            }
            return@withContext outcome
        }
        val streamsById = streams.filter { it.url.isNotBlank() }.associateBy { it.itag }
        val orderedItags = YoutubeRecipeSupport.ITAG_ORDER.filter { streamsById.containsKey(it) } +
            streams.filter { it.url.isNotBlank() && it.itag !in YoutubeRecipeSupport.ITAG_ORDER }
                .map { it.itag }
                .distinct()
        if (orderedItags.isEmpty()) {
            if (context != null) {
                tryYoutubeFallbacks(jobId, videoId, normalized, targetDir, onProgress)?.let { return@withContext it }
            }
            return@withContext DownloadOutcome.NeedsManual("youtube_unavailable")
        }
        var lastFailure: DownloadOutcome? = null
        for (itag in orderedItags) {
            val stream = streamsById[itag] ?: streams.firstOrNull { it.itag == itag && it.url.isNotBlank() } ?: continue
            val outcome = tryDownloadStream(
                jobId = jobId,
                stream = stream,
                recipe = normalized,
                targetDir = targetDir,
                onProgress = onProgress,
            )
            if (outcome is DownloadOutcome.Done) return@withContext outcome
            lastFailure = outcome
            if (outcome is DownloadOutcome.NeedsManual) break
        }
        val shouldFallbackAfterStream = context != null && (
            (lastFailure is DownloadOutcome.Retry && (lastFailure.reason == "youtube_rate_limited" || lastFailure.reason == "network_error")) ||
                (lastFailure is DownloadOutcome.NeedsManual && lastFailure.reason == "youtube_unavailable") ||
                (lastFailure is DownloadOutcome.Failed && lastFailure.reason == "http_403")
            )
        if (shouldFallbackAfterStream) {
            tryYoutubeFallbacks(jobId, videoId, normalized, targetDir, onProgress)?.let { return@withContext it }
        }
        lastFailure ?: DownloadOutcome.NeedsManual("youtube_unavailable")
    }

    private suspend fun tryDownloadStream(
        jobId: String,
        stream: YoutubeAudioStream,
        recipe: RecipeDto,
        targetDir: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): DownloadOutcome {
        if (stream.url.isBlank()) return DownloadOutcome.NeedsManual("youtube_unavailable")
        val ext = YoutubeRecipeSupport.extensionForItag(stream.itag)
        val rawFile = File(targetDir, "audio.youtube.$ext")
        if (rawFile.exists()) rawFile.delete()
        val downloaded = downloadMedia(jobId, stream.url, rawFile, onProgress)
        if (downloaded != null) return downloaded
        val finalFile = if (ext == "opus") {
            val ogg = File(targetDir, "audio.opus")
            if (ogg.exists()) ogg.delete()
            val ok = remuxer(rawFile, ogg)
            if (ok && ogg.isFile && ogg.length() > 0L) {
                rawFile.delete()
                ogg
            } else {
                rawFile.delete()
                return DownloadOutcome.Failed("remux_failed")
            }
        } else {
            val m4a = File(targetDir, "audio.m4a")
            if (m4a.exists()) m4a.delete()
            if (!rawFile.renameTo(m4a)) {
                rawFile.copyTo(m4a, overwrite = true)
                rawFile.delete()
            }
            m4a
        }
        val sha = SpotikDigest.sha256(finalFile) ?: return DownloadOutcome.Failed("sha_error")
        return DownloadOutcome.Done(
            DownloadResult(
                stagingFile = finalFile,
                format = YoutubeRecipeSupport.formatForItag(stream.itag),
                quality = recipe.quality ?: "opus_128",
                sha256 = sha,
                sizeBytes = finalFile.length(),
                durationMs = 0L,
                lossy = true,
                recipe = recipe.canonical(),
            )
        )
    }

    private suspend fun downloadMedia(
        jobId: String,
        url: String,
        target: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): DownloadOutcome? {
        val httpUrl = url.toHttpUrlOrNull() ?: return DownloadOutcome.NeedsManual("youtube_unavailable")
        val request = Request.Builder()
            .url(httpUrl)
            .header("Accept-Encoding", "identity")
            .header("User-Agent", USER_AGENT)
            .build()
        val call = client.newCall(request)
        activeCalls[jobId] = call
        try {
            val response = suspendCancellableCoroutine<Response> { cont ->
                cont.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (!cont.isCancelled) cont.resumeWithException(e)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        if (cont.isCancelled) response.close() else cont.resume(response)
                    }
                })
            }
            response.use { res ->
                if (res.code !in 200..299) {
                    val outcome = YoutubeOutcomeMapper.fromHttpStatus(res.code, backoffMs)
                    if (outcome is DownloadOutcome.Retry && outcome.reason == "youtube_rate_limited") {
                        cooldownUntilMs.set(System.currentTimeMillis() + cooldownMs())
                    }
                    return outcome
                }
                val body = res.body
                val total = body.contentLength().takeIf { it >= 0L }
                var copied = 0L
                target.outputStream().use { output ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            if (cancelledJobs.contains(jobId)) throw CancellationException("download cancelled")
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read == 0) continue
                            copied += read
                            if (copied > MAX_YOUTUBE_BYTES) {
                                target.delete()
                                return DownloadOutcome.Failed("too_large")
                            }
                            output.write(buffer, 0, read)
                            onProgress(copied, total)
                        }
                    }
                }
                if (copied <= 0L) {
                    target.delete()
                    return DownloadOutcome.Failed("empty_file")
                }
                if (total != null && copied != total) {
                    target.delete()
                    return DownloadOutcome.Retry("incomplete_download", backoffMs)
                }
            }
            return null
        } catch (error: CancellationException) {
            target.delete()
            throw error
        } catch (_: IOException) {
            target.delete()
            if (cancelledJobs.contains(jobId) || !currentCoroutineContext().isActive) {
                throw CancellationException("download cancelled")
            }
            Log.w(TAG, "YouTube media download failed for $jobId")
            return DownloadOutcome.Retry("network_error", backoffMs)
        } finally {
            activeCalls.remove(jobId, call)
        }
    }

    private suspend fun tryYoutubeFallbacks(
        jobId: String,
        videoId: String,
        recipe: RecipeDto,
        targetDir: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): DownloadOutcome? {
        tryInnertubeFallback(jobId, videoId, recipe, targetDir, onProgress)?.let { return it }
        tryYtDlpFallback(jobId, videoId, recipe, targetDir, onProgress)?.let { return it }
        tryDownloadChainFallback(jobId, videoId, recipe, targetDir, onProgress)?.let { return it }
        return null
    }

    private suspend fun tryInnertubeFallback(
        jobId: String,
        videoId: String,
        recipe: RecipeDto,
        targetDir: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): DownloadOutcome? {
        val env = AudioSourceRegistry.environment ?: return null
        if (cancelledJobs.contains(jobId) || !currentCoroutineContext().isActive) {
            throw CancellationException("download cancelled")
        }
        val fullTrack = FullTrack(id = TrackRef.PREFIX_YTM + videoId, name = videoId)
        val stream = runCatching {
            InnertubeAudioSource(env).resolveStreamUrl(fullTrack, hint = videoId).getOrNull()
        }.getOrNull() ?: return null
        val isWebm = stream.mimeType?.contains("webm", ignoreCase = true) == true ||
            stream.mimeType?.contains("opus", ignoreCase = true) == true
        val rawExt = if (isWebm) "webm" else "m4a"
        val rawFile = File(targetDir, "audio.innertube.$rawExt")
        if (rawFile.exists()) rawFile.delete()
        val downloadErr = downloadMedia(jobId, stream.uri, rawFile, onProgress)
        if (downloadErr != null) return null
        val sniffed = DownloadFormat.sniff(rawFile)
        val needsRemux = isWebm || sniffed == DownloadFormat.WEBM
        val (finalFile, format) = if (needsRemux) {
            val ogg = File(targetDir, "audio.opus")
            if (ogg.exists()) ogg.delete()
            val ok = remuxer(rawFile, ogg)
            rawFile.delete()
            if (!ok || !ogg.isFile || ogg.length() <= 0L) return null
            ogg to "opus"
        } else {
            val ext = sniffed?.extension ?: "m4a"
            val target = File(targetDir, "audio.$ext")
            if (target.exists()) target.delete()
            if (!rawFile.renameTo(target)) {
                rawFile.copyTo(target, overwrite = true)
                rawFile.delete()
            }
            target to ext
        }
        val sha = SpotikDigest.sha256(finalFile) ?: return null
        return DownloadOutcome.Done(
            DownloadResult(
                stagingFile = finalFile,
                format = format,
                quality = recipe.quality ?: if (format == "opus") "opus_128" else format,
                sha256 = sha,
                sizeBytes = finalFile.length(),
                durationMs = 0L,
                lossy = SpotikDownloadPolicy.isLossyFormat(format),
                recipe = recipe.canonical(),
            )
        )
    }

    private suspend fun tryDownloadChainFallback(
        jobId: String,
        videoId: String,
        recipe: RecipeDto,
        targetDir: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): DownloadOutcome? {
        if (AudioSourceRegistry.environment == null) return null
        if (cancelledJobs.contains(jobId) || !currentCoroutineContext().isActive) {
            throw CancellationException("download cancelled")
        }
        val fullTrack = FullTrack(id = TrackRef.PREFIX_YTM + videoId, name = videoId)
        val tmpFile = File(targetDir, "audio.chain.tmp")
        if (tmpFile.exists()) tmpFile.delete()
        val result = runCatching {
            AudioSourceRegistry.downloadChain().downloadTo(fullTrack, tmpFile) { pct ->
                if (pct >= 0) onProgress((pct.coerceIn(0, 100) * 10L), 1000L)
            }
        }.getOrNull() ?: return null
        if (result.isFailure || !tmpFile.isFile || tmpFile.length() <= 0L) {
            tmpFile.delete()
            return null
        }
        val sniffed = DownloadFormat.sniff(tmpFile)
        val ext = sniffed?.extension ?: SpotikAudioFormatDetector.detectMagic(tmpFile) ?: "bin"
        val (finalFile, format) = if (ext == "webm") {
            val ogg = File(targetDir, "audio.opus")
            if (ogg.exists()) ogg.delete()
            val ok = remuxer(tmpFile, ogg)
            tmpFile.delete()
            if (!ok || !ogg.isFile || ogg.length() <= 0L) return null
            ogg to "opus"
        } else {
            val target = File(targetDir, "audio.$ext")
            if (target.exists()) target.delete()
            if (!tmpFile.renameTo(target)) {
                tmpFile.copyTo(target, overwrite = true)
                tmpFile.delete()
            }
            target to ext
        }
        val sha = SpotikDigest.sha256(finalFile) ?: return null
        return DownloadOutcome.Done(
            DownloadResult(
                stagingFile = finalFile,
                format = format,
                quality = recipe.quality ?: format,
                sha256 = sha,
                sizeBytes = finalFile.length(),
                durationMs = 0L,
                lossy = SpotikDownloadPolicy.isLossyFormat(format),
                recipe = recipe.canonical(),
            )
        )
    }

    private fun ensureYtDlpInit(appContext: Context) {
        if (ytDlpInitialized) return
        synchronized(ytDlpInitLock) {
            if (!ytDlpInitialized) {
                YoutubeDL.getInstance().init(appContext.applicationContext)
                ytDlpInitialized = true
            }
        }
    }

    private suspend fun tryYtDlpFallback(
        jobId: String,
        videoId: String,
        recipe: RecipeDto,
        targetDir: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): DownloadOutcome? {
        val appContext = context?.applicationContext ?: return null
        if (cancelledJobs.contains(jobId) || !currentCoroutineContext().isActive) {
            throw CancellationException("download cancelled")
        }
        return try {
            ensureYtDlpInit(appContext)
            targetDir.listFiles()?.filter { it.name.startsWith("audio.ytdlp.") }?.forEach { it.delete() }
            val watchUrl = YoutubeRecipeSupport.watchUrl(videoId)
            val request = YoutubeDLRequest(watchUrl).apply {
                addOption("--no-playlist")
                addOption("-f", "bestaudio[ext=webm]/bestaudio[ext=m4a]/bestaudio")
                addOption("--extractor-args", "youtube:player_client=android_vr,android,web_safari")
                addOption("-o", File(targetDir, "audio.ytdlp.%(ext)s").absolutePath)
            }
            val processId = "ponify:$jobId"
            YoutubeDL.getInstance().execute(request, processId) { progress, _, _ ->
                if (progress >= 0f) {
                    onProgress((progress * 10f).toLong().coerceIn(0L, 1000L), 1000L)
                }
            }
            if (cancelledJobs.contains(jobId) || !currentCoroutineContext().isActive) {
                throw CancellationException("download cancelled")
            }
            val rawFile = targetDir.listFiles()
                ?.filter { it.isFile && it.name.startsWith("audio.ytdlp.") && it.length() > 0L }
                ?.maxByOrNull { it.lastModified() }
                ?: return null
            val rawExt = rawFile.extension.lowercase(Locale.ROOT)
            val (finalFile, format) = when (rawExt) {
                "webm", "mkv" -> {
                    val ogg = File(targetDir, "audio.opus")
                    if (ogg.exists()) ogg.delete()
                    val ok = remuxer(rawFile, ogg)
                    rawFile.delete()
                    if (!ok || !ogg.isFile || ogg.length() <= 0L) {
                        return DownloadOutcome.Failed("remux_failed")
                    }
                    ogg to "opus"
                }
                "m4a", "opus", "mp3" -> {
                    val target = File(targetDir, "audio.$rawExt")
                    if (target.exists()) target.delete()
                    if (!rawFile.renameTo(target)) {
                        rawFile.copyTo(target, overwrite = true)
                        rawFile.delete()
                    }
                    target to rawExt
                }
                else -> {
                    val target = File(targetDir, "audio.$rawExt")
                    if (target.exists()) target.delete()
                    if (!rawFile.renameTo(target)) {
                        rawFile.copyTo(target, overwrite = true)
                        rawFile.delete()
                    }
                    target to rawExt
                }
            }
            val sha = SpotikDigest.sha256(finalFile) ?: return DownloadOutcome.Failed("sha_error")
            DownloadOutcome.Done(
                DownloadResult(
                    stagingFile = finalFile,
                    format = format,
                    quality = recipe.quality ?: if (format == "opus") "opus_128" else format,
                    sha256 = sha,
                    sizeBytes = finalFile.length(),
                    durationMs = 0L,
                    lossy = true,
                    recipe = recipe.canonical(),
                )
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (cancelledJobs.contains(jobId) || !currentCoroutineContext().isActive) {
                throw CancellationException("download cancelled")
            }
            Log.w(TAG, "YouTube yt-dlp fallback failed for $videoId (${error.javaClass.simpleName}): ${sanitizeErrorMessage(error)}")
            null
        }
    }

    private fun sanitizeErrorMessage(error: Throwable): String {
        val raw = error.message.orEmpty()
            .replace(URL_SANITIZE_REGEX, "[url]")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return if (raw.length > 160) raw.take(160) + "..." else raw
    }

    private fun cooldownMs(): Long = backoffMs.coerceAtLeast(30_000L)

    override fun cancel(jobId: String) {
        cancelledJobs.add(jobId)
        activeCalls.remove(jobId)?.cancel()
        (extractor as? NewPipeYoutubeExtractor)?.cancelJob(jobId)
        if (context != null && ytDlpInitialized) {
            runCatching { YoutubeDL.getInstance().destroyProcessById("ponify:$jobId") }
        }
    }

    companion object {
        private const val TAG = "PonifyDownload"
        private val URL_SANITIZE_REGEX = Regex("""https?://\S+""")
        private const val MAX_YOUTUBE_BYTES = 512L * 1024L * 1024L
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

        fun buildClient(allowInsecureLocalHttp: Boolean = false): OkHttpClient {
            val base = HttpDownloadExecutor.buildStrictClient(
                SpotikHttpDownloadConfig(
                    allowInsecureLocalHttp = allowInsecureLocalHttp,
                    connectTimeoutMs = 15_000L,
                    readTimeoutMs = 30_000L,
                )
            )
            return base.newBuilder()
                .followRedirects(true)
                .followSslRedirects(false)
                .addInterceptor { chain ->
                    if (chain.request().url.scheme != "https" &&
                        !(allowInsecureLocalHttp && SpotikUrlSafety.isLocalHost(chain.request().url.toString()))
                    ) {
                        throw IOException("HTTPS is required for YouTube requests")
                    }
                    chain.proceed(chain.request())
                }
                .build()
        }
    }
}
