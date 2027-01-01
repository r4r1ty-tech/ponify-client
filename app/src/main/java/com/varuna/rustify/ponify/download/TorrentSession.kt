package com.varuna.rustify.ponify.download

import android.util.Log
import java.io.File
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.libtorrent4j.Priority
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.Sha1Hash
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo

sealed interface TorrentEngineResult {
    data class Done(val file: File, val displayName: String) : TorrentEngineResult
    data class MetadataTimeout(val reason: String = "torrent_metadata_timeout") : TorrentEngineResult
    data class Failure(val reason: String) : TorrentEngineResult
}

/** Test seam around libtorrent4j; production implementation is [LibtorrentTorrentEngine]. */
interface TorrentEngine {
    suspend fun download(
        jobId: String,
        magnet: String?,
        torrentBytes: ByteArray?,
        saveDir: File,
        wantedFiles: List<String>?,
        metadataTimeoutMs: Long,
        downloadTimeoutMs: Long,
        noPeersTimeoutMs: Long = LibtorrentTorrentEngine.DEFAULT_NO_PEERS_TIMEOUT_MS,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): TorrentEngineResult

    fun cancel(jobId: String)
}

/** Pure torrent file selection: exact/relative/basename, NFC/case-insensitive normalization. */
object TorrentFileSelector {
    private val AUDIO_EXTENSIONS = setOf(
        "flac", "m4a", "alac", "mp3", "wav", "aiff", "aif", "opus", "ogg", "ape", "wv", "wavpack",
    )

    private fun normalize(raw: String): String =
        Normalizer.normalize(raw.trim(), Normalizer.Form.NFC)
            .replace('\\', '/')
            .trimStart('/')
            .lowercase(Locale.ROOT)

    private fun baseName(raw: String): String = normalize(raw).substringAfterLast('/')

    fun select(filePaths: List<String>, wantedFiles: List<String>?): Int? {
        if (filePaths.isEmpty()) return null
        val wanted = wantedFiles.orEmpty().map(::normalize).filter { it.isNotEmpty() }
        if (wanted.isEmpty()) {
            val audioIndex = filePaths.indexOfFirst {
                it.substringAfterLast('.', "").lowercase(Locale.ROOT) in AUDIO_EXTENSIONS
            }
            return if (audioIndex >= 0) audioIndex else 0
        }
        val normalizedPaths = filePaths.map(::normalize)
        val normalizedNames = filePaths.map(::baseName)
        for (want in wanted) {
            val wantedBase = want.substringAfterLast('/')
            val exactPath = normalizedPaths.indexOfFirst { it == want }
            if (exactPath >= 0) return exactPath
            val exactName = normalizedNames.indexOfFirst { it == wantedBase }
            if (exactName >= 0) return exactName
            val suffix = normalizedPaths.filter { it.endsWith("/$want") }
            if (suffix.size == 1) return normalizedPaths.indexOf(suffix.single())
        }
        return null
    }
}

/**
 * In-process libtorrent4j engine: one shared SessionManager with DHT/LSD, selective file
 * priorities (everything else [Priority.IGNORE]), upload rate capped, **seeding strictly OFF
 * by default** (torrent is paused and removed immediately upon completion).
 */
class LibtorrentTorrentEngine : TorrentEngine {
    private val sessionLock = Any()
    @Volatile
    private var manager: SessionManager? = null
    private val workerMutex = Mutex()
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cancelled = ConcurrentHashMap<String, AtomicBoolean>()
    private val activeHandles = ConcurrentHashMap<String, TorrentHandle>()
    internal var stallTimeoutMs: Long = DEFAULT_STALL_TIMEOUT_MS

    /** Seeding is strictly OFF by default. */
    val seedingEnabled: Boolean = false

    /**
     * Effective upload rate limit passed to libtorrent4j.
     * IMPORTANT: in libtorrent, `0` means **unlimited**, so this always returns a strictly
     * positive cap ([UPLOAD_LIMIT_BYTES_PER_SEC]) to prevent unbounded upload while downloading.
     */
    internal fun effectiveUploadRateLimitBytesPerSec(): Int = UPLOAD_LIMIT_BYTES_PER_SEC

    private fun ensureSession(): SessionManager {
        manager?.let { if (it.isRunning) return it }
        synchronized(sessionLock) {
            manager?.let { if (it.isRunning) return it }
            val uploadLimit = effectiveUploadRateLimitBytesPerSec()
            val settings = SettingsPack.defaultSettings().apply {
                uploadRateLimit(uploadLimit)
                setEnableDht(true)
                setEnableLsd(true)
            }
            val created = SessionManager()
            created.start(SessionParams(settings))
            created.uploadRateLimit(uploadLimit)
            created.startDht()
            manager = created
            return created
        }
    }

    override suspend fun download(
        jobId: String,
        magnet: String?,
        torrentBytes: ByteArray?,
        saveDir: File,
        wantedFiles: List<String>?,
        metadataTimeoutMs: Long,
        downloadTimeoutMs: Long,
        noPeersTimeoutMs: Long,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): TorrentEngineResult = workerMutex.withLock {
        withContext(Dispatchers.IO) {
            val cancelFlag = AtomicBoolean(false)
            cancelled[jobId] = cancelFlag
            var handle: TorrentHandle? = null
            var completed = false
            try {
                val session = ensureSession()
                if (!saveDir.exists() && !saveDir.mkdirs()) {
                    return@withContext TorrentEngineResult.Failure("no_space")
                }
                val hashHex: String
                if (torrentBytes != null && torrentBytes.isNotEmpty()) {
                    val info = try {
                        TorrentInfo(torrentBytes)
                    } catch (error: Exception) {
                        Log.w(TAG, "invalid .torrent metadata for $jobId", error)
                        return@withContext TorrentEngineResult.Failure("torrent_invalid_repository")
                    }
                    try {
                        session.download(info, saveDir)
                    } catch (error: Exception) {
                        Log.w(TAG, "invalid torrent for $jobId", error)
                        return@withContext TorrentEngineResult.Failure("torrent_invalid_repository")
                    }
                    handle = session.find(info.infoHash())
                    hashHex = info.infoHash().toHex()
                } else {
                    val magnetUri = magnet?.takeIf { it.startsWith("magnet:", ignoreCase = true) }
                        ?: return@withContext TorrentEngineResult.Failure("torrent_invalid_repository")
                    hashHex = Regex("""(?i)xt=urn:btih:([0-9a-f]{40})""")
                        .find(magnetUri)?.groupValues?.get(1)
                        ?: return@withContext TorrentEngineResult.Failure("torrent_invalid_repository")
                    try {
                        session.download(magnetUri, saveDir, TorrentFlags.AUTO_MANAGED)
                    } catch (error: Exception) {
                        Log.w(TAG, "invalid magnet for $jobId", error)
                        return@withContext TorrentEngineResult.Failure("torrent_invalid_repository")
                    }
                }
                val hash = Sha1Hash.parseHex(hashHex.lowercase(Locale.ROOT))
                val effectiveNoPeersTimeoutMs = noPeersTimeoutMs.coerceAtLeast(1_000L)
                val metadataDeadline = System.currentTimeMillis() + metadataTimeoutMs.coerceAtLeast(1_000L)
                var noPeersMetaSinceMs: Long? = null
                while (true) {
                    currentCoroutineContext().ensureActive()
                    if (cancelFlag.get()) return@withContext TorrentEngineResult.Failure("cancelled")
                    if (handle == null) {
                        val found = session.find(hash)
                        if (found != null) handle = found
                    }
                    val h = handle
                    var hasPeers = false
                    if (h != null && h.isValid) {
                        activeHandles[jobId] = h
                        val status = h.status()
                        if (status.hasMetadata()) break
                        if (status.errorCode().isError) {
                            return@withContext TorrentEngineResult.Failure("torrent_error")
                        }
                        hasPeers = status.numPeers() > 0 || status.numSeeds() > 0
                    }
                    val now = System.currentTimeMillis()
                    if (hasPeers) {
                        noPeersMetaSinceMs = null
                    } else {
                        val since = noPeersMetaSinceMs ?: now.also { noPeersMetaSinceMs = it }
                        if (now - since >= effectiveNoPeersTimeoutMs) {
                            return@withContext TorrentEngineResult.Failure("torrent_no_peers")
                        }
                    }
                    if (now >= metadataDeadline) {
                        return@withContext TorrentEngineResult.MetadataTimeout()
                    }
                    delay(POLL_MS)
                }
                val torrentHandle = handle ?: session.find(hash)
                    ?: return@withContext TorrentEngineResult.MetadataTimeout()
                activeHandles[jobId] = torrentHandle
                val torrentInfo = torrentHandle.torrentFile()
                val storage = torrentInfo.files()
                val paths = (0 until storage.numFiles()).map { storage.filePath(it) }
                val selected = TorrentFileSelector.select(paths, wantedFiles)
                    ?: return@withContext TorrentEngineResult.Failure("torrent_file_not_found")
                for (index in 0 until storage.numFiles()) {
                    torrentHandle.filePriority(
                        index,
                        if (index == selected) Priority.DEFAULT else Priority.IGNORE,
                    )
                }
                val fileSize = storage.fileSize(selected)
                val downloadDeadline = System.currentTimeMillis() + downloadTimeoutMs.coerceAtLeast(5_000L)
                var lastProgressBytes = 0L
                var lastProgressAtMs = System.currentTimeMillis()
                var noPeersZeroBytesSinceMs: Long? = null
                val effectiveStallTimeoutMs = stallTimeoutMs.coerceAtLeast(10_000L)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    if (cancelFlag.get()) return@withContext TorrentEngineResult.Failure("cancelled")
                    val status = torrentHandle.status()
                    if (status.errorCode().isError) {
                        return@withContext TorrentEngineResult.Failure("torrent_error")
                    }
                    val progress = torrentHandle.fileProgress().getOrElse(selected) { 0L }
                    onProgress(progress, fileSize.takeIf { it > 0L })
                    val finished = status.isSeeding || status.isFinished ||
                        (fileSize > 0L && progress >= fileSize)
                    if (finished) break
                    val now = System.currentTimeMillis()
                    if (progress == 0L && status.numPeers() == 0 && status.numSeeds() == 0) {
                        val since = noPeersZeroBytesSinceMs ?: now.also { noPeersZeroBytesSinceMs = it }
                        if (now - since >= effectiveNoPeersTimeoutMs) {
                            return@withContext TorrentEngineResult.Failure("torrent_no_peers")
                        }
                    } else {
                        noPeersZeroBytesSinceMs = null
                    }
                    if (progress > lastProgressBytes) {
                        lastProgressBytes = progress
                        lastProgressAtMs = now
                    } else if (now - lastProgressAtMs >= effectiveStallTimeoutMs) {
                        return@withContext TorrentEngineResult.Failure("torrent_stall_timeout")
                    }
                    if (now >= downloadDeadline) {
                        return@withContext TorrentEngineResult.Failure("torrent_download_timeout")
                    }
                    delay(POLL_MS)
                }
                val selectedFile = File(saveDir, storage.filePath(selected))
                if (!selectedFile.isFile || selectedFile.length() <= 0L) {
                    return@withContext TorrentEngineResult.Failure("torrent_file_not_found")
                }
                // Seeding strictly OFF: pause and remove handle immediately after finishing.
                quietly { torrentHandle.pause() }
                quietly { session.remove(torrentHandle) }
                activeHandles.remove(jobId)
                handle = null
                completed = true
                TorrentEngineResult.Done(selectedFile, storage.fileName(selected))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "torrent engine failure for $jobId", error)
                TorrentEngineResult.Failure("torrent_error")
            } finally {
                if (!completed) {
                    val removed = activeHandles.remove(jobId)
                    val h = removed ?: if (handle != null && cancelled[jobId]?.get() != true) handle else null
                    val m = manager
                    if (h != null) {
                        quietly { h.pause() }
                        quietly { m?.remove(h) }
                    }
                }
                cancelled.remove(jobId)
            }
        }
    }

    override fun cancel(jobId: String) {
        cancelled[jobId]?.set(true)
        val h = activeHandles.remove(jobId) ?: return
        val m = manager
        cleanupScope.launch {
            quietly { h.pause() }
            quietly { m?.remove(h) }
        }
    }

    private inline fun quietly(block: () -> Unit) {
        try {
            block()
        } catch (_: Exception) {
            // Best-effort libtorrent cleanup.
        }
    }

    companion object {
        private const val TAG = "PonifyDownload"
        const val UPLOAD_LIMIT_BYTES_PER_SEC = 10 * 1024
        const val DEFAULT_STALL_TIMEOUT_MS = 90_000L
        const val DEFAULT_NO_PEERS_TIMEOUT_MS = 25_000L
        private const val POLL_MS = 300L
    }
}
