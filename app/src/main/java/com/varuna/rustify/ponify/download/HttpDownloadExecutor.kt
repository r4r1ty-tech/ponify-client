package com.varuna.rustify.ponify.download

import android.util.Log
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.security.KeyStore
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionSpec
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

data class SpotikHttpDownloadConfig(
    val allowInsecureLocalHttp: Boolean = false,
    val allowPrivateNetwork: Boolean = false,
    val maxBytes: Long = 512L * 1024L * 1024L,
    val connectTimeoutMs: Long = 15_000L,
    val readTimeoutMs: Long = 60_000L,
    val retryBackoffMs: Long = 30_000L,
)

/**
 * Strict HTTP download executor (HTTPS-only, modern TLS, manual safe redirects, system CA,
 * SSRF/DNS guard, Range/If-Range/416 resume via [PartialDownload]).
 */
class HttpDownloadExecutor(
    private val client: OkHttpClient,
    private val config: SpotikHttpDownloadConfig = SpotikHttpDownloadConfig(),
) : SpotikDownloadExecutor {
    override val type: String = "http"

    private val activeCalls = ConcurrentHashMap<String, Call>()
    private val cancelledJobs = ConcurrentHashMap.newKeySet<String>()

    constructor(config: SpotikHttpDownloadConfig = SpotikHttpDownloadConfig()) : this(
        client = buildStrictClient(config),
        config = config,
    )

    override suspend fun download(
        jobId: String,
        recipe: RecipeDto,
        pinned: PinnedRecipe?,
        targetDir: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): DownloadOutcome = withContext(Dispatchers.IO) {
        downloadInternal(jobId, recipe, pinned, targetDir, onProgress)
    }

    private suspend fun downloadInternal(
        jobId: String,
        recipe: RecipeDto,
        pinned: PinnedRecipe?,
        targetDir: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): DownloadOutcome {
        cancelledJobs.remove(jobId)
        val normalized = recipe.normalize()
        if (normalized.type != "http") return DownloadOutcome.NeedsManual("manual_required")
        val urlText = normalized.url ?: return DownloadOutcome.NeedsManual("manual_required")
        val httpUrl = urlText.toHttpUrlOrNull()
            ?: return DownloadOutcome.NeedsManual("manual_required")
        if (httpUrl.username.isNotEmpty() || httpUrl.password.isNotEmpty()) {
            return DownloadOutcome.NeedsManual("manual_required")
        }
        val hostAllowed = SpotikUrlSafety.isLocalHost(httpUrl.toString())
        when (httpUrl.scheme.lowercase(Locale.ROOT)) {
            "https" -> if (!config.allowInsecureLocalHttp && hostAllowed) {
                return DownloadOutcome.NeedsManual("manual_required")
            }
            "http" -> if (!(config.allowInsecureLocalHttp && hostAllowed)) {
                return DownloadOutcome.NeedsManual("insecure_http_recipe")
            }
            else -> return DownloadOutcome.NeedsManual("insecure_http_recipe")
        }
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            return DownloadOutcome.Failed("no_space")
        }
        val partial = PartialDownload(targetDir, PARTIAL_STEM)
        val variant = partialVariant(httpUrl, normalized.quality)
        try {
            var restarted = false
            while (true) {
                val origin = if (restarted) null else partial.origin()?.takeIf { it.variant == variant }
                val outcome = downloadAttempt(
                    jobId = jobId,
                    url = httpUrl,
                    recipe = normalized,
                    pinned = pinned,
                    targetDir = targetDir,
                    partial = partial,
                    variant = variant,
                    origin = origin,
                    onProgress = onProgress,
                )
                if (outcome == null) {
                    restarted = true
                    continue
                }
                return outcome
            }
        } catch (error: CancellationException) {
            Log.d(TAG, "HTTP download cancelled ($jobId)")
            throw error
        } catch (error: IOException) {
            if (cancelledJobs.contains(jobId) || !currentCoroutineContext().isActive) {
                throw CancellationException("download cancelled")
            }
            Log.w(TAG, "HTTP download failed: ${error.javaClass.simpleName}")
            return DownloadOutcome.Retry("network_error", config.retryBackoffMs)
        } finally {
            activeCalls.remove(jobId)
        }
    }

    override fun cancel(jobId: String) {
        cancelledJobs.add(jobId)
        activeCalls.remove(jobId)?.cancel()
    }

    /** Returns null to signal that the partial file was discarded and the request must restart. */
    private suspend fun downloadAttempt(
        jobId: String,
        url: HttpUrl,
        recipe: RecipeDto,
        pinned: PinnedRecipe?,
        targetDir: File,
        partial: PartialDownload,
        variant: String,
        origin: PartialDownload.Origin?,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): DownloadOutcome? {
        val length = partial.length
        var currentUrl = url
        var currentOrigin = origin
        var currentLength = length
        var hops = 0
        return coroutineScope {
            val callWatcher = launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    activeCalls[jobId]?.cancel()
                }
            }
            try {
                while (true) {
                    if (cancelledJobs.contains(jobId) || !currentCoroutineContext().isActive) {
                        throw CancellationException("download cancelled")
                    }
                    val requestBuilder = Request.Builder()
                        .url(currentUrl)
                        .header("Accept-Encoding", "identity")
                    pinned?.headers?.forEach { (name, value) -> requestBuilder.header(name, value) }
                    if (currentOrigin != null && currentLength > 0L) {
                        requestBuilder.header("Range", "bytes=$currentLength-")
                        requestBuilder.header("If-Range", currentOrigin.validator)
                    }
                    val call = client.newCall(requestBuilder.build())
                    activeCalls[jobId] = call
                    val response = awaitResponse(call)
                    if (response.code in 300..399) {
                        val location = response.header("Location")
                        response.close()
                        if (location.isNullOrBlank()) {
                            return@coroutineScope DownloadOutcome.Failed("redirect_without_location")
                        }
                        if (hops >= MAX_REDIRECTS) {
                            Log.w(TAG, "too many redirects ($hops) for $jobId")
                            return@coroutineScope DownloadOutcome.Failed("too_many_redirects")
                        }
                        val next = currentUrl.resolve(location)
                            ?: return@coroutineScope DownloadOutcome.Failed("invalid_redirect")
                        if (!isRedirectAllowed(currentUrl, next)) {
                            Log.w(
                                TAG,
                                "blocked redirect ${SpotikUrlSafety.sanitizedForLog(currentUrl.toString())} -> " +
                                    SpotikUrlSafety.sanitizedForLog(next.toString()),
                            )
                            return@coroutineScope DownloadOutcome.Failed("redirect_blocked")
                        }
                        hops++
                        val sameResource = isSameRedirectResource(currentUrl, next)
                        Log.d(
                            TAG,
                            "redirect $hops/$MAX_REDIRECTS ${SpotikUrlSafety.sanitizedForLog(currentUrl.toString())} -> " +
                                "${SpotikUrlSafety.sanitizedForLog(next.toString())} (sameResource=$sameResource)",
                        )
                        if (!sameResource) {
                            if (partial.length > 0L) partial.delete()
                            currentOrigin = null
                            currentLength = 0L
                        }
                        currentUrl = next
                        continue
                    }
                    return@coroutineScope response.use { resp ->
                        handleResponse(
                            jobId = jobId,
                            url = currentUrl,
                            recipe = recipe,
                            pinned = pinned,
                            targetDir = targetDir,
                            partial = partial,
                            variant = variant,
                            origin = currentOrigin,
                            length = currentLength,
                            resp = resp,
                            onProgress = onProgress,
                        )
                    }
                }
                @Suppress("UNREACHABLE_CODE")
                null
            } catch (error: IOException) {
                if (cancelledJobs.contains(jobId) || !currentCoroutineContext().isActive) {
                    throw CancellationException("download cancelled")
                }
                throw error
            } finally {
                callWatcher.cancel()
                activeCalls.remove(jobId)
            }
        }
    }

    private fun isSameRedirectResource(from: HttpUrl, to: HttpUrl): Boolean {
        val fromName = from.pathSegments.lastOrNull()?.takeIf { it.isNotEmpty() }
        val toName = to.pathSegments.lastOrNull()?.takeIf { it.isNotEmpty() }
        return fromName != null && fromName == toName
    }

    private fun isRedirectAllowed(from: HttpUrl, to: HttpUrl): Boolean {
        if (to.username.isNotEmpty() || to.password.isNotEmpty()) return false
        val host = to.host.lowercase(Locale.ROOT)
        val fromHost = from.host.lowercase(Locale.ROOT)
        if (isMetadataOrLinkLocal(host)) return false
        val scheme = to.scheme.lowercase(Locale.ROOT)
        val fromScheme = from.scheme.lowercase(Locale.ROOT)
        return when (scheme) {
            "https" -> {
                if (isPrivateOrLocalHost(host)) {
                    config.allowInsecureLocalHttp && host == fromHost
                } else {
                    true
                }
            }
            "http" -> {
                config.allowInsecureLocalHttp &&
                    fromScheme == "http" &&
                    host == fromHost &&
                    SpotikLocalHosts.isLocalDebugHttpHost(host)
            }
            else -> false
        }
    }

    private fun isMetadataOrLinkLocal(host: String): Boolean {
        val h = host.trim().lowercase(Locale.ROOT).trimEnd('.')
        if (h.startsWith("169.254.") || h == "169.254.169.254") return true
        if (h.contains(':')) {
            val bare = h.removePrefix("[").removeSuffix("]")
            if (bare == "::" || bare == "::1") return true
            if (bare.startsWith("fe80:") || bare.startsWith("fc") || bare.startsWith("fd")) return true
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

    private suspend fun awaitResponse(call: Call): Response = suspendCancellableCoroutine { cont ->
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

    private suspend fun handleResponse(
        jobId: String,
        url: HttpUrl,
        recipe: RecipeDto,
        pinned: PinnedRecipe?,
        targetDir: File,
        partial: PartialDownload,
        variant: String,
        origin: PartialDownload.Origin?,
        length: Long,
        resp: Response,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): DownloadOutcome? {
        if (resp.code in 300..399) {
            return DownloadOutcome.Failed("redirect_not_allowed")
        }
        if (resp.code == 416) {
            partial.delete()
            return null
        }
        val continues = origin != null &&
            length > 0L &&
            origin.isContinuedBy(resp, length)
        if (origin != null && resp.code == 206 && !continues) {
            partial.delete()
            return null
        }
        if (resp.code !in 200..299) {
            val reason = httpReason(resp.code)
            return when {
                resp.code == 404 || resp.code == 410 -> DownloadOutcome.NeedsManual(reason)
                resp.code == 429 || resp.code >= 500 -> DownloadOutcome.Retry(reason, config.retryBackoffMs)
                else -> DownloadOutcome.Failed(reason)
            }
        }
        val contentType = resp.header("Content-Type").orEmpty()
        if (!SpotikStreamSecurity.isSupportedAudioContentType(contentType)) {
            return DownloadOutcome.Failed("invalid_content_type")
        }
        val body = resp.body
        val declaredLength = body.contentLength().takeIf { it >= 0L }
        val originTotal = origin?.totalBytes
        val total = if (continues && originTotal != null) originTotal else declaredLength
        if (total != null && total > config.maxBytes) {
            partial.delete()
            return DownloadOutcome.Failed("too_large")
        }
        if (!continues) {
            val newOrigin = if (resp.code == 200 && declaredLength != null && declaredLength > 0L) {
                val validator = resp.header("ETag")?.takeUnless { it.startsWith("W/") }
                    ?: resp.header("Last-Modified")
                validator?.let {
                    PartialDownload.Origin(variant, it, declaredLength, contentType)
                }
            } else {
                null
            }
            partial.startOver(newOrigin)
        }
        var copied = if (continues) partial.length else 0L
        val start = copied
        try {
            partial.append().use { output ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        if (cancelledJobs.contains(jobId)) throw CancellationException("download cancelled")
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        copied += read
                        if (copied > config.maxBytes) {
                            output.close()
                            partial.delete()
                            return DownloadOutcome.Failed("too_large")
                        }
                        output.write(buffer, 0, read)
                        onProgress(copied, total)
                    }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: IOException) {
            if (cancelledJobs.contains(jobId)) throw CancellationException("download cancelled")
            val reason = if (copied > start) "incomplete_download" else "network_error"
            return DownloadOutcome.Retry(reason, config.retryBackoffMs)
        }
        if (copied <= 0L) {
            partial.delete()
            return DownloadOutcome.Failed("empty_file")
        }
        if (total != null && copied != total) {
            val reason = if (copied < total) "incomplete_download" else "size_mismatch"
            if (copied > total) partial.delete()
            return DownloadOutcome.Retry(reason, config.retryBackoffMs)
        }
        val declaredUrl = SpotikAudioFormatDetector.declaredFormatFromUrl(url.toString())
        val declaredMime = SpotikAudioFormatDetector.declaredFormatFromMime(contentType)
        val declared = declaredUrl ?: detectFormat(url, contentType).takeIf { it.isNotBlank() }
        val finalFile = File(targetDir, "audio.${(declared ?: "bin").ifEmpty { "bin" }}")
        if (finalFile.exists()) finalFile.delete()
        partial.moveTo(finalFile)
        val actual = SpotikAudioFormatDetector.detectMagic(finalFile)
        if (actual != null) {
            val mismatched = listOfNotNull(declaredUrl, declaredMime).any { declaredFormat ->
                !SpotikAudioFormatDetector.matchesDeclared(declaredFormat, actual)
            }
            if (mismatched) {
                finalFile.delete()
                partial.delete()
                return DownloadOutcome.Failed("format_mismatch")
            }
        }
        val format = actual ?: declaredMime ?: declared ?: ""
        val size = finalFile.length()
        val sha = SpotikDigest.sha256(finalFile)
            ?: return DownloadOutcome.Failed("sha_error")
        if (pinned?.pinnedSizeBytes != null && pinned.pinnedSizeBytes != size) {
            finalFile.delete()
            return DownloadOutcome.Retry("size_mismatch", config.retryBackoffMs)
        }
        if (pinned?.pinnedSha256 != null && !pinned.pinnedSha256.equals(sha, ignoreCase = true)) {
            finalFile.delete()
            return DownloadOutcome.Retry("sha_mismatch", config.retryBackoffMs)
        }
        return DownloadOutcome.Done(
            DownloadResult(
                stagingFile = finalFile,
                format = format,
                quality = recipe.quality,
                sha256 = sha,
                sizeBytes = size,
                durationMs = 0L,
                lossy = SpotikDownloadPolicy.isLossyFormat(format),
                recipe = recipe.canonical(),
            )
        )
    }

    private fun httpReason(code: Int): String = when (code) {
        401, 403 -> "http_$code"
        404 -> "http_404"
        408 -> "timeout"
        429 -> "rate_limited"
        else -> "http_$code"
    }

    private fun detectFormat(url: HttpUrl, contentType: String): String {
        val ext = url.pathSegments.lastOrNull()?.substringAfterLast('.', "")?.lowercase(Locale.ROOT).orEmpty()
        if (ext in KNOWN_FORMATS) return ext
        val mime = contentType.substringBefore(';').trim().lowercase(Locale.ROOT)
        return when (mime) {
            "audio/flac", "audio/x-flac" -> "flac"
            "audio/mpeg" -> "mp3"
            "audio/opus" -> "opus"
            "audio/ogg", "application/ogg" -> "ogg"
            "audio/mp4", "audio/x-m4a", "audio/aac" -> "m4a"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/aiff", "audio/x-aiff" -> "aiff"
            else -> ""
        }
    }

    companion object {
        private const val TAG = "PonifyDownload"
        private const val PARTIAL_STEM = "download"
        const val MAX_REDIRECTS = 8

        internal fun partialVariant(url: HttpUrl, quality: String?): String =
            "${SpotikUrlSafety.sanitizedForLog(url.toString())}|${quality.orEmpty()}"

        val KNOWN_FORMATS = setOf(
            "flac", "mp3", "opus", "ogg", "oga", "m4a", "mp4", "aac", "wav",
            "aiff", "aif", "alac", "ape", "wv", "wavpack",
        )

        /** Strict HTTPS-only client: modern TLS, no auto-redirects, system CA, safe DNS. */
        fun buildStrictClient(
            config: SpotikHttpDownloadConfig = SpotikHttpDownloadConfig(),
            base: OkHttpClient? = null,
        ): OkHttpClient {
            val builder = (base?.newBuilder() ?: OkHttpClient.Builder())
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .connectTimeout(config.connectTimeoutMs, TimeUnit.MILLISECONDS)
                .readTimeout(config.readTimeoutMs, TimeUnit.MILLISECONDS)
                .writeTimeout(config.readTimeoutMs, TimeUnit.MILLISECONDS)
            val specs = if (config.allowInsecureLocalHttp) {
                listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.CLEARTEXT)
            } else {
                listOf(ConnectionSpec.MODERN_TLS)
            }
            builder.connectionSpecs(specs)
            val trustManager = systemOnlyTrustManager()
            val sslContext = SSLContext.getInstance("TLS")
            sslContext.init(null, arrayOf<TrustManager>(trustManager), null)
            builder.sslSocketFactory(sslContext.socketFactory, trustManager)
            builder.dns(buildDns(config, Dns.SYSTEM))
            return builder.build()
        }

        /** Trust manager backed only by system CA certificates, bypassing user-installed CAs. */
        internal fun systemOnlyTrustManager(): X509TrustManager {
            val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            val androidStore = try {
                KeyStore.getInstance("AndroidCAStore").apply { load(null) }
            } catch (_: Exception) {
                null
            }
            if (androidStore != null) {
                val systemStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null) }
                val aliases = androidStore.aliases().toList()
                val hasSystemPrefix = aliases.any { it.startsWith("system:") }
                var copied = 0
                for (alias in aliases) {
                    val isSystem = if (hasSystemPrefix) alias.startsWith("system:") else !alias.startsWith("user:")
                    if (!isSystem) continue
                    val cert = androidStore.getCertificate(alias) ?: continue
                    systemStore.setCertificateEntry(alias, cert)
                    copied++
                }
                if (copied > 0) {
                    factory.init(systemStore)
                    return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
                }
            }
            factory.init(null as KeyStore?)
            return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
        }

        internal fun buildDns(
            config: SpotikHttpDownloadConfig,
            delegate: Dns = Dns.SYSTEM,
        ): Dns {
            val safeDns = SpotikStreamSecurity.createSafeStreamDns(delegate, allowPrivateNetwork = false)
            if (!config.allowInsecureLocalHttp) return safeDns
            return Dns { hostname ->
                val normalized = hostname.trim().lowercase(Locale.ROOT)
                    .removePrefix("[").removeSuffix("]").trimEnd('.')
                if (SpotikLocalHosts.isLocalDebugHttpHost(normalized)) {
                    val resolved = delegate.lookup(hostname)
                    if (resolved.isEmpty() || resolved.any(::isUnsafeForLocalDebug)) {
                        throw UnknownHostException("Blocked unsafe local address for host: $hostname")
                    }
                    resolved
                } else {
                    safeDns.lookup(hostname)
                }
            }
        }

        private fun isUnsafeForLocalDebug(address: InetAddress): Boolean {
            if (address.isAnyLocalAddress || address.isLinkLocalAddress || address.isMulticastAddress) return true
            val bytes = address.address
            if (bytes.size == 4) {
                val first = bytes[0].toInt() and 0xff
                val second = bytes[1].toInt() and 0xff
                if (first == 0 || first >= 224) return true
                if (first == 169 && second == 254) return true
            }
            return false
        }
    }
}
