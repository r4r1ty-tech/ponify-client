package com.varuna.rustify.ponify.download

import com.varuna.rustify.spotik.core.SpotikJson
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** Persistent sidecar metadata for a resumable chunked download (`.part.meta`). */
@Serializable
data class PartialDownloadMeta(
    val version: Int = CURRENT_VERSION,
    @SerialName("track_id") val trackId: String,
    @SerialName("source_key") val sourceKey: String,
    @SerialName("url_or_source") val urlOrSource: String,
    val etag: String? = null,
    @SerialName("last_modified") val lastModified: String? = null,
    @SerialName("content_type") val contentType: String? = null,
    @SerialName("proxy_source") val proxySource: String? = null,
    @SerialName("total_bytes") val totalBytes: Long? = null,
    @SerialName("downloaded_bytes") val downloadedBytes: Long = 0L,
    @SerialName("chunk_size") val chunkSize: Int = AdaptiveChunkSizer.INITIAL_CHUNK_SIZE,
    @SerialName("supports_range") val supportsRange: Boolean = true,
    @SerialName("updated_at_ms") val updatedAtMs: Long = 0L,
) {
    val ifRangeValidator: String?
        get() = etag?.takeUnless { it.startsWith("W/") } ?: lastModified

    companion object {
        const val CURRENT_VERSION = 1
    }
}

/**
 * Crash-safe store for `<stem>.part` and `<stem>.part.meta`.
 * Writes metadata atomically via `<stem>.part.meta.tmp` and validates/truncates on open.
 */
class ChunkedPartStore(directory: File, stem: String) {
    val partFile: File = File(directory, "$stem$PART_SUFFIX")
    val metaFile: File = File(directory, "$stem$META_SUFFIX")
    private val metaTmpFile: File = File(directory, "$stem$META_TMP_SUFFIX")

    val partLength: Long
        get() = if (partFile.isFile) partFile.length() else 0L

    /**
     * Loads and validates existing partial state for [sourceKey].
     * - If `.part` is longer than `meta.downloadedBytes`, truncates it cleanly via `FileChannel.truncate`.
     * - If `.part` is shorter than `meta.downloadedBytes`, `sourceKey` mismatches, or meta is corrupt,
     *   deletes both files and returns `null`.
     */
    fun openOrReset(sourceKey: String): PartialDownloadMeta? {
        if (!metaFile.isFile) {
            if (partFile.exists()) partFile.delete()
            return null
        }
        val meta = runCatching {
            SpotikJson.decodeFromString(PartialDownloadMeta.serializer(), metaFile.readText(Charsets.UTF_8))
        }.getOrNull()
        if (meta == null ||
            meta.version != PartialDownloadMeta.CURRENT_VERSION ||
            meta.sourceKey != sourceKey ||
            meta.downloadedBytes < 0L
        ) {
            delete()
            return null
        }
        if (meta.downloadedBytes == 0L) {
            if (partFile.exists() && partFile.length() > 0L) {
                truncatePart(0L)
            }
            return meta
        }
        if (!partFile.isFile) {
            delete()
            return null
        }
        val actual = partFile.length()
        return when {
            actual == meta.downloadedBytes -> meta
            actual > meta.downloadedBytes -> {
                if (truncatePart(meta.downloadedBytes)) {
                    meta
                } else {
                    delete()
                    null
                }
            }
            else -> {
                delete()
                null
            }
        }
    }

    /** Atomically writes [meta] to `<stem>.part.meta` via `<stem>.part.meta.tmp`. */
    fun save(meta: PartialDownloadMeta) {
        val parent = metaFile.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val encoded = SpotikJson.encodeToString(PartialDownloadMeta.serializer(), meta)
        val bytes = encoded.toByteArray(Charsets.UTF_8)
        FileOutputStream(metaTmpFile, false).use { out ->
            out.write(bytes)
            out.flush()
            runCatching { out.fd.sync() }
        }
        if (!metaTmpFile.renameTo(metaFile)) {
            metaTmpFile.copyTo(metaFile, overwrite = true)
            metaTmpFile.delete()
        }
    }

    fun append(): OutputStream {
        val parent = partFile.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        return FileOutputStream(partFile, true)
    }

    fun overwrite(): OutputStream {
        val parent = partFile.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        return FileOutputStream(partFile, false)
    }

    fun moveTo(target: File) {
        if (target.exists()) target.delete()
        if (!partFile.renameTo(target)) {
            partFile.copyTo(target, overwrite = true)
        }
        delete()
    }

    fun delete() {
        partFile.delete()
        metaFile.delete()
        metaTmpFile.delete()
    }

    private fun truncatePart(length: Long): Boolean = runCatching {
        FileChannel.open(partFile.toPath(), StandardOpenOption.WRITE).use { channel ->
            channel.truncate(length)
            channel.force(false)
        }
        true
    }.getOrDefault(false)

    companion object {
        const val PART_SUFFIX = ".part"
        const val META_SUFFIX = ".part.meta"
        const val META_TMP_SUFFIX = ".part.meta.tmp"
    }
}

/**
 * Adaptive chunk-size controller with discrete tiers: 128 KiB, 256 KiB, 512 KiB, 1 MiB.
 * - Starts at 1 MiB (or the persisted tier clamped to the allowed range).
 * - Any drop/502/503/504/429/timeout shrinks by 1 step.
 * - 3 consecutive successful chunks at `>= 256 KiB/s` or completed in `< 4s` grow by 1 step.
 */
class AdaptiveChunkSizer(initialChunkSize: Int = INITIAL_CHUNK_SIZE) {
    private var stepIndex: Int = STEPS.indexOfFirst { it >= initialChunkSize }
        .takeIf { it >= 0 }
        ?: (STEPS.size - 1)
    private var consecutiveFastChunks: Int = 0

    val currentChunkSize: Int
        get() = STEPS[stepIndex]

    fun onFailure() {
        consecutiveFastChunks = 0
        if (stepIndex > 0) stepIndex -= 1
    }

    fun onChunkSuccess(bytes: Long, elapsedMs: Long) {
        val safeElapsedMs = elapsedMs.coerceAtLeast(1L)
        val speedBytesPerSec = (bytes.coerceAtLeast(0L) * 1000.0) / safeElapsedMs.toDouble()
        val fast = speedBytesPerSec >= FAST_SPEED_THRESHOLD_BPS || safeElapsedMs < FAST_DURATION_THRESHOLD_MS
        if (fast) {
            consecutiveFastChunks += 1
            if (consecutiveFastChunks >= PROMOTE_AFTER_CONSECUTIVE) {
                consecutiveFastChunks = 0
                if (stepIndex < STEPS.lastIndex) stepIndex += 1
            }
        } else {
            consecutiveFastChunks = 0
        }
    }

    companion object {
        val STEPS: IntArray = intArrayOf(
            128 * 1024,
            256 * 1024,
            512 * 1024,
            1024 * 1024,
        )
        const val INITIAL_CHUNK_SIZE: Int = 1024 * 1024
        const val FAST_SPEED_THRESHOLD_BPS: Double = 256.0 * 1024.0
        const val FAST_DURATION_THRESHOLD_MS: Long = 4_000L
        const val PROMOTE_AFTER_CONSECUTIVE: Int = 3
    }
}

sealed class ChunkedDownloadOutcome {
    data class Done(
        val file: File,
        val bytes: Long,
        val totalBytes: Long?,
        val contentType: String?,
        val proxySource: String?,
        val finalUrl: String,
    ) : ChunkedDownloadOutcome()

    data class Permanent(
        val reason: String,
        val httpCode: Int? = null,
        val needsManual: Boolean = false,
    ) : ChunkedDownloadOutcome()

    data class Transient(
        val reason: String,
        val httpCode: Int? = null,
        val partialBytes: Long = 0L,
    ) : ChunkedDownloadOutcome()
}

data class ChunkedDownloadRequest(
    val jobId: String,
    val trackId: String,
    val sourceKey: String,
    val initialUrl: String,
    val targetDir: File,
    val stem: String = "download",
    val headers: Map<String, String> = emptyMap(),
    val maxBytes: Long = 512L * 1024L * 1024L,
    val relayPool: ProxyRelayPool? = null,
    val relayUrlBuilder: ((baseUrl: String) -> String)? = null,
    val contentTypeValidator: ((String) -> Boolean)? = null,
    val redirectValidator: ((from: HttpUrl, to: HttpUrl) -> Boolean)? = null,
    val onProgress: (downloaded: Long, total: Long?) -> Unit = { _, _ -> },
    val isCancelled: () -> Boolean = { false },
    val onCallCreated: (Call) -> Unit = {},
    val onCallFinished: (Call) -> Unit = {},
)

/**
 * Resumable HTTP downloader using adaptive byte-range chunks, atomic `.part.meta` checkpoints,
 * mid-chunk progress preservation, proxy relay failover, and injected retry delay.
 */
class ChunkedDownloadClient(
    private val client: OkHttpClient,
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val maxChunkRetries: Int = DEFAULT_MAX_CHUNK_RETRIES,
    private val maxTotalErrors: Int = DEFAULT_MAX_TOTAL_ERRORS,
    private val baseBackoffMs: Long = DEFAULT_BASE_BACKOFF_MS,
    private val maxBackoffMs: Long = DEFAULT_MAX_BACKOFF_MS,
    private val maxRedirects: Int = DEFAULT_MAX_REDIRECTS,
    private val maxRestarts: Int = DEFAULT_MAX_RESTARTS,
) {
    suspend fun download(request: ChunkedDownloadRequest): ChunkedDownloadOutcome {
        if (!request.targetDir.exists() && !request.targetDir.mkdirs()) {
            return ChunkedDownloadOutcome.Permanent("no_space")
        }
        val store = ChunkedPartStore(request.targetDir, request.stem)
        var meta = store.openOrReset(request.sourceKey)
        val sizer = AdaptiveChunkSizer(meta?.chunkSize ?: AdaptiveChunkSizer.INITIAL_CHUNK_SIZE)

        var offset = meta?.downloadedBytes ?: 0L
        var totalBytes = meta?.totalBytes
        var etag = meta?.etag
        var lastModified = meta?.lastModified
        var contentType = meta?.contentType
        var proxySource = meta?.proxySource
        var supportsRange = meta?.supportsRange ?: true

        val pool = request.relayPool
        var activeRelayBase: String? = null
        var currentUrlText = if (pool != null && request.relayUrlBuilder != null) {
            activeRelayBase = pool.selectRelay() ?: return ChunkedDownloadOutcome.Permanent("proxy_not_configured", needsManual = true)
            request.relayUrlBuilder.invoke(activeRelayBase)
        } else {
            request.initialUrl
        }
        var currentUrl = currentUrlText.toHttpUrlOrNull()
            ?: return ChunkedDownloadOutcome.Permanent("invalid_url", needsManual = true)

        var chunkRetries = 0
        var totalErrors = 0
        var redirects = 0
        var restarts = 0
        val failedRelaysForChunk = LinkedHashSet<String>()

        fun persistCurrentMeta(urlText: String) {
            val updated = PartialDownloadMeta(
                trackId = request.trackId,
                sourceKey = request.sourceKey,
                urlOrSource = urlText,
                etag = etag,
                lastModified = lastModified,
                contentType = contentType,
                proxySource = proxySource,
                totalBytes = totalBytes,
                downloadedBytes = offset,
                chunkSize = sizer.currentChunkSize,
                supportsRange = supportsRange,
                updatedAtMs = nowMs(),
            )
            meta = updated
            store.save(updated)
        }

        fun resetState() {
            store.delete()
            meta = null
            offset = 0L
            totalBytes = null
            etag = null
            lastModified = null
            contentType = null
            proxySource = null
            supportsRange = true
        }

        fun switchRelayIfAvailable() {
            if (pool == null || request.relayUrlBuilder == null) return
            val nextBase = pool.selectRelay(exclude = failedRelaysForChunk) ?: return
            activeRelayBase = nextBase
            val nextUrlText = request.relayUrlBuilder.invoke(nextBase)
            nextUrlText.toHttpUrlOrNull()?.let {
                currentUrlText = nextUrlText
                currentUrl = it
            }
        }

        while (true) {
            currentCoroutineContext().ensureActive()
            if (request.isCancelled()) throw CancellationException("download cancelled")

            val knownTotal = totalBytes
            if (knownTotal != null && knownTotal > 0L && offset >= knownTotal) {
                return ChunkedDownloadOutcome.Done(
                    file = store.partFile,
                    bytes = offset,
                    totalBytes = knownTotal,
                    contentType = contentType,
                    proxySource = proxySource,
                    finalUrl = currentUrl.toString(),
                )
            }

            val chunkSize = sizer.currentChunkSize.toLong()
            val rangeEnd = if (knownTotal != null && knownTotal > 0L) {
                minOf(offset + chunkSize - 1L, knownTotal - 1L)
            } else {
                offset + chunkSize - 1L
            }

            val reqBuilder = Request.Builder()
                .url(currentUrl)
                .header("Accept-Encoding", "identity")
            request.headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            if (supportsRange) {
                reqBuilder.header("Range", "bytes=$offset-$rangeEnd")
                if (offset > 0L) {
                    val validator = etag?.takeUnless { it.startsWith("W/") } ?: lastModified
                    if (!validator.isNullOrBlank()) {
                        reqBuilder.header("If-Range", validator)
                    }
                }
            }

            val startMs = nowMs()
            val call = client.newCall(reqBuilder.build())
            request.onCallCreated(call)

            val response = try {
                awaitResponse(call)
            } catch (error: CancellationException) {
                throw error
            } catch (error: IOException) {
                if (request.isCancelled() || !currentCoroutineContext().isActive) {
                    throw CancellationException("download cancelled")
                }
                val isTimeoutOrEof = error is SocketTimeoutException || error is EOFException
                sizer.onFailure()
                activeRelayBase?.let {
                    pool?.recordFailure(it, isEofOrTimeout = isTimeoutOrEof)
                    failedRelaysForChunk.add(it)
                }
                totalErrors++
                chunkRetries++
                if (chunkRetries > maxChunkRetries || totalErrors > maxTotalErrors) {
                    return ChunkedDownloadOutcome.Transient(
                        reason = if (isTimeoutOrEof) "timeout" else "network_error",
                        partialBytes = offset,
                    )
                }
                switchRelayIfAvailable()
                delayFn(backoffFor(chunkRetries))
                continue
            } finally {
                request.onCallFinished(call)
            }

            var shouldContinue = false
            var immediateReturn: ChunkedDownloadOutcome? = null

            response.use { res ->
                val code = res.code
                if (code in 300..399) {
                    val location = res.header("Location")
                    if (location.isNullOrBlank()) {
                        immediateReturn = ChunkedDownloadOutcome.Permanent("redirect_without_location", code)
                        return@use
                    }
                    if (redirects >= maxRedirects) {
                        immediateReturn = ChunkedDownloadOutcome.Permanent("too_many_redirects", code)
                        return@use
                    }
                    val nextUrl = currentUrl.resolve(location)
                    if (nextUrl == null) {
                        immediateReturn = ChunkedDownloadOutcome.Permanent("invalid_redirect", code)
                        return@use
                    }
                    if (request.redirectValidator != null && !request.redirectValidator.invoke(currentUrl, nextUrl)) {
                        immediateReturn = ChunkedDownloadOutcome.Permanent("redirect_blocked", code)
                        return@use
                    }
                    redirects++
                    if (!isSameRedirectResource(currentUrl, nextUrl) && offset > 0L) {
                        resetState()
                    }
                    currentUrl = nextUrl
                    currentUrlText = nextUrl.toString()
                    shouldContinue = true
                    return@use
                }

                when (code) {
                    206 -> {
                        val contentRange = res.header("Content-Range")
                        val parsedRange = parseContentRange(contentRange)
                        val respType = res.header("Content-Type")?.takeIf { it.isNotBlank() }
                        if (respType != null && request.contentTypeValidator != null && !request.contentTypeValidator.invoke(respType)) {
                            resetState()
                            immediateReturn = ChunkedDownloadOutcome.Permanent("invalid_content_type", code)
                            return@use
                        }
                        if (parsedRange == null || parsedRange.start != offset) {
                            if (restarts < maxRestarts) {
                                restarts++
                                resetState()
                                shouldContinue = true
                            } else {
                                immediateReturn = ChunkedDownloadOutcome.Transient("range_mismatch", code, offset)
                            }
                            return@use
                        }
                        if (parsedRange.total != null && parsedRange.total > request.maxBytes) {
                            resetState()
                            immediateReturn = ChunkedDownloadOutcome.Permanent("too_large", code)
                            return@use
                        }
                        val respEtag = res.header("ETag")?.takeIf { it.isNotBlank() }
                        val respLastMod = res.header("Last-Modified")?.takeIf { it.isNotBlank() }
                        val respProxySource = res.header(HEADER_PROXY_SOURCE)?.takeIf { it.isNotBlank() }

                        val contentChanged =
                            (offset > 0L && totalBytes != null && parsedRange.total != null && totalBytes != parsedRange.total) ||
                                (offset > 0L && !etag.isNullOrBlank() && !respEtag.isNullOrBlank() && etag != respEtag) ||
                                (offset > 0L && etag.isNullOrBlank() && !lastModified.isNullOrBlank() && !respLastMod.isNullOrBlank() && lastModified != respLastMod) ||
                                (offset > 0L && !proxySource.isNullOrBlank() && !respProxySource.isNullOrBlank() && proxySource != respProxySource)

                        if (contentChanged) {
                            if (restarts < maxRestarts) {
                                restarts++
                                resetState()
                                shouldContinue = true
                            } else {
                                immediateReturn = ChunkedDownloadOutcome.Transient("content_changed", code, 0L)
                            }
                            return@use
                        }

                        if (parsedRange.total != null) totalBytes = parsedRange.total
                        if (respEtag != null) etag = respEtag
                        if (respLastMod != null) lastModified = respLastMod
                        if (respType != null) contentType = respType
                        if (respProxySource != null) proxySource = respProxySource
                        supportsRange = true

                        val startOffset = offset
                        val streamResult = streamBody(
                            store = store,
                            append = offset > 0L,
                            body = res.body,
                            startOffset = startOffset,
                            totalBytes = totalBytes,
                            maxBytes = request.maxBytes,
                            isCancelled = request.isCancelled,
                            onProgress = request.onProgress,
                            onBytesUpdated = { newOffset -> offset = newOffset },
                        )
                        val elapsedMs = nowMs() - startMs
                        when (streamResult) {
                            is StreamResult.Ok -> {
                                persistCurrentMeta(currentUrlText)
                                val chunkBytes = offset - startOffset
                                sizer.onChunkSuccess(chunkBytes, elapsedMs)
                                activeRelayBase?.let { pool?.recordSuccess(it, elapsedMs) }
                                chunkRetries = 0
                                failedRelaysForChunk.clear()
                                val doneTotal = totalBytes
                                if (doneTotal != null && offset >= doneTotal) {
                                    immediateReturn = ChunkedDownloadOutcome.Done(
                                        file = store.partFile,
                                        bytes = offset,
                                        totalBytes = doneTotal,
                                        contentType = contentType,
                                        proxySource = proxySource,
                                        finalUrl = currentUrl.toString(),
                                    )
                                } else if (chunkBytes == 0L) {
                                    if (offset > 0L) {
                                        immediateReturn = ChunkedDownloadOutcome.Done(
                                            file = store.partFile,
                                            bytes = offset,
                                            totalBytes = totalBytes ?: offset,
                                            contentType = contentType,
                                            proxySource = proxySource,
                                            finalUrl = currentUrl.toString(),
                                        )
                                    } else {
                                        resetState()
                                        immediateReturn = ChunkedDownloadOutcome.Permanent("empty_file", code)
                                    }
                                } else {
                                    shouldContinue = true
                                }
                            }
                            is StreamResult.TooLarge -> {
                                resetState()
                                immediateReturn = ChunkedDownloadOutcome.Permanent("too_large", code)
                            }
                            is StreamResult.IoFailure -> {
                                persistCurrentMeta(currentUrlText)
                                sizer.onFailure()
                                activeRelayBase?.let {
                                    pool?.recordFailure(it, isEofOrTimeout = streamResult.isTimeoutOrEof)
                                    failedRelaysForChunk.add(it)
                                }
                                totalErrors++
                                chunkRetries++
                                if (chunkRetries > maxChunkRetries || totalErrors > maxTotalErrors) {
                                    immediateReturn = ChunkedDownloadOutcome.Transient(
                                        reason = if (offset > 0L) "incomplete_download" else "network_error",
                                        httpCode = code,
                                        partialBytes = offset,
                                    )
                                } else {
                                    switchRelayIfAvailable()
                                    delayFn(backoffFor(chunkRetries))
                                    shouldContinue = true
                                }
                            }
                        }
                    }

                    200 -> {
                        val respType = res.header("Content-Type")?.takeIf { it.isNotBlank() }
                        if (respType != null && request.contentTypeValidator != null && !request.contentTypeValidator.invoke(respType)) {
                            resetState()
                            immediateReturn = ChunkedDownloadOutcome.Permanent("invalid_content_type", code)
                            return@use
                        }
                        val declaredLength = res.body.contentLength().takeIf { it >= 0L }
                        if (declaredLength != null && declaredLength > request.maxBytes) {
                            resetState()
                            immediateReturn = ChunkedDownloadOutcome.Permanent("too_large", code)
                            return@use
                        }
                        // No-Range fallback in the same connection: discard any stale partial and stream cleanly.
                        if (offset > 0L) {
                            resetState()
                        }
                        totalBytes = declaredLength
                        etag = res.header("ETag")?.takeIf { it.isNotBlank() }
                        lastModified = res.header("Last-Modified")?.takeIf { it.isNotBlank() }
                        contentType = respType
                        proxySource = res.header(HEADER_PROXY_SOURCE)?.takeIf { it.isNotBlank() }
                        supportsRange = false
                        persistCurrentMeta(currentUrlText)

                        val streamResult = streamBody(
                            store = store,
                            append = false,
                            body = res.body,
                            startOffset = 0L,
                            totalBytes = totalBytes,
                            maxBytes = request.maxBytes,
                            isCancelled = request.isCancelled,
                            onProgress = request.onProgress,
                            onBytesUpdated = { newOffset -> offset = newOffset },
                        )
                        val elapsedMs = nowMs() - startMs
                        when (streamResult) {
                            is StreamResult.Ok -> {
                                if (offset <= 0L) {
                                    resetState()
                                    immediateReturn = ChunkedDownloadOutcome.Permanent("empty_file", code)
                                } else {
                                    val expectedTotal = totalBytes
                                    if (expectedTotal != null && offset != expectedTotal) {
                                        persistCurrentMeta(currentUrlText)
                                        sizer.onFailure()
                                        totalErrors++
                                        chunkRetries++
                                        if (chunkRetries > maxChunkRetries || totalErrors > maxTotalErrors) {
                                            immediateReturn = ChunkedDownloadOutcome.Transient(
                                                reason = if (offset < expectedTotal) "incomplete_download" else "size_mismatch",
                                                httpCode = code,
                                                partialBytes = offset,
                                            )
                                        } else {
                                            if (offset > expectedTotal) resetState()
                                            switchRelayIfAvailable()
                                            delayFn(backoffFor(chunkRetries))
                                            shouldContinue = true
                                        }
                                    } else {
                                        persistCurrentMeta(currentUrlText)
                                        activeRelayBase?.let { pool?.recordSuccess(it, elapsedMs) }
                                        immediateReturn = ChunkedDownloadOutcome.Done(
                                            file = store.partFile,
                                            bytes = offset,
                                            totalBytes = expectedTotal ?: offset,
                                            contentType = contentType,
                                            proxySource = proxySource,
                                            finalUrl = currentUrl.toString(),
                                        )
                                    }
                                }
                            }
                            is StreamResult.TooLarge -> {
                                resetState()
                                immediateReturn = ChunkedDownloadOutcome.Permanent("too_large", code)
                            }
                            is StreamResult.IoFailure -> {
                                persistCurrentMeta(currentUrlText)
                                sizer.onFailure()
                                activeRelayBase?.let {
                                    pool?.recordFailure(it, isEofOrTimeout = streamResult.isTimeoutOrEof)
                                    failedRelaysForChunk.add(it)
                                }
                                totalErrors++
                                chunkRetries++
                                if (chunkRetries > maxChunkRetries || totalErrors > maxTotalErrors) {
                                    immediateReturn = ChunkedDownloadOutcome.Transient(
                                        reason = if (offset > 0L) "incomplete_download" else "network_error",
                                        httpCode = code,
                                        partialBytes = offset,
                                    )
                                } else {
                                    // Retry from 0 or with Range if server happens to support it on next relay.
                                    switchRelayIfAvailable()
                                    delayFn(backoffFor(chunkRetries))
                                    shouldContinue = true
                                }
                            }
                        }
                    }

                    416 -> {
                        val parsedTotal = parseContentRangeTotal(res.header("Content-Range"))
                        if (parsedTotal != null && offset > 0L && parsedTotal == offset) {
                            totalBytes = parsedTotal
                            immediateReturn = ChunkedDownloadOutcome.Done(
                                file = store.partFile,
                                bytes = offset,
                                totalBytes = parsedTotal,
                                contentType = contentType,
                                proxySource = proxySource,
                                finalUrl = currentUrl.toString(),
                            )
                        } else if (restarts < maxRestarts) {
                            restarts++
                            resetState()
                            shouldContinue = true
                        } else {
                            resetState()
                            immediateReturn = ChunkedDownloadOutcome.Transient("range_not_satisfiable", code, 0L)
                        }
                    }

                    429, 500, 502, 503, 504 -> {
                        sizer.onFailure()
                        activeRelayBase?.let {
                            pool?.recordFailure(it, httpCode = code)
                            failedRelaysForChunk.add(it)
                        }
                        totalErrors++
                        chunkRetries++
                        val reason = if (code == 429) "rate_limited" else "http_$code"
                        if (chunkRetries > maxChunkRetries || totalErrors > maxTotalErrors) {
                            immediateReturn = ChunkedDownloadOutcome.Transient(reason, code, offset)
                        } else {
                            switchRelayIfAvailable()
                            delayFn(backoffFor(chunkRetries))
                            shouldContinue = true
                        }
                    }

                    401, 403, 404, 410 -> {
                        val reason = "http_$code"
                        immediateReturn = ChunkedDownloadOutcome.Permanent(reason, code, needsManual = true)
                    }

                    else -> {
                        immediateReturn = ChunkedDownloadOutcome.Permanent("http_$code", code, needsManual = false)
                    }
                }
            }

            if (immediateReturn != null) return immediateReturn!!
            if (!shouldContinue) {
                return ChunkedDownloadOutcome.Transient("network_error", partialBytes = offset)
            }
        }
    }

    private sealed class StreamResult {
        data object Ok : StreamResult()
        data object TooLarge : StreamResult()
        data class IoFailure(val isTimeoutOrEof: Boolean) : StreamResult()
    }

    private suspend fun streamBody(
        store: ChunkedPartStore,
        append: Boolean,
        body: okhttp3.ResponseBody,
        startOffset: Long,
        totalBytes: Long?,
        maxBytes: Long,
        isCancelled: () -> Boolean,
        onProgress: (Long, Long?) -> Unit,
        onBytesUpdated: (Long) -> Unit,
    ): StreamResult {
        var copied = startOffset
        val out = if (append) store.append() else store.overwrite()
        try {
            out.use { output ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(STREAM_BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        if (isCancelled()) throw CancellationException("download cancelled")
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        copied += read
                        if (copied > maxBytes) {
                            return StreamResult.TooLarge
                        }
                        output.write(buffer, 0, read)
                        onBytesUpdated(copied)
                        onProgress(copied, totalBytes)
                    }
                    output.flush()
                }
            }
            return StreamResult.Ok
        } catch (error: CancellationException) {
            throw error
        } catch (error: IOException) {
            if (isCancelled() || !currentCoroutineContext().isActive) {
                throw CancellationException("download cancelled")
            }
            runCatching { out.flush() }
            onBytesUpdated(copied)
            return StreamResult.IoFailure(
                isTimeoutOrEof = error is SocketTimeoutException || error is EOFException
            )
        }
    }

    private fun backoffFor(attempt: Int): Long {
        val exp = (attempt - 1).coerceIn(0, 6)
        return (baseBackoffMs shl exp).coerceAtMost(maxBackoffMs)
    }

    private fun isSameRedirectResource(from: HttpUrl, to: HttpUrl): Boolean {
        val fromName = from.pathSegments.lastOrNull()?.takeIf { it.isNotEmpty() }
        val toName = to.pathSegments.lastOrNull()?.takeIf { it.isNotEmpty() }
        return fromName != null && fromName == toName
    }

    private suspend fun awaitResponse(call: Call): Response = suspendCancellableCoroutine { cont ->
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

    internal data class ContentRange(val start: Long, val end: Long, val total: Long?)

    companion object {
        const val HEADER_PROXY_SOURCE = "X-Ponify-Proxy-Source"
        const val DEFAULT_MAX_CHUNK_RETRIES = 5
        const val DEFAULT_MAX_TOTAL_ERRORS = 16
        const val DEFAULT_BASE_BACKOFF_MS = 500L
        const val DEFAULT_MAX_BACKOFF_MS = 10_000L
        const val DEFAULT_MAX_REDIRECTS = 8
        const val DEFAULT_MAX_RESTARTS = 2
        private const val STREAM_BUFFER_SIZE = 64 * 1024

        private val CONTENT_RANGE_REGEX = Regex("""^bytes\s+(\d+)-(\d+)/(\d+|\*)$""", RegexOption.IGNORE_CASE)
        private val CONTENT_RANGE_TOTAL_REGEX = Regex("""^bytes\s+\*/(\d+)$""", RegexOption.IGNORE_CASE)

        internal fun parseContentRange(header: String?): ContentRange? {
            val trimmed = header?.trim() ?: return null
            val match = CONTENT_RANGE_REGEX.matchEntire(trimmed) ?: return null
            val start = match.groupValues[1].toLongOrNull() ?: return null
            val end = match.groupValues[2].toLongOrNull() ?: return null
            if (end < start) return null
            val totalRaw = match.groupValues[3]
            val total = if (totalRaw == "*") null else totalRaw.toLongOrNull()
            return ContentRange(start, end, total)
        }

        internal fun parseContentRangeTotal(header: String?): Long? {
            val trimmed = header?.trim() ?: return null
            val starMatch = CONTENT_RANGE_TOTAL_REGEX.matchEntire(trimmed)
            if (starMatch != null) return starMatch.groupValues[1].toLongOrNull()
            return parseContentRange(trimmed)?.total
        }
    }
}
