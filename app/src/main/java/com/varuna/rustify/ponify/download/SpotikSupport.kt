package com.varuna.rustify.ponify.download

import android.content.Context
import android.content.SharedPreferences
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import com.varuna.rustify.spotik.core.SpotikJson
import com.varuna.rustify.spotik.core.SpotikStore
import com.varuna.rustify.ui.spotik.PonifyProxyMode
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.security.MessageDigest
import java.text.Normalizer
import java.time.Instant
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import okhttp3.Dns
import okhttp3.Response

/** Wanted-row state constants matching the Ponify downloader state machine. */
object SpotikWantedStates {
    const val PENDING = "pending"
    const val SEARCHING = "searching"
    const val DOWNLOADING = "downloading"
    const val VERIFYING = "verifying"
    const val IMPORTING = "importing"
    const val DONE = "done"
    const val FAILED = "failed"
    const val NEEDS_MANUAL = "needs_manual"
}

/** Local-track state constants stored in `spotik-core`'s `local_tracks.state`. */
object SpotikLocalTrackState {
    const val PRESENT = "present"
    const val MISSING = "missing"
    const val TRASHED = "trashed"
}

/** Persistent per-track download attempt/result record stored inside `SpotikStore` metadata. */
@Serializable
data class SpotikDownloadStateRecord(
    val trackId: String,
    val recipeIndex: Int = 0,
    val attempts: Int = 0,
    val cycles: Int = 0,
    val strictRetried: Boolean = false,
    val errorCode: String? = null,
    val localUri: String? = null,
    val sha256: String? = null,
    val format: String? = null,
    val resultQuality: String? = null,
    val lossy: Boolean = false,
    val sizeBytes: Long? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

/** Thin helper storing [SpotikDownloadStateRecord] in `SpotikStore` meta keys without schema changes. */
internal object SpotikDownloadStateStore {
    private const val PREFIX = "ponify.dl.state."
    private const val KEY_SCAN_GENERATION = "ponify.scan_generation"

    fun load(store: SpotikStore, trackId: String): SpotikDownloadStateRecord? {
        val raw = store.getMeta(PREFIX + trackId) ?: return null
        return runCatching {
            SpotikJson.decodeFromString(SpotikDownloadStateRecord.serializer(), raw)
        }.getOrNull()
    }

    fun save(store: SpotikStore, record: SpotikDownloadStateRecord) {
        val encoded = SpotikJson.encodeToString(SpotikDownloadStateRecord.serializer(), record)
        store.setMeta(PREFIX + record.trackId, encoded)
    }

    fun remove(store: SpotikStore, trackId: String) {
        store.removeMeta(PREFIX + trackId)
    }

    fun nextScanGeneration(store: SpotikStore): Long =
        (store.getMeta(KEY_SCAN_GENERATION)?.toLongOrNull() ?: 0L) + 1L

    fun saveScanGeneration(store: SpotikStore, value: Long) {
        store.setMeta(KEY_SCAN_GENERATION, value.toString())
    }
}

/** Helper parsing/formatting `WantedRow.nextAt` (ISO-8601 UTC or epoch millis string). */
internal object SpotikTimeCodec {
    fun parseNextAtMs(raw: String?): Long? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        trimmed.toLongOrNull()?.let { return it }
        return runCatching { Instant.parse(trimmed).toEpochMilli() }.getOrNull()
    }

    fun formatIsoUtc(epochMs: Long): String = Instant.ofEpochMilli(epochMs).toString()
}

/** Digest and lossless format classification helpers. */
object SpotikDigest {
    const val SHA_BUFFER_BYTES = 128 * 1024
    private val LOSSLESS_FORMATS = setOf(
        "flac", "alac", "wav", "wave", "aiff", "aif", "ape", "wv", "wavpack",
    )

    fun sha256(file: File, bufferSize: Int = SHA_BUFFER_BYTES): String? {
        if (!file.isFile) return null
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(bufferSize.coerceIn(64 * 1024, 256 * 1024))
            file.inputStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read > 0) digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    fun isLosslessFormat(format: String?): Boolean =
        format?.trim()?.lowercase(Locale.ROOT)?.removePrefix(".") in LOSSLESS_FORMATS
}

/** Path sanitizing and validation for `Music/Ponify` library paths. */
object SpotikPaths {
    const val DEFAULT_SEGMENT = "Unknown"
    const val MAX_SEGMENT_BYTES = 255
    const val MAX_PATH_BYTES = 1024

    fun sanitizePathSegment(input: String, fallback: String = DEFAULT_SEGMENT): String {
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFC)
        val replaced = buildString(normalized.length) {
            var i = 0
            while (i < normalized.length) {
                val cp = normalized.codePointAt(i)
                i += Character.charCount(cp)
                when {
                    cp == '/'.code || cp == '\\'.code -> append('_')
                    cp == 0 || cp < 0x20 || cp == 0x7f -> Unit
                    else -> appendCodePoint(cp)
                }
            }
        }.trim().trim('.')
        val cleaned = replaced.takeIf { it.isNotEmpty() && it != "." && it != ".." }
            ?: return fallback.takeIf { it.isNotBlank() } ?: DEFAULT_SEGMENT
        val truncated = truncateUtf8(cleaned, MAX_SEGMENT_BYTES).trim().trim('.')
        return truncated.ifEmpty { fallback.takeIf { it.isNotBlank() } ?: DEFAULT_SEGMENT }
    }

    fun truncateUtf8(input: String, maxBytes: Int): String {
        require(maxBytes > 0) { "maxBytes must be positive" }
        if (input.toByteArray(Charsets.UTF_8).size <= maxBytes) return input
        val out = StringBuilder()
        var bytes = 0
        var i = 0
        while (i < input.length) {
            val cp = input.codePointAt(i)
            val piece = String(Character.toChars(cp))
            val size = piece.toByteArray(Charsets.UTF_8).size
            if (bytes + size > maxBytes) break
            out.append(piece)
            bytes += size
            i += Character.charCount(cp)
        }
        return out.toString()
    }

    fun joinPath(vararg segments: String): String =
        segments.joinToString("/") { sanitizePathSegment(it) }

    fun isValidRelativePath(path: String): Boolean {
        if (path.isEmpty()) return false
        if (path.toByteArray(Charsets.UTF_8).size > MAX_PATH_BYTES) return false
        if (path != Normalizer.normalize(path, Normalizer.Form.NFC)) return false
        if (path.startsWith("/") || path.endsWith("/") || path.contains('\\')) return false
        for (ch in path) {
            if (ch == '\u0000' || ch.code < 0x20 || ch.code == 0x7f) return false
        }
        val segments = path.split('/')
        return segments.all { segment ->
            segment.isNotEmpty() && segment != "." && segment != ".." &&
                segment.toByteArray(Charsets.UTF_8).size <= MAX_SEGMENT_BYTES
        }
    }
}

/** Local-debug host classification (loopback, LAN, Tailscale, mDNS, ULA IPv6). */
internal object SpotikLocalHosts {
    private val LOCAL_DEBUG_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2", "::1")

    fun isLocalDebugHttpHost(host: String): Boolean {
        val normalized = host.trim().lowercase(Locale.ROOT).removePrefix("[").removeSuffix("]").trimEnd('.')
        if (normalized.isEmpty()) return false
        if (normalized in LOCAL_DEBUG_HOSTS) return true
        if (normalized.endsWith(".local") || normalized.endsWith(".lan") ||
            normalized.endsWith(".ts.net") || normalized.endsWith(".tailscale.net")
        ) return true
        if (isUniqueLocalIpv6Literal(normalized)) return true
        val parts = normalized.split('.')
        if (parts.size == 4) {
            val octets = parts.map { it.toIntOrNull()?.takeIf { v -> v in 0..255 } ?: return false }
            return when {
                octets[0] == 127 -> true
                octets[0] == 10 -> true
                octets[0] == 192 && octets[1] == 168 -> true
                octets[0] == 172 && octets[1] in 16..31 -> true
                octets[0] == 100 && octets[1] in 64..127 -> true
                else -> false
            }
        }
        return false
    }

    private fun isUniqueLocalIpv6Literal(host: String): Boolean {
        if (!host.contains(':')) return false
        if (!host.matches(Regex("^[0-9a-f:.]+$"))) return false
        val address = runCatching { InetAddress.getByName(host) }.getOrNull() as? Inet6Address
            ?: return false
        val first = address.address.firstOrNull()?.toInt()?.and(0xff) ?: return false
        return (first and 0xfe) == 0xfc
    }
}

/** Safe DNS & Content-Type guards against SSRF/DNS-rebinding and non-audio payloads. */
internal object SpotikStreamSecurity {
    private val EXTRA_ALLOWED_AUDIO_TYPES = setOf(
        "application/octet-stream",
        "application/ogg",
        "application/x-flac",
        "application/x-mpegurl",
        "application/vnd.apple.mpegurl",
        "binary/octet-stream",
    )

    private val FORBIDDEN_HOSTS = setOf(
        "localhost",
        "metadata.google.internal",
        "metadata",
        "169.254.169.254",
    )

    private val NUMERIC_LABEL_REGEX = Regex("""^(0x[0-9a-f]+|\d+)$""")
    private val AWS_IPV6_METADATA_BYTES = byteArrayOf(
        0xfd.toByte(), 0x00, 0x0e, 0xc2.toByte(), 0x00, 0x00, 0x00, 0x00,
        0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x02, 0x54,
    )

    fun isSupportedAudioContentType(contentTypeHeader: String?): Boolean {
        if (contentTypeHeader.isNullOrBlank()) return true
        val normalized = contentTypeHeader.substringBefore(';').trim().lowercase(Locale.ROOT)
        if (normalized.startsWith("audio/")) return true
        return normalized in EXTRA_ALLOWED_AUDIO_TYPES
    }

    fun createSafeStreamDns(
        delegate: Dns = Dns.SYSTEM,
        allowPrivateNetwork: Boolean = false,
    ): Dns = Dns { hostname ->
        val normalized = normalizeHost(hostname)
        if (isForbiddenUpstreamHost(normalized)) {
            throw UnknownHostException("Blocked unsafe upstream host: $hostname")
        }
        val resolved = delegate.lookup(hostname).filterNot { it.isLinkLocalAddress }
        if (resolved.isEmpty() || resolved.any { isForbiddenResolvedAddress(it, allowPrivateNetwork) }) {
            throw UnknownHostException("Blocked unsafe resolved address for host: $hostname")
        }
        resolved
    }

    fun isForbiddenResolvedAddress(
        address: InetAddress,
        allowPrivateNetwork: Boolean = false,
    ): Boolean {
        val bytes = address.address
        if (bytes.size == 4) return isForbiddenIpv4Bytes(bytes, allowPrivateNetwork)
        if (bytes.size == 16) return isForbiddenIpv6Bytes(bytes, address, allowPrivateNetwork)
        return true
    }

    private fun isForbiddenIpv4Bytes(bytes: ByteArray, allowPrivateNetwork: Boolean): Boolean {
        val first = bytes[0].toInt() and 0xFF
        val second = bytes[1].toInt() and 0xFF
        if (first == 0 || first == 127 || (first == 169 && second == 254) || first >= 224) {
            return true
        }
        if (!allowPrivateNetwork) {
            if (first == 10 ||
                (first == 100 && second in 64..127) ||
                (first == 172 && second in 16..31) ||
                (first == 192 && second == 168)
            ) {
                return true
            }
        }
        return false
    }

    private fun isForbiddenIpv6Bytes(
        bytes: ByteArray,
        address: InetAddress,
        allowPrivateNetwork: Boolean,
    ): Boolean {
        if (address.isLoopbackAddress ||
            address.isAnyLocalAddress ||
            address.isLinkLocalAddress ||
            address.isMulticastAddress
        ) {
            return true
        }
        if (bytes.contentEquals(AWS_IPV6_METADATA_BYTES)) return true
        val embeddedV4 = extractEmbeddedIpv4Bytes(bytes)
        if (embeddedV4 != null && isForbiddenIpv4Bytes(embeddedV4, allowPrivateNetwork)) {
            return true
        }
        if (!allowPrivateNetwork) {
            val firstByte = bytes[0].toInt() and 0xFF
            if ((firstByte and 0xFE) == 0xFC || address.isSiteLocalAddress) {
                return true
            }
        }
        return false
    }

    private fun extractEmbeddedIpv4Bytes(bytes: ByteArray): ByteArray? {
        val tail = bytes.copyOfRange(12, 16)
        val isZeroPrefix8 = (0 until 8).all { bytes[it] == 0.toByte() }
        val isZeroPrefix10 = isZeroPrefix8 && bytes[8] == 0.toByte() && bytes[9] == 0.toByte()
        if (isZeroPrefix10 && bytes[10] == 0.toByte() && bytes[11] == 0.toByte()) return tail
        if (isZeroPrefix10 && bytes[10] == 0xFF.toByte() && bytes[11] == 0xFF.toByte()) return tail
        if (isZeroPrefix8 &&
            bytes[8] == 0xFF.toByte() && bytes[9] == 0xFF.toByte() &&
            bytes[10] == 0.toByte() && bytes[11] == 0.toByte()
        ) return tail
        if (bytes[0] == 0x00.toByte() && bytes[1] == 0x64.toByte() &&
            bytes[2] == 0xFF.toByte() && bytes[3] == 0x9B.toByte() &&
            (4 until 12).all { bytes[it] == 0.toByte() }
        ) return tail
        return null
    }

    private fun normalizeHost(host: String): String =
        host.lowercase(Locale.ROOT).removePrefix("[").removeSuffix("]").trimEnd('.')

    private fun isForbiddenUpstreamHost(host: String): Boolean {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) return true
        if (normalized in FORBIDDEN_HOSTS || normalized.endsWith(".localhost")) return true
        if (normalized.contains(':')) {
            val address = runCatching { InetAddress.getByName(normalized) }.getOrNull() ?: return true
            return isForbiddenResolvedAddress(address, allowPrivateNetwork = true)
        }
        val parts = normalized.split('.')
        if (parts.all { NUMERIC_LABEL_REGEX.matches(it) }) {
            if (parts.size != 4) return true
            if (parts.any { it.startsWith("0x") || (it.length > 1 && it.startsWith('0')) }) return true
            val octets = parts.map { it.toIntOrNull() ?: return true }
            if (octets.any { it !in 0..255 }) return true
            val first = octets[0]
            val second = octets[1]
            return first == 0 || first == 127 || (first == 169 && second == 254) || first >= 224
        }
        return false
    }
}

/** Resumable `<stem>.part` file with sidecar `.part.info` validator note. */
internal class PartialDownload(directory: File, stem: String) {
    private val file = File(directory, "$stem$PART_SUFFIX")
    private val note = File(directory, "$stem$NOTE_SUFFIX")

    data class Origin(
        val variant: String,
        val validator: String,
        val totalBytes: Long,
        val contentType: String,
    ) {
        fun isContinuedBy(response: Response, length: Long): Boolean =
            response.code == 206 &&
                response.header("Content-Range") == "bytes $length-${totalBytes - 1}/$totalBytes" &&
                response.header("Content-Type").orEmpty() == contentType
    }

    val length: Long get() = file.length()

    fun origin(): Origin? {
        val lines = try {
            note.readLines()
        } catch (_: IOException) {
            return null
        }
        if (lines.size != 4) return null
        val total = lines[2].toLongOrNull() ?: return null
        return Origin(lines[0], lines[1], total, lines[3]).takeIf { length in 1 until total }
    }

    fun startOver(origin: Origin?) {
        delete()
        origin?.run { note.writeText("$variant\n$validator\n$totalBytes\n$contentType") }
    }

    fun append(): OutputStream = FileOutputStream(file, true)

    fun moveTo(target: File) {
        if (!file.renameTo(target)) file.copyTo(target, overwrite = true)
        delete()
    }

    fun delete() {
        file.delete()
        note.delete()
    }

    private companion object {
        const val PART_SUFFIX = ".part"
        const val NOTE_SUFFIX = ".part.info"
    }
}

/** Disk space reservation guard keeping [RESERVED_BYTES] free on the target volume. */
class DownloadStorage internal constructor(private val usableBytes: (directory: File) -> Long) {
    constructor() : this(File::getUsableSpace)

    private class Claim(val directory: File, val bytes: Long)

    private val claims = HashMap<String, Claim>()
    private val tracksInUse = MutableStateFlow<Set<String>>(emptySet())

    fun isFull(directory: File): Boolean = usableBytes(directory) < RESERVED_BYTES

    @Synchronized
    fun hasRoomFor(bytes: Long, directory: File): Boolean = fits(bytes, directory)

    @Synchronized
    fun claim(downloadId: String, bytes: Long, directory: File): Boolean {
        claims.remove(downloadId)
        if (!fits(bytes, directory)) return false
        claims[downloadId] = Claim(directory, bytes)
        return true
    }

    @Synchronized
    fun release(downloadId: String) {
        claims.remove(downloadId)
    }

    suspend fun <T> withTrack(downloadId: String, block: suspend () -> T): T {
        do {
            val inUse = tracksInUse.first { downloadId !in it }
        } while (!tracksInUse.compareAndSet(inUse, inUse + downloadId))
        try {
            return block()
        } finally {
            tracksInUse.update { it - downloadId }
        }
    }

    private fun fits(bytes: Long, directory: File): Boolean {
        val claimed = claims.values.sumOf { if (it.directory == directory) it.bytes else 0L }
        return usableBytes(directory) - claimed - bytes >= RESERVED_BYTES
    }

    companion object {
        const val RESERVED_BYTES = 300L * 1024L * 1024L
    }
}

/** Small SharedPreferences wrapper for persisted downloader settings (quality policy, proxy mode). */
class SpotikDownloadPrefs(
    private val prefs: SharedPreferences,
    private val uiPrefs: SharedPreferences? = null,
) {
    constructor(context: Context) : this(
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
        uiPrefs = context.applicationContext.getSharedPreferences("rustify_settings", Context.MODE_PRIVATE),
    )

    fun getDownloadQuality(): PonifyDownloadQuality =
        PonifyDownloadQuality.fromStorage(prefs.getString(KEY_DOWNLOAD_QUALITY, null))

    fun setDownloadQuality(quality: PonifyDownloadQuality) {
        prefs.edit().putString(KEY_DOWNLOAD_QUALITY, quality.storageValue).apply()
    }

    fun getProxyMode(): PonifyProxyMode {
        val raw = uiPrefs?.getString(PonifyProxyMode.PREF_KEY, null)
            ?: prefs.getString(PonifyProxyMode.PREF_KEY, null)
        return PonifyProxyMode.fromPref(raw)
    }

    fun setProxyMode(mode: PonifyProxyMode) {
        prefs.edit().putString(PonifyProxyMode.PREF_KEY, mode.prefValue).apply()
        uiPrefs?.edit()?.putString(PonifyProxyMode.PREF_KEY, mode.prefValue)?.apply()
    }

    fun getProxyMirrors(): String =
        uiPrefs?.getString(PonifyProxyMode.MIRRORS_PREF_KEY, null)
            ?: prefs.getString(PonifyProxyMode.MIRRORS_PREF_KEY, null)
            ?: ""

    fun getProxyMirrorList(): List<String> = ProxyRelayPool.parseMirrors(getProxyMirrors())

    fun setProxyMirrors(raw: String) {
        val cleaned = raw.trim()
        prefs.edit().putString(PonifyProxyMode.MIRRORS_PREF_KEY, cleaned).apply()
        uiPrefs?.edit()?.putString(PonifyProxyMode.MIRRORS_PREF_KEY, cleaned)?.apply()
    }

    companion object {
        const val PREFS_NAME = "ponify_download_prefs"
        private const val KEY_DOWNLOAD_QUALITY = "download_quality"
    }
}

/**
 * Duplicates a [ParcelFileDescriptor] rewound to offset 0 for TagLib calls that take ownership
 * of and close the returned fd.
 */
internal fun ParcelFileDescriptor.duplicateAtStart(): Int {
    Os.lseek(fileDescriptor, 0, OsConstants.SEEK_SET)
    return dup().detachFd()
}
