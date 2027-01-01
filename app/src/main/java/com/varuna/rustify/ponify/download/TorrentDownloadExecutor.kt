package com.varuna.rustify.ponify.download

import android.util.Log
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Torrent downloader: magnet/infohash (DHT) or `.torrent` URL via strict HTTPS client,
 * one selected file per recipe, all other files [org.libtorrent4j.Priority.IGNORE],
 * seeding strictly OFF via [LibtorrentTorrentEngine].
 */
class TorrentDownloadExecutor(
    private val engine: TorrentEngine = LibtorrentTorrentEngine(),
    private val client: OkHttpClient = buildClient(),
    private val metadataTimeoutMs: Long = DEFAULT_METADATA_TIMEOUT_MS,
    private val downloadTimeoutMs: Long = DEFAULT_DOWNLOAD_TIMEOUT_MS,
    private val noPeersTimeoutMs: Long = DEFAULT_NO_PEERS_TIMEOUT_MS,
    private val allowInsecureLocalHttp: Boolean = false,
) : SpotikDownloadExecutor {
    override val type: String = "torrent"
    private val activeCalls = ConcurrentHashMap<String, Call>()

    override suspend fun download(
        jobId: String,
        recipe: RecipeDto,
        pinned: PinnedRecipe?,
        targetDir: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): DownloadOutcome = withContext(Dispatchers.IO) {
        val normalized = recipe.normalize()
        if (normalized.type != "torrent") return@withContext DownloadOutcome.NeedsManual("manual_required")
        if (!targetDir.exists() && !targetDir.mkdirs()) return@withContext DownloadOutcome.Failed("no_space")
        val saveDir = File(targetDir, "torrent")
        saveDir.deleteRecursively()
        val magnet = buildMagnet(normalized)
        val torrentUrl = normalized.url?.takeIf { url ->
            val path = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
            path.endsWith(".torrent")
        }
        if (magnet == null && torrentUrl == null) {
            return@withContext DownloadOutcome.NeedsManual("torrent_invalid_repository")
        }
        val torrentBytes = if (magnet == null && torrentUrl != null) {
            when (val fetched = fetchTorrentFile(jobId, torrentUrl)) {
                is TorrentFetch.Bytes -> fetched.bytes
                is TorrentFetch.Permanent -> {
                    saveDir.deleteRecursively()
                    return@withContext DownloadOutcome.NeedsManual(fetched.reason)
                }
                is TorrentFetch.Retry -> {
                    saveDir.deleteRecursively()
                    return@withContext DownloadOutcome.Retry(fetched.reason, 30_000L)
                }
            }
        } else null
        val result = try {
            engine.download(
                jobId = jobId,
                magnet = magnet,
                torrentBytes = torrentBytes,
                saveDir = saveDir,
                wantedFiles = normalized.files,
                metadataTimeoutMs = metadataTimeoutMs,
                downloadTimeoutMs = downloadTimeoutMs,
                noPeersTimeoutMs = noPeersTimeoutMs,
                onProgress = onProgress,
            )
        } catch (error: CancellationException) {
            saveDir.deleteRecursively()
            throw error
        } catch (error: Exception) {
            saveDir.deleteRecursively()
            Log.w(TAG, "torrent executor failure for $jobId", error)
            return@withContext DownloadOutcome.Retry("network_error", 30_000L)
        }
        when (result) {
            is TorrentEngineResult.MetadataTimeout -> {
                saveDir.deleteRecursively()
                DownloadOutcome.NeedsManual("torrent_metadata_timeout")
            }
            is TorrentEngineResult.Failure -> {
                saveDir.deleteRecursively()
                when (result.reason) {
                    "cancelled" -> throw CancellationException("download cancelled")
                    "torrent_file_not_found", "torrent_invalid_repository", "torrent_no_peers" ->
                        DownloadOutcome.NeedsManual(result.reason)
                    "torrent_download_timeout" ->
                        DownloadOutcome.Retry("torrent_download_timeout", 30_000L)
                    "torrent_stall_timeout" ->
                        DownloadOutcome.Retry("timeout", 30_000L)
                    else -> DownloadOutcome.Retry("network_error", 30_000L)
                }
            }
            is TorrentEngineResult.Done -> {
                val source = result.file
                if (!source.isFile || source.length() <= 0L) {
                    saveDir.deleteRecursively()
                    return@withContext DownloadOutcome.Failed("empty_file")
                }
                val magic = SpotikAudioFormatDetector.detectMagic(source)
                val ext = normalizeTorrentExtension(
                    magic ?: source.extension.ifBlank { result.displayName.substringAfterLast('.', "") }
                )
                val finalFile = File(targetDir, "audio.${ext.ifBlank { "bin" }}")
                if (finalFile.exists()) finalFile.delete()
                try {
                    if (!source.renameTo(finalFile)) {
                        source.copyTo(finalFile, overwrite = true)
                    }
                    saveDir.deleteRecursively()
                } catch (_: IOException) {
                    saveDir.deleteRecursively()
                    return@withContext DownloadOutcome.Failed("no_space")
                }
                val sha = SpotikDigest.sha256(finalFile) ?: return@withContext DownloadOutcome.Failed("sha_error")
                val format = magic ?: ext
                DownloadOutcome.Done(
                    DownloadResult(
                        stagingFile = finalFile,
                        format = format,
                        quality = normalized.quality,
                        sha256 = sha,
                        sizeBytes = finalFile.length(),
                        durationMs = 0L,
                        lossy = SpotikDownloadPolicy.isLossyFormat(format),
                        recipe = normalized.canonical(),
                    )
                )
            }
        }
    }

    override fun cancel(jobId: String) {
        engine.cancel(jobId)
        activeCalls.remove(jobId)?.cancel()
    }

    private sealed interface TorrentFetch {
        data class Bytes(val bytes: ByteArray) : TorrentFetch
        data class Permanent(val reason: String) : TorrentFetch
        data class Retry(val reason: String = "network_error") : TorrentFetch
    }

    private suspend fun fetchTorrentFile(jobId: String, rawUrl: String): TorrentFetch =
        withContext(Dispatchers.IO) {
            val start = rawUrl.toHttpUrlOrNull()
                ?: return@withContext TorrentFetch.Permanent("torrent_invalid_repository")
            validateInitialUrl(start)?.let { return@withContext TorrentFetch.Permanent(it) }
            var current = start
            var hops = 0
            try {
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val request = Request.Builder().url(current).get().build()
                    val call = client.newCall(request)
                    activeCalls[jobId] = call
                    val response = try {
                        await(call)
                    } finally {
                        activeCalls.remove(jobId, call)
                    }
                    if (response.code in 300..399) {
                        val location = response.header("Location")
                        response.close()
                        if (location.isNullOrBlank() || hops >= HttpDownloadExecutor.MAX_REDIRECTS) {
                            return@withContext TorrentFetch.Retry()
                        }
                        val next = current.resolve(location)
                            ?: return@withContext TorrentFetch.Retry()
                        if (!isRedirectAllowed(current, next)) {
                            Log.w(
                                TAG,
                                "blocked .torrent redirect ${SpotikUrlSafety.sanitizedForLog(current.toString())} -> " +
                                    SpotikUrlSafety.sanitizedForLog(next.toString()),
                            )
                            return@withContext TorrentFetch.Retry()
                        }
                        hops++
                        current = next
                        continue
                    }
                    response.use { res ->
                        if (res.code == 404 || res.code == 410) {
                            return@withContext TorrentFetch.Permanent("torrent_invalid_repository")
                        }
                        if (res.code == 429 || res.code >= 500) {
                            return@withContext TorrentFetch.Retry()
                        }
                        if (res.code !in 200..299) {
                            return@withContext TorrentFetch.Permanent("torrent_invalid_repository")
                        }
                        val body = res.body
                        if (body.contentLength() > MAX_TORRENT_FILE_BYTES) {
                            return@withContext TorrentFetch.Permanent("torrent_invalid_repository")
                        }
                        val bytes = body.bytes()
                        if (bytes.isEmpty() || bytes.size > MAX_TORRENT_FILE_BYTES) {
                            return@withContext TorrentFetch.Permanent("torrent_invalid_repository")
                        }
                        return@withContext TorrentFetch.Bytes(bytes)
                    }
                }
                @Suppress("UNREACHABLE_CODE")
                TorrentFetch.Retry()
            } catch (error: CancellationException) {
                throw error
            } catch (_: IOException) {
                if (!currentCoroutineContext().isActive) throw CancellationException("download cancelled")
                Log.w(TAG, ".torrent fetch failed for $jobId")
                TorrentFetch.Retry()
            } catch (_: Exception) {
                Log.w(TAG, ".torrent fetch error for $jobId")
                TorrentFetch.Retry()
            }
        }

    private suspend fun await(call: Call): Response = suspendCancellableCoroutine { cont ->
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

    private fun validateInitialUrl(url: HttpUrl): String? {
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return "torrent_invalid_repository"
        return when (url.scheme.lowercase(Locale.ROOT)) {
            "https" -> if (!allowInsecureLocalHttp && isPrivateOrLocalHost(url.host)) {
                "torrent_invalid_repository"
            } else null
            "http" -> if (allowInsecureLocalHttp && SpotikUrlSafety.isLocalHost(url.toString())) null
            else "torrent_invalid_repository"
            else -> "torrent_invalid_repository"
        }
    }

    private fun isRedirectAllowed(from: HttpUrl, to: HttpUrl): Boolean {
        if (to.username.isNotEmpty() || to.password.isNotEmpty()) return false
        val host = to.host.lowercase(Locale.ROOT)
        val fromHost = from.host.lowercase(Locale.ROOT)
        if (isMetadataOrLinkLocal(host)) return false
        return when (to.scheme.lowercase(Locale.ROOT)) {
            "https" -> !isPrivateOrLocalHost(host) ||
                (allowInsecureLocalHttp && host == fromHost)
            "http" -> allowInsecureLocalHttp &&
                from.scheme.equals("http", ignoreCase = true) &&
                host == fromHost &&
                SpotikLocalHosts.isLocalDebugHttpHost(host)
            else -> false
        }
    }

    private fun isMetadataOrLinkLocal(host: String): Boolean {
        val h = host.trim().lowercase(Locale.ROOT).trimEnd('.')
        if (h.startsWith("169.254.") || h == "169.254.169.254") return true
        if (h.contains(':')) {
            val bare = h.removePrefix("[").removeSuffix("]")
            if (bare == "::" || bare == "::1" || bare.startsWith("fe80:") ||
                bare.startsWith("fc") || bare.startsWith("fd")
            ) return true
        }
        return h == "0.0.0.0" || h == "metadata.google.internal"
    }

    private fun isPrivateOrLocalHost(host: String): Boolean {
        val h = host.trim().lowercase(Locale.ROOT).trimEnd('.')
        if (isMetadataOrLinkLocal(h)) return true
        if (SpotikLocalHosts.isLocalDebugHttpHost(h)) return true
        if (h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local") ||
            h.endsWith(".lan") || h.endsWith(".internal")
        ) return true
        val parts = h.split('.')
        if (parts.size == 4) {
            val octets = parts.map { it.toIntOrNull()?.takeIf { v -> v in 0..255 } ?: return false }
            return when {
                octets[0] == 0 || octets[0] == 10 || octets[0] == 127 -> true
                octets[0] == 100 && octets[1] in 64..127 -> true
                octets[0] == 169 && octets[1] == 254 -> true
                octets[0] == 172 && octets[1] in 16..31 -> true
                octets[0] == 192 && octets[1] == 168 -> true
                octets[0] >= 224 -> true
                else -> false
            }
        }
        return false
    }

    companion object {
        private const val TAG = "PonifyDownload"
        const val DEFAULT_METADATA_TIMEOUT_MS = 20_000L
        const val DEFAULT_NO_PEERS_TIMEOUT_MS = 25_000L
        const val DEFAULT_DOWNLOAD_TIMEOUT_MS = 30L * 60L * 1000L
        private const val MAX_TORRENT_FILE_BYTES = 5 * 1024 * 1024

        fun buildMagnet(recipe: RecipeDto): String? {
            recipe.magnet?.let { RecipeDto.sanitizeMagnet(it) }?.let { return it }
            val hash = recipe.infohash?.let { RecipeDto.normalizeInfoHash(it) }
                ?.takeIf { Regex("^[0-9a-f]{40}$").matches(it) }
                ?: return null
            return "magnet:?xt=urn:btih:$hash"
        }

        fun normalizeTorrentExtension(raw: String): String =
            raw.trim().lowercase(Locale.ROOT).removePrefix(".").let {
                when (it) {
                    "wave" -> "wav"
                    "alac" -> "m4a"
                    "mp4", "aac" -> "m4a"
                    else -> it
                }
            }

        fun buildClient(allowInsecureLocalHttp: Boolean = false): OkHttpClient =
            HttpDownloadExecutor.buildStrictClient(
                SpotikHttpDownloadConfig(
                    allowInsecureLocalHttp = allowInsecureLocalHttp,
                    connectTimeoutMs = 15_000L,
                    readTimeoutMs = 30_000L,
                )
            )
    }
}
