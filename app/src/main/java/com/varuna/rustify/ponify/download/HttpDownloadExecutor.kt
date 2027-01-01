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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.ConnectionSpec
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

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
 * SSRF/DNS guard, adaptive chunked Range/If-Range/416 resume via [ChunkedDownloadClient]).
 */
class HttpDownloadExecutor internal constructor(
    private val client: OkHttpClient,
    private val config: SpotikHttpDownloadConfig = SpotikHttpDownloadConfig(),
    private val chunkedClient: ChunkedDownloadClient = ChunkedDownloadClient(client),
) : SpotikDownloadExecutor {
    override val type: String = "http"

    private val activeCalls = ConcurrentHashMap<String, Call>()
    private val cancelledJobs = ConcurrentHashMap.newKeySet<String>()

    constructor(config: SpotikHttpDownloadConfig = SpotikHttpDownloadConfig()) : this(
        client = buildStrictClient(config),
        config = config,
    )

    constructor(client: OkHttpClient, config: SpotikHttpDownloadConfig = SpotikHttpDownloadConfig()) : this(
        client = client,
        config = config,
        chunkedClient = ChunkedDownloadClient(client),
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
        val sourceKey = partialVariant(httpUrl, normalized.quality)
        val headers = pinned?.headers.orEmpty()
        try {
            val chunkedOutcome = chunkedClient.download(
                ChunkedDownloadRequest(
                    jobId = jobId,
                    trackId = jobId,
                    sourceKey = sourceKey,
                    initialUrl = httpUrl.toString(),
                    targetDir = targetDir,
                    stem = PARTIAL_STEM,
                    headers = headers,
                    maxBytes = config.maxBytes,
                    contentTypeValidator = SpotikStreamSecurity::isSupportedAudioContentType,
                    redirectValidator = ::isRedirectAllowed,
                    onProgress = onProgress,
                    isCancelled = { cancelledJobs.contains(jobId) },
                    onCallCreated = { call -> activeCalls[jobId] = call },
                    onCallFinished = { call -> activeCalls.remove(jobId, call) },
                )
            )
            return when (chunkedOutcome) {
                is ChunkedDownloadOutcome.Done -> finalizeDownload(
                    url = chunkedOutcome.finalUrl.toHttpUrlOrNull() ?: httpUrl,
                    contentType = chunkedOutcome.contentType.orEmpty(),
                    recipe = normalized,
                    pinned = pinned,
                    targetDir = targetDir,
                    partStore = ChunkedPartStore(targetDir, PARTIAL_STEM),
                )
                is ChunkedDownloadOutcome.Permanent -> {
                    val reason = if (chunkedOutcome.httpCode in 300..399) {
                        chunkedOutcome.reason
                    } else {
                        chunkedOutcome.httpCode?.let(::httpReason) ?: chunkedOutcome.reason
                    }
                    if (chunkedOutcome.needsManual) {
                        DownloadOutcome.NeedsManual(reason)
                    } else {
                        DownloadOutcome.Failed(reason)
                    }
                }
                is ChunkedDownloadOutcome.Transient -> {
                    val reason = chunkedOutcome.httpCode?.let(::httpReason) ?: chunkedOutcome.reason
                    DownloadOutcome.Retry(reason, config.retryBackoffMs)
                }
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

    private fun finalizeDownload(
        url: HttpUrl,
        contentType: String,
        recipe: RecipeDto,
        pinned: PinnedRecipe?,
        targetDir: File,
        partStore: ChunkedPartStore,
    ): DownloadOutcome {
        val declaredUrl = SpotikAudioFormatDetector.declaredFormatFromUrl(url.toString())
        val declaredMime = SpotikAudioFormatDetector.declaredFormatFromMime(contentType)
        val declared = declaredUrl ?: detectFormat(url, contentType).takeIf { it.isNotBlank() }
        val finalFile = File(targetDir, "audio.${(declared ?: "bin").ifEmpty { "bin" }}")
        if (finalFile.exists()) finalFile.delete()
        partStore.moveTo(finalFile)
        val actual = SpotikAudioFormatDetector.detectMagic(finalFile)
        if (actual != null) {
            val mismatched = listOfNotNull(declaredUrl, declaredMime).any { declaredFormat ->
                !SpotikAudioFormatDetector.matchesDeclared(declaredFormat, actual)
            }
            if (mismatched) {
                finalFile.delete()
                partStore.delete()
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
