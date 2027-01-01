package com.varuna.rustify.ponify

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.util.Log
import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.bridge.SimpleAlbum
import com.varuna.rustify.bridge.SimpleArtist
import com.varuna.rustify.bridge.SpotifyImage
import com.varuna.rustify.bridge.TrackRef
import com.varuna.rustify.player.PlayerController
import com.varuna.rustify.ponify.download.PonifyDownloadQuality as DownloaderQuality
import com.varuna.rustify.ponify.download.PonifyDownloadRuntime
import com.varuna.rustify.ponify.download.SpotikDownloadProgress
import com.varuna.rustify.ponify.download.SpotikDownloadStateStore
import com.varuna.rustify.ponify.download.SpotikDownloadStatusAggregator
import com.varuna.rustify.ponify.download.SpotikLocalTrackState
import com.varuna.rustify.ponify.download.SpotikWantedStates
import com.varuna.rustify.ponify.download.formatSpotikSourceLabel
import com.varuna.rustify.spotik.core.ConnectDevice
import com.varuna.rustify.spotik.core.ConnectEvent
import com.varuna.rustify.spotik.core.ConnectPlaybackState
import com.varuna.rustify.spotik.core.ConnectTransferRequest
import com.varuna.rustify.spotik.core.ListeningStatsApi
import com.varuna.rustify.spotik.core.ListeningStatsTracker
import com.varuna.rustify.spotik.core.PonifyAuthApi
import com.varuna.rustify.spotik.core.PonifyConnectClient
import com.varuna.rustify.spotik.core.SpotikApi
import com.varuna.rustify.spotik.core.SpotikJson
import com.varuna.rustify.spotik.core.SpotikLog
import com.varuna.rustify.spotik.core.SpotikStore
import com.varuna.rustify.spotik.core.StatsPeriod
import com.varuna.rustify.spotik.core.Track
import com.varuna.rustify.spotik.core.WantedRow
import com.varuna.rustify.ui.spotik.PonifyAlbumInfo
import com.varuna.rustify.ui.spotik.PonifyAuthPairStart
import com.varuna.rustify.ui.spotik.PonifyAuthPollResult
import com.varuna.rustify.ui.spotik.PonifyAuthTelegramStart
import com.varuna.rustify.ui.spotik.PonifyBridge
import com.varuna.rustify.ui.spotik.PonifyConnectCommandPayload
import com.varuna.rustify.ui.spotik.PonifyConnectController
import com.varuna.rustify.ui.spotik.PonifyConnectDevice
import com.varuna.rustify.ui.spotik.PonifyConnectPlaybackState
import com.varuna.rustify.ui.spotik.PonifyConnectTransferPayload
import com.varuna.rustify.ui.spotik.PonifyDeviceStats
import com.varuna.rustify.ui.spotik.PonifyDownloadItem
import com.varuna.rustify.ui.spotik.PonifyDownloadItemPhase
import com.varuna.rustify.ui.spotik.PonifyDownloadProgress
import com.varuna.rustify.ui.spotik.PonifyDownloadQuality
import com.varuna.rustify.ui.spotik.PonifyLinkedDevice
import com.varuna.rustify.ui.spotik.PonifyListeningSegment
import com.varuna.rustify.ui.spotik.PonifyLyrics
import com.varuna.rustify.ui.spotik.PonifyMessage
import com.varuna.rustify.ui.spotik.PonifyMessageCode
import com.varuna.rustify.ui.spotik.PonifyMissingTrackPrompt
import com.varuna.rustify.ui.spotik.PonifyPushStatus
import com.varuna.rustify.ui.spotik.PonifyStatsPeriod
import com.varuna.rustify.ui.spotik.PonifyStatsSummary
import com.varuna.rustify.ui.spotik.PonifySyncStatus
import com.varuna.rustify.ui.spotik.PonifyTestResult
import com.varuna.rustify.ui.spotik.PonifyTopNameStat
import com.varuna.rustify.ui.spotik.PonifyTopTrackStat
import com.varuna.rustify.ui.spotik.PonifyTrackInfo
import com.varuna.rustify.ui.spotik.PonifyTrackSource
import com.varuna.rustify.ui.spotik.PonifyWantedInfo
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.URI
import java.util.concurrent.atomic.AtomicLong

/** Process-wide Connect UI state shared between [PonifyConnectWakeService] and [AndroidPonifyBridge]. */
internal object PonifyConnectSharedState {
    val devices = MutableStateFlow<List<PonifyConnectDevice>>(emptyList())
    val activeDeviceId = MutableStateFlow<String?>(null)
    val remotePlaybackState = MutableStateFlow<PonifyConnectPlaybackState?>(null)
    val missingTrackPrompt = MutableStateFlow<PonifyMissingTrackPrompt?>(null)
}

/**
 * Android implementation of [PonifyBridge] wiring together:
 * - [AndroidPonifyAccountStore] (Android Keystore + EncryptedSharedPreferences for Bearer token)
 * - [AndroidSqliteSpotikStore] (`filesDir/ponify/ponify.sqlite`, schema v4)
 * - [PonifyLocalLibraryScanner] + single-writer [libraryMutex] + M3U8 generation
 * - [PonifyAndroidSyncExecutor] / [PonifySyncWorker] (`dataSync`, `429 Retry-After`)
 * - [PonifyDownloadRuntime] / [PonifyDownloadWorker] (Stream 2B downloader)
 * - [PonifyAuthApi] + external browser/Telegram intent
 * - [PonifyConnectClient] + [PonifyConnectController] + [PonifyUnifiedPushManager]
 * - [ListeningStatsTracker] + [ListeningStatsApi] (offline-first SQLite outbox)
 */
class AndroidPonifyBridge(
    private val context: Context?,
    private val storeProvider: () -> SpotikStore = {
        PonifyRuntime.store(requireNotNull(context) { "Context is required" })
    },
    private val accountStore: AndroidPonifyAccountStore =
        PonifyRuntime.accountStore(requireNotNull(context) { "Context is required" }),
    private val libraryMutex: Mutex = PonifyRuntime.libraryMutex,
    private val httpClientFactory: () -> HttpClient = PonifyRuntime::newHttpClient,
    private val downloadRuntimeProvider: (() -> PonifyDownloadRuntime)? = context?.let { ctx ->
        { PonifyRuntime.ensureDownloadRuntime(ctx) }
    },
    private val externalUrlOpener: (String) -> Boolean = { url -> openAndroidExternalUrl(context, url) },
    private val debugBuild: Boolean = context?.let(PonifyRuntime::isDebugBuild) ?: false,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val log: (String) -> Unit = { Log.i(TAG, SpotikLog.redact(it)) },
) : PonifyBridge {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _downloadProgress = MutableStateFlow(PonifyDownloadProgress())
    override val downloadProgress: StateFlow<PonifyDownloadProgress> get() = _downloadProgress

    override val connectDevices: StateFlow<List<PonifyConnectDevice>> get() = PonifyConnectSharedState.devices
    override val activeConnectDeviceId: StateFlow<String?> get() = PonifyConnectSharedState.activeDeviceId
    override val remotePlaybackState: StateFlow<PonifyConnectPlaybackState?> get() = PonifyConnectSharedState.remotePlaybackState
    override val missingTrackPrompt: StateFlow<PonifyMissingTrackPrompt?> get() = PonifyConnectSharedState.missingTrackPrompt
    override val unifiedPushStatus: StateFlow<PonifyPushStatus> get() = PonifyUnifiedPushManager.unifiedPushStatus

    private val _statsEnabled = MutableStateFlow(true)
    override val statsEnabled: StateFlow<Boolean> get() = _statsEnabled

    private val _statsPendingCount = MutableStateFlow(0)
    override val statsPendingCount: StateFlow<Int> get() = _statsPendingCount

    @Volatile
    private var lastLoadedTracks: List<PonifyTrackInfo> = emptyList()

    @Volatile
    private var lastLocalLibraryTracks: List<FullTrack> = emptyList()

    @Volatile
    private var activePlayerController: PlayerController? = null

    private val statsEventSeq = AtomicLong(0L)
    private val lastAutoScanMs = AtomicLong(0L)
    private val connectLock = Any()
    private var connectStreamJob: Job? = null
    private var connectStatePushJob: Job? = null
    private var progressBridgeJob: Job? = null

    init {
        startDownloadProgressObserver()
    }

    private fun startDownloadProgressObserver() {
        val provider = downloadRuntimeProvider ?: return
        progressBridgeJob = scope.launch {
            val runtime = runCatching { provider() }.getOrNull() ?: return@launch
            if (runtime.activeCount.value == 0) {
                runCatching { runtime.engine.resetStaleActiveToPending() }
                runtime.progressStore.notifyWantedChanged()
            }
            val finishedTracker = SpotikDownloadFinishedTracker()
            combine(
                runtime.progress,
                runtime.activeCount,
                runtime.summary,
                runtime.progressStore.revision,
            ) { progressMap, activeCount, summary, _ ->
                val wanted = runCatching { storeProvider().loadWanted() }.getOrDefault(emptyList())
                val tracksById = runCatching { storeProvider().loadTracks().associateBy { it.id } }
                    .getOrDefault(emptyMap())
                val banner = SpotikDownloadStatusAggregator.build(
                    wanted = wanted,
                    progress = progressMap,
                    activeCount = activeCount,
                    tracksById = tracksById,
                    summary = summary,
                )
                val finishedAt = finishedTracker.update(banner.running, banner.completed)
                val firstErr = banner.firstErrorCode
                val items = buildPonifyDownloadItems(
                    wanted = wanted,
                    progressMap = progressMap,
                    tracksById = tracksById,
                )
                PonifyDownloadProgress(
                    running = banner.running,
                    total = banner.total,
                    processed = banner.processed,
                    done = banner.done,
                    failed = banner.failed,
                    needsManual = banner.needsManual,
                    currentTrackId = banner.currentTrackId,
                    currentTitle = banner.currentTitle,
                    currentArtist = banner.currentArtist,
                    lastError = firstErr,
                    lastErrorCode = firstErr,
                    lastErrorHint = firstErr,
                    finishedAt = finishedAt,
                    items = items,
                )
            }.collect { mapped ->
                _downloadProgress.value = mapped
            }
        }
    }

    internal fun cachedManifestTracks(): List<PonifyTrackInfo> = lastLoadedTracks

    internal fun cachedLocalFullTracks(): List<FullTrack> = resolveAllLocalTracks()

    private fun allowInsecureFor(url: String): Boolean =
        PonifyRuntime.allowInsecureHttp(url, debugBuild)

    private fun resolveServerUrl(explicit: String? = null): String? =
        explicit?.trim()?.takeIf { it.isNotEmpty() }
            ?: accountStore.serverUrl.trim().takeIf { it.isNotEmpty() }

    private fun readTokenOrNull(): String? =
        accountStore.getToken()?.takeIf { it.isNotBlank() }

    private fun mapQuality(quality: PonifyDownloadQuality): DownloaderQuality = when (quality) {
        PonifyDownloadQuality.ASK_EVERY_TIME -> DownloaderQuality.ASK_EVERY_TIME
        PonifyDownloadQuality.BEST_AVAILABLE -> DownloaderQuality.BEST_AVAILABLE
        PonifyDownloadQuality.LOSSLESS_ONLY -> DownloaderQuality.LOSSLESS_ONLY
        PonifyDownloadQuality.LOSSY_HIGH -> DownloaderQuality.LOSSY_HIGH
    }

    private fun ponifyTrackToFullTrack(t: PonifyTrackInfo): FullTrack? {
        val uri = t.playbackUri?.takeIf { it.isNotBlank() }
            ?: t.localPath?.takeIf { it.isNotBlank() }?.let { localPath ->
                when {
                    localPath.startsWith("content://") || localPath.startsWith("file://") -> localPath
                    else -> File(localPath).toURI().toASCIIString()
                }
            }
            ?: return null
        val coverImages = t.artworkUrl?.takeIf { it.isNotBlank() }?.let { listOf(SpotifyImage(it)) }.orEmpty()
        val album = t.album?.takeIf { it.isNotBlank() }?.let { SimpleAlbum(name = it, images = coverImages) }
            ?: if (coverImages.isNotEmpty()) SimpleAlbum(name = "", images = coverImages) else null
        return FullTrack(
            id = TrackRef.Local(uri).raw,
            name = t.title.ifBlank { t.id },
            artists = t.artists.map { SimpleArtist(name = it) },
            album = album,
            durationMs = (t.durationMs ?: 0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            externalUri = t.artworkUrl.orEmpty(),
        )
    }

    private fun resolveAllLocalTracks(): List<FullTrack> {
        val merged = LinkedHashMap<String, FullTrack>()
        fun addAll(list: List<FullTrack>) {
            for (t in list) {
                val key = t.id?.takeIf { it.isNotBlank() } ?: "${t.name}|${t.externalUri}"
                merged.putIfAbsent(key, t)
            }
        }
        addAll(activePlayerController?.state?.value?.queue.orEmpty())
        addAll(lastLocalLibraryTracks)
        addAll(lastLoadedTracks.filter { it.onDevice }.mapNotNull(::ponifyTrackToFullTrack))
        return merged.values.toList()
    }

    override fun updateLocalLibrary(tracks: List<FullTrack>) {
        lastLocalLibraryTracks = tracks
    }

    private fun maybeStartConnectSession() {
        val player = activePlayerController ?: return
        if (resolveServerUrl() != null && readTokenOrNull() != null) {
            startConnectSession(player)
        }
    }

    private fun ConnectPlaybackState.toUi(): PonifyConnectPlaybackState = PonifyConnectPlaybackState(
        trackId = trackId,
        title = title,
        artists = artists.orEmpty(),
        album = album,
        artworkUrl = artworkUrl,
        positionMs = positionMs,
        durationMs = durationMs,
        isPlaying = isPlaying,
        volume = volume,
        shuffle = shuffle,
        repeatMode = repeatMode,
        queueTrackIds = queueTrackIds.orEmpty(),
        queueIndex = queueIndex,
        updatedAt = updatedAt,
    )

    private fun ConnectDevice.toUi(): PonifyConnectDevice = PonifyConnectDevice(
        deviceId = deviceId,
        deviceName = deviceName,
        platform = platform,
        status = status,
        isActive = isActive,
        current = current,
        lastSeenAt = lastSeenAt,
        playbackState = playbackState?.toUi(),
    )

    private fun makeConnectController(): PonifyConnectController {
        val deviceId = accountStore.deviceId.ifBlank { "android" }
        return PonifyConnectController(
            localDeviceName = { deviceId },
            localDeviceId = { deviceId },
            manifestTracksProvider = { lastLoadedTracks },
            localTracksProvider = { resolveAllLocalTracks() },
            onReportTrackMissing = { trackId, title, skippedToTrackId ->
                withContext(ioDispatcher) {
                    val url = resolveServerUrl() ?: return@withContext
                    val token = readTokenOrNull() ?: return@withContext
                    val client = httpClientFactory()
                    try {
                        PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                            .reportTrackMissing(url, token, trackId, title, skippedToTrackId)
                    } catch (e: Exception) {
                        log("connect reportTrackMissing failed: ${e.message}")
                    } finally {
                        runCatching { client.close() }
                    }
                }
            },
            onMissingPrompt = { prompt -> PonifyConnectSharedState.missingTrackPrompt.value = prompt },
        )
    }

    private fun libraryRootPath(): String =
        runCatching {
            File(Environment.getExternalStorageDirectory(), "Music/Ponify").absolutePath
        }.getOrDefault("/storage/emulated/0/Music/Ponify")

    override suspend fun load(): PonifySyncStatus = withContext(Dispatchers.IO) {
        val serverUrl = accountStore.serverUrl
        val deviceId = accountStore.deviceId
        val hasToken = accountStore.hasToken()
        val libraryRoot = libraryRootPath()
        var cursor = 0L
        var pending = 0
        var lastSync: String? = null
        var lastError: String? = null
        val tracks = ArrayList<PonifyTrackInfo>()
        val albums = ArrayList<PonifyAlbumInfo>()
        val wanted = ArrayList<PonifyWantedInfo>()

        runCatching {
            val store = storeProvider()
            if (context != null) {
                val nowMs = System.currentTimeMillis()
                val prevMs = lastAutoScanMs.get()
                if (nowMs - prevMs >= 3_000L && lastAutoScanMs.compareAndSet(prevMs, nowMs)) {
                    runCatching { PonifyLocalLibraryScanner.scanAndReconcile(context, store, libraryMutex) }
                }
            }
            cursor = store.cursorValue()
            pending = store.pendingOutboxCount()
            lastSync = store.getMeta(PonifyAndroidSyncExecutor.META_LAST_SYNC_AT)
            lastError = store.getMeta(PonifyAndroidSyncExecutor.META_LAST_ERROR)
            _statsEnabled.value = store.isStatsEnabled()
            _statsPendingCount.value = store.pendingListeningEvents(limit = 500).size
            val localRows = store.loadLocalTracks()
            val active = store.loadTracks().filter { !it.deleted }
            active.forEach { t ->
                val rel = t.path
                val localRow = rel?.let { localRows[it] }
                    ?: t.id.takeIf { it.isNotBlank() }?.let { id -> localRows.values.firstOrNull { it.trackId == id } }
                val onDevice = localRow?.state == SpotikLocalTrackState.PRESENT
                val resolvedRel = rel ?: localRow?.relPath
                val playbackUri = if (onDevice) {
                    SpotikDownloadStateStore.load(store, t.id)?.localUri?.takeIf { it.isNotBlank() }
                        ?: localRow?.absPath?.takeIf { it.isNotBlank() }?.let { abs ->
                            if (abs.startsWith("content://") || abs.startsWith("file://")) abs else File(abs).toURI().toASCIIString()
                        }
                } else {
                    null
                }
                val albumKey = t.album?.takeIf { it.isNotBlank() }?.let { album ->
                    (t.albumArtist?.takeIf { it.isNotBlank() } ?: t.artists.firstOrNull() ?: "") + "|" + album
                }
                val trackSources = buildList<PonifyTrackSource> {
                    fun addSource(obj: JsonObject?) {
                        val type = runCatching { obj?.get("type")?.jsonPrimitive?.content?.trim() }
                            .getOrNull()?.takeIf { it.isNotEmpty() } ?: return
                        val quality = runCatching { obj?.get("quality")?.jsonPrimitive?.content?.trim() }.getOrNull()
                        val item = PonifyTrackSource(type = type, quality = quality)
                        if (none { it.type.equals(item.type, ignoreCase = true) && it.quality == item.quality }) {
                            add(item)
                        }
                    }
                    addSource(t.source)
                    t.altSources.forEach(::addSource)
                }
                tracks += PonifyTrackInfo(
                    id = t.id,
                    title = t.title.orEmpty(),
                    artists = t.artists,
                    album = t.album,
                    albumKey = albumKey,
                    addedAt = t.addedAt,
                    topRank = t.topRank,
                    contexts = t.contexts,
                    relPath = resolvedRel,
                    localPath = localRow?.absPath,
                    durationMs = t.durationMs,
                    onDevice = onDevice,
                    isLiked = "liked" in t.contexts,
                    artworkUrl = t.artworkUrl,
                    isrc = t.isrc,
                    sources = trackSources,
                    genres = t.genres.orEmpty(),
                    playbackUri = playbackUri,
                )
            }
            val byAlbum = active.groupBy { t ->
                val album = t.album?.takeIf { it.isNotBlank() } ?: UNKNOWN_ALBUM_KEY
                val artist = t.albumArtist?.takeIf { it.isNotBlank() } ?: t.artists.firstOrNull() ?: UNKNOWN_ARTIST_KEY
                "$artist|$album"
            }
            byAlbum.forEach { (key, list) ->
                val completion = list.mapNotNull { it.albumCompletion }.maxByOrNull { it.expectedTotal }
                val title = list.firstNotNullOfOrNull { it.album?.takeIf { a -> a.isNotBlank() } }.orEmpty()
                val artist = list.firstNotNullOfOrNull { it.albumArtist?.takeIf { a -> a.isNotBlank() } }
                    ?: list.firstOrNull()?.artists?.firstOrNull().orEmpty()
                val ids = list.map { it.id }
                val present = tracks.count { it.albumKey == key && it.onDevice }
                albums += PonifyAlbumInfo(
                    key = key,
                    title = title,
                    artist = artist,
                    complete = completion?.complete ?: false,
                    expectedTotal = completion?.expectedTotal ?: list.size,
                    expectedTrackIds = completion?.expectedTrackIds ?: ids,
                    trackIds = ids,
                    presentCount = present,
                    legacyV1 = completion == null,
                    artworkUrl = list.asSequence()
                        .mapNotNull { it.artworkUrl?.takeIf { url -> url.isNotBlank() } }
                        .firstOrNull(),
                )
            }
            store.loadWanted().forEach { w ->
                wanted += PonifyWantedInfo(w.trackId, w.relPath, w.state, w.recipeJson, w.attempts, w.lastError)
            }
        }.onFailure { err ->
            log("load failed: ${err.javaClass.simpleName}: ${err.message}")
        }

        val playlistsDir = context?.let { PonifyRuntime.playlistsDir(it) }
        val m3uFiles = runCatching {
            playlistsDir?.listFiles { f -> f.isFile && f.extension == "m3u8" }?.map { it.name }?.sorted().orEmpty()
        }.getOrDefault(emptyList())
        lastLoadedTracks = tracks

        PonifySyncStatus(
            configured = serverUrl.isNotBlank() && deviceId.isNotBlank(),
            serverUrl = serverUrl,
            deviceId = deviceId,
            hasToken = hasToken,
            libraryRoot = libraryRoot,
            cursor = cursor,
            pendingOps = pending,
            lastSyncAt = lastSync,
            lastError = lastError,
            protocol = runCatching { storeProvider().getMeta("last_protocol")?.toIntOrNull() }.getOrNull(),
            tracks = tracks,
            albums = albums.sortedBy { it.title.lowercase() },
            wanted = wanted,
            playlistsDir = playlistsDir?.absolutePath.orEmpty(),
            m3uFiles = m3uFiles,
        )
    }

    override suspend fun saveConfig(serverUrl: String, deviceId: String): PonifyMessage? = withContext(Dispatchers.IO) {
        val url = serverUrl.trim()
        val device = deviceId.trim()
        if (url.isEmpty()) return@withContext PonifyMessage(PonifyMessageCode.MISSING_SERVER)
        if (!device.matches(Regex("^[A-Za-z0-9_.-]{1,64}$"))) {
            return@withContext PonifyMessage(PonifyMessageCode.INVALID_DEVICE_ID)
        }
        val secureOk = runCatching { SpotikApi.validateBaseUrl(url, allowInsecureHttp = false) }.isSuccess
        val localOk = allowInsecureFor(url) &&
            runCatching { SpotikApi.validateBaseUrl(url, allowInsecureHttp = true) }.isSuccess
        if (!secureOk && !localOk) {
            return@withContext PonifyMessage(PonifyMessageCode.INVALID_SERVER_URL)
        }
        accountStore.serverUrl = url
        accountStore.deviceId = device
        runCatching { storeProvider().setMeta("device_id", device) }
        log("config saved device=$device server=${url.substringBefore('?')}")
        maybeStartConnectSession()
        null
    }

    override suspend fun saveToken(token: String): PonifyMessage? = withContext(Dispatchers.IO) {
        val clean = token.trim()
        if (clean.isEmpty()) return@withContext PonifyMessage(PonifyMessageCode.EMPTY_TOKEN)
        accountStore.saveToken(clean).fold(
            onSuccess = {
                log("token saved in Android Keystore")
                context?.let { PonifyUnifiedPushManager.registerIfAvailable(it) }
                maybeStartConnectSession()
                null
            },
            onFailure = { err ->
                log("token save refused: ${err.javaClass.simpleName}")
                PonifyMessage(PonifyMessageCode.SAVE_TOKEN_FAILED, err.message)
            },
        )
    }

    override suspend fun clearToken() = withContext(Dispatchers.IO) {
        stopConnectSession()
        context?.let { PonifyUnifiedPushManager.unregister(it) }
        accountStore.clearToken()
        log("token cleared")
    }

    override suspend fun testConnection(): PonifyTestResult = withContext(Dispatchers.IO) {
        val serverUrl = resolveServerUrl()
            ?: return@withContext PonifyTestResult(false, PonifyMessage(PonifyMessageCode.CONNECTION_CONFIG_MISSING))
        val token = readTokenOrNull()
            ?: return@withContext PonifyTestResult(false, PonifyMessage(PonifyMessageCode.CONNECTION_TOKEN_MISSING))
        val started = System.currentTimeMillis()
        val client = httpClientFactory()
        try {
            val api = SpotikApi(
                client = client,
                baseUrl = serverUrl,
                tokenProvider = { token },
                maxAttempts = 2,
                allowInsecureHttp = allowInsecureFor(serverUrl),
            )
            val health = api.healthz()
            api.time()
            val ms = System.currentTimeMillis() - started
            log("health ok protocol=${health.protocolVersion} ms=$ms")
            PonifyTestResult(
                true,
                PonifyMessage(
                    PonifyMessageCode.CONNECTED,
                    health.protocolVersion.toString(),
                    ms.toString(),
                    health.features.joinToString().ifBlank { "—" },
                ),
            )
        } catch (e: Exception) {
            PonifyTestResult(
                false,
                PonifyMessage(PonifyMessageCode.CONNECTION_ERROR, SpotikLog.redact(e.message ?: e.javaClass.simpleName)),
            )
        } finally {
            runCatching { client.close() }
        }
    }

    override suspend fun syncNow(runFetcher: Boolean, writeM3u: Boolean): PonifyMessage = withContext(Dispatchers.IO) {
        val ctx = context ?: return@withContext PonifyMessage(PonifyMessageCode.BRIDGE_UNAVAILABLE)
        when (val outcome = PonifyAndroidSyncExecutor.runOnce(ctx, storeProvider(), accountStore, libraryMutex, writeM3u)) {
            is PonifySyncRunOutcome.Success -> {
                if (runFetcher) {
                    downloadMissing(writeM3u)
                }
                PonifyMessage(PonifyMessageCode.SYNC_DONE, outcome.syncedAtIso)
            }
            is PonifySyncRunOutcome.RateLimited -> {
                PonifySyncWorker.scheduleDelayed(ctx, outcome.retryAfterSeconds, writeM3u)
                PonifyMessage(PonifyMessageCode.SYNC_ERROR, "HTTP 429 (Retry-After ${outcome.retryAfterSeconds}s)")
            }
            is PonifySyncRunOutcome.AuthError ->
                PonifyMessage(PonifyMessageCode.SYNC_ERROR, "HTTP ${outcome.status}: ${outcome.message}")
            is PonifySyncRunOutcome.NotConfigured ->
                PonifyMessage(PonifyMessageCode.SYNC_NOT_CONFIGURED)
            is PonifySyncRunOutcome.Failed ->
                PonifyMessage(PonifyMessageCode.SYNC_ERROR, outcome.message)
        }
    }

    override suspend fun downloadMissing(
        writeM3u: Boolean,
        quality: PonifyDownloadQuality,
    ): PonifyMessage = withContext(Dispatchers.IO) {
        val provider = downloadRuntimeProvider
            ?: return@withContext PonifyMessage(PonifyMessageCode.BRIDGE_UNAVAILABLE)
        val runtime = provider()
        val store = storeProvider()
        val tracks = store.loadTracks().filter { !it.deleted }
        val localRows = store.loadLocalTracks()
        val missing = tracks.filter { t ->
            val rel = t.path
            rel == null || localRows[rel]?.state != SpotikLocalTrackState.PRESENT
        }
        val mappedQuality = mapQuality(quality)
        val pendingCount = store.loadWanted().count { it.state == SpotikWantedStates.PENDING }
        if (pendingCount > 0) {
            runtime.scheduler.enqueuePendingDownloads(mappedQuality)
            return@withContext PonifyMessage(PonifyMessageCode.DOWNLOAD_STARTED)
        }
        if (missing.isEmpty()) {
            return@withContext PonifyMessage(PonifyMessageCode.WANTED_NOT_FOUND)
        }
        runtime.scheduler.enqueueTracks(missing, mappedQuality)
        PonifyMessage(PonifyMessageCode.DOWNLOAD_STARTED)
    }

    override suspend fun downloadAlbum(
        albumKey: String,
        writeM3u: Boolean,
        quality: PonifyDownloadQuality,
    ): PonifyMessage = withContext(Dispatchers.IO) {
        val provider = downloadRuntimeProvider
            ?: return@withContext PonifyMessage(PonifyMessageCode.BRIDGE_UNAVAILABLE)
        val runtime = provider()
        val store = storeProvider()
        val albumTracks = store.loadTracks().filter { !it.deleted && albumKeyOf(it) == albumKey }
        if (albumTracks.isEmpty()) return@withContext PonifyMessage(PonifyMessageCode.WANTED_NOT_FOUND)
        val localRows = store.loadLocalTracks()
        val selected = albumTracks.filter { t ->
            val rel = t.path
            rel == null || localRows[rel]?.state != SpotikLocalTrackState.PRESENT
        }.ifEmpty { albumTracks }
        runtime.scheduler.enqueueTracks(selected, mapQuality(quality))
        PonifyMessage(PonifyMessageCode.DOWNLOAD_STARTED)
    }

    override suspend fun downloadTrack(
        trackId: String,
        writeM3u: Boolean,
        quality: PonifyDownloadQuality,
    ): PonifyMessage = withContext(Dispatchers.IO) {
        val provider = downloadRuntimeProvider
            ?: return@withContext PonifyMessage(PonifyMessageCode.BRIDGE_UNAVAILABLE)
        val runtime = provider()
        val track = storeProvider().loadTracks().firstOrNull {
            !it.deleted && (
                it.id == trackId ||
                    it.isrc?.equals(trackId, ignoreCase = true) == true ||
                    it.id.equals("trk_$trackId", ignoreCase = true)
                )
        } ?: return@withContext PonifyMessage(PonifyMessageCode.WANTED_NOT_FOUND)
        runtime.scheduler.enqueueTrack(track, mapQuality(quality))
        PonifyMessage(PonifyMessageCode.DOWNLOAD_STARTED)
    }

    override fun cancelDownload(): Boolean {
        val provider = downloadRuntimeProvider ?: return false
        val runtime = runCatching { provider() }.getOrNull() ?: return false
        val wasRunning = _downloadProgress.value.running || runtime.activeCount.value > 0
        scope.launch { runtime.scheduler.cancelAll() }
        return wasRunning
    }

    override suspend fun retryTrack(trackId: String): PonifyMessage = updateWanted(trackId, "retry")

    override suspend fun updateWanted(trackId: String, action: String): PonifyMessage = withContext(Dispatchers.IO) {
        runCatching {
            val outcome = libraryMutex.withLock {
                val store = storeProvider()
                val existing = store.loadWanted()
                if (existing.none { it.trackId == trackId }) {
                    return@withLock PonifyMessage(PonifyMessageCode.WANTED_NOT_FOUND)
                }
                val updated = when (action) {
                    "retry" -> existing.map {
                        if (it.trackId == trackId) {
                            it.copy(state = SpotikWantedStates.PENDING, attempts = 0, nextAt = null, lastError = null)
                        } else {
                            it
                        }
                    }
                    "manual" -> existing.map {
                        if (it.trackId == trackId) it.copy(state = SpotikWantedStates.NEEDS_MANUAL) else it
                    }
                    "cancel" -> existing.filterNot { it.trackId == trackId }
                    else -> return@withLock PonifyMessage(PonifyMessageCode.WANTED_UNKNOWN_ACTION)
                }
                store.replaceWanted(updated)
                if (action == "retry") {
                    SpotikDownloadStateStore.remove(store, trackId)
                }
                runCatching { downloadRuntimeProvider?.invoke()?.progressStore?.notifyWantedChanged() }
                when (action) {
                    "retry" -> PonifyMessage(PonifyMessageCode.WANTED_RETRY)
                    "manual" -> PonifyMessage(PonifyMessageCode.WANTED_MANUAL)
                    else -> PonifyMessage(PonifyMessageCode.WANTED_CANCEL)
                }
            }
            if (action == "retry" && outcome.code == PonifyMessageCode.WANTED_RETRY) {
                runCatching {
                    val runtime = downloadRuntimeProvider?.invoke()
                    val track = storeProvider().loadTracks().firstOrNull { !it.deleted && it.id == trackId }
                    if (runtime != null && track != null) {
                        runtime.scheduler.enqueueTrack(track)
                    }
                }
            }
            outcome
        }.getOrElse { PonifyMessage(PonifyMessageCode.WANTED_UPDATE_FAILED, it.message) }
    }

    override suspend fun lyricsForTrack(trackId: String?, localPath: String?): PonifyLyrics = withContext(Dispatchers.IO) {
        runCatching {
            val store = storeProvider()
            val tracks = store.loadTracks().filter { !it.deleted }
            val byId = if (!trackId.isNullOrBlank()) {
                tracks.firstOrNull {
                    it.id == trackId ||
                        it.isrc?.equals(trackId, ignoreCase = true) == true ||
                        it.id.equals("trk_$trackId", ignoreCase = true)
                }
            } else null
            val byPath = if (byId == null && !localPath.isNullOrBlank()) {
                val norm = localPath.replace('\\', '/')
                tracks.firstOrNull { t ->
                    val rel = t.path?.takeIf { it.isNotBlank() } ?: return@firstOrNull false
                    norm.endsWith(rel)
                }
            } else null
            val track = byId ?: byPath
            PonifyLyrics(
                plain = track?.lyrics?.takeIf { it.isNotBlank() },
                synced = track?.syncedLyrics?.takeIf { it.isNotBlank() },
            )
        }.getOrElse { PonifyLyrics() }
    }

    override suspend fun lyricsForPath(localPath: String?): PonifyLyrics = lyricsForTrack(null, localPath)

    // --- Auth (Telegram + QR pairing + Linked devices) ---

    override suspend fun startTelegramAuth(
        serverUrl: String,
        deviceId: String,
        deviceName: String,
        platform: String,
    ): Result<PonifyAuthTelegramStart> = withContext(Dispatchers.IO) {
        val url = serverUrl.trim()
        runCatching {
            val client = httpClientFactory()
            try {
                val resp = PonifyAuthApi(client, url, allowInsecureHttp = allowInsecureFor(url))
                    .startTelegramAuth(deviceId, deviceName, platform)
                PonifyAuthTelegramStart(
                    challengeId = resp.challengeId,
                    pollToken = resp.pollToken,
                    botUsername = resp.botUsername,
                    deepLink = resp.deepLink,
                    expiresAt = resp.expiresAt,
                )
            } finally {
                runCatching { client.close() }
            }
        }
    }

    override suspend fun startPairAuth(
        serverUrl: String,
        deviceId: String,
        deviceName: String,
        platform: String,
    ): Result<PonifyAuthPairStart> = withContext(Dispatchers.IO) {
        val url = serverUrl.trim()
        runCatching {
            val client = httpClientFactory()
            try {
                val resp = PonifyAuthApi(client, url, allowInsecureHttp = allowInsecureFor(url))
                    .startPairAuth(deviceId, deviceName, platform)
                PonifyAuthPairStart(
                    challengeId = resp.challengeId,
                    pollToken = resp.pollToken,
                    pairCode = resp.pairCode,
                    qrUri = resp.qrUri,
                    expiresAt = resp.expiresAt,
                )
            } finally {
                runCatching { client.close() }
            }
        }
    }

    override suspend fun approvePairAuth(
        serverUrl: String,
        challengeId: String,
        pairCode: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val url = resolveServerUrl(serverUrl)
            ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull()
            ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        runCatching {
            val client = httpClientFactory()
            try {
                PonifyAuthApi(client, url, tokenProvider = { token }, allowInsecureHttp = allowInsecureFor(url))
                    .approvePairAuth(challengeId = challengeId, pairCode = pairCode, token = token)
                Unit
            } finally {
                runCatching { client.close() }
            }
        }
    }

    override suspend fun pollAuth(
        serverUrl: String,
        challengeId: String,
        pollToken: String,
    ): Result<PonifyAuthPollResult> = withContext(Dispatchers.IO) {
        val url = serverUrl.trim()
        runCatching {
            val client = httpClientFactory()
            try {
                val resp = PonifyAuthApi(client, url, allowInsecureHttp = allowInsecureFor(url))
                    .pollAuth(challengeId, pollToken)
                PonifyAuthPollResult(
                    status = resp.status,
                    deviceToken = resp.deviceToken,
                    deviceId = resp.deviceId,
                    userId = resp.userId,
                    expiresAt = resp.expiresAt,
                )
            } finally {
                runCatching { client.close() }
            }
        }
    }

    override suspend fun listLinkedDevices(): Result<List<PonifyLinkedDevice>> = withContext(Dispatchers.IO) {
        val url = resolveServerUrl()
            ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull()
            ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        runCatching {
            val client = httpClientFactory()
            try {
                PonifyAuthApi(client, url, tokenProvider = { token }, allowInsecureHttp = allowInsecureFor(url))
                    .listDevices(token)
                    .map { d ->
                        PonifyLinkedDevice(
                            deviceId = d.deviceId,
                            deviceName = d.deviceName,
                            platform = d.platform,
                            createdBy = d.createdBy,
                            createdAt = d.createdAt,
                            lastSeenAt = d.lastSeenAt,
                            revoked = d.revoked,
                            current = d.current,
                        )
                    }
            } finally {
                runCatching { client.close() }
            }
        }
    }

    override suspend fun revokeLinkedDevice(deviceId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val url = resolveServerUrl()
            ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull()
            ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        runCatching {
            val client = httpClientFactory()
            try {
                PonifyAuthApi(client, url, tokenProvider = { token }, allowInsecureHttp = allowInsecureFor(url))
                    .revokeDevice(deviceId, token)
                Unit
            } finally {
                runCatching { client.close() }
            }
        }
    }

    // --- Ponify Connect ---

    override fun startConnectSession(playerController: PlayerController) {
        synchronized(connectLock) {
            activePlayerController = playerController
            if (connectStreamJob?.isActive == true) return
            val url = resolveServerUrl() ?: return
            val token = readTokenOrNull() ?: return
            val controller = makeConnectController()
            connectStreamJob = scope.launch {
                val client = httpClientFactory()
                val connectClient = PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                try {
                    runCatching {
                        val initial = connectClient.fetchDevices(url, token).map { it.toUi() }
                        PonifyConnectSharedState.devices.value = initial
                        PonifyConnectSharedState.activeDeviceId.value = initial.firstOrNull { it.isActive }?.deviceId
                    }
                    connectClient.streamEvents(url, token).collect { event ->
                        when (event) {
                            is ConnectEvent.DevicesUpdated -> {
                                val uiList = event.devices.map { it.toUi() }
                                PonifyConnectSharedState.devices.value = uiList
                                PonifyConnectSharedState.activeDeviceId.value =
                                    uiList.firstOrNull { it.isActive }?.deviceId
                            }
                            is ConnectEvent.StateUpdated -> {
                                if (event.isActive) PonifyConnectSharedState.activeDeviceId.value = event.deviceId
                                PonifyConnectSharedState.remotePlaybackState.value = event.state.toUi()
                            }
                            is ConnectEvent.TransferReceived -> {
                                val t = event.transfer
                                dispatchConnectTransfer(
                                    controller = controller,
                                    transfer = PonifyConnectTransferPayload(
                                        trackId = t.trackId,
                                        positionMs = t.positionMs,
                                        isPlaying = t.isPlaying,
                                        queueTrackIds = t.queueTrackIds.orEmpty(),
                                        queueIndex = t.queueIndex,
                                        shuffle = t.shuffle,
                                        repeatMode = t.repeatMode,
                                    ),
                                    playerController = playerController,
                                )
                            }
                            is ConnectEvent.CommandReceived -> {
                                val c = event.command
                                dispatchConnectCommand(
                                    controller = controller,
                                    command = PonifyConnectCommandPayload(
                                        type = c.type,
                                        fromDeviceId = c.fromDeviceId,
                                        payloadJson = c.payload?.toString(),
                                    ),
                                    playerController = playerController,
                                )
                            }
                            is ConnectEvent.TrackMissing -> {
                                val devName = PonifyConnectSharedState.devices.value
                                    .firstOrNull { it.deviceId == event.fromDeviceId }?.deviceName
                                controller.handleRemoteTrackMissing(
                                    trackId = event.trackId,
                                    title = event.title,
                                    fromDeviceId = event.fromDeviceId,
                                    fromDeviceName = devName,
                                    skippedToTrackId = event.skippedToTrackId,
                                )
                            }
                            is ConnectEvent.Disconnected -> {
                                event.reason?.let { log("connect stream disconnected: $it") }
                            }
                        }
                    }
                } finally {
                    runCatching { client.close() }
                }
            }
            connectStatePushJob?.cancel()
            connectStatePushJob = scope.launch {
                val client = httpClientFactory()
                val connectClient = PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                try {
                    while (true) {
                        delay(5_000L)
                        val st = playerController.state.value
                        val track = st.currentTrack ?: continue
                        val payload = ConnectPlaybackState(
                            trackId = track.id,
                            title = track.name,
                            artists = track.artists.map { it.name },
                            album = track.album?.name,
                            positionMs = st.positionMs,
                            durationMs = st.durationMs.takeIf { it > 0L },
                            isPlaying = st.isPlaying,
                            shuffle = st.isShuffle,
                            repeatMode = st.repeatMode.wire(),
                            queueTrackIds = st.queue.mapNotNull { it.id },
                        )
                        runCatching { connectClient.pushState(url, token, payload) }
                    }
                } finally {
                    runCatching { client.close() }
                }
            }
        }
    }

    /** Dispatches incoming Connect transfers on [mainDispatcher] so Media3 Player is only touched on main. */
    internal suspend fun dispatchConnectTransfer(
        controller: PonifyConnectController,
        transfer: PonifyConnectTransferPayload,
        playerController: PlayerController,
    ) = withContext(mainDispatcher) {
        controller.handleTransfer(transfer, playerController)
    }

    /** Dispatches incoming Connect commands on [mainDispatcher] so Media3 Player is only touched on main. */
    internal suspend fun dispatchConnectCommand(
        controller: PonifyConnectController,
        command: PonifyConnectCommandPayload,
        playerController: PlayerController,
    ) = withContext(mainDispatcher) {
        controller.handleCommand(command, playerController)
    }

    fun isConnectSessionActive(): Boolean = synchronized(connectLock) {
        connectStreamJob?.isActive == true
    }

    override fun stopConnectSession() {
        synchronized(connectLock) {
            connectStreamJob?.cancel()
            connectStreamJob = null
            connectStatePushJob?.cancel()
            connectStatePushJob = null
        }
    }

    override suspend fun refreshConnectDevices(): Result<List<PonifyConnectDevice>> = withContext(Dispatchers.IO) {
        val url = resolveServerUrl()
            ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull()
            ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        runCatching {
            val client = httpClientFactory()
            try {
                val list = PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                    .fetchDevices(url, token)
                    .map { it.toUi() }
                PonifyConnectSharedState.devices.value = list
                PonifyConnectSharedState.activeDeviceId.value = list.firstOrNull { it.isActive }?.deviceId
                list
            } finally {
                runCatching { client.close() }
            }
        }
    }

    override suspend fun transferPlaybackTo(targetDeviceId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val url = resolveServerUrl()
            ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull()
            ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        val st = activePlayerController?.state?.value
        val track = st?.currentTrack
        val queueIds = st?.queue?.mapNotNull { it.id }.orEmpty()
        val trackId = track?.id ?: queueIds.firstOrNull() ?: ""
        runCatching {
            val client = httpClientFactory()
            try {
                PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                    .transferPlayback(
                        url,
                        token,
                        ConnectTransferRequest(
                            targetDeviceId = targetDeviceId,
                            trackId = trackId,
                            positionMs = st?.positionMs ?: 0L,
                            isPlaying = st?.isPlaying ?: true,
                            queueTrackIds = queueIds.takeIf { it.isNotEmpty() },
                            queueIndex = st?.let { cur -> cur.queue.indexOfFirst { it.id == trackId }.coerceAtLeast(0) } ?: 0,
                            shuffle = st?.isShuffle ?: false,
                            repeatMode = st?.repeatMode?.wire(),
                        ),
                    )
                Unit
            } finally {
                runCatching { client.close() }
            }
        }
    }

    override suspend fun sendRemoteCommand(
        targetDeviceId: String,
        type: String,
        payloadJson: String?,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val url = resolveServerUrl()
            ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull()
            ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        val element = payloadJson?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { Json.parseToJsonElement(raw) }.getOrNull()
        }
        runCatching {
            val client = httpClientFactory()
            try {
                PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                    .sendCommand(url, token, targetDeviceId, type, element)
                Unit
            } finally {
                runCatching { client.close() }
            }
        }
    }

    override fun dismissMissingTrackPrompt() {
        PonifyConnectSharedState.missingTrackPrompt.value = null
    }

    // --- Listening Stats ---

    override suspend fun setStatsEnabled(enabled: Boolean) = withContext(Dispatchers.IO) {
        _statsEnabled.value = enabled
        runCatching {
            val store = storeProvider()
            store.setStatsEnabled(enabled)
            _statsPendingCount.value = store.pendingListeningEvents(limit = 500).size
        }
        Unit
    }

    override suspend fun recordListeningSegment(segment: PonifyListeningSegment): Boolean = withContext(Dispatchers.IO) {
        if (!_statsEnabled.value) return@withContext false
        val url = resolveServerUrl()
        val token = readTokenOrNull()
        val client = if (url != null && token != null) httpClientFactory() else null
        try {
            val store = storeProvider()
            val tracker = ListeningStatsTracker(
                store = store,
                api = client?.let { ListeningStatsApi(it, allowInsecureHttp = allowInsecureFor(url.orEmpty())) },
                serverUrlProvider = { url },
                tokenProvider = { token },
            )
            val uniqueEventId = "evt_${System.currentTimeMillis()}_${statsEventSeq.incrementAndGet()}_${segment.trackId.hashCode().toUInt()}"
            val recorded = tracker.recordSegment(
                trackId = segment.trackId,
                title = segment.title,
                artists = segment.artists,
                album = segment.album,
                genres = segment.genres,
                startedAt = segment.startedAt,
                listenedMs = segment.listenedMs,
                durationMs = segment.durationMs,
                completed = segment.completed,
                sourceContext = segment.sourceContext,
                eventId = uniqueEventId,
            )
            _statsPendingCount.value = store.pendingListeningEvents(limit = 500).size
            recorded
        } catch (e: Exception) {
            log("stats record failed: ${e.message}")
            false
        } finally {
            runCatching { client?.close() }
        }
    }

    override suspend fun loadStatsSummary(period: PonifyStatsPeriod): PonifyStatsSummary = withContext(Dispatchers.IO) {
        val corePeriod = when (period) {
            PonifyStatsPeriod.DAYS_7 -> StatsPeriod.DAYS_7
            PonifyStatsPeriod.DAYS_30 -> StatsPeriod.DAYS_30
            PonifyStatsPeriod.DAYS_365 -> StatsPeriod.DAYS_365
            PonifyStatsPeriod.ALL -> StatsPeriod.ALL
        }
        runCatching {
            val tracker = ListeningStatsTracker(store = storeProvider())
            val s = tracker.localSummary(corePeriod)
            PonifyStatsSummary(
                period = s.period,
                totalListenedMs = s.totalListenedMs,
                totalPlays = s.totalPlays,
                topTracks = s.topTracks.map {
                    PonifyTopTrackStat(it.trackId, it.title, it.artists, it.album, it.plays, it.listenedMs)
                },
                topArtists = s.topArtists.map { PonifyTopNameStat(it.name, it.plays, it.listenedMs) },
                topAlbums = s.topAlbums.map { PonifyTopNameStat(it.name, it.plays, it.listenedMs) },
                topGenres = s.topGenres.map { PonifyTopNameStat(it.name, it.plays, it.listenedMs) },
                byDevice = s.byDevice.map { PonifyDeviceStats(it.deviceId, it.plays, it.listenedMs) },
            )
        }.getOrElse { PonifyStatsSummary(period = period.key) }
    }

    override suspend fun flushStatsNow(): Int = withContext(Dispatchers.IO) {
        val url = resolveServerUrl() ?: return@withContext 0
        val token = readTokenOrNull() ?: return@withContext 0
        val client = httpClientFactory()
        try {
            val store = storeProvider()
            val tracker = ListeningStatsTracker(
                store = store,
                api = ListeningStatsApi(client, allowInsecureHttp = allowInsecureFor(url)),
                serverUrlProvider = { url },
                tokenProvider = { token },
            )
            val flushed = tracker.flushPending()
            _statsPendingCount.value = store.pendingListeningEvents(limit = 500).size
            flushed
        } catch (e: Exception) {
            log("stats flush failed: ${e.message}")
            0
        } finally {
            runCatching { client.close() }
        }
    }

    override suspend fun clearStats(includeServer: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val url = resolveServerUrl()
        val token = readTokenOrNull()
        val client = if (includeServer && url != null && token != null) httpClientFactory() else null
        runCatching {
            val store = storeProvider()
            val tracker = ListeningStatsTracker(
                store = store,
                api = client?.let { ListeningStatsApi(it, allowInsecureHttp = allowInsecureFor(url.orEmpty())) },
                serverUrlProvider = { url },
                tokenProvider = { token },
            )
            tracker.clearStats(includeServer = includeServer)
            _statsPendingCount.value = 0
        }.also {
            runCatching { client?.close() }
        }
    }

    override fun openExternalUrl(url: String): Boolean = externalUrlOpener(url)

    private fun albumKeyOf(t: Track): String {
        val album = t.album?.takeIf { it.isNotBlank() } ?: UNKNOWN_ALBUM_KEY
        val artist = t.albumArtist?.takeIf { it.isNotBlank() } ?: t.artists.firstOrNull() ?: UNKNOWN_ARTIST_KEY
        return "$artist|$album"
    }

    companion object {
        private const val TAG = "AndroidPonifyBridge"
        private const val UNKNOWN_ALBUM_KEY = "__unknown_album__"
        private const val UNKNOWN_ARTIST_KEY = "__unknown_artist__"

        internal fun openAndroidExternalUrl(context: Context?, url: String): Boolean {
            val ctx = context ?: return false
            val trimmed = url.trim()
            val scheme = runCatching { URI(trimmed).scheme?.lowercase() }.getOrNull().orEmpty()
            if (scheme != "http" && scheme != "https" && scheme != "tg") return false
            return runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.applicationContext.startActivity(intent)
                true
            }.getOrDefault(false)
        }
    }
}


internal fun buildPonifyDownloadItems(
    wanted: List<WantedRow>,
    progressMap: Map<String, SpotikDownloadProgress>,
    tracksById: Map<String, Track>,
    limit: Int = 150,
): List<PonifyDownloadItem> {
    val wantedById = wanted.associateBy { it.trackId }
    val allIds = LinkedHashSet<String>()
    allIds.addAll(progressMap.keys)
    wanted.forEach { allIds.add(it.trackId) }

    fun sourceFromJson(obj: JsonObject?): String? {
        if (obj == null) return null
        val type = runCatching { obj["type"]?.jsonPrimitive?.contentOrNull }.getOrNull()
        val quality = runCatching { obj["quality"]?.jsonPrimitive?.contentOrNull }.getOrNull()
        return formatSpotikSourceLabel(type, quality)
    }

    fun sourceFromRecipeJson(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val obj = runCatching { SpotikJson.decodeFromString(JsonObject.serializer(), raw) }.getOrNull()
        return sourceFromJson(obj)
    }

    fun mapPhase(raw: String?): PonifyDownloadItemPhase = when (raw?.lowercase()) {
        SpotikWantedStates.SEARCHING -> PonifyDownloadItemPhase.SEARCHING
        SpotikWantedStates.DOWNLOADING -> PonifyDownloadItemPhase.DOWNLOADING
        SpotikWantedStates.VERIFYING -> PonifyDownloadItemPhase.VERIFYING
        SpotikWantedStates.IMPORTING -> PonifyDownloadItemPhase.IMPORTING
        SpotikWantedStates.DONE -> PonifyDownloadItemPhase.DONE
        SpotikWantedStates.FAILED -> PonifyDownloadItemPhase.FAILED
        SpotikWantedStates.NEEDS_MANUAL -> PonifyDownloadItemPhase.NEEDS_MANUAL
        "cancelled" -> PonifyDownloadItemPhase.CANCELLED
        else -> PonifyDownloadItemPhase.QUEUED
    }

    fun sortBucket(phase: PonifyDownloadItemPhase): Int = when (phase) {
        PonifyDownloadItemPhase.SEARCHING,
        PonifyDownloadItemPhase.DOWNLOADING,
        PonifyDownloadItemPhase.VERIFYING,
        PonifyDownloadItemPhase.TAGGING,
        PonifyDownloadItemPhase.IMPORTING,
        -> 0
        PonifyDownloadItemPhase.QUEUED -> 1
        PonifyDownloadItemPhase.FAILED,
        PonifyDownloadItemPhase.NEEDS_MANUAL,
        PonifyDownloadItemPhase.CANCELLED,
        -> 2
        PonifyDownloadItemPhase.DONE -> 3
    }

    val items = allIds.map { trackId ->
        val w = wantedById[trackId]
        val p = progressMap[trackId]
        val t = tracksById[trackId]
        val phase = mapPhase(p?.phase ?: w?.state)
        val downloaded = p?.downloaded ?: 0L
        val total = p?.total
        val progress = when (phase) {
            PonifyDownloadItemPhase.DONE -> 1f
            PonifyDownloadItemPhase.VERIFYING, PonifyDownloadItemPhase.IMPORTING ->
                SpotikDownloadStatusAggregator.progressFraction(downloaded, total) ?: 1f
            PonifyDownloadItemPhase.DOWNLOADING ->
                SpotikDownloadStatusAggregator.progressFraction(downloaded, total)
            else -> null
        }
        val title = p?.title?.takeIf { it.isNotBlank() }
            ?: t?.title?.takeIf { it.isNotBlank() }
            ?: trackId
        val artist = p?.artist?.takeIf { it.isNotBlank() }
            ?: t?.artists?.filter { it.isNotBlank() }?.joinToString(", ").orEmpty()
        val source = p?.source?.takeIf { it.isNotBlank() }
            ?: sourceFromRecipeJson(w?.recipeJson)
            ?: sourceFromJson(t?.source)
        val error = if (phase == PonifyDownloadItemPhase.FAILED || phase == PonifyDownloadItemPhase.NEEDS_MANUAL) {
            w?.lastError?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        PonifyDownloadItem(
            trackId = trackId,
            title = title,
            artist = artist,
            source = source,
            phase = phase,
            progress = progress,
            downloadedBytes = downloaded,
            totalBytes = total,
            speedBytesPerSec = p?.speedBytesPerSec,
            etaSeconds = p?.etaSeconds,
            error = error,
        )
    }

    if (items.size <= limit) {
        return items.sortedBy { sortBucket(it.phase) }
    }

    val active = items.filter { sortBucket(it.phase) == 0 }
    val queued = items.filter { sortBucket(it.phase) == 1 }
    val errors = items.filter { sortBucket(it.phase) == 2 }
    val done = items.filter { sortBucket(it.phase) == 3 }

    val kept = ArrayList<PonifyDownloadItem>(limit)
    kept.addAll(active.take(limit))
    if (kept.size < limit) kept.addAll(errors.take(limit - kept.size))
    if (kept.size < limit) kept.addAll(queued.take(limit - kept.size))
    if (kept.size < limit) kept.addAll(done.take(limit - kept.size))
    return kept.sortedBy { sortBucket(it.phase) }
}

internal class SpotikDownloadFinishedTracker(
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private var wasRunning = false
    var finishedAt: Long? = null
        private set

    fun update(running: Boolean, completed: Boolean): Long? {
        if (running) {
            wasRunning = true
            finishedAt = null
        } else if (wasRunning || (completed && finishedAt == null)) {
            wasRunning = false
            finishedAt = nowMs()
        }
        return finishedAt
    }
}
