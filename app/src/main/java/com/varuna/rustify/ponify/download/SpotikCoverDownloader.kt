package com.varuna.rustify.ponify.download

import android.util.Log
import com.varuna.rustify.spotik.core.Track
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** Policy controlling whether explicit local-debug HTTP artwork URLs are allowed. */
data class SpotikCoverUrlPolicy(
    val allowInsecureLocalHttp: Boolean = false,
)

/** Downloads and caches the optional cover image for a manifest track before tag writing. */
interface SpotikCoverDownloader {
    /**
     * Returns the cover bytes/mime for [track], caching them under [stagingDir] as `cover.<ext>`.
     * Returns null (never fails the download) when there is no URL or the fetch is unusable.
     */
    suspend fun fetch(track: Track, stagingDir: File): SpotikTagCover?
}

/**
 * Strict cover fetcher using a dedicated OkHttp client (HTTPS, system CA only, safe DNS,
 * no redirects, 10/30 s timeouts). Accepts only HTTP 200 with `image/jpeg`, `image/png` or
 * `image/webp` up to 5 MiB. Non-HTTPS and credential-bearing URLs are rejected before any call.
 */
class OkHttpSpotikCoverDownloader(
    private val client: OkHttpClient = buildStrictClient(),
    private val urlPolicy: SpotikCoverUrlPolicy = SpotikCoverUrlPolicy(),
) : SpotikCoverDownloader {

    override suspend fun fetch(track: Track, stagingDir: File): SpotikTagCover? {
        val rawUrl = track.artworkUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (rawUrl.toByteArray(Charsets.UTF_8).size > MAX_URL_BYTES) {
            Log.w(TAG, "artwork_url too long for ${track.id}")
            return null
        }
        val httpUrl = validateUrl(track.id, rawUrl) ?: return null
        val cached = readCached(track.id, stagingDir)
        if (cached != null) return cached
        return withContext(Dispatchers.IO) {
            download(track.id, httpUrl, stagingDir)
        }
    }

    private fun validateUrl(trackId: String, rawUrl: String): HttpUrl? {
        val parsed = rawUrl.toHttpUrlOrNull()
        if (parsed == null) {
            Log.w(TAG, "malformed artwork_url for $trackId")
            return null
        }
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
            Log.w(TAG, "credentials in artwork_url rejected for $trackId")
            return null
        }
        return when (parsed.scheme.lowercase()) {
            "https" -> parsed
            "http" -> {
                if (urlPolicy.allowInsecureLocalHttp && SpotikUrlSafety.isLocalHost(parsed.toString())) {
                    parsed
                } else {
                    Log.w(TAG, "non-HTTPS artwork_url rejected for $trackId")
                    null
                }
            }
            else -> {
                Log.w(TAG, "unsupported scheme in artwork_url for $trackId")
                null
            }
        }
    }

    private suspend fun download(trackId: String, httpUrl: HttpUrl, stagingDir: File): SpotikTagCover? {
        return try {
            val request = Request.Builder()
                .url(httpUrl)
                .get()
                .header("Accept", ACCEPT_IMAGE)
                .build()
            val response = await(request)
            response.use { res ->
                if (res.code != 200) {
                    Log.w(TAG, "cover HTTP ${res.code} for $trackId")
                    return null
                }
                val contentType = res.header("Content-Type")
                    ?.substringBefore(';')
                    ?.trim()
                    ?.lowercase()
                val kind = when (contentType) {
                    "image/jpeg", "image/jpg" -> CoverKind("image/jpeg", "jpg")
                    "image/png" -> CoverKind("image/png", "png")
                    "image/webp" -> CoverKind("image/webp", "webp")
                    else -> {
                        Log.w(TAG, "unsupported cover content-type for $trackId")
                        return null
                    }
                }
                val body = res.body
                val declaredLength = body.contentLength()
                if (declaredLength > MAX_COVER_BYTES) {
                    Log.w(TAG, "cover too large ($declaredLength) for $trackId")
                    return null
                }
                val bytes = readLimited(body.byteStream(), MAX_COVER_BYTES)
                if (bytes == null) {
                    Log.w(TAG, "cover stream exceeds $MAX_COVER_BYTES bytes for $trackId")
                    return null
                }
                if (bytes.isEmpty()) {
                    Log.w(TAG, "empty cover image for $trackId")
                    return null
                }
                writeCached(trackId, stagingDir, kind, bytes)
                SpotikTagCover(bytes, kind.mimeType)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: IOException) {
            Log.w(TAG, "cover network fetch failed for $trackId")
            null
        } catch (_: Exception) {
            Log.w(TAG, "cover fetch failed for $trackId")
            null
        }
    }

    private fun readCached(trackId: String, stagingDir: File): SpotikTagCover? {
        for (kind in COVER_KINDS) {
            val file = File(stagingDir, "cover.${kind.extension}")
            if (!file.isFile) continue
            val length = file.length()
            if (length <= 0L || length > MAX_COVER_BYTES) {
                deleteQuietly(file)
                continue
            }
            val bytes = runCatching { file.readBytes() }.getOrNull() ?: continue
            if (bytes.isEmpty() || bytes.size > MAX_COVER_BYTES) continue
            Log.d(TAG, "cover cache hit for $trackId")
            return SpotikTagCover(bytes, kind.mimeType)
        }
        return null
    }

    private fun writeCached(
        trackId: String,
        stagingDir: File,
        kind: CoverKind,
        bytes: ByteArray,
    ): Boolean = try {
        if (!stagingDir.exists() && !stagingDir.mkdirs()) return false
        for (other in COVER_KINDS) {
            if (other.extension != kind.extension) {
                deleteQuietly(File(stagingDir, "cover.${other.extension}"))
            }
        }
        val target = File(stagingDir, "cover.${kind.extension}")
        val temp = File(stagingDir, "cover.${kind.extension}.part")
        temp.writeBytes(bytes)
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        Log.d(TAG, "cached cover ${bytes.size} bytes for $trackId")
        true
    } catch (error: Exception) {
        Log.w(TAG, "could not cache cover for $trackId", error)
        false
    }

    private fun deleteQuietly(file: File) {
        try {
            file.delete()
        } catch (_: Exception) {
            // Best effort cleanup.
        }
    }

    private fun readLimited(input: InputStream, maxBytes: Long): ByteArray? {
        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                if (read == 0) continue
                total += read
                if (total > maxBytes) return null
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }

    private suspend fun await(request: Request): Response = suspendCancellableCoroutine { cont ->
        val call = client.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isCancelled) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isCancelled) {
                    response.close()
                } else {
                    cont.resume(response)
                }
            }
        })
    }

    private data class CoverKind(val mimeType: String, val extension: String)

    companion object {
        private const val TAG = "PonifyDownload"
        const val MAX_COVER_BYTES = 5L * 1024L * 1024L
        const val MAX_URL_BYTES = 2048
        const val CONNECT_TIMEOUT_MS = 10_000L
        const val READ_TIMEOUT_MS = 30_000L
        const val ACCEPT_IMAGE = "image/jpeg,image/png,image/webp,image/*;q=0.8"

        private val COVER_KINDS = listOf(
            CoverKind("image/jpeg", "jpg"),
            CoverKind("image/png", "png"),
            CoverKind("image/webp", "webp"),
        )

        /** Dedicated strict cover client: HTTPS, system CA only, safe DNS, no redirects. */
        fun buildStrictClient(
            allowInsecureLocalHttp: Boolean = false,
        ): OkHttpClient = HttpDownloadExecutor.buildStrictClient(
            SpotikHttpDownloadConfig(
                allowInsecureLocalHttp = allowInsecureLocalHttp,
                allowPrivateNetwork = false,
                maxBytes = MAX_COVER_BYTES,
                connectTimeoutMs = CONNECT_TIMEOUT_MS,
                readTimeoutMs = READ_TIMEOUT_MS,
            )
        )
    }
}
