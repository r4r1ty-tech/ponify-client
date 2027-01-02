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
import com.varuna.rustify.platform.KeystoreSecrets
import com.varuna.rustify.player.PlayerController
import com.varuna.rustify.ui.AppPlatform
import com.varuna.rustify.ponify.download.PonifyDownloadQuality as DownloaderQuality
import com.varuna.rustify.ponify.download.PonifyDownloadRuntime
import com.varuna.rustify.ponify.download.SpotikDownloadProgress
import com.varuna.rustify.ponify.download.SpotikDownloadStateStore
import com.varuna.rustify.ponify.download.SpotikDownloadStatusAggregator
import com.varuna.rustify.ponify.download.SpotikLocalTrackState
import com.varuna.rustify.ponify.download.SpotikWantedStates
import com.varuna.rustify.ponify.download.formatSpotikSourceLabel
import com.varuna.rustify.spotik.core.CanonicalJson
import com.varuna.rustify.spotik.core.ConnectDevice
import com.varuna.rustify.spotik.core.DiscoverAlbumDetailDto
import com.varuna.rustify.spotik.core.DiscoverAlbumSummaryDto
import com.varuna.rustify.spotik.core.DiscoverArtistDetailDto
import com.varuna.rustify.spotik.core.DiscoverArtistRefDto
import com.varuna.rustify.spotik.core.DiscoverFeedDto
import com.varuna.rustify.spotik.core.DiscoverSearchResponseDto
import com.varuna.rustify.spotik.core.DiscoverSimilarArtistDto
import com.varuna.rustify.spotik.core.DiscoverSourcesPlanner
import com.varuna.rustify.spotik.core.DiscoverTrackSummaryDto
import com.varuna.rustify.spotik.core.PonifyDiscoverApi
import com.varuna.rustify.spotik.core.SourceCandidateDto
import com.varuna.rustify.spotik.core.ConnectEvent
import com.varuna.rustify.spotik.core.ConnectPlaybackState
import com.varuna.rustify.spotik.core.ConnectTransferRequest
import com.varuna.rustify.spotik.core.CreatePlaylistRequest
import com.varuna.rustify.spotik.core.DeezerImportClient
import com.varuna.rustify.spotik.core.ExternalAuthCredential
import com.varuna.rustify.spotik.core.ExternalBatchImportPlanner
import com.varuna.rustify.spotik.core.ExternalImportException
import com.varuna.rustify.spotik.core.ExternalMusicService
import com.varuna.rustify.spotik.core.ExternalPlaylistSummary
import com.varuna.rustify.spotik.core.ExternalPlaylistTracks
import com.varuna.rustify.spotik.core.ExternalServiceClient
import com.varuna.rustify.spotik.core.Hlc
import com.varuna.rustify.spotik.core.HlcClock
import com.varuna.rustify.spotik.core.ImportInputKind
import com.varuna.rustify.spotik.core.ImportParseResponse
import com.varuna.rustify.spotik.core.ImportedTrackDto
import com.varuna.rustify.spotik.core.ListeningStatsApi
import com.varuna.rustify.spotik.core.ListeningStatsTracker
import com.varuna.rustify.spotik.core.PlaylistRow
import com.varuna.rustify.spotik.core.PonifyAuthApi
import com.varuna.rustify.spotik.core.PonifyConnectClient
import com.varuna.rustify.spotik.core.PonifyImportMatcher
import com.varuna.rustify.spotik.core.PonifyImportParser
import com.varuna.rustify.spotik.core.PonifyPlaylistApi
import com.varuna.rustify.spotik.core.Reducer
import com.varuna.rustify.spotik.core.Snapshot
import com.varuna.rustify.spotik.core.SpotikApi
import com.varuna.rustify.spotik.core.SpotikJson
import com.varuna.rustify.spotik.core.SpotikLog
import com.varuna.rustify.spotik.core.SpotikStore
import com.varuna.rustify.spotik.core.SpotifyImportClient
import com.varuna.rustify.spotik.core.StatsPeriod
import com.varuna.rustify.spotik.core.StoredOp
import com.varuna.rustify.spotik.core.Track
import com.varuna.rustify.spotik.core.UpdatePlaylistRequest
import com.varuna.rustify.spotik.core.WantedRow
import com.varuna.rustify.spotik.core.YandexImportClient
import com.varuna.rustify.spotik.core.registerExternalCredentialSecrets
import com.varuna.rustify.ui.spotik.PonifyAlbumInfo
import com.varuna.rustify.ui.spotik.PonifyAuthPairStart
import com.varuna.rustify.ui.spotik.PonifyAuthPollResult
import com.varuna.rustify.ui.spotik.PonifyAuthTelegramStart
import com.varuna.rustify.ui.spotik.PonifyBatchImportProgress
import com.varuna.rustify.ui.spotik.PonifyBatchImportResult
import com.varuna.rustify.ui.spotik.PonifyBridge
import com.varuna.rustify.ui.spotik.PonifyConnectCommandPayload
import com.varuna.rustify.ui.spotik.PonifyConnectController
import com.varuna.rustify.ui.spotik.PonifyConnectDevice
import com.varuna.rustify.ui.spotik.PonifyConnectPlaybackState
import com.varuna.rustify.ui.spotik.PonifyConnectTransferPayload
import com.varuna.rustify.ui.spotik.PonifyDeviceIdentity
import com.varuna.rustify.ui.spotik.PonifyDeviceStats
import com.varuna.rustify.ui.spotik.PonifyDiscoverAlbumDetail
import com.varuna.rustify.ui.spotik.PonifyDiscoverAlbumSummary
import com.varuna.rustify.ui.spotik.PonifyDiscoverArtistDetail
import com.varuna.rustify.ui.spotik.PonifyDiscoverArtistRef
import com.varuna.rustify.ui.spotik.PonifyDiscoverFeed
import com.varuna.rustify.ui.spotik.PonifyDiscoverSearchResult
import com.varuna.rustify.ui.spotik.PonifyDiscoverSimilarArtist
import com.varuna.rustify.ui.spotik.PonifyDiscoverTrack
import com.varuna.rustify.ui.spotik.PonifySourceCandidate
import com.varuna.rustify.ui.spotik.PonifyDownloadItem
import com.varuna.rustify.ui.spotik.PonifyDownloadItemPhase
import com.varuna.rustify.ui.spotik.PonifyDownloadProgress
import com.varuna.rustify.ui.spotik.PonifyDownloadQuality
import com.varuna.rustify.ui.spotik.PonifyExternalAccount
import com.varuna.rustify.ui.spotik.PonifyExternalAuthResult
import com.varuna.rustify.ui.spotik.PonifyExternalPlaylistItem
import com.varuna.rustify.ui.spotik.PonifyExternalService
import com.varuna.rustify.ui.spotik.PonifyImportPreview
import com.varuna.rustify.ui.spotik.PonifyImportTrackPreview
import com.varuna.rustify.ui.spotik.PonifyLinkedDevice
import com.varuna.rustify.ui.spotik.PonifyListeningSegment
import com.varuna.rustify.ui.spotik.PonifyLyrics
import com.varuna.rustify.ui.spotik.PonifyMessage
import com.varuna.rustify.ui.spotik.PonifyMessageCode
import com.varuna.rustify.ui.spotik.PonifyMissingTrackPrompt
import com.varuna.rustify.ui.spotik.PonifyPlaylistInfo
import com.varuna.rustify.ui.spotik.PonifyPushStatus
import com.varuna.rustify.ui.spotik.PonifyRemoteSession
import com.varuna.rustify.ui.spotik.PonifyStatePushTracker
import com.varuna.rustify.ui.spotik.PonifyStatsPeriod
import com.varuna.rustify.ui.spotik.PonifyStatsSummary
import com.varuna.rustify.ui.spotik.PonifySyncStatus
import com.varuna.rustify.ui.spotik.PonifyTestResult
import com.varuna.rustify.ui.spotik.PonifyTopNameStat
import com.varuna.rustify.ui.spotik.PonifyTopTrackStat
import com.varuna.rustify.ui.spotik.PonifyTrackInfo
import com.varuna.rustify.ui.spotik.PonifyTrackSource
import com.varuna.rustify.ui.spotik.PonifyWantedInfo
import com.varuna.rustify.ui.spotik.buildPlayTrackCommandPayload
import com.varuna.rustify.ui.spotik.computeInterpolatedRemotePositionMs
import com.varuna.rustify.ui.spotik.ponifyMonotonicNowMs
import com.varuna.rustify.ui.spotik.reduceRemoteSessionFromDevices
import com.varuna.rustify.ui.spotik.reduceRemoteSessionFromState
import com.varuna.rustify.ui.spotik.withOptimisticSeek
import com.varuna.rustify.ui.spotik.withOptimisticVolume
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong

/** Process-wide Connect UI state shared between [PonifyConnectWakeService] and [AndroidPonifyBridge]. */
internal object PonifyConnectSharedState {
    val devices = MutableStateFlow<List<PonifyConnectDevice>>(emptyList())
    val activeDeviceId = MutableStateFlow<String?>(null)
    val remotePlaybackState = MutableStateFlow<PonifyConnectPlaybackState?>(null)
    val remoteSession = MutableStateFlow<PonifyRemoteSession?>(null)
    val missingTrackPrompt = MutableStateFlow<PonifyMissingTrackPrompt?>(null)
    val connectAuthError = MutableStateFlow<String?>(null)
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
    override val remoteSession: StateFlow<PonifyRemoteSession?> get() = PonifyConnectSharedState.remoteSession
    override val missingTrackPrompt: StateFlow<PonifyMissingTrackPrompt?> get() = PonifyConnectSharedState.missingTrackPrompt
    override val unifiedPushStatus: StateFlow<PonifyPushStatus> get() = PonifyUnifiedPushManager.unifiedPushStatus
    override val connectAuthError: StateFlow<String?> get() = PonifyConnectSharedState.connectAuthError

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
    private val connectStateSeq = AtomicLong(0L)
    private val lastAutoScanMs = AtomicLong(0L)
    @Volatile
    private var suppressPushUntilElapsedMs: Long = 0L
    private val pushNowSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val volumeThrottleLock = Any()
    private var volumeThrottleJob: Job? = null
    @Volatile
    private var pendingVolumeTarget: String? = null
    @Volatile
    private var pendingVolumeLevel: Float = 1f
    private val connectLock = Any()
    private var connectStreamJob: Job? = null
    private var connectStatePushJob: Job? = null
    private var connectHeartbeatJob: Job? = null
    private var activeSessionKey: String? = null
    private var progressBridgeJob: Job? = null

    // Long-lived reusable HTTP client and stats tracker per bridge instance.
    private val sharedHttpClient: HttpClient by lazy { httpClientFactory() }
    private val statsTrackerLock = Any()
    private var cachedStatsApi: Pair<Boolean, ListeningStatsApi>? = null
    private var cachedStatsTracker: Pair<ListeningStatsApi, ListeningStatsTracker>? = null

    private fun getOrCreateStatsApi(allowInsecure: Boolean): ListeningStatsApi = synchronized(statsTrackerLock) {
        val pair = cachedStatsApi
        if (pair != null && pair.first == allowInsecure) return pair.second
        ListeningStatsApi(sharedHttpClient, allowInsecureHttp = allowInsecure).also {
            cachedStatsApi = allowInsecure to it
        }
    }

    private fun getOrCreateStatsTracker(store: SpotikStore, allowInsecure: Boolean): ListeningStatsTracker =
        synchronized(statsTrackerLock) {
            val api = getOrCreateStatsApi(allowInsecure)
            val pair = cachedStatsTracker
            if (pair != null && pair.first === api) return pair.second
            ListeningStatsTracker(
                store = store,
                api = api,
                serverUrlProvider = { resolveServerUrl() },
                tokenProvider = { readTokenOrNull() },
            ).also {
                cachedStatsTracker = api to it
            }
        }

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
        canVolume = canVolume,
        shuffle = shuffle,
        repeatMode = repeatMode,
        queueTrackIds = queueTrackIds.orEmpty(),
        queueIndex = queueIndex,
        updatedAt = updatedAt,
        timestampMs = timestampMs,
        stateSeq = stateSeq,
    )

    private fun sha256Prefix(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.take(6).joinToString("") { b -> (b.toInt() and 0xff).toString(16).padStart(2, '0') }
    }

    override fun currentLocalDeviceId(): String =
        accountStore.deviceId.trim().takeIf { it.isNotEmpty() }
            ?: context?.let { ctx ->
                PonifyDeviceIdentity.defaultDeviceId(KeystoreSecrets.prefs(ctx.applicationContext, AppPlatform.SETTINGS))
            }
            ?: PonifyDeviceIdentity.generateId()

    private fun ConnectDevice.toUi(localDeviceId: String): PonifyConnectDevice = PonifyConnectDevice(
        deviceId = deviceId,
        deviceName = deviceName,
        platform = platform,
        status = status,
        isActive = isActive,
        current = deviceId == localDeviceId,
        lastSeenAt = lastSeenAt,
        playbackState = playbackState?.toUi(),
    )

    private fun triggerPushStateNow() {
        pushNowSignal.tryEmit(Unit)
    }

    private fun makeConnectController(): PonifyConnectController {
        return PonifyConnectController(
            localDeviceName = { PonifyDeviceIdentity.defaultDeviceName() },
            localDeviceId = { currentLocalDeviceId() },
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
            onDownloadTrack = { trackId -> scope.launch { downloadTrack(trackId) } },
            onStateMutated = { triggerPushStateNow() },
        )
    }

    private fun libraryRootPath(): String =
        runCatching {
            File(Environment.getExternalStorageDirectory(), "Music/Ponify").absolutePath
        }.getOrDefault("/storage/emulated/0/Music/Ponify")

    private suspend fun refreshAuthMe(
        explicitUrl: String? = null,
        explicitToken: String? = null,
        syncDeviceId: Boolean = false,
    ): Triple<String, String, String>? {
        val url = resolveServerUrl(explicitUrl) ?: return null
        val token = explicitToken?.trim()?.takeIf { it.isNotEmpty() } ?: readTokenOrNull() ?: return null
        SpotikLog.registerSecret(token)
        val client = httpClientFactory()
        return try {
            val me = PonifyAuthApi(client, url, tokenProvider = { token }, allowInsecureHttp = allowInsecureFor(url))
                .me(token)
            val meta = LinkedHashMap<String, String>()
            if (me.userId.isNotBlank()) meta[META_AUTH_USER_ID] = me.userId
            if (me.displayName.isNotBlank()) meta[META_AUTH_DISPLAY_NAME] = me.displayName
            if (me.role.isNotBlank()) meta[META_AUTH_ROLE] = me.role
            if (meta.isNotEmpty()) {
                runCatching { storeProvider().setMetaBatch(meta) }
            }
            if (syncDeviceId && me.deviceId.isNotBlank() && me.deviceId.matches(Regex("^[A-Za-z0-9_.-]{1,64}$"))) {
                if (accountStore.deviceId != me.deviceId) {
                    accountStore.deviceId = me.deviceId
                    runCatching { storeProvider().setMeta("device_id", me.deviceId) }
                }
            }
            Triple(me.userId, me.displayName, me.role)
        } catch (e: Exception) {
            log("auth/me failed: ${SpotikLog.redact(e.message ?: e.javaClass.simpleName)}")
            null
        } finally {
            runCatching { client.close() }
        }
    }

    private fun PlaylistRow.toInfo(tracksById: Map<String, PonifyTrackInfo>): PonifyPlaylistInfo =
        PonifyPlaylistInfo(
            id = playlistId,
            name = name,
            description = description,
            coverUrl = coverUrl,
            sourceType = sourceType,
            sourceUrl = sourceUrl,
            trackIds = trackIds,
            trackCount = trackIds.size,
            presentCount = trackIds.count { id -> tracksById[id]?.onDevice == true },
            updatedAt = updatedAt,
            syncState = syncState,
        )

    override suspend fun load(): PonifySyncStatus = withContext(Dispatchers.IO) {
        val serverUrl = accountStore.serverUrl
        val hasToken = accountStore.hasToken()
        val libraryRoot = libraryRootPath()
        var cursor = 0L
        var pending = 0
        var lastSync: String? = null
        var lastError: String? = null
        var authUserId = ""
        var authDisplayName = ""
        var authRole = ""
        val tracks = ArrayList<PonifyTrackInfo>()
        val albums = ArrayList<PonifyAlbumInfo>()
        val wanted = ArrayList<PonifyWantedInfo>()
        val playlistRows = ArrayList<PlaylistRow>()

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
            authUserId = store.getMeta(META_AUTH_USER_ID).orEmpty()
            authDisplayName = store.getMeta(META_AUTH_DISPLAY_NAME).orEmpty()
            authRole = store.getMeta(META_AUTH_ROLE).orEmpty()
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
            playlistRows.addAll(store.listPlaylists(includeDeleted = false))
        }.onFailure { err ->
            log("load failed: ${err.javaClass.simpleName}: ${err.message}")
        }

        if (authUserId.isBlank() && serverUrl.isNotBlank() && hasToken) {
            refreshAuthMe(explicitUrl = serverUrl, syncDeviceId = false)?.let { (uid, name, role) ->
                authUserId = uid
                authDisplayName = name
                authRole = role
            }
        }
        val deviceId = accountStore.deviceId
        val tracksById = tracks.associateBy { it.id }
        val playlists = playlistRows.map { it.toInfo(tracksById) }
        val playlistsDir = context?.let { PonifyRuntime.playlistsDir(it) }
        val m3uFiles = runCatching {
            playlistsDir?.listFiles { f -> f.isFile && f.extension == "m3u8" }?.map { it.name }?.sorted().orEmpty()
        }.getOrDefault(emptyList())
        lastLoadedTracks = tracks

        PonifySyncStatus(
            configured = serverUrl.isNotBlank() && deviceId.isNotBlank() && hasToken,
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
            accountUserId = authUserId,
            accountDisplayName = authDisplayName,
            accountRole = authRole,
            playlists = playlists,
        )
    }

    private suspend fun saveConfigInternal(serverUrl: String, deviceId: String): PonifyMessage? = withContext(Dispatchers.IO) {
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
        null
    }

    override suspend fun saveConfig(serverUrl: String, deviceId: String): PonifyMessage? {
        val err = saveConfigInternal(serverUrl, deviceId)
        if (err == null) maybeStartConnectSession()
        return err
    }

    private suspend fun saveTokenInternal(token: String): PonifyMessage? = withContext(Dispatchers.IO) {
        val clean = token.trim()
        if (clean.isEmpty()) return@withContext PonifyMessage(PonifyMessageCode.EMPTY_TOKEN)
        accountStore.saveToken(clean).fold(
            onSuccess = {
                log("token saved in Android Keystore")
                null
            },
            onFailure = { err ->
                log("token save refused: ${err.javaClass.simpleName}")
                PonifyMessage(PonifyMessageCode.SAVE_TOKEN_FAILED, err.message)
            },
        )
    }

    override suspend fun saveToken(token: String): PonifyMessage? {
        val err = saveTokenInternal(token)
        if (err == null) {
            refreshAuthMe(explicitToken = token.trim(), syncDeviceId = true)
            context?.let { ctx ->
                PonifyUnifiedPushManager.registerIfAvailable(ctx)
                scope.launch { PonifyUnifiedPushManager.syncSavedEndpointToServer(ctx) }
            }
            maybeStartConnectSession()
        }
        return err
    }

    override suspend fun completeAuthLogin(
        serverUrl: String,
        deviceId: String,
        token: String,
    ): PonifyMessage? {
        val cfgErr = saveConfigInternal(serverUrl, deviceId)
        if (cfgErr != null) return cfgErr
        val tokErr = saveTokenInternal(token)
        if (tokErr != null) return tokErr
        refreshAuthMe(explicitUrl = serverUrl, explicitToken = token, syncDeviceId = true)
        context?.let { ctx ->
            PonifyUnifiedPushManager.registerIfAvailable(ctx)
            scope.launch { PonifyUnifiedPushManager.syncSavedEndpointToServer(ctx) }
        }
        maybeStartConnectSession()
        return null
    }

    override suspend fun clearToken() = withContext(Dispatchers.IO) {
        stopConnectSession()
        PonifyConnectSharedState.devices.value = emptyList()
        PonifyConnectSharedState.activeDeviceId.value = null
        PonifyConnectSharedState.remotePlaybackState.value = null
        PonifyConnectSharedState.remoteSession.value = null
        PonifyConnectSharedState.connectAuthError.value = null
        runCatching {
            val store = storeProvider()
            store.removeMeta(META_AUTH_USER_ID)
            store.removeMeta(META_AUTH_DISPLAY_NAME)
            store.removeMeta(META_AUTH_ROLE)
        }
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
                val url = resolveServerUrl()
                val token = readTokenOrNull()
                if (url != null && token != null) {
                    val client = httpClientFactory()
                    try {
                        PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                            .syncWithStore(storeProvider(), token = token, log = log)
                    } finally {
                        runCatching { client.close() }
                    }
                }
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

    private fun isPreemptOrTransferPause(command: PonifyConnectCommandPayload): Boolean {
        if (!command.type.equals("pause", ignoreCase = true)) return false
        val raw = command.payloadJson?.takeIf { it.isNotBlank() } ?: return false
        val obj = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return false
        val reason = runCatching { obj["reason"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase() }.getOrNull()
        return reason == "preempted" || reason == "transferred"
    }

    private suspend fun pushCurrentPlaybackState(
        connectClient: PonifyConnectClient,
        url: String,
        token: String,
        playerController: PlayerController,
        tracker: PonifyStatePushTracker,
    ) {
        val nowElapsed = ponifyMonotonicNowMs()
        val st = playerController.state.value
        val track = st.currentTrack ?: return
        if (nowElapsed < suppressPushUntilElapsedMs && st.isPlaying) {
            return
        }
        val manifestSnapshot = lastLoadedTracks
        val resolvedTrackId = PonifyConnectController.resolveManifestTrackId(track, manifestSnapshot)
        val artworkUrl = manifestSnapshot.firstOrNull { it.id == resolvedTrackId }?.artworkUrl
        val queueIds = st.queue.mapNotNull { PonifyConnectController.resolveManifestTrackId(it, manifestSnapshot) }
        val qIdx = if (resolvedTrackId != null) {
            queueIds.indexOfFirst { it == resolvedTrackId }.coerceAtLeast(0)
        } else 0
        val payload = ConnectPlaybackState(
            trackId = resolvedTrackId,
            title = track.name,
            artists = track.artists.map { it.name },
            album = track.album?.name,
            artworkUrl = artworkUrl,
            positionMs = st.positionMs.coerceAtLeast(0L),
            durationMs = st.durationMs.takeIf { it > 0L },
            isPlaying = st.isPlaying,
            volume = st.volume.coerceIn(0f, 1f).toDouble(),
            canVolume = playerController.canControlVolume,
            shuffle = st.isShuffle,
            repeatMode = st.repeatMode.wire(),
            queueTrackIds = queueIds,
            queueIndex = qIdx,
            timestampMs = System.currentTimeMillis(),
            stateSeq = connectStateSeq.incrementAndGet(),
        )
        tracker.record(resolvedTrackId, st, queueIds.hashCode(), nowElapsed)
        runCatching { connectClient.pushState(url, token, payload) }
    }

    override fun startConnectSession(playerController: PlayerController) {
        synchronized(connectLock) {
            activePlayerController = playerController
            val url = resolveServerUrl() ?: return
            val token = readTokenOrNull() ?: return
            val localDeviceId = currentLocalDeviceId()
            val newKey = "$url|$localDeviceId|${sha256Prefix(token)}"
            if (connectStreamJob?.isActive == true && activeSessionKey == newKey) return
            connectStreamJob?.cancel()
            connectStatePushJob?.cancel()
            connectHeartbeatJob?.cancel()
            PonifyConnectSharedState.connectAuthError.value = null
            activeSessionKey = newKey
            val controller = makeConnectController()
            connectStreamJob = scope.launch {
                val client = httpClientFactory()
                val connectClient = PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                try {
                    runCatching {
                        val initial = connectClient.fetchDevices(url, token).map { it.toUi(localDeviceId) }
                        if (synchronized(connectLock) { activeSessionKey != newKey }) return@runCatching
                        val activeId = initial.firstOrNull { it.isActive }?.deviceId
                        PonifyConnectSharedState.devices.value = initial
                        PonifyConnectSharedState.activeDeviceId.value = activeId
                        PonifyConnectSharedState.remoteSession.value = reduceRemoteSessionFromDevices(
                            current = PonifyConnectSharedState.remoteSession.value,
                            devices = initial,
                            activeDeviceId = activeId,
                            localDeviceId = localDeviceId,
                            activeEpoch = 0L,
                            nowElapsedMs = ponifyMonotonicNowMs(),
                        )
                    }
                    connectClient.streamEvents(url, token).collect { event ->
                        if (synchronized(connectLock) { activeSessionKey != newKey }) return@collect
                        when (event) {
                            is ConnectEvent.DevicesUpdated -> {
                                val uiList = event.devices.map { it.toUi(localDeviceId) }
                                val activeId = event.activeDeviceId?.takeIf { it.isNotBlank() }
                                    ?: uiList.firstOrNull { it.isActive }?.deviceId
                                PonifyConnectSharedState.devices.value = uiList
                                PonifyConnectSharedState.activeDeviceId.value = activeId
                                PonifyConnectSharedState.remoteSession.value = reduceRemoteSessionFromDevices(
                                    current = PonifyConnectSharedState.remoteSession.value,
                                    devices = uiList,
                                    activeDeviceId = activeId,
                                    localDeviceId = localDeviceId,
                                    activeEpoch = event.activeEpoch,
                                    nowElapsedMs = ponifyMonotonicNowMs(),
                                )
                            }
                            is ConnectEvent.StateUpdated -> {
                                val uiState = event.state.toUi()
                                if (event.isActive) {
                                    PonifyConnectSharedState.activeDeviceId.value = event.deviceId
                                } else if (!event.activeDeviceId.isNullOrBlank()) {
                                    PonifyConnectSharedState.activeDeviceId.value = event.activeDeviceId
                                }
                                PonifyConnectSharedState.remotePlaybackState.value = uiState
                                PonifyConnectSharedState.remoteSession.value = reduceRemoteSessionFromState(
                                    current = PonifyConnectSharedState.remoteSession.value,
                                    devices = PonifyConnectSharedState.devices.value,
                                    eventDeviceId = event.deviceId,
                                    eventIsActive = event.isActive,
                                    eventActiveDeviceId = event.activeDeviceId,
                                    state = uiState,
                                    localDeviceId = localDeviceId,
                                    activeEpoch = event.activeEpoch,
                                    nowElapsedMs = ponifyMonotonicNowMs(),
                                )
                            }
                            is ConnectEvent.TransferReceived -> {
                                val t = event.transfer
                                PonifyConnectSharedState.remoteSession.value = null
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
                                val cmdPayload = PonifyConnectCommandPayload(
                                    type = c.type,
                                    fromDeviceId = c.fromDeviceId,
                                    payloadJson = c.payload?.toString(),
                                )
                                if (isPreemptOrTransferPause(cmdPayload)) {
                                    suppressPushUntilElapsedMs = ponifyMonotonicNowMs() + 2_000L
                                }
                                dispatchConnectCommand(
                                    controller = controller,
                                    command = cmdPayload,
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
                                if (event.retryInMs == null) {
                                    synchronized(connectLock) {
                                        if (activeSessionKey != newKey) return@synchronized
                                        connectStatePushJob?.cancel()
                                        connectStatePushJob = null
                                        connectHeartbeatJob?.cancel()
                                        connectHeartbeatJob = null
                                        activeSessionKey = null
                                        PonifyConnectSharedState.connectAuthError.value = event.reason ?: "unauthorized"
                                        PonifyConnectSharedState.devices.value = emptyList()
                                        PonifyConnectSharedState.activeDeviceId.value = null
                                        PonifyConnectSharedState.remotePlaybackState.value = null
                                        PonifyConnectSharedState.remoteSession.value = null
                                    }
                                }
                            }
                        }
                    }
                } finally {
                    runCatching { client.close() }
                }
            }
            val tracker = PonifyStatePushTracker()
            val pushMutex = Mutex()
            val pushClient = httpClientFactory()
            val pushConnectClient = PonifyConnectClient(pushClient, allowInsecureHttp = allowInsecureFor(url))
            connectStatePushJob = scope.launch {
                try {
                    var debounceJob: Job? = null
                    val immediateJob = launch {
                        pushNowSignal.collect {
                            debounceJob?.cancel()
                            pushMutex.withLock {
                                if (synchronized(connectLock) { activeSessionKey != newKey }) return@withLock
                                pushCurrentPlaybackState(pushConnectClient, url, token, playerController, tracker)
                            }
                        }
                    }
                    try {
                        playerController.state.collect { st ->
                            val track = st.currentTrack ?: return@collect
                            val manifestSnapshot = lastLoadedTracks
                            val resolvedTrackId = PonifyConnectController.resolveManifestTrackId(track, manifestSnapshot)
                            val queueSig = st.queue.mapNotNull {
                                PonifyConnectController.resolveManifestTrackId(it, manifestSnapshot)
                            }.hashCode()
                            val now = ponifyMonotonicNowMs()
                            val shouldSchedule = pushMutex.withLock {
                                tracker.shouldPush(resolvedTrackId, st, queueSig, now)
                            }
                            if (shouldSchedule) {
                                if (now < suppressPushUntilElapsedMs && st.isPlaying) return@collect
                                if (PonifyConnectSharedState.remoteSession.value != null && !st.isPlaying) return@collect
                                debounceJob?.cancel()
                                debounceJob = launch {
                                    delay(120L)
                                    pushMutex.withLock {
                                        if (synchronized(connectLock) { activeSessionKey != newKey }) return@withLock
                                        pushCurrentPlaybackState(pushConnectClient, url, token, playerController, tracker)
                                    }
                                }
                            }
                        }
                    } finally {
                        debounceJob?.cancel()
                        immediateJob.cancel()
                    }
                } finally {
                    runCatching { pushClient.close() }
                }
            }
            connectHeartbeatJob = scope.launch {
                val hbClient = httpClientFactory()
                val hbConnectClient = PonifyConnectClient(hbClient, allowInsecureHttp = allowInsecureFor(url))
                try {
                    while (isActive) {
                        playerController.state.first { it.isPlaying }
                        delay(15_000L)
                        pushMutex.withLock {
                            if (synchronized(connectLock) { activeSessionKey != newKey }) return@withLock
                            val st = playerController.state.value
                            if (st.isPlaying && st.currentTrack != null && ponifyMonotonicNowMs() >= suppressPushUntilElapsedMs) {
                                pushCurrentPlaybackState(hbConnectClient, url, token, playerController, tracker)
                            }
                        }
                    }
                } finally {
                    runCatching { hbClient.close() }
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
        val oldStreamJob: Job?
        val oldPushJob: Job?
        val oldHbJob: Job?
        val url: String?
        val token: String?
        synchronized(connectLock) {
            oldStreamJob = connectStreamJob
            oldPushJob = connectStatePushJob
            oldHbJob = connectHeartbeatJob
            connectStreamJob = null
            connectStatePushJob = null
            connectHeartbeatJob = null
            activeSessionKey = null
            url = resolveServerUrl()
            token = readTokenOrNull()
        }
        PonifyConnectSharedState.remoteSession.value = null
        oldPushJob?.cancel()
        oldHbJob?.cancel()
        synchronized(volumeThrottleLock) {
            volumeThrottleJob?.cancel()
            volumeThrottleJob = null
        }
        if (oldStreamJob != null && url != null && token != null) {
            scope.launch {
                val client = httpClientFactory()
                try {
                    withTimeoutOrNull(1_500L) {
                        PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                            .goOffline(url, token)
                    }
                } finally {
                    runCatching { client.close() }
                    oldStreamJob.cancel()
                }
            }
        } else {
            oldStreamJob?.cancel()
        }
    }

    override suspend fun refreshConnectDevices(): Result<List<PonifyConnectDevice>> = withContext(Dispatchers.IO) {
        val url = resolveServerUrl()
            ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull()
            ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        val localDeviceId = currentLocalDeviceId()
        runCatching {
            val client = httpClientFactory()
            try {
                val list = PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                    .fetchDevices(url, token)
                    .map { it.toUi(localDeviceId) }
                val activeId = list.firstOrNull { it.isActive }?.deviceId
                PonifyConnectSharedState.devices.value = list
                PonifyConnectSharedState.activeDeviceId.value = activeId
                PonifyConnectSharedState.remoteSession.value = reduceRemoteSessionFromDevices(
                    current = PonifyConnectSharedState.remoteSession.value,
                    devices = list,
                    activeDeviceId = activeId,
                    localDeviceId = localDeviceId,
                    activeEpoch = 0L,
                    nowElapsedMs = ponifyMonotonicNowMs(),
                )
                list
            } finally {
                runCatching { client.close() }
            }
        }
    }

    override suspend fun transferToHere(): Result<Unit> = withContext(Dispatchers.IO) {
        val remote = PonifyConnectSharedState.remoteSession.value
            ?: return@withContext transferPlaybackTo(currentLocalDeviceId())
        val url = resolveServerUrl()
            ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull()
            ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        val localId = currentLocalDeviceId()
        val interpolatedPosMs = computeInterpolatedRemotePositionMs(remote, ponifyMonotonicNowMs())
        val queueIds = remote.state.queueTrackIds.takeIf { it.isNotEmpty() }
        val req = ConnectTransferRequest(
            targetDeviceId = localId,
            sourceDeviceId = remote.targetDeviceId,
            trackId = remote.state.trackId.orEmpty(),
            positionMs = interpolatedPosMs,
            isPlaying = remote.state.isPlaying,
            queueTrackIds = queueIds,
            queueIndex = (remote.state.queueIndex ?: 0).coerceAtLeast(0),
            shuffle = remote.state.shuffle == true,
            repeatMode = remote.state.repeatMode,
        )
        runCatching {
            val client = httpClientFactory()
            try {
                PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                    .transferPlayback(url, token, req)
                PonifyConnectSharedState.remoteSession.value = null
                Unit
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
        val localId = currentLocalDeviceId()
        val player = activePlayerController
        val st = player?.state?.value
        if (targetDeviceId != localId && player != null && st?.isPlaying == true) {
            suppressPushUntilElapsedMs = ponifyMonotonicNowMs() + 2_000L
            withContext(mainDispatcher) { player.pause(immediate = true) }
        }
        val track = st?.currentTrack
        val manifestSnapshot = lastLoadedTracks
        val queueIds = st?.queue?.mapNotNull { PonifyConnectController.resolveManifestTrackId(it, manifestSnapshot) }.orEmpty()
        val trackId = track?.let { PonifyConnectController.resolveManifestTrackId(it, manifestSnapshot) }
            ?: queueIds.firstOrNull() ?: ""
        val queueIdx = queueIds.indexOfFirst { it == trackId }.coerceAtLeast(0)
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
                            positionMs = (st?.positionMs ?: 0L).coerceAtLeast(0L),
                            isPlaying = st?.isPlaying ?: true,
                            queueTrackIds = queueIds.takeIf { it.isNotEmpty() },
                            queueIndex = queueIdx,
                            shuffle = st?.isShuffle ?: false,
                            repeatMode = st?.repeatMode?.wire(),
                            sourceDeviceId = if (targetDeviceId == localId) PonifyConnectSharedState.remoteSession.value?.targetDeviceId else localId,
                        ),
                    )
                if (targetDeviceId == localId) {
                    PonifyConnectSharedState.remoteSession.value = null
                }
                Unit
            } finally {
                runCatching { client.close() }
            }
        }
    }

    override suspend fun sendRemoteSeek(positionMs: Long): Result<Unit> {
        val current = PonifyConnectSharedState.remoteSession.value
            ?: return Result.failure(IllegalStateException("no active remote session"))
        val safePos = positionMs.coerceAtLeast(0L)
        PonifyConnectSharedState.remoteSession.value = current.withOptimisticSeek(safePos, ponifyMonotonicNowMs())
        val payload = buildJsonObject { put("position_ms", safePos) }.toString()
        return sendRemoteCommand(current.targetDeviceId, "seek", payload)
    }

    override suspend fun sendRemoteVolume(volume: Float): Result<Unit> {
        val current = PonifyConnectSharedState.remoteSession.value
            ?: return Result.failure(IllegalStateException("no active remote session"))
        val clamped = volume.coerceIn(0f, 1f)
        PonifyConnectSharedState.remoteSession.value = current.withOptimisticVolume(clamped)
        synchronized(volumeThrottleLock) {
            pendingVolumeTarget = current.targetDeviceId
            pendingVolumeLevel = clamped
            if (volumeThrottleJob?.isActive == true) {
                return Result.success(Unit)
            }
            volumeThrottleJob = scope.launch {
                while (true) {
                    val target: String
                    val level: Float
                    synchronized(volumeThrottleLock) {
                        target = pendingVolumeTarget ?: run {
                            volumeThrottleJob = null
                            return@launch
                        }
                        level = pendingVolumeLevel
                        pendingVolumeTarget = null
                    }
                    val payload = buildJsonObject { put("level", level.toDouble()) }.toString()
                    sendRemoteCommand(target, "volume", payload)
                    delay(120L)
                    synchronized(volumeThrottleLock) {
                        if (pendingVolumeTarget == null) {
                            volumeThrottleJob = null
                            return@launch
                        }
                    }
                }
            }
        }
        return Result.success(Unit)
    }

    override fun playTrackSmart(
        tracks: List<PonifyTrackInfo>,
        startIndex: Int,
        manifestTracks: List<PonifyTrackInfo>,
        player: PlayerController,
    ) {
        if (tracks.isEmpty()) return
        val idx = startIndex.coerceIn(0, tracks.lastIndex)
        val remote = PonifyConnectSharedState.remoteSession.value
        if (remote != null) {
            val target = tracks[idx]
            val payload = buildPlayTrackCommandPayload(
                trackId = target.id,
                queueTrackIds = tracks.map { it.id },
                queueIndex = idx,
            )
            scope.launch {
                sendRemoteCommand(remote.targetDeviceId, "play_track", payload)
            }
            return
        }
        val locals = resolveAllLocalTracks()
        val mapped = tracks.withIndex().mapNotNull { (origIndex, mt) ->
            val ft = com.varuna.rustify.ui.spotik.ponifyPlayableTrack(mt, locals) ?: ponifyTrackToFullTrack(mt)
            ft?.let { origIndex to it }
        }
        val playable = mapped.map { it.second }
        val startPlayable = mapped.indexOfFirst { it.first == idx }.takeIf { it >= 0 } ?: 0
        if (playable.isNotEmpty()) {
            player.loadPlaylist(playable, startPlayable)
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
            PonifyConnectClient(sharedHttpClient, allowInsecureHttp = allowInsecureFor(url))
                .sendCommand(url, token, targetDeviceId, type, element)
            Unit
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
        val allowInsecure = url?.let(::allowInsecureFor) ?: false
        try {
            val store = storeProvider()
            val tracker = getOrCreateStatsTracker(store, allowInsecure)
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
        }
    }

    override suspend fun loadStatsSummary(period: PonifyStatsPeriod): PonifyStatsSummary = withContext(Dispatchers.IO) {
        val corePeriod = when (period) {
            PonifyStatsPeriod.DAYS_7 -> StatsPeriod.DAYS_7
            PonifyStatsPeriod.DAYS_30 -> StatsPeriod.DAYS_30
            PonifyStatsPeriod.DAYS_365 -> StatsPeriod.DAYS_365
            PonifyStatsPeriod.ALL -> StatsPeriod.ALL
        }
        val url = resolveServerUrl()
        val token = readTokenOrNull()
        val hasServer = !url.isNullOrBlank() && !token.isNullOrBlank()
        val allowInsecure = url?.let(::allowInsecureFor) ?: false
        runCatching {
            val store = storeProvider()
            val tracker = getOrCreateStatsTracker(store, allowInsecure)
            if (hasServer) {
                runCatching {
                    withTimeoutOrNull(4_000L) { tracker.flushPending(url, token) }
                }
                _statsPendingCount.value = runCatching { store.pendingListeningEvents(limit = 500).size }.getOrDefault(0)
                val serverSummary = runCatching {
                    tracker.fetchServerSummary(corePeriod, url, token)
                }.getOrNull()
                if (serverSummary != null) {
                    return@runCatching serverSummary.toPonifySummary(fromServer = true)
                }
            }
            tracker.localSummary(corePeriod).toPonifySummary(fromServer = false)
        }.getOrElse { PonifyStatsSummary(period = period.key, fromServer = false) }
    }

    override suspend fun flushStatsNow(): Int = withContext(Dispatchers.IO) {
        val url = resolveServerUrl() ?: return@withContext 0
        val token = readTokenOrNull() ?: return@withContext 0
        try {
            val store = storeProvider()
            val tracker = getOrCreateStatsTracker(store, allowInsecureFor(url))
            val flushed = tracker.flushPending(url, token)
            _statsPendingCount.value = store.pendingListeningEvents(limit = 500).size
            flushed
        } catch (e: Exception) {
            log("stats flush failed: ${e.message}")
            0
        }
    }

    override suspend fun clearStats(includeServer: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val url = resolveServerUrl()
        val token = readTokenOrNull()
        val allowInsecure = url?.let(::allowInsecureFor) ?: false
        runCatching {
            val store = storeProvider()
            val tracker = getOrCreateStatsTracker(store, allowInsecure)
            tracker.clearStats(serverUrl = url, token = token, includeServer = includeServer)
            _statsPendingCount.value = 0
        }
    }

    private fun com.varuna.rustify.spotik.core.ListeningStatsSummary.toPonifySummary(fromServer: Boolean): PonifyStatsSummary =
        PonifyStatsSummary(
            period = period,
            totalListenedMs = totalListenedMs,
            totalPlays = totalPlays,
            topTracks = topTracks.map {
                PonifyTopTrackStat(it.trackId, it.title, it.artists, it.album, it.plays, it.listenedMs)
            },
            topArtists = topArtists.map { PonifyTopNameStat(it.name, it.plays, it.listenedMs) },
            topAlbums = topAlbums.map { PonifyTopNameStat(it.name, it.plays, it.listenedMs) },
            topGenres = topGenres.map { PonifyTopNameStat(it.name, it.plays, it.listenedMs) },
            byDevice = byDevice.map { PonifyDeviceStats(it.deviceId, it.plays, it.listenedMs) },
            fromServer = fromServer,
        )

    // --- Playlists & Import ---

    override suspend fun parsePlaylistImport(
        input: String,
        sourceHint: String?,
    ): Result<PonifyImportPreview> = withContext(Dispatchers.IO) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return@withContext Result.failure(IllegalArgumentException("empty import input"))
        runCatching {
            val kind = PonifyImportParser.detectInputKind(trimmed, sourceHint)
            val url = resolveServerUrl()
            val token = readTokenOrNull()
            val client = httpClientFactory()
            val parsed: ImportParseResponse = try {
                when (kind) {
                    ImportInputKind.YANDEX_URL -> {
                        runCatching { PonifyImportParser.fetchYandexPlaylist(client, trimmed) }
                            .getOrElse { yandexErr ->
                                if (url != null && token != null) {
                                    PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                                        .parseImportUrl(trimmed, token)
                                } else {
                                    throw yandexErr
                                }
                            }
                    }
                    ImportInputKind.SPOTIFY_URL -> {
                        if (url == null || token == null) {
                            throw IllegalStateException("Spotify import requires a connected Ponify server")
                        }
                        PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                            .parseImportUrl(trimmed, token)
                    }
                    ImportInputKind.DEEZER_URL -> {
                        if (url != null && token != null) {
                            runCatching {
                                PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                                    .parseImportUrl(trimmed, token)
                            }.getOrElse {
                                PonifyImportParser.fetchDeezerPlaylist(client, trimmed)
                            }
                        } else {
                            PonifyImportParser.fetchDeezerPlaylist(client, trimmed)
                        }
                    }
                    ImportInputKind.CSV -> PonifyImportParser.parseCsv(trimmed)
                    ImportInputKind.M3U -> PonifyImportParser.parseM3u(trimmed)
                    ImportInputKind.PLAIN_TEXT -> PonifyImportParser.parsePlainText(trimmed)
                }
            } finally {
                runCatching { client.close() }
            }

            val existingTracks = runCatching { storeProvider().loadTracks().filter { !it.deleted } }
                .getOrDefault(emptyList())
            val onDeviceById = lastLoadedTracks.associate { it.id to it.onDevice }
            val previewTracks = parsed.tracks.map { dto ->
                val matched = PonifyImportMatcher.matchTrack(dto, existingTracks)?.first
                PonifyImportTrackPreview(
                    title = dto.title,
                    artists = dto.artists,
                    album = dto.album,
                    durationMs = dto.durationMs,
                    isrc = dto.isrc,
                    artworkUrl = dto.artworkUrl,
                    externalId = dto.externalId,
                    externalSource = dto.externalSource,
                    matchedTrackId = matched?.id,
                    onDevice = matched?.id?.let { onDeviceById[it] == true } ?: false,
                )
            }
            val sourceUrl = if (kind == ImportInputKind.YANDEX_URL || kind == ImportInputKind.DEEZER_URL || kind == ImportInputKind.SPOTIFY_URL) {
                trimmed
            } else null
            PonifyImportPreview(
                source = parsed.source.ifBlank { kind.name.lowercase() },
                name = parsed.name.ifBlank { "Imported Playlist" },
                description = parsed.description,
                coverUrl = parsed.coverUrl,
                sourceUrl = sourceUrl,
                tracks = previewTracks,
                warnings = parsed.warnings,
            )
        }
    }

    override suspend fun commitPlaylistImport(
        preview: PonifyImportPreview,
        playlistName: String,
        downloadAfterImport: Boolean,
    ): Result<PonifyPlaylistInfo> = withContext(Dispatchers.IO) {
        val cleanName = playlistName.trim().ifBlank { preview.name.trim() }.ifBlank { "Imported Playlist" }
        val url = resolveServerUrl()
        val token = readTokenOrNull()
        val deviceId = currentLocalDeviceId()
        val nowMs = System.currentTimeMillis()
        val nowIso = Hlc.format(nowMs)

        runCatching {
            val store = storeProvider()
            val dtos = preview.tracks.map { t ->
                ImportedTrackDto(
                    title = t.title,
                    artists = t.artists,
                    album = t.album,
                    durationMs = t.durationMs,
                    isrc = t.isrc,
                    artworkUrl = t.artworkUrl,
                    externalId = t.externalId,
                    externalSource = t.externalSource,
                )
            }
            val plan = libraryMutex.withLock {
                val hlc = HlcClock { System.currentTimeMillis() }.apply {
                    restore(store.getMeta("hlc_last"), store.getMeta("hlc_offset_ms")?.toLongOrNull() ?: 0L)
                }
                val existing = store.loadTracks()
                val built = PonifyImportMatcher.buildMatchPlan(dtos, existing, deviceId, hlc, nowMs)
                store.setMeta("hlc_last", hlc.lastTs ?: nowIso)
                built.newTrackOps.forEach { op -> store.enqueueOutbox(op, nowIso) }
                built
            }

            if (plan.newTrackOps.isNotEmpty() && url != null && token != null) {
                val client = httpClientFactory()
                try {
                    val api = SpotikApi(client, url, { token }, maxAttempts = 2, allowInsecureHttp = allowInsecureFor(url))
                    for (batch in plan.newTrackOps.chunked(IMPORT_OPS_BATCH_SIZE)) {
                        runCatching {
                            val resp = api.postOps(batch)
                            val acked = (resp.accepted + resp.duplicates).distinct()
                            if (acked.isNotEmpty()) {
                                libraryMutex.withLock { store.markOutboxAcked(acked, nowIso) }
                            }
                        }.onFailure { err ->
                            log("import push ops failed: ${SpotikLog.redact(err.message ?: err.javaClass.simpleName)}")
                        }
                    }
                } finally {
                    runCatching { client.close() }
                }
            }

            val playlistId = "pl_${PonifyImportMatcher.generateUlid26(nowMs)}"
            var row = PlaylistRow(
                playlistId = playlistId,
                name = cleanName,
                description = preview.description,
                coverUrl = preview.coverUrl,
                sourceType = preview.source.ifBlank { null },
                sourceUrl = preview.sourceUrl,
                trackIds = plan.playlistTrackIds,
                updatedAt = nowIso,
                updatedBy = deviceId,
                deleted = false,
                syncState = PlaylistRow.SYNC_STATE_PENDING_UPSERT,
            )
            libraryMutex.withLock { store.upsertPlaylist(row) }

            if (url != null && token != null) {
                val client = httpClientFactory()
                try {
                    runCatching {
                        val saved = PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                            .createPlaylist(
                                CreatePlaylistRequest(
                                    playlistId = row.playlistId,
                                    name = row.name,
                                    description = row.description,
                                    coverUrl = row.coverUrl,
                                    sourceKind = row.sourceType,
                                    sourceUrl = row.sourceUrl,
                                    trackIds = row.trackIds,
                                ),
                                token = token,
                            )
                        libraryMutex.withLock {
                            store.markPlaylistSynced(row.playlistId, saved.updatedAt.ifBlank { nowIso })
                        }
                        row = row.copy(syncState = PlaylistRow.SYNC_STATE_SYNCED, updatedAt = saved.updatedAt.ifBlank { nowIso })
                    }.onFailure { err ->
                        log("import createPlaylist remote failed: ${SpotikLog.redact(err.message ?: err.javaClass.simpleName)}")
                    }
                } finally {
                    runCatching { client.close() }
                }
            }

            if (downloadAfterImport) {
                runCatching { downloadPlaylist(playlistId, writeM3u = true, quality = PonifyDownloadQuality.BEST_AVAILABLE) }
            }

            row.toInfo(lastLoadedTracks.associateBy { it.id })
        }
    }

    override suspend fun createPlaylist(
        name: String,
        trackIds: List<String>,
    ): Result<PonifyPlaylistInfo> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return@withContext Result.failure(IllegalArgumentException("playlist name must not be empty"))
        val nowMs = System.currentTimeMillis()
        val nowIso = Hlc.format(nowMs)
        val deviceId = currentLocalDeviceId()
        val playlistId = "pl_${PonifyImportMatcher.generateUlid26(nowMs)}"
        runCatching {
            val store = storeProvider()
            var row = PlaylistRow(
                playlistId = playlistId,
                name = cleanName,
                trackIds = trackIds.distinct(),
                updatedAt = nowIso,
                updatedBy = deviceId,
                deleted = false,
                syncState = PlaylistRow.SYNC_STATE_PENDING_UPSERT,
            )
            libraryMutex.withLock { store.upsertPlaylist(row) }
            val url = resolveServerUrl()
            val token = readTokenOrNull()
            if (url != null && token != null) {
                val client = httpClientFactory()
                try {
                    runCatching {
                        val saved = PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                            .createPlaylist(
                                CreatePlaylistRequest(playlistId = playlistId, name = cleanName, trackIds = row.trackIds),
                                token = token,
                            )
                        libraryMutex.withLock {
                            store.markPlaylistSynced(playlistId, saved.updatedAt.ifBlank { nowIso })
                        }
                        row = row.copy(syncState = PlaylistRow.SYNC_STATE_SYNCED, updatedAt = saved.updatedAt.ifBlank { nowIso })
                    }.onFailure { err ->
                        log("playlist remote create failed id=$playlistId: ${SpotikLog.redact(err.message ?: err.javaClass.simpleName)}")
                    }
                } finally {
                    runCatching { client.close() }
                }
            }
            row.toInfo(lastLoadedTracks.associateBy { it.id })
        }
    }

    override suspend fun renamePlaylist(playlistId: String, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return@withContext Result.failure(IllegalArgumentException("playlist name must not be empty"))
        val nowIso = Hlc.format(System.currentTimeMillis())
        runCatching {
            val store = storeProvider()
            val existing = libraryMutex.withLock {
                val cur = store.getPlaylist(playlistId) ?: throw NoSuchElementException("playlist not found")
                val updated = cur.copy(name = cleanName, updatedAt = nowIso, syncState = PlaylistRow.SYNC_STATE_PENDING_UPSERT)
                store.upsertPlaylist(updated)
                updated
            }
            val url = resolveServerUrl()
            val token = readTokenOrNull()
            if (url != null && token != null) {
                val client = httpClientFactory()
                try {
                    runCatching {
                        val saved = PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                            .updatePlaylist(playlistId, UpdatePlaylistRequest(name = existing.name), token = token)
                        libraryMutex.withLock {
                            store.markPlaylistSynced(playlistId, saved.updatedAt.ifBlank { nowIso })
                        }
                    }.onFailure { err ->
                        log("playlist remote rename failed id=$playlistId: ${SpotikLog.redact(err.message ?: err.javaClass.simpleName)}")
                    }
                } finally {
                    runCatching { client.close() }
                }
            }
            Unit
        }
    }

    override suspend fun deletePlaylist(playlistId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val nowIso = Hlc.format(System.currentTimeMillis())
        runCatching {
            val store = storeProvider()
            libraryMutex.withLock { store.markPlaylistDeleted(playlistId, nowIso) }
            val url = resolveServerUrl()
            val token = readTokenOrNull()
            if (url != null && token != null) {
                val client = httpClientFactory()
                try {
                    runCatching {
                        PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                            .deletePlaylist(playlistId, token = token)
                        libraryMutex.withLock { store.markPlaylistSynced(playlistId, nowIso) }
                    }.onFailure { err ->
                        log("playlist remote delete failed id=$playlistId: ${SpotikLog.redact(err.message ?: err.javaClass.simpleName)}")
                    }
                } finally {
                    runCatching { client.close() }
                }
            }
            Unit
        }
    }

    override suspend fun addTrackToPlaylist(playlistId: String, trackId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val nowIso = Hlc.format(System.currentTimeMillis())
        runCatching {
            val store = storeProvider()
            val updated = libraryMutex.withLock {
                val cur = store.getPlaylist(playlistId) ?: throw NoSuchElementException("playlist not found")
                val ids = if (trackId in cur.trackIds) cur.trackIds else cur.trackIds + trackId
                val next = cur.copy(trackIds = ids, updatedAt = nowIso, syncState = PlaylistRow.SYNC_STATE_PENDING_UPSERT)
                store.upsertPlaylist(next)
                next
            }
            val url = resolveServerUrl()
            val token = readTokenOrNull()
            if (url != null && token != null) {
                val client = httpClientFactory()
                try {
                    runCatching {
                        val saved = PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                            .patchPlaylistTracks(playlistId, addTrackIds = listOf(trackId), token = token)
                        libraryMutex.withLock {
                            store.markPlaylistSynced(playlistId, saved.updatedAt.ifBlank { nowIso })
                        }
                    }.onFailure { err ->
                        log("playlist remote addTrack failed id=$playlistId count=${updated.trackIds.size}: ${SpotikLog.redact(err.message ?: err.javaClass.simpleName)}")
                    }
                } finally {
                    runCatching { client.close() }
                }
            }
            Unit
        }
    }

    override suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val nowIso = Hlc.format(System.currentTimeMillis())
        runCatching {
            val store = storeProvider()
            val updated = libraryMutex.withLock {
                val cur = store.getPlaylist(playlistId) ?: throw NoSuchElementException("playlist not found")
                val next = cur.copy(
                    trackIds = cur.trackIds.filterNot { it == trackId },
                    updatedAt = nowIso,
                    syncState = PlaylistRow.SYNC_STATE_PENDING_UPSERT,
                )
                store.upsertPlaylist(next)
                next
            }
            val url = resolveServerUrl()
            val token = readTokenOrNull()
            if (url != null && token != null) {
                val client = httpClientFactory()
                try {
                    runCatching {
                        val saved = PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                            .patchPlaylistTracks(playlistId, removeTrackIds = listOf(trackId), token = token)
                        libraryMutex.withLock {
                            store.markPlaylistSynced(playlistId, saved.updatedAt.ifBlank { nowIso })
                        }
                    }.onFailure { err ->
                        log("playlist remote removeTrack failed id=$playlistId count=${updated.trackIds.size}: ${SpotikLog.redact(err.message ?: err.javaClass.simpleName)}")
                    }
                } finally {
                    runCatching { client.close() }
                }
            }
            Unit
        }
    }

    override suspend fun downloadPlaylist(
        playlistId: String,
        writeM3u: Boolean,
        quality: PonifyDownloadQuality,
    ): PonifyMessage = withContext(Dispatchers.IO) {
        val provider = downloadRuntimeProvider
            ?: return@withContext PonifyMessage(PonifyMessageCode.BRIDGE_UNAVAILABLE)
        val runtime = provider()
        val store = storeProvider()
        val pl = store.getPlaylist(playlistId)
            ?: return@withContext PonifyMessage(PonifyMessageCode.WANTED_NOT_FOUND)
        val idSet = pl.trackIds.toSet()
        val plTracks = store.loadTracks().filter { !it.deleted && it.id in idSet }
        if (plTracks.isEmpty()) return@withContext PonifyMessage(PonifyMessageCode.WANTED_NOT_FOUND)
        val localRows = store.loadLocalTracks()
        val selected = plTracks.filter { t ->
            val rel = t.path
            rel == null || localRows[rel]?.state != SpotikLocalTrackState.PRESENT
        }.ifEmpty { plTracks }
        runtime.scheduler.enqueueTracks(selected, mapQuality(quality))
        PonifyMessage(PonifyMessageCode.DOWNLOAD_STARTED)
    }

    override fun openExternalUrl(url: String): Boolean = externalUrlOpener(url)

    override suspend fun fetchExternalPlaylists(
        auth: PonifyExternalAuthResult,
    ): Result<Pair<PonifyExternalAccount, List<PonifyExternalPlaylistItem>>> = withContext(Dispatchers.IO) {
        val credential = auth.toCoreCredential()
        registerExternalCredentialSecrets(credential)
        val serviceClient = newExternalServiceClient(credential.service)
        try {
            val client = httpClientFactory()
            try {
                val (account, playlists) = serviceClient.fetchAccountAndPlaylists(client, credential)
                val uiAccount = PonifyExternalAccount(
                    service = account.service.toUiService(),
                    userId = account.userId,
                    displayName = account.displayName,
                )
                val uiPlaylists = playlists.map { it.toUiItem() }
                Result.success(uiAccount to uiPlaylists)
            } finally {
                runCatching { client.close() }
            }
        } catch (err: Throwable) {
            val safeMsg = SpotikLog.redact(err.message?.takeIf { it.isNotBlank() } ?: err.javaClass.simpleName)
            log("fetchExternalPlaylists failed service=${credential.service.wireName}: $safeMsg")
            val sanitized = if (err is ExternalImportException) {
                ExternalImportException(
                    code = err.code,
                    message = safeMsg,
                    recoverableHint = err.recoverableHint?.let { SpotikLog.redact(it) },
                )
            } else {
                IllegalStateException(safeMsg)
            }
            Result.failure(sanitized)
        }
    }

    override suspend fun importExternalPlaylists(
        auth: PonifyExternalAuthResult,
        playlists: List<PonifyExternalPlaylistItem>,
        addLikedToFavorites: Boolean,
        downloadAfterImport: Boolean,
        onProgress: (PonifyBatchImportProgress) -> Unit,
    ): Result<PonifyBatchImportResult> = withContext(Dispatchers.IO) {
        if (playlists.isEmpty()) {
            return@withContext Result.success(PonifyBatchImportResult(emptyList()))
        }
        val credential = auth.toCoreCredential()
        registerExternalCredentialSecrets(credential)
        val serviceClient = newExternalServiceClient(credential.service)
        val sourceKind = credential.service.wireName
        val url = resolveServerUrl()
        val token = readTokenOrNull()
        val deviceId = currentLocalDeviceId()
        val nowMs = System.currentTimeMillis()
        val nowIso = Hlc.format(nowMs)

        runCatching {
            val fetched = ArrayList<ExternalPlaylistTracks>(playlists.size)
            val failures = ArrayList<Pair<String, String>>()
            val extHttpClient = httpClientFactory()
            try {
                playlists.forEachIndexed { idx, item ->
                    val currentIndex = idx + 1
                    onProgress(
                        PonifyBatchImportProgress(
                            currentIndex = currentIndex,
                            totalPlaylists = playlists.size,
                            currentPlaylistName = item.name,
                            stage = "fetching",
                            loadedTracks = 0,
                            totalTracks = item.trackCount,
                            createdCount = fetched.size,
                            failedCount = failures.size,
                        ),
                    )
                    runCatching {
                        serviceClient.fetchPlaylistTracks(
                            client = extHttpClient,
                            credential = credential,
                            playlist = item.toCoreSummary(),
                            onProgress = { loaded, total ->
                                onProgress(
                                    PonifyBatchImportProgress(
                                        currentIndex = currentIndex,
                                        totalPlaylists = playlists.size,
                                        currentPlaylistName = item.name,
                                        stage = "fetching",
                                        loadedTracks = loaded,
                                        totalTracks = total ?: item.trackCount,
                                        createdCount = fetched.size,
                                        failedCount = failures.size,
                                    ),
                                )
                            },
                        )
                    }.fold(
                        onSuccess = { loadedPlaylist -> fetched += loadedPlaylist },
                        onFailure = { err ->
                            val safeMsg = SpotikLog.redact(err.message?.takeIf { it.isNotBlank() } ?: err.javaClass.simpleName)
                            log("external import fetch failed service=$sourceKind playlist=${item.id}: $safeMsg")
                            failures += (item.name to safeMsg)
                        },
                    )
                }
            } finally {
                runCatching { extHttpClient.close() }
            }

            if (fetched.isEmpty()) {
                return@runCatching PonifyBatchImportResult(
                    createdPlaylists = emptyList(),
                    failures = failures,
                    totalTracksAdded = 0,
                )
            }

            onProgress(
                PonifyBatchImportProgress(
                    currentIndex = playlists.size,
                    totalPlaylists = playlists.size,
                    currentPlaylistName = fetched.last().summary.name,
                    stage = "matching",
                    createdCount = fetched.size,
                    failedCount = failures.size,
                ),
            )

            val store = storeProvider()
            val plan = libraryMutex.withLock {
                val hlc = HlcClock { System.currentTimeMillis() }.apply {
                    restore(store.getMeta("hlc_last"), store.getMeta("hlc_offset_ms")?.toLongOrNull() ?: 0L)
                }
                val existing = store.loadTracks()
                val built = ExternalBatchImportPlanner.plan(
                    playlists = fetched,
                    existingTracks = existing,
                    deviceId = deviceId,
                    hlc = hlc,
                    sourceKind = sourceKind,
                    addLikedToFavorites = addLikedToFavorites,
                    nowMs = nowMs,
                )
                store.setMeta("hlc_last", hlc.lastTs ?: nowIso)
                built.ops.forEach { op -> store.enqueueOutbox(op, nowIso) }
                if (built.ops.isNotEmpty()) {
                    runCatching {
                        val cursor = store.cursorValue()
                        val clocks = store.loadFieldClocks()
                        val reducer = Reducer.stateFromSnapshot(Snapshot(seq = cursor, tracks = existing), clocks)
                        reducer.applyAll(
                            built.ops.map { op ->
                                StoredOp(
                                    seq = cursor,
                                    opId = op.opId,
                                    deviceId = op.deviceId ?: deviceId,
                                    trackId = op.trackId,
                                    ts = op.ts,
                                    set = op.set,
                                    receivedAt = nowIso,
                                )
                            },
                        )
                        store.saveState(reducer.snapshot().tracks, reducer.fieldClocks(), cursor)
                    }.onFailure { err ->
                        log("external batch import local materialize failed: ${SpotikLog.redact(err.message ?: err.javaClass.simpleName)}")
                    }
                }
                built
            }

            onProgress(
                PonifyBatchImportProgress(
                    currentIndex = playlists.size,
                    totalPlaylists = playlists.size,
                    currentPlaylistName = "",
                    stage = "syncing",
                    createdCount = 0,
                    failedCount = failures.size,
                ),
            )

            if (plan.ops.isNotEmpty() && url != null && token != null) {
                val client = httpClientFactory()
                try {
                    val api = SpotikApi(client, url, { token }, maxAttempts = 2, allowInsecureHttp = allowInsecureFor(url))
                    for (batch in plan.ops.chunked(EXTERNAL_IMPORT_OPS_BATCH_SIZE)) {
                        runCatching {
                            val resp = api.postOps(batch)
                            val acked = (resp.accepted + resp.duplicates).distinct()
                            if (acked.isNotEmpty()) {
                                libraryMutex.withLock { store.markOutboxAcked(acked, nowIso) }
                            }
                        }.onFailure { err ->
                            log("external batch import push ops failed: ${SpotikLog.redact(err.message ?: err.javaClass.simpleName)}")
                        }
                    }
                } finally {
                    runCatching { client.close() }
                }
            }

            val createdRows = ArrayList<PlaylistRow>(plan.playlistItems.size)
            val tracksById = lastLoadedTracks.associateBy { it.id }
            val createdInfos = ArrayList<PonifyPlaylistInfo>(plan.playlistItems.size)
            val remoteClient = if (url != null && token != null) httpClientFactory() else null
            try {
                val playlistApi = if (remoteClient != null && url != null && token != null) {
                    PonifyPlaylistApi(remoteClient, url, { token }, allowInsecureFor(url))
                } else {
                    null
                }
                plan.playlistItems.forEachIndexed { idx, planned ->
                    val playlistId = "pl_${PonifyImportMatcher.generateUlid26(nowMs + idx)}"
                    var row = PlaylistRow(
                        playlistId = playlistId,
                        name = planned.name,
                        description = planned.description,
                        coverUrl = planned.coverUrl,
                        sourceType = planned.sourceKind.ifBlank { null },
                        sourceUrl = planned.sourceUrl,
                        trackIds = planned.trackIds,
                        updatedAt = nowIso,
                        updatedBy = deviceId,
                        deleted = false,
                        syncState = PlaylistRow.SYNC_STATE_PENDING_UPSERT,
                    )
                    libraryMutex.withLock { store.upsertPlaylist(row) }
                    if (playlistApi != null && token != null) {
                        runCatching {
                            val saved = playlistApi.createPlaylist(
                                CreatePlaylistRequest(
                                    playlistId = row.playlistId,
                                    name = row.name,
                                    description = row.description,
                                    coverUrl = row.coverUrl,
                                    sourceKind = row.sourceType,
                                    sourceUrl = row.sourceUrl,
                                    trackIds = row.trackIds,
                                ),
                                token = token,
                            )
                            val updatedAt = saved.updatedAt.ifBlank { nowIso }
                            libraryMutex.withLock { store.markPlaylistSynced(row.playlistId, updatedAt) }
                            row = row.copy(syncState = PlaylistRow.SYNC_STATE_SYNCED, updatedAt = updatedAt)
                        }.onFailure { err ->
                            log("external batch import createPlaylist failed id=$playlistId: ${SpotikLog.redact(err.message ?: err.javaClass.simpleName)}")
                        }
                    }
                    createdRows += row
                    createdInfos += row.toInfo(tracksById)
                    onProgress(
                        PonifyBatchImportProgress(
                            currentIndex = idx + 1,
                            totalPlaylists = plan.playlistItems.size,
                            currentPlaylistName = planned.name,
                            stage = "syncing",
                            createdCount = createdInfos.size,
                            failedCount = failures.size,
                        ),
                    )
                }
            } finally {
                remoteClient?.let { runCatching { it.close() } }
            }

            if (downloadAfterImport && createdRows.isNotEmpty()) {
                onProgress(
                    PonifyBatchImportProgress(
                        currentIndex = createdRows.size,
                        totalPlaylists = createdRows.size,
                        currentPlaylistName = "",
                        stage = "downloading",
                        createdCount = createdInfos.size,
                        failedCount = failures.size,
                    ),
                )
                runCatching {
                    val provider = downloadRuntimeProvider
                    if (provider != null) {
                        val runtime = provider()
                        val allIds = createdRows.flatMapTo(LinkedHashSet()) { it.trackIds }
                        val localRows = store.loadLocalTracks()
                        val selected = store.loadTracks().filter { t ->
                            !t.deleted && t.id in allIds && (t.path == null || localRows[t.path]?.state != SpotikLocalTrackState.PRESENT)
                        }
                        if (selected.isNotEmpty()) {
                            runtime.scheduler.enqueueTracks(selected, mapQuality(PonifyDownloadQuality.BEST_AVAILABLE))
                        }
                    }
                }.onFailure { err ->
                    log("external batch import enqueue downloads failed: ${SpotikLog.redact(err.message ?: err.javaClass.simpleName)}")
                }
            }

            val totalTracksAdded = plan.playlistItems.flatMapTo(LinkedHashSet()) { it.newTrackIds }.size
            runCatching { load() }

            PonifyBatchImportResult(
                createdPlaylists = createdInfos,
                failures = failures,
                totalTracksAdded = totalTracksAdded,
            )
        }
    }

    private fun PonifyExternalAuthResult.toCoreCredential(): ExternalAuthCredential = when (this) {
        is PonifyExternalAuthResult.Spotify -> ExternalAuthCredential.SpotifySession(
            bearerToken = bearerToken,
            clientToken = clientToken,
            spDc = spDc,
        )
        is PonifyExternalAuthResult.Yandex -> ExternalAuthCredential.YandexOAuth(accessToken = accessToken)
        is PonifyExternalAuthResult.Deezer -> ExternalAuthCredential.DeezerArl(arl = arl)
    }

    private fun newExternalServiceClient(service: ExternalMusicService): ExternalServiceClient = when (service) {
        ExternalMusicService.SPOTIFY -> SpotifyImportClient()
        ExternalMusicService.YANDEX -> YandexImportClient()
        ExternalMusicService.DEEZER -> DeezerImportClient()
    }

    private fun ExternalMusicService.toUiService(): PonifyExternalService = when (this) {
        ExternalMusicService.SPOTIFY -> PonifyExternalService.SPOTIFY
        ExternalMusicService.YANDEX -> PonifyExternalService.YANDEX
        ExternalMusicService.DEEZER -> PonifyExternalService.DEEZER
    }

    private fun ExternalPlaylistSummary.toUiItem(): PonifyExternalPlaylistItem = PonifyExternalPlaylistItem(
        id = id,
        name = name,
        description = description,
        coverUrl = coverUrl,
        trackCount = trackCount,
        isPrivate = isPrivate,
        isLiked = isLiked,
        ownerName = ownerName,
        sourceUrl = sourceUrl,
    )

    private fun PonifyExternalPlaylistItem.toCoreSummary(): ExternalPlaylistSummary = ExternalPlaylistSummary(
        id = id,
        name = name,
        description = description,
        coverUrl = coverUrl,
        trackCount = trackCount,
        isPrivate = isPrivate,
        isLiked = isLiked,
        ownerName = ownerName,
        sourceUrl = sourceUrl,
    )

    // --- Discover / Wave & Cookie-less Sources ---

    private fun discoverApiOrNull(): PonifyDiscoverApi? {
        val url = resolveServerUrl() ?: return null
        val token = readTokenOrNull() ?: return null
        return PonifyDiscoverApi(sharedHttpClient, url, token, allowInsecureHttp = allowInsecureFor(url))
    }

    private fun requireDiscoverApi(): PonifyDiscoverApi =
        discoverApiOrNull() ?: throw IllegalStateException("Server URL or token not configured")

    override suspend fun loadDiscoverFeed(refresh: Boolean): Result<PonifyDiscoverFeed> = withContext(Dispatchers.IO) {
        runCatching { requireDiscoverApi().fetchFeed(refresh = refresh).toUi() }
    }

    override suspend fun searchDiscover(
        query: String,
        type: String,
        limit: Int,
    ): Result<PonifyDiscoverSearchResult> = withContext(Dispatchers.IO) {
        runCatching { requireDiscoverApi().search(query = query, type = type, limit = limit).toUi() }
    }

    override suspend fun loadDiscoverAlbum(
        provider: String,
        externalId: String,
    ): Result<PonifyDiscoverAlbumDetail> = withContext(Dispatchers.IO) {
        runCatching { requireDiscoverApi().fetchAlbum(provider, externalId).toUi() }
    }

    override suspend fun loadDiscoverArtist(
        provider: String,
        externalId: String,
    ): Result<PonifyDiscoverArtistDetail> = withContext(Dispatchers.IO) {
        runCatching { requireDiscoverApi().fetchArtist(provider, externalId).toUi() }
    }

    override suspend fun followArtist(artist: PonifyDiscoverArtistRef): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requireDiscoverApi().followArtist(
                artistName = artist.name,
                deezerId = artist.deezerId ?: if (artist.provider.equals("deezer", ignoreCase = true)) artist.externalId else "",
                mbid = artist.mbid ?: if (artist.provider.equals("musicbrainz", ignoreCase = true)) artist.externalId else "",
                itunesId = artist.itunesId ?: if (artist.provider.equals("itunes", ignoreCase = true)) artist.externalId else "",
                pictureUrl = artist.pictureUrl.orEmpty(),
            )
            Unit
        }
    }

    override suspend fun unfollowArtist(artistKey: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requireDiscoverApi().unfollowArtist(artistKey)
            Unit
        }
    }

    override suspend fun searchSources(
        artist: String,
        album: String?,
        title: String?,
        isrc: String?,
        durationMs: Long?,
        full: Boolean,
    ): Result<List<PonifySourceCandidate>> = withContext(Dispatchers.IO) {
        runCatching {
            requireDiscoverApi().searchSources(
                artist = artist,
                album = album,
                title = title,
                isrc = isrc,
                durationMs = durationMs,
                mode = if (full) "full" else "fast",
            ).map { it.toUi() }
        }
    }

    override suspend fun addDiscoverTrackToLibrary(
        track: PonifyDiscoverTrack,
        downloadNow: Boolean,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val primaryArtist = track.artists.firstOrNull().orEmpty()
            val candidates = withTimeoutOrNull(3_000L) {
                runCatching {
                    discoverApiOrNull()?.searchSources(
                        artist = primaryArtist,
                        album = track.album,
                        title = track.title,
                        isrc = track.isrc,
                        durationMs = track.durationMs.takeIf { it > 0L },
                        mode = "full",
                    ).orEmpty()
                }.getOrDefault(emptyList())
            }.orEmpty()
            val ids = enqueueDiscoverTracks(
                tracks = listOf(track),
                albumArtistOverride = null,
                releaseDateOverride = null,
                candidatesByTrackKey = mapOf(discoverTrackKey(track) to candidates),
                downloadNow = downloadNow,
            )
            ids.firstOrNull() ?: error("track title is empty")
        }
    }

    override suspend fun addDiscoverAlbumToLibrary(
        album: PonifyDiscoverAlbumDetail,
        downloadNow: Boolean,
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            if (album.tracks.isEmpty()) error("album has no tracks")
            val albumCandidates = withTimeoutOrNull(3_000L) {
                runCatching {
                    discoverApiOrNull()?.searchSources(
                        artist = album.artist,
                        album = album.title,
                        title = null,
                        mode = "full",
                    ).orEmpty()
                }.getOrDefault(emptyList())
            }.orEmpty()
            val enriched = album.tracks.map { t ->
                t.copy(
                    artists = t.artists.ifEmpty { listOfNotNull(album.artist.takeIf(String::isNotBlank)) },
                    album = t.album?.takeIf(String::isNotBlank) ?: album.title,
                    artworkUrl = t.artworkUrl?.takeIf(String::isNotBlank) ?: album.artworkUrl,
                )
            }
            enqueueDiscoverTracks(
                tracks = enriched,
                albumArtistOverride = album.artist,
                releaseDateOverride = album.releaseDate,
                candidatesByTrackKey = enriched.associate { discoverTrackKey(it) to albumCandidates },
                downloadNow = downloadNow,
                albumLevelSources = true,
            )
        }
    }

    private fun discoverTrackKey(t: PonifyDiscoverTrack): String =
        "${t.provider}:${t.externalId}:${t.title}"

    private suspend fun enqueueDiscoverTracks(
        tracks: List<PonifyDiscoverTrack>,
        albumArtistOverride: String?,
        releaseDateOverride: String?,
        candidatesByTrackKey: Map<String, List<SourceCandidateDto>>,
        downloadNow: Boolean,
        albumLevelSources: Boolean = false,
    ): List<String> {
        val deviceId = currentLocalDeviceId()
        val nowMs = System.currentTimeMillis()
        val nowIso = Hlc.format(nowMs)
        val resultIds = ArrayList<String>(tracks.size)
        val syntheticTracks = ArrayList<Track>(tracks.size)
        val wantedToAdd = ArrayList<WantedRow>()
        var addedAnyOp = false
        val store = storeProvider()

        libraryMutex.withLock {
            val hlc = HlcClock { System.currentTimeMillis() }.apply {
                restore(store.getMeta("hlc_last"), store.getMeta("hlc_offset_ms")?.toLongOrNull() ?: 0L)
            }
            val activePool = store.loadTracks().filter { !it.deleted }.toMutableList()
            for (t in tracks) {
                val cleanTitle = t.title.trim()
                if (cleanTitle.isEmpty()) continue
                val dto = ImportedTrackDto(
                    title = cleanTitle,
                    artists = t.artists,
                    album = t.album,
                    durationMs = t.durationMs.takeIf { it > 0L },
                    isrc = t.isrc,
                    artworkUrl = t.artworkUrl,
                    externalId = t.externalId.takeIf(String::isNotBlank),
                    externalSource = t.provider.takeIf(String::isNotBlank),
                )
                val existing = PonifyImportMatcher.matchTrack(dto, activePool)?.first
                if (existing != null) {
                    resultIds += existing.id
                    syntheticTracks += existing
                    if (downloadNow) {
                        val recipeJson = CanonicalJson.compact(
                            DiscoverSourcesPlanner.selectSources(
                                artist = t.artists.firstOrNull().orEmpty(),
                                title = cleanTitle,
                                candidates = candidatesByTrackKey[discoverTrackKey(t)].orEmpty(),
                                albumLevel = albumLevelSources,
                            ).primary,
                        )
                        wantedToAdd += WantedRow(
                            trackId = existing.id,
                            relPath = existing.path ?: "${existing.id}.flac",
                            state = SpotikWantedStates.PENDING,
                            recipeJson = recipeJson,
                        )
                    }
                    continue
                }
                val newId = PonifyImportMatcher.generateTrackId(nowMs)
                val ts = hlc.next()
                val sourceSelection = DiscoverSourcesPlanner.selectSources(
                    artist = t.artists.firstOrNull().orEmpty(),
                    title = cleanTitle,
                    candidates = candidatesByTrackKey[discoverTrackKey(t)].orEmpty(),
                    albumLevel = albumLevelSources,
                )
                val op = DiscoverSourcesPlanner.buildTrackAddOp(
                    trackId = newId,
                    deviceId = deviceId,
                    ts = ts,
                    nowIso = nowIso,
                    title = cleanTitle,
                    artists = t.artists,
                    album = t.album,
                    albumArtist = albumArtistOverride,
                    releaseDate = releaseDateOverride,
                    trackNo = t.trackNo,
                    discNo = t.discNo,
                    durationMs = t.durationMs,
                    isrc = t.isrc,
                    artworkUrl = t.artworkUrl,
                    sources = sourceSelection,
                )
                store.enqueueOutbox(op, nowIso)
                addedAnyOp = true
                val created = Track(
                    id = newId,
                    isrc = t.isrc,
                    title = cleanTitle,
                    artists = t.artists,
                    album = t.album,
                    albumArtist = albumArtistOverride,
                    releaseDate = releaseDateOverride,
                    durationMs = t.durationMs.takeIf { it > 0L },
                    trackNo = t.trackNo.takeIf { it > 0 }?.toLong(),
                    discNo = t.discNo.takeIf { it > 0 }?.toLong(),
                    source = sourceSelection.primary,
                    altSources = sourceSelection.alts,
                    artworkUrl = t.artworkUrl,
                    addedAt = nowIso,
                    updatedAt = ts,
                    updatedBy = deviceId,
                )
                activePool += created
                resultIds += newId
                syntheticTracks += created
                if (downloadNow) {
                    wantedToAdd += WantedRow(
                        trackId = newId,
                        relPath = "$newId.flac",
                        state = SpotikWantedStates.PENDING,
                        recipeJson = CanonicalJson.compact(sourceSelection.primary),
                    )
                }
            }
            store.setMeta("hlc_last", hlc.lastTs ?: nowIso)
            if (wantedToAdd.isNotEmpty()) {
                val existingWanted = store.loadWanted().associateBy { it.trackId }.toMutableMap()
                for (w in wantedToAdd) {
                    existingWanted.putIfAbsent(w.trackId, w)
                }
                store.replaceWanted(existingWanted.values.toList())
                runCatching { downloadRuntimeProvider?.invoke()?.progressStore?.notifyWantedChanged() }
            }
        }

        if (addedAnyOp) {
            runCatching { syncNow(runFetcher = false, writeM3u = false) }.onFailure { err ->
                log("discover syncNow failed (kept in outbox): ${SpotikLog.redact(err.message ?: err.javaClass.simpleName)}")
            }
        }

        if (downloadNow && syntheticTracks.isNotEmpty()) {
            runCatching {
                val runtime = downloadRuntimeProvider?.invoke()
                if (runtime != null) {
                    val quality = mapQuality(PonifyDownloadQuality.BEST_AVAILABLE)
                    syntheticTracks.forEach { tr -> runtime.scheduler.enqueueTrack(tr, quality) }
                }
            }.onFailure { err ->
                log("discover enqueue download failed: ${SpotikLog.redact(err.message ?: err.javaClass.simpleName)}")
            }
        }
        return resultIds
    }

    private fun DiscoverArtistRefDto.toUi() = PonifyDiscoverArtistRef(
        provider = provider,
        externalId = externalId,
        artistKey = artistKey,
        name = name,
        pictureUrl = pictureUrl,
        deezerId = deezerId,
        mbid = mbid,
        itunesId = itunesId,
        inLibrary = inLibrary,
        isFollowed = isFollowed,
    )

    private fun DiscoverAlbumSummaryDto.toUi() = PonifyDiscoverAlbumSummary(
        provider = provider,
        externalId = externalId,
        title = title,
        artist = artist,
        artistId = artistId,
        releaseDate = releaseDate,
        recordType = recordType,
        artworkUrl = artworkUrl,
        trackCount = trackCount,
        inLibrary = inLibrary,
        inLibraryCount = inLibraryCount,
    )

    private fun DiscoverTrackSummaryDto.toUi() = PonifyDiscoverTrack(
        provider = provider,
        externalId = externalId,
        trackNo = trackNo,
        discNo = discNo,
        title = title,
        artists = artists,
        album = album,
        durationMs = durationMs,
        isrc = isrc,
        artworkUrl = artworkUrl,
        inLibrary = inLibrary,
        matchedTrackId = matchedTrackId,
    )

    private fun DiscoverAlbumDetailDto.toUi() = PonifyDiscoverAlbumDetail(
        provider = provider,
        externalId = externalId,
        title = title,
        artist = artist,
        releaseDate = releaseDate,
        recordType = recordType,
        artworkUrl = artworkUrl,
        tracks = tracks.map { it.toUi() },
    )

    private fun DiscoverArtistDetailDto.toUi() = PonifyDiscoverArtistDetail(
        provider = provider,
        externalId = externalId,
        name = name,
        pictureUrl = pictureUrl,
        isFollowed = isFollowed,
        albums = albums.map { it.toUi() },
        topTracks = topTracks.map { it.toUi() },
        relatedArtists = relatedArtists.map { it.toUi() },
    )

    private fun DiscoverSimilarArtistDto.toUi() = PonifyDiscoverSimilarArtist(
        provider = provider,
        externalId = externalId,
        artistKey = artistKey,
        name = name,
        pictureUrl = pictureUrl,
        reasonArtist = reasonArtist,
        score = score,
        topTracks = topTracks.map { it.toUi() },
    )

    private fun DiscoverFeedDto.toUi() = PonifyDiscoverFeed(
        generatedAt = generatedAt,
        providerStatus = providerStatus,
        followedArtists = followedArtists.map { it.toUi() },
        newReleases = newReleases.map { it.toUi() },
        missingAlbums = missingAlbums.map { it.toUi() },
        similarArtists = similarArtists.map { it.toUi() },
    )

    private fun DiscoverSearchResponseDto.toUi() = PonifyDiscoverSearchResult(
        query = query,
        provider = provider,
        artists = artists.map { it.toUi() },
        albums = albums.map { it.toUi() },
        tracks = tracks.map { it.toUi() },
    )

    private fun SourceCandidateDto.toUi() = PonifySourceCandidate(
        provider = provider,
        sourceType = sourceType,
        quality = quality,
        url = url,
        infohash = infohash,
        magnetUri = magnetUri,
        query = query,
        files = files.orEmpty(),
        seeders = seeders,
        sizeBytes = sizeBytes,
        verified = verified,
    )

    private fun albumKeyOf(t: Track): String {
        val album = t.album?.takeIf { it.isNotBlank() } ?: UNKNOWN_ALBUM_KEY
        val artist = t.albumArtist?.takeIf { it.isNotBlank() } ?: t.artists.firstOrNull() ?: UNKNOWN_ARTIST_KEY
        return "$artist|$album"
    }

    companion object {
        private const val TAG = "AndroidPonifyBridge"
        private const val UNKNOWN_ALBUM_KEY = "__unknown_album__"
        private const val UNKNOWN_ARTIST_KEY = "__unknown_artist__"
        private const val META_AUTH_USER_ID = "auth_user_id"
        private const val META_AUTH_DISPLAY_NAME = "auth_display_name"
        private const val META_AUTH_ROLE = "auth_role"
        private const val IMPORT_OPS_BATCH_SIZE = 200
        private const val EXTERNAL_IMPORT_OPS_BATCH_SIZE = 500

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
