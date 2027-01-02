package com.varuna.rustify.ui.spotik

import com.varuna.rustify.bridge.DesktopLocalFiles
import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.bridge.SimpleAlbum
import com.varuna.rustify.bridge.SimpleArtist
import com.varuna.rustify.bridge.SpotifyImage
import com.varuna.rustify.bridge.TrackRef
import com.varuna.rustify.platform.AppDirs
import com.varuna.rustify.platform.DesktopStores
import com.varuna.rustify.platform.Log
import com.varuna.rustify.player.PlayerController
import com.varuna.rustify.ui.AppPlatform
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
import com.varuna.rustify.spotik.core.FieldClock
import com.varuna.rustify.spotik.core.ListeningEvent
import com.varuna.rustify.spotik.core.ListeningEventRejectStore
import com.varuna.rustify.spotik.core.ListeningStatsApi
import com.varuna.rustify.spotik.core.ListeningStatsTracker
import com.varuna.rustify.spotik.core.LocalTrackRow
import com.varuna.rustify.spotik.core.OutboxRow
import com.varuna.rustify.spotik.core.PlaylistRow
import com.varuna.rustify.spotik.core.PonifyAuthApi
import com.varuna.rustify.spotik.core.PonifyConnectClient
import com.varuna.rustify.spotik.core.PonifyImportMatcher
import com.varuna.rustify.spotik.core.PonifyImportParser
import com.varuna.rustify.spotik.core.PonifyPlaylistApi
import com.varuna.rustify.spotik.core.Reducer
import com.varuna.rustify.spotik.core.Snapshot
import com.varuna.rustify.spotik.core.SpotikApi
import com.varuna.rustify.spotik.core.SpotikConfig
import com.varuna.rustify.spotik.core.SpotikConfigFile
import com.varuna.rustify.spotik.core.SpotikConfigLoader
import com.varuna.rustify.spotik.core.SpotikJson
import com.varuna.rustify.spotik.core.SpotikLog
import com.varuna.rustify.spotik.core.SpotikPaths
import com.varuna.rustify.spotik.core.SpotikStore
import com.varuna.rustify.spotik.core.SpotikSyncRunner
import com.varuna.rustify.spotik.core.SpotifyImportClient
import com.varuna.rustify.spotik.core.SqliteSpotikStore
import com.varuna.rustify.spotik.core.StatsPeriod
import com.varuna.rustify.spotik.core.StoredOp
import com.varuna.rustify.spotik.core.TokenStore
import com.varuna.rustify.spotik.core.Track
import com.varuna.rustify.spotik.core.TrashRow
import com.varuna.rustify.spotik.core.UpdatePlaylistRequest
import com.varuna.rustify.spotik.core.WantedRow
import com.varuna.rustify.spotik.core.WireOp
import com.varuna.rustify.spotik.core.YandexImportClient
import com.varuna.rustify.spotik.core.defaultRuntimePaths
import com.varuna.rustify.spotik.core.newSpotikHttpClient
import com.varuna.rustify.spotik.core.registerExternalCredentialSecrets
import com.varuna.rustify.spotik.core.RuntimeOptions
import com.varuna.rustify.spotik.core.RuntimePaths
import com.varuna.rustify.spotik.core.RunOutcome
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.awt.Desktop
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/** Expand `~/` (via SpotikConfigLoader) or resolve a bare executable name in [pathEnv]. */
internal fun resolveFetcherExecutable(rawPath: String?, pathEnv: String = System.getenv("PATH").orEmpty()): File? {
    val raw = rawPath?.trim()?.takeIf { it.isNotEmpty() } ?: "ponify-fetcher"
    val name = SpotikConfigLoader.expandFetcherPath(raw)
    val direct = File(name)
    if (direct.isFile && direct.canExecute()) return direct
    if (!name.contains('/') && !name.contains('\\')) {
        for (dir in pathEnv.split(File.pathSeparator)) {
            if (dir.isBlank()) continue
            val candidate = File(dir, name)
            if (candidate.isFile && candidate.canExecute()) return candidate
        }
    }
    return null
}

/** Desktop implementation of the Ponify sync bridge (spotik-core SQLite/config/token/runner). */
class DesktopPonifyBridge(
    private val log: (String) -> Unit = { Log.i("PonifySync", it) },
    private val configPath: java.nio.file.Path = SpotikPaths.configFile,
    private val tokenPath: java.nio.file.Path = SpotikPaths.tokenFile,
    private val dbPath: java.nio.file.Path = SpotikPaths.database,
    private val defaultLibraryRoot: java.nio.file.Path = SpotikConfigLoader.defaultLibraryRoot(),
    private val syncRunner: (SpotikConfig, RuntimePaths, String, RuntimeOptions, (String) -> Unit) -> RunOutcome =
        { config, paths, token, options, logLine -> SpotikSyncRunner(config, paths, token, options, log = logLine).run() },
) : PonifyBridge {
    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadLock = Any()
    private var downloadJob: Job? = null
    private val pendingQueue = ArrayDeque<QueuedDownload>()
    private var activeOnly: String? = null
    private var activeQuality: PonifyDownloadQuality? = null
    private val fetcherProcess = AtomicReference<Process?>(null)
    private val downloadCancelRequested = AtomicBoolean(false)
    private val _downloadProgress = MutableStateFlow(PonifyDownloadProgress())
    override val downloadProgress: StateFlow<PonifyDownloadProgress> get() = _downloadProgress

    private val _connectDevices = MutableStateFlow<List<PonifyConnectDevice>>(emptyList())
    override val connectDevices: StateFlow<List<PonifyConnectDevice>> get() = _connectDevices

    private val _activeConnectDeviceId = MutableStateFlow<String?>(null)
    override val activeConnectDeviceId: StateFlow<String?> get() = _activeConnectDeviceId

    private val _remotePlaybackState = MutableStateFlow<PonifyConnectPlaybackState?>(null)
    override val remotePlaybackState: StateFlow<PonifyConnectPlaybackState?> get() = _remotePlaybackState

    private val _remoteSession = MutableStateFlow<PonifyRemoteSession?>(null)
    override val remoteSession: StateFlow<PonifyRemoteSession?> get() = _remoteSession

    private val _missingTrackPrompt = MutableStateFlow<PonifyMissingTrackPrompt?>(null)
    override val missingTrackPrompt: StateFlow<PonifyMissingTrackPrompt?> get() = _missingTrackPrompt

    private val _unifiedPushStatus = MutableStateFlow(PonifyPushStatus.UNAVAILABLE)
    override val unifiedPushStatus: StateFlow<PonifyPushStatus> get() = _unifiedPushStatus

    private val _connectAuthError = MutableStateFlow<String?>(null)
    override val connectAuthError: StateFlow<String?> get() = _connectAuthError

    private val _statsEnabled = MutableStateFlow(false)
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
    @Volatile
    private var suppressPushUntilElapsedMs: Long = 0L
    private val pushNowSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val volumeThrottleLock = Any()
    private var volumeThrottleJob: Job? = null
    @Volatile
    private var pendingVolumeTarget: String? = null
    @Volatile
    private var pendingVolumeLevel: Float = 1f
    private var connectStreamJob: Job? = null
    private var connectStatePushJob: Job? = null
    private var connectHeartbeatJob: Job? = null
    private var activeSessionKey: String? = null
    private val connectLock = Any()

    // Long-lived reusable HTTP client and synchronized stats store/tracker per bridge instance.
    private val sharedHttpClient: HttpClient by lazy { newSpotikHttpClient() }
    private val statsStoreLock = Any()
    private val statsStore = SynchronizedStatsStore(dbPath, statsStoreLock)
    private var cachedStatsApi: Pair<Boolean, ListeningStatsApi>? = null
    private var cachedStatsTracker: Pair<ListeningStatsApi, ListeningStatsTracker>? = null

    private fun getOrCreateStatsApi(allowInsecure: Boolean): ListeningStatsApi = synchronized(statsStoreLock) {
        val pair = cachedStatsApi
        if (pair != null && pair.first == allowInsecure) return pair.second
        ListeningStatsApi(sharedHttpClient, allowInsecureHttp = allowInsecure).also {
            cachedStatsApi = allowInsecure to it
        }
    }

    private fun getOrCreateStatsTracker(allowInsecure: Boolean): ListeningStatsTracker =
        synchronized(statsStoreLock) {
            val api = getOrCreateStatsApi(allowInsecure)
            val pair = cachedStatsTracker
            if (pair != null && pair.first === api) return pair.second
            ListeningStatsTracker(
                store = statsStore,
                api = api,
                serverUrlProvider = { resolveServerUrl() },
                tokenProvider = { readTokenOrNull() },
            ).also {
                cachedStatsTracker = api to it
            }
        }

    fun close() {
        synchronized(statsStoreLock) {
            statsStore.close()
            cachedStatsTracker = null
            cachedStatsApi = null
        }
        runCatching { sharedHttpClient.close() }
    }

    /**
     * Thread-safe wrapper around a long-lived [SqliteSpotikStore] for stats operations.
     * Each JDBC call holds [lock] only for the duration of that DB call (never during HTTP I/O),
     * preventing concurrent Connection access and preventing close-under-flight races.
     */
    private class SynchronizedStatsStore(
        private val dbPath: java.nio.file.Path,
        private val lock: Any,
    ) : SpotikStore, ListeningEventRejectStore {
        private var delegate: SqliteSpotikStore? = null

        private inline fun <T> withDb(block: (SqliteSpotikStore) -> T): T = synchronized(lock) {
            val existing = delegate
            val store = if (existing != null && Files.isRegularFile(dbPath)) {
                existing
            } else {
                runCatching { existing?.close() }
                dbPath.parent?.let { runCatching { Files.createDirectories(it) } }
                SqliteSpotikStore(dbPath).also { delegate = it }
            }
            try {
                block(store)
            } catch (e: Throwable) {
                runCatching { store.close() }
                if (delegate === store) delegate = null
                throw e
            }
        }

        override fun close() = synchronized(lock) {
            runCatching { delegate?.close() }
            delegate = null
        }

        override val schemaVersion: Int get() = withDb { it.schemaVersion }
        override var cursor: Long
            get() = withDb { it.cursor }
            set(value) = withDb { it.cursor = value }
        override var initialized: Boolean
            get() = withDb { it.initialized }
            set(value) = withDb { it.initialized = value }
        override val tracks: Map<String, Track> get() = withDb { it.tracks }
        override fun fieldClocks(): List<FieldClock> = withDb { it.fieldClocks() }
        override fun replaceState(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long, initialized: Boolean) =
            withDb { it.replaceState(tracks, clocks, cursor, initialized) }

        override fun getMeta(key: String): String? = withDb { it.getMeta(key) }
        override fun setMeta(key: String, value: String) = withDb { it.setMeta(key, value) }
        override fun setMetaBatch(values: Map<String, String>) = withDb { it.setMetaBatch(values) }
        override fun removeMeta(key: String) = withDb { it.removeMeta(key) }
        override fun isInitialized(): Boolean = withDb { it.isInitialized() }
        override fun cursorValue(): Long = withDb { it.cursorValue() }
        override fun loadTracks(): List<Track> = withDb { it.loadTracks() }
        override fun loadFieldClocks(): List<FieldClock> = withDb { it.loadFieldClocks() }
        override fun saveMaterialized(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long, firstSyncCompleted: Boolean) =
            withDb { it.saveMaterialized(tracks, clocks, cursor, firstSyncCompleted) }
        override fun saveState(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long) =
            withDb { it.saveState(tracks, clocks, cursor) }
        override fun loadLocalTracks(): Map<String, LocalTrackRow> = withDb { it.loadLocalTracks() }
        override fun upsertLocalTrack(row: LocalTrackRow) = withDb { it.upsertLocalTrack(row) }
        override fun deleteLocalTrack(relPath: String) = withDb { it.deleteLocalTrack(relPath) }
        override fun localTrackByTrackId(trackId: String): LocalTrackRow? = withDb { it.localTrackByTrackId(trackId) }
        override fun enqueueOutbox(op: WireOp, createdAt: String): Boolean = withDb { it.enqueueOutbox(op, createdAt) }
        override fun pendingOutbox(): List<OutboxRow> = withDb { it.pendingOutbox() }
        override fun outboxByState(state: String): List<OutboxRow> = withDb { it.outboxByState(state) }
        override fun allOutbox(): List<OutboxRow> = withDb { it.allOutbox() }
        override fun pendingOutboxCount(): Int = withDb { it.pendingOutboxCount() }
        override fun markOutboxAttempt(opIds: List<String>) = withDb { it.markOutboxAttempt(opIds) }
        override fun markOutboxAcked(opIds: List<String>, nowIso: String) = withDb { it.markOutboxAcked(opIds, nowIso) }
        override fun markOutboxFailure(opId: String, error: String, state: String) =
            withDb { it.markOutboxFailure(opId, error, state) }
        override fun deleteOutboxForTrack(trackId: String, pendingOnly: Boolean) =
            withDb { it.deleteOutboxForTrack(trackId, pendingOnly) }
        override fun replaceWanted(rows: List<WantedRow>) = withDb { it.replaceWanted(rows) }
        override fun loadWanted(): List<WantedRow> = withDb { it.loadWanted() }
        override fun insertTrash(row: TrashRow) = withDb { it.insertTrash(row) }
        override fun loadTrash(): List<TrashRow> = withDb { it.loadTrash() }
        override fun updateTrashState(relPath: String, state: String, restoredAt: String?) =
            withDb { it.updateTrashState(relPath, state, restoredAt) }
        override fun deleteTrash(relPath: String) = withDb { it.deleteTrash(relPath) }

        override fun recordListeningEvent(event: ListeningEvent) = withDb { it.recordListeningEvent(event) }
        override fun pendingListeningEvents(limit: Int): List<ListeningEvent> = withDb { it.pendingListeningEvents(limit) }
        override fun markListeningEventsSynced(eventIds: List<String>) = withDb { it.markListeningEventsSynced(eventIds) }
        override fun markListeningEventsRejected(eventIds: List<String>) = withDb { it.markListeningEventsRejected(eventIds) }
        override fun loadListeningEvents(sinceMs: Long?, untilMs: Long?): List<ListeningEvent> =
            withDb { it.loadListeningEvents(sinceMs, untilMs) }
        override fun clearListeningEvents() = withDb { it.clearListeningEvents() }
        override fun isStatsEnabled(): Boolean = withDb { it.isStatsEnabled() }
        override fun setStatsEnabled(enabled: Boolean) = withDb { it.setStatsEnabled(enabled) }

        override fun listPlaylists(includeDeleted: Boolean): List<PlaylistRow> = withDb { it.listPlaylists(includeDeleted) }
        override fun getPlaylist(playlistId: String): PlaylistRow? = withDb { it.getPlaylist(playlistId) }
        override fun upsertPlaylist(row: PlaylistRow) = withDb { it.upsertPlaylist(row) }
        override fun markPlaylistDeleted(playlistId: String, updatedAt: String) = withDb { it.markPlaylistDeleted(playlistId, updatedAt) }
        override fun replacePlaylistsFromServer(rows: List<PlaylistRow>) = withDb { it.replacePlaylistsFromServer(rows) }
        override fun listPendingPlaylists(): List<PlaylistRow> = withDb { it.listPendingPlaylists() }
        override fun markPlaylistSynced(playlistId: String, serverUpdatedAt: String?) =
            withDb { it.markPlaylistSynced(playlistId, serverUpdatedAt) }
    }

    private fun ponifyTrackToFullTrack(t: PonifyTrackInfo): FullTrack? {
        val uri = t.playbackUri?.takeIf { it.isNotBlank() }
            ?: t.localPath?.takeIf { it.isNotBlank() }?.let {
                if (it.startsWith("file://")) it else DesktopLocalFiles.uriOf(File(it))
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

    /** Updates the cached local library snapshot so Ponify Connect resolves tracks outside the active queue. */
    override fun updateLocalLibrary(tracks: List<FullTrack>) {
        lastLocalLibraryTracks = tracks
    }

    private fun maybeStartConnectSession() {
        val player = activePlayerController ?: return
        if (resolveServerUrl() != null && readTokenOrNull() != null) {
            startConnectSession(player)
        }
    }

    private fun allowInsecureFor(url: String): Boolean {
        val trimmed = url.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        if (!uri.scheme.equals("http", ignoreCase = true)) return false
        if (uri.userInfo != null) return false
        val host = uri.host?.lowercase()?.removeSurrounding("[", "]") ?: return false
        return host == "127.0.0.1" || host == "localhost" || host == "::1"
    }

    private fun readTokenOrNull(): String? = runCatching { TokenStore.readTokenFile(tokenPath) }.getOrNull()
        ?.takeIf { it.isNotBlank() }

    private fun resolveServerUrl(explicit: String? = null): String? {
        explicit?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        return loadedConfig()?.serverUrl?.trim()?.takeIf { it.isNotEmpty() }
            ?: runCatching { SpotikConfigLoader.readFile(configPath) }.getOrNull()
                ?.let { it.serverUrl ?: it.baseUrl }
                ?.trim()?.takeIf { it.isNotEmpty() }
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
        loadedConfig()?.deviceId?.trim()?.takeIf { it.isNotEmpty() }
            ?: runCatching { SpotikConfigLoader.readFile(configPath)?.deviceId?.trim() }.getOrNull()
                ?.takeIf { it.isNotEmpty() }
            ?: PonifyDeviceIdentity.defaultDeviceId(DesktopStores.named(AppPlatform.SETTINGS))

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

    private fun makeConnectController(): PonifyConnectController = PonifyConnectController(
        localDeviceName = { PonifyDeviceIdentity.defaultDeviceName() },
        localDeviceId = { currentLocalDeviceId() },
        manifestTracksProvider = { lastLoadedTracks },
        localTracksProvider = { resolveAllLocalTracks() },
        onReportTrackMissing = { trackId, title, skippedToTrackId ->
            val url = resolveServerUrl() ?: return@PonifyConnectController
            val token = readTokenOrNull() ?: return@PonifyConnectController
            val client = newSpotikHttpClient()
            try {
                PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                    .reportTrackMissing(url, token, trackId, title, skippedToTrackId)
            } catch (e: Exception) {
                log("connect reportTrackMissing failed: ${e.message}")
            } finally {
                runCatching { client.close() }
            }
        },
        onMissingPrompt = { prompt -> _missingTrackPrompt.value = prompt },
        onDownloadTrack = { trackId -> downloadScope.launch { downloadTrack(trackId) } },
        onStateMutated = { triggerPushStateNow() },
    )

    private companion object {
        const val UNKNOWN_ALBUM_KEY = "__unknown_album__"
        const val UNKNOWN_ARTIST_KEY = "__unknown_artist__"
        const val META_AUTH_USER_ID = "auth_user_id"
        const val META_AUTH_DISPLAY_NAME = "auth_display_name"
        const val META_AUTH_ROLE = "auth_role"
        const val IMPORT_OPS_BATCH_SIZE = 200
        const val EXTERNAL_IMPORT_OPS_BATCH_SIZE = 500
    }

    private suspend fun refreshAuthMe(
        explicitUrl: String? = null,
        explicitToken: String? = null,
        syncDeviceId: Boolean = false,
    ): Triple<String, String, String>? {
        val url = resolveServerUrl(explicitUrl) ?: return null
        val token = explicitToken?.trim()?.takeIf { it.isNotEmpty() } ?: readTokenOrNull() ?: return null
        SpotikLog.registerSecret(token)
        val client = newSpotikHttpClient()
        return try {
            val me = PonifyAuthApi(client, url, tokenProvider = { token }, allowInsecureHttp = allowInsecureFor(url))
                .me(token)
            val meta = LinkedHashMap<String, String>()
            if (me.userId.isNotBlank()) meta[META_AUTH_USER_ID] = me.userId
            if (me.displayName.isNotBlank()) meta[META_AUTH_DISPLAY_NAME] = me.displayName
            if (me.role.isNotBlank()) meta[META_AUTH_ROLE] = me.role
            if (meta.isNotEmpty()) {
                runCatching {
                    dbPath.parent?.let { Files.createDirectories(it) }
                    SqliteSpotikStore(dbPath).use { it.setMetaBatch(meta) }
                }
            }
            if (syncDeviceId && me.deviceId.isNotBlank() && me.deviceId.matches(Regex("^[A-Za-z0-9_.-]{1,64}$"))) {
                runCatching {
                    val prev = runCatching { SpotikConfigLoader.readFile(configPath) }.getOrNull() ?: SpotikConfigFile()
                    if (prev.deviceId != me.deviceId) {
                        writeConfig(prev.copy(deviceId = me.deviceId))
                    }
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
        val raw = runCatching { SpotikConfigLoader.readFile(configPath) }.getOrNull()
        val config = raw?.let { runCatching { SpotikConfigLoader.resolve(it, configPath) }.getOrNull() }
        val hasToken = Files.isRegularFile(tokenPath)
        val serverUrl = raw?.serverUrl ?: raw?.baseUrl ?: ""
        val deviceId = raw?.deviceId ?: ""
        val libraryRoot = config?.libraryRoot ?: defaultLibraryRoot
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
        if (Files.isRegularFile(dbPath)) {
            runCatching {
                SqliteSpotikStore(dbPath).use { store ->
                    cursor = store.cursorValue()
                    pending = store.pendingOutboxCount()
                    lastSync = store.getMeta("last_sync_at")
                    lastError = store.getMeta("last_error")
                    authUserId = store.getMeta(META_AUTH_USER_ID).orEmpty()
                    authDisplayName = store.getMeta(META_AUTH_DISPLAY_NAME).orEmpty()
                    authRole = store.getMeta(META_AUTH_ROLE).orEmpty()
                    _statsEnabled.value = store.isStatsEnabled()
                    _statsPendingCount.value = store.pendingListeningEvents(limit = 500).size
                    val localRows = store.loadLocalTracks()
                    val active = store.loadTracks().filter { !it.deleted }
                    active.forEach { t ->
                        val rel = t.path
                        val abs = rel?.takeIf { it.isNotBlank() }?.let { libraryRoot.resolve(it).normalize() }
                        val onDevice = (abs != null && Files.isRegularFile(abs)) || localRows.containsKey(rel)
                        val playbackUri = if (onDevice && abs != null) DesktopLocalFiles.uriOf(abs.toFile()) else null
                        val albumKey = t.album?.takeIf { it.isNotBlank() }?.let { album ->
                            (t.albumArtist?.takeIf { it.isNotBlank() } ?: t.artists.firstOrNull() ?: "") + "|" + album
                        }
                        val trackSources = buildList<PonifyTrackSource> {
                            fun addSource(obj: JsonObject?) {
                                val type = obj?.get("type")?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() } ?: return
                                val quality = runCatching { obj["quality"]?.jsonPrimitive?.content?.trim() }.getOrNull()
                                val item = PonifyTrackSource(type = type, quality = quality)
                                if (this.none { it.type.equals(item.type, ignoreCase = true) && it.quality == item.quality }) {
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
                            relPath = rel,
                            localPath = abs?.toString(),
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
                }
            }.onFailure { Log.w("PonifySync", "could not read SQLite ${dbPath}: ${it.message}") }
        }
        if (authUserId.isBlank() && serverUrl.isNotBlank() && hasToken) {
            refreshAuthMe(explicitUrl = serverUrl, syncDeviceId = false)?.let { (uid, name, role) ->
                authUserId = uid
                authDisplayName = name
                authRole = role
            }
        }
        val effectiveDeviceId = runCatching { SpotikConfigLoader.readFile(configPath)?.deviceId }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: deviceId
        val tracksById = tracks.associateBy { it.id }
        val playlists = playlistRows.map { it.toInfo(tracksById) }
        val playlistsDir = libraryRoot.resolve(".ponify/playlists")
        lastLoadedTracks = tracks
        val m3uFiles = runCatching {
            playlistsDir.toFile().listFiles { f -> f.isFile && f.extension == "m3u8" }?.map { it.name }?.sorted().orEmpty()
        }.getOrDefault(emptyList())
        PonifySyncStatus(
            configured = serverUrl.isNotBlank() && effectiveDeviceId.isNotBlank() && hasToken,
            serverUrl = serverUrl,
            deviceId = effectiveDeviceId,
            hasToken = hasToken,
            libraryRoot = libraryRoot.toString(),
            cursor = cursor,
            pendingOps = pending,
            lastSyncAt = lastSync,
            lastError = lastError,
            protocol = null,
            features = emptyList(),
            tracks = tracks,
            albums = albums.sortedBy { it.title.lowercase() },
            wanted = wanted,
            playlistsDir = playlistsDir.toString(),
            m3uFiles = m3uFiles,
            accountUserId = authUserId,
            accountDisplayName = authDisplayName,
            accountRole = authRole,
            playlists = playlists,
        )
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun writeConfig(file: SpotikConfigFile) {
        val json = kotlinx.serialization.json.Json {
            encodeDefaults = true
            explicitNulls = false
            prettyPrint = true
        }
        val text = json.encodeToString(SpotikConfigFile.serializer(), file) + "\n"
        val dir = configPath.parent
        Files.createDirectories(dir)
        val tmp = Files.createTempFile(dir, ".config-", ".tmp")
        Files.writeString(tmp, text)
        Files.move(tmp, configPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        runCatching { Files.setPosixFilePermissions(configPath, PosixFilePermissions.fromString("rw-r--r--")) }
    }

    private suspend fun saveConfigInternal(serverUrl: String, deviceId: String): PonifyMessage? = withContext(Dispatchers.IO) {
        val url = serverUrl.trim()
        val device = deviceId.trim()
        if (url.isEmpty()) return@withContext PonifyMessage(PonifyMessageCode.MISSING_SERVER)
        if (!device.matches(Regex("^[A-Za-z0-9_.-]{1,64}$"))) return@withContext PonifyMessage(PonifyMessageCode.INVALID_DEVICE_ID)
        val validUrl = runCatching { SpotikApi.validateBaseUrl(url, allowInsecureFor(url)) }.isSuccess
        if (!validUrl) return@withContext PonifyMessage(PonifyMessageCode.INVALID_SERVER_URL)
        val previous = runCatching { SpotikConfigLoader.readFile(configPath) }.getOrNull() ?: SpotikConfigFile()
        val updated = previous.copy(
            serverUrl = url,
            baseUrl = null,
            deviceId = device,
            libraryRoot = previous.libraryRoot ?: defaultLibraryRoot.toString(),
            tokenFile = previous.tokenFile ?: tokenPath.toString(),
            fetcherPath = previous.fetcherPath ?: "ponify-fetcher",
        )
        runCatching { writeConfig(updated) }.fold(
            onSuccess = {
                log("config saved device=$device server=${url.substringBefore('?')}")
                null
            },
            onFailure = { log("config save failed: ${it.javaClass.simpleName}"); PonifyMessage(PonifyMessageCode.SAVE_CONFIG_FAILED, it.message) },
        )
    }

    @OptIn(ExperimentalSerializationApi::class)
    override suspend fun saveConfig(serverUrl: String, deviceId: String): PonifyMessage? {
        val err = saveConfigInternal(serverUrl, deviceId)
        if (err == null) maybeStartConnectSession()
        return err
    }

    private suspend fun saveTokenInternal(token: String): PonifyMessage? = withContext(Dispatchers.IO) {
        val value = token.trim()
        if (value.isEmpty()) return@withContext PonifyMessage(PonifyMessageCode.EMPTY_TOKEN)
        runCatching {
            TokenStore.writeTokenFile(tokenPath, value)
            val perms = Files.getPosixFilePermissions(tokenPath)
            val expected = java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")
            if (perms != expected) {
                Files.deleteIfExists(tokenPath)
                error("unsafe token permissions $perms (expected rw-------)")
            }
            log("token saved to ${tokenPath.fileName} (0600 fallback file; keyring unavailable)")
        }.fold(
            onSuccess = { null },
            onFailure = { PonifyMessage(PonifyMessageCode.SAVE_TOKEN_FAILED, it.message) },
        )
    }

    override suspend fun saveToken(token: String): PonifyMessage? {
        val err = saveTokenInternal(token)
        if (err == null) {
            refreshAuthMe(explicitToken = token.trim(), syncDeviceId = true)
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
        maybeStartConnectSession()
        return null
    }

    override suspend fun clearToken() = withContext(Dispatchers.IO) {
        stopConnectSession()
        _connectDevices.value = emptyList()
        _activeConnectDeviceId.value = null
        _remotePlaybackState.value = null
        _remoteSession.value = null
        _connectAuthError.value = null
        runCatching { Files.deleteIfExists(tokenPath) }
        if (Files.isRegularFile(dbPath)) {
            runCatching {
                SqliteSpotikStore(dbPath).use { store ->
                    store.removeMeta(META_AUTH_USER_ID)
                    store.removeMeta(META_AUTH_DISPLAY_NAME)
                    store.removeMeta(META_AUTH_ROLE)
                }
            }
        }
        log("token cleared")
        Unit
    }

    override suspend fun lyricsForTrack(trackId: String?, localPath: String?): PonifyLyrics = withContext(Dispatchers.IO) {
        if (!Files.isRegularFile(dbPath)) return@withContext PonifyLyrics()
        var rel: String? = null
        if (!localPath.isNullOrBlank()) {
            val raw = runCatching { SpotikConfigLoader.readFile(configPath) }.getOrNull()
            val config = raw?.let { runCatching { SpotikConfigLoader.resolve(it, configPath) }.getOrNull() }
            val root = (config?.libraryRoot ?: defaultLibraryRoot).toAbsolutePath().normalize()
            val abs = runCatching { java.nio.file.Path.of(localPath).toAbsolutePath().normalize() }.getOrNull()
            if (abs != null && abs.startsWith(root)) {
                rel = root.relativize(abs).toString().replace('\\', '/')
            }
        }
        runCatching {
            SqliteSpotikStore(dbPath).use { store ->
                val tracks = store.loadTracks().filter { !it.deleted }
                val byId = if (!trackId.isNullOrBlank()) tracks.firstOrNull {
                    it.id == trackId || it.isrc?.equals(trackId, ignoreCase = true) == true ||
                        it.id.equals("trk_$trackId", ignoreCase = true)
                } else null
                val byPath = if (byId == null && rel != null) tracks.firstOrNull { it.path == rel } else null
                val track = byId ?: byPath
                PonifyLyrics(
                    plain = track?.lyrics?.takeIf { it.isNotBlank() },
                    synced = track?.syncedLyrics?.takeIf { it.isNotBlank() },
                )
            }
        }.getOrElse { PonifyLyrics() }
    }

    override suspend fun lyricsForPath(localPath: String?): PonifyLyrics = lyricsForTrack(null, localPath)

    private fun loadedConfig(): SpotikConfig? = runCatching {
        SpotikConfigLoader.resolve(SpotikConfigLoader.readFile(configPath), configPath)
    }.getOrNull()

    override suspend fun testConnection(): PonifyTestResult = withContext(Dispatchers.IO) {
        val config = loadedConfig() ?: return@withContext PonifyTestResult(false, PonifyMessage(PonifyMessageCode.CONNECTION_CONFIG_MISSING))
        val token = runCatching { TokenStore.readTokenFile(tokenPath) }.getOrNull()
            ?: return@withContext PonifyTestResult(false, PonifyMessage(PonifyMessageCode.CONNECTION_TOKEN_MISSING))
        val started = System.currentTimeMillis()
        val client = newSpotikHttpClient()
        try {
            runBlocking {
                val api = SpotikApi(client, config.serverUrl, { token }, maxAttempts = 2)
                val health = api.healthz()
                api.time()
                log("health ok protocol=${health.protocolVersion} ms=${System.currentTimeMillis() - started}")
                PonifyTestResult(
                    true,
                    PonifyMessage(
                        PonifyMessageCode.CONNECTED,
                        health.protocolVersion.toString(),
                        (System.currentTimeMillis() - started).toString(),
                        health.features.joinToString().ifBlank { "—" },
                    ),
                )
            }
        } catch (e: Exception) {
            PonifyTestResult(false, PonifyMessage(PonifyMessageCode.CONNECTION_ERROR, e.message ?: e.javaClass.simpleName))
        } finally {
            runCatching { client.close() }
        }
    }

    private fun runSync(runFetcher: Boolean, writeM3u: Boolean = true): PonifyMessage {
        val config = loadedConfig() ?: return PonifyMessage(PonifyMessageCode.SYNC_NOT_CONFIGURED)
        val token = runCatching { TokenStore.readTokenFile(tokenPath) }.getOrNull()
            ?: return PonifyMessage(PonifyMessageCode.TOKEN_NOT_SAVED, tokenPath.toString())
        val options = RuntimeOptions(runFetcher = runFetcher, writeM3u = writeM3u, fetcherPath = config.fetcherPath)
        val paths = defaultRuntimePaths(config, options)
        val lines = ArrayList<String>()
        val outcome = try {
            syncRunner(config, paths, token, options) { msg ->
                val safe = msg.replace(token, "<скрыто>")
                lines += safe
                log(safe)
            }
        } catch (e: Exception) {
            log("sync failed ${e.javaClass.simpleName}: ${e.message}")
            return PonifyMessage(PonifyMessageCode.SYNC_ERROR, e.message ?: e.javaClass.simpleName)
        }
        return when (outcome.exitCode) {
            0 -> PonifyMessage(PonifyMessageCode.SYNC_DONE, Instant.now().toString())
            3 -> PonifyMessage(PonifyMessageCode.SYNC_OFFLINE)
            else -> PonifyMessage(PonifyMessageCode.SYNC_FAILED_CODE, outcome.exitCode.toString())
        }
    }

    override suspend fun syncNow(runFetcher: Boolean, writeM3u: Boolean): PonifyMessage =
        withContext(Dispatchers.IO) {
            val result = runSync(runFetcher, writeM3u)
            if (result.code == PonifyMessageCode.SYNC_DONE) {
                val url = resolveServerUrl()
                val token = readTokenOrNull()
                if (url != null && token != null && Files.isRegularFile(dbPath)) {
                    val client = newSpotikHttpClient()
                    try {
                        SqliteSpotikStore(dbPath).use { store ->
                            PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                                .syncWithStore(store, token = token, log = log)
                        }
                    } finally {
                        runCatching { client.close() }
                    }
                }
            }
            result
        }

    private data class DownloadTarget(
        val only: String?,
        val total: Int,
        val tracks: List<PonifyTrackInfo>,
        val targetTracks: List<PonifyTrackInfo>,
        val first: PonifyTrackInfo?,
    )

    private data class QueuedDownload(
        val only: String?,
        val total: Int,
        val tracks: List<PonifyTrackInfo>,
        val targetTracks: List<PonifyTrackInfo>,
        val first: PonifyTrackInfo?,
        val writeM3u: Boolean,
        val quality: PonifyDownloadQuality,
    )

    private fun buildQueuedItems(tracks: List<PonifyTrackInfo>, limit: Int = 150): List<PonifyDownloadItem> =
        tracks.take(limit.coerceAtLeast(0)).map { t ->
            PonifyDownloadItem(
                trackId = t.id,
                title = t.title.ifBlank { t.id },
                artist = t.artists.filter { it.isNotBlank() }.joinToString(", "),
                source = t.sources.firstOrNull()?.displayLabel(),
                phase = PonifyDownloadItemPhase.QUEUED,
            )
        }

    /** Resolve `~/` path or look up a bare program name in PATH (new-profile default "ponify-fetcher"). */
    private fun resolveFetcher(config: SpotikConfig): File? =
        resolveFetcherExecutable(config.fetcherPath)

    private suspend fun startDownload(
        writeM3u: Boolean,
        quality: PonifyDownloadQuality,
        prepare: suspend (PonifySyncStatus) -> DownloadTarget?,
    ): PonifyMessage {
        val config = loadedConfig() ?: return PonifyMessage(PonifyMessageCode.SYNC_NOT_CONFIGURED)
        val token = runCatching { TokenStore.readTokenFile(tokenPath) }.getOrNull()
            ?: return PonifyMessage(PonifyMessageCode.TOKEN_NOT_SAVED, tokenPath.toString())
        val fetcher = resolveFetcher(config)
        if (fetcher == null) {
            log("fetcher_missing path=${config.fetcherPath ?: "-"}")
            return PonifyMessage(PonifyMessageCode.FETCHER_MISSING)
        }
        val status = load()
        val target = prepare(status) ?: return PonifyMessage(PonifyMessageCode.WANTED_NOT_FOUND)
        val item = QueuedDownload(
            only = target.only,
            total = target.total.coerceAtLeast(0),
            tracks = target.tracks,
            targetTracks = target.targetTracks,
            first = target.first,
            writeM3u = writeM3u,
            quality = quality,
        )
        synchronized(downloadLock) {
            if (_downloadProgress.value.running) {
                val duplicateActive = activeOnly == item.only && activeQuality == item.quality && downloadJob?.isActive == true
                val duplicateQueued = pendingQueue.any { it.only == item.only && it.quality == item.quality }
                if (!duplicateActive && !duplicateQueued) {
                    pendingQueue.addLast(item)
                    _downloadProgress.update { cur ->
                        val existingIds = cur.items.mapTo(HashSet()) { it.trackId }
                        val room = (150 - cur.items.size).coerceAtLeast(0)
                        val added = buildQueuedItems(item.targetTracks.filter { it.id !in existingIds }, limit = room)
                        cur.copy(
                            total = cur.total + item.total,
                            items = if (added.isEmpty()) cur.items else cur.items + added,
                        )
                    }
                    log("download_queued only=${item.only ?: "-"} total=${item.total} queue_size=${pendingQueue.size}")
                }
                return PonifyMessage(PonifyMessageCode.DOWNLOAD_QUEUED, item.total.coerceAtLeast(1).toString())
            }
            val now = System.currentTimeMillis()
            downloadCancelRequested.set(false)
            activeOnly = item.only
            activeQuality = item.quality
            _downloadProgress.value = PonifyDownloadProgress(
                running = true,
                total = item.total,
                startedAt = now,
                currentTrackId = item.first?.id,
                currentTitle = item.first?.title,
                currentArtist = item.first?.artists?.joinToString(", "),
                cancelled = false,
                items = buildQueuedItems(item.targetTracks),
            )
            downloadJob = downloadScope.launch {
                val thisJob = coroutineContext[Job]
                var failure: Throwable? = null
                var lastOutcome: RunOutcome? = null
                try {
                    var current: QueuedDownload? = item
                    while (current != null && !downloadCancelRequested.get()) {
                        val curItem = current
                        synchronized(downloadLock) {
                            activeOnly = curItem.only
                            activeQuality = curItem.quality
                        }
                        _downloadProgress.update { cur ->
                            cur.copy(
                                currentTrackId = curItem.first?.id ?: cur.currentTrackId,
                                currentTitle = curItem.first?.title ?: cur.currentTitle,
                                currentArtist = curItem.first?.artists?.joinToString(", ") ?: cur.currentArtist,
                            )
                        }
                        val lookup = ponifyTrackLookup(curItem.tracks)
                        val options = RuntimeOptions(
                            runFetcher = true,
                            writeM3u = curItem.writeM3u,
                            only = curItem.only,
                            quality = curItem.quality.cliValue,
                            force = true,
                            waitForLockMs = 30_000L,
                            fetcherPath = fetcher.absolutePath,
                            onFetcherLine = { line ->
                                parsePonifyFetcherLine(line)?.let { event ->
                                    _downloadProgress.update { cur ->
                                        // Late lines from the reader thread must not flip a finished job
                                        // back to running after finalization.
                                        if (!cur.running) cur
                                        else reducePonifyDownloadProgress(cur, event, lookup, System.currentTimeMillis())
                                    }
                                }
                            },
                            onFetcherProcess = { proc -> fetcherProcess.set(proc) },
                            cancelRequested = { downloadCancelRequested.get() },
                        )
                        val paths = defaultRuntimePaths(config, options)
                        val lines = ArrayList<String>()
                        val outcome = syncRunner(config, paths, token, options) { msg ->
                            val safe = msg.replace(token, "<скрыто>")
                            lines += safe
                            log(safe)
                        }
                        lastOutcome = outcome
                        if (outcome.exitCode != 0 && !downloadCancelRequested.get() && _downloadProgress.value.lastError == null) {
                            val raw = lines.lastOrNull { it.contains("failed", ignoreCase = true) || it.contains("error", ignoreCase = true) }
                                ?: "fetcher/sync exit code ${outcome.exitCode}"
                            val detail = sanitizePonifyDownloadError(raw)
                            val kind = classifyPonifyDownloadError(raw)
                            _downloadProgress.update { cur ->
                                cur.copy(
                                    lastError = cur.lastError ?: detail,
                                    lastErrorCode = cur.lastErrorCode ?: kind.name,
                                    lastErrorHint = cur.lastErrorHint ?: detail,
                                )
                            }
                        }
                        current = synchronized(downloadLock) {
                            if (downloadCancelRequested.get()) {
                                pendingQueue.clear()
                                activeOnly = null
                                activeQuality = null
                                downloadJob = null
                                _downloadProgress.update { cur ->
                                    cur.copy(
                                        running = false,
                                        cancelled = true,
                                        finishedAt = cur.finishedAt ?: System.currentTimeMillis(),
                                        lastError = cur.lastError ?: "cancelled",
                                        lastErrorCode = PonifyDownloadErrorKind.CANCELLED.name,
                                        lastErrorHint = cur.lastErrorHint ?: "cancelled",
                                    )
                                }
                                null
                            } else {
                                val next = pendingQueue.removeFirstOrNull()
                                if (next == null) {
                                    activeOnly = null
                                    activeQuality = null
                                    downloadJob = null
                                    _downloadProgress.update { cur ->
                                        cur.copy(running = false, finishedAt = cur.finishedAt ?: System.currentTimeMillis())
                                    }
                                }
                                next
                            }
                        }
                    }
                } catch (e: Throwable) {
                    failure = e
                    log("download failed ${e.javaClass.simpleName}: ${e.message}")
                    val raw = e.message ?: e.javaClass.simpleName
                    val detail = sanitizePonifyDownloadError(raw)
                    val kind = classifyPonifyDownloadError(raw)
                    _downloadProgress.update { cur ->
                        cur.copy(
                            lastError = cur.lastError ?: detail,
                            lastErrorCode = cur.lastErrorCode ?: kind.name,
                            lastErrorHint = cur.lastErrorHint ?: detail,
                        )
                    }
                } finally {
                    val code = lastOutcome?.exitCode
                    val cancelled = downloadCancelRequested.get()
                    if (cancelled) {
                        log("download_cancelled total=${_downloadProgress.value.total} done=${_downloadProgress.value.done} " +
                            "failed=${_downloadProgress.value.failed} needs_manual=${_downloadProgress.value.needsManual}")
                    } else if (failure == null && code == 0) {
                        log("download_done total=${_downloadProgress.value.total} done=${_downloadProgress.value.done} " +
                            "failed=${_downloadProgress.value.failed} needs_manual=${_downloadProgress.value.needsManual}")
                    }
                    synchronized(downloadLock) {
                        if (downloadJob === thisJob) {
                            fetcherProcess.set(null)
                            pendingQueue.clear()
                            activeOnly = null
                            activeQuality = null
                            downloadJob = null
                            _downloadProgress.update { cur ->
                                if (cancelled) {
                                    cur.copy(
                                        running = false,
                                        cancelled = true,
                                        finishedAt = cur.finishedAt ?: System.currentTimeMillis(),
                                        lastError = cur.lastError ?: "cancelled",
                                        lastErrorCode = PonifyDownloadErrorKind.CANCELLED.name,
                                        lastErrorHint = cur.lastErrorHint ?: "cancelled",
                                    )
                                } else if (cur.running) {
                                    cur.copy(running = false, finishedAt = cur.finishedAt ?: System.currentTimeMillis())
                                } else {
                                    cur
                                }
                            }
                        }
                    }
                }
            }
        }
        return PonifyMessage(PonifyMessageCode.DOWNLOAD_STARTED)
    }

    override suspend fun downloadMissing(writeM3u: Boolean, quality: PonifyDownloadQuality): PonifyMessage =
        startDownload(writeM3u, quality) { status ->
            val wantedIds = status.wanted.map { it.trackId }.toSet()
            val missing = status.tracks.filter { !it.onDevice }
            val selected = if (wantedIds.isNotEmpty()) status.tracks.filter { it.id in wantedIds } else missing
            DownloadTarget(
                only = null,
                total = if (wantedIds.isNotEmpty()) wantedIds.size else missing.size,
                tracks = status.tracks,
                targetTracks = selected,
                first = selected.firstOrNull() ?: missing.firstOrNull(),
            )
        }

    override suspend fun downloadAlbum(albumKey: String, writeM3u: Boolean, quality: PonifyDownloadQuality): PonifyMessage =
        startDownload(writeM3u, quality) { status ->
            val albumTracks = status.tracks.filter { it.albumKey == albumKey }
            val selected = albumTracks.filter { !it.onDevice }.ifEmpty { albumTracks }
            if (selected.isEmpty()) null
            else DownloadTarget(
                only = selected.joinToString(",") { it.id },
                total = selected.size,
                tracks = status.tracks,
                targetTracks = selected,
                first = selected.firstOrNull(),
            )
        }

    override suspend fun downloadTrack(trackId: String, writeM3u: Boolean, quality: PonifyDownloadQuality): PonifyMessage =
        startDownload(writeM3u, quality) { status ->
            val t = status.tracks.firstOrNull {
                it.id == trackId || it.isrc?.equals(trackId, ignoreCase = true) == true ||
                    it.id.equals("trk_$trackId", ignoreCase = true)
            }
            DownloadTarget(
                only = t?.id ?: trackId,
                total = 1,
                tracks = status.tracks,
                targetTracks = listOfNotNull(t),
                first = t,
            )
        }

    override fun cancelDownload(): Boolean {
        if (!_downloadProgress.value.running) return false
        downloadCancelRequested.set(true)
        val jobToCancel = synchronized(downloadLock) {
            pendingQueue.clear()
            downloadJob
        }
        jobToCancel?.cancel()
        _downloadProgress.update { it.copy(cancelled = true) }
        val proc = fetcherProcess.get()
        if (proc != null) {
            // Never block the UI coroutine: graceful signal first, bounded wait, then force-kill
            // the process and all spawned children (yt-dlp/ffmpeg/etc.) on a daemon thread.
            Thread {
                val handle = runCatching { proc.toHandle() }.getOrNull()
                val descendants = runCatching { handle?.descendants()?.toList() }.getOrNull().orEmpty()
                runCatching { proc.destroy() }
                runCatching { descendants.forEach { it.destroy() } }
                val deadline = System.currentTimeMillis() + 2500L
                while (proc.isAlive && System.currentTimeMillis() < deadline) {
                    runCatching { Thread.sleep(100) }
                }
                if (proc.isAlive) {
                    runCatching { descendants.forEach { if (it.isAlive) it.destroyForcibly() } }
                    runCatching { proc.destroyForcibly() }
                    runCatching { proc.waitFor(1, java.util.concurrent.TimeUnit.SECONDS) }
                } else {
                    runCatching { descendants.forEach { if (it.isAlive) it.destroyForcibly() } }
                }
            }.apply { isDaemon = true; name = "ponify-fetcher-cancel"; start() }
        }
        return true
    }

    override suspend fun updateWanted(trackId: String, action: String): PonifyMessage = withContext(Dispatchers.IO) {
        if (!Files.isRegularFile(dbPath)) return@withContext PonifyMessage(PonifyMessageCode.DB_NOT_CREATED)
        runCatching {
            SqliteSpotikStore(dbPath).use { store ->
                val row = store.loadWanted().firstOrNull { it.trackId == trackId }
                    ?: return@use PonifyMessage(PonifyMessageCode.WANTED_NOT_FOUND)
                val rows = when (action) {
                    "retry" -> store.loadWanted().map { if (it.trackId == trackId) it.copy(state = "pending", attempts = 0, lastError = null) else it }
                    "manual" -> store.loadWanted().map { if (it.trackId == trackId) it.copy(state = "needs_manual") else it }
                    "cancel" -> store.loadWanted().filterNot { it.trackId == trackId }
                    else -> return@use PonifyMessage(PonifyMessageCode.WANTED_UNKNOWN_ACTION)
                }
                store.replaceWanted(rows)
                when (action) {
                    "retry" -> PonifyMessage(PonifyMessageCode.WANTED_RETRY)
                    "manual" -> PonifyMessage(PonifyMessageCode.WANTED_MANUAL)
                    else -> PonifyMessage(PonifyMessageCode.WANTED_CANCEL)
                }
            }
        }.getOrElse { PonifyMessage(PonifyMessageCode.WANTED_UPDATE_FAILED, it.message) }
    }

    // --- Auth (Telegram + QR pairing + Linked devices) ---

    override suspend fun startTelegramAuth(
        serverUrl: String,
        deviceId: String,
        deviceName: String,
        platform: String,
    ): Result<PonifyAuthTelegramStart> = withContext(Dispatchers.IO) {
        val url = serverUrl.trim()
        runCatching {
            val client = newSpotikHttpClient()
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
            val client = newSpotikHttpClient()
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
        val url = resolveServerUrl(serverUrl) ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull() ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        runCatching {
            val client = newSpotikHttpClient()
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
            val client = newSpotikHttpClient()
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
        val url = resolveServerUrl() ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull() ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        runCatching {
            val client = newSpotikHttpClient()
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
        val url = resolveServerUrl() ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull() ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        runCatching {
            val client = newSpotikHttpClient()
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
            _connectAuthError.value = null
            activeSessionKey = newKey
            val controller = makeConnectController()
            connectStreamJob = downloadScope.launch {
                val client = newSpotikHttpClient()
                val connectClient = PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                try {
                    runCatching {
                        val initial = connectClient.fetchDevices(url, token).map { it.toUi(localDeviceId) }
                        if (synchronized(connectLock) { activeSessionKey != newKey }) return@runCatching
                        val activeId = initial.firstOrNull { it.isActive }?.deviceId
                        _connectDevices.value = initial
                        _activeConnectDeviceId.value = activeId
                        _remoteSession.value = reduceRemoteSessionFromDevices(
                            current = _remoteSession.value,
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
                                _connectDevices.value = uiList
                                _activeConnectDeviceId.value = activeId
                                _remoteSession.value = reduceRemoteSessionFromDevices(
                                    current = _remoteSession.value,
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
                                    _activeConnectDeviceId.value = event.deviceId
                                } else if (!event.activeDeviceId.isNullOrBlank()) {
                                    _activeConnectDeviceId.value = event.activeDeviceId
                                }
                                _remotePlaybackState.value = uiState
                                _remoteSession.value = reduceRemoteSessionFromState(
                                    current = _remoteSession.value,
                                    devices = _connectDevices.value,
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
                                _remoteSession.value = null
                                controller.handleTransfer(
                                    PonifyConnectTransferPayload(
                                        trackId = t.trackId,
                                        positionMs = t.positionMs,
                                        isPlaying = t.isPlaying,
                                        queueTrackIds = t.queueTrackIds.orEmpty(),
                                        queueIndex = t.queueIndex,
                                        shuffle = t.shuffle,
                                        repeatMode = t.repeatMode,
                                    ),
                                    playerController,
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
                                controller.handleCommand(cmdPayload, playerController)
                            }
                            is ConnectEvent.TrackMissing -> {
                                val devName = _connectDevices.value.firstOrNull { it.deviceId == event.fromDeviceId }?.deviceName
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
                                        _connectAuthError.value = event.reason ?: "unauthorized"
                                        _connectDevices.value = emptyList()
                                        _activeConnectDeviceId.value = null
                                        _remotePlaybackState.value = null
                                        _remoteSession.value = null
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
            val pushClient = newSpotikHttpClient()
            val pushConnectClient = PonifyConnectClient(pushClient, allowInsecureHttp = allowInsecureFor(url))
            connectStatePushJob = downloadScope.launch {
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
                                if (_remoteSession.value != null && !st.isPlaying) return@collect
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
            connectHeartbeatJob = downloadScope.launch {
                val hbClient = newSpotikHttpClient()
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
        _remoteSession.value = null
        oldPushJob?.cancel()
        oldHbJob?.cancel()
        synchronized(volumeThrottleLock) {
            volumeThrottleJob?.cancel()
            volumeThrottleJob = null
        }
        if (oldStreamJob != null && url != null && token != null) {
            downloadScope.launch {
                val client = newSpotikHttpClient()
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
        val url = resolveServerUrl() ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull() ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        val localDeviceId = currentLocalDeviceId()
        runCatching {
            val client = newSpotikHttpClient()
            try {
                val list = PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                    .fetchDevices(url, token)
                    .map { it.toUi(localDeviceId) }
                val activeId = list.firstOrNull { it.isActive }?.deviceId
                _connectDevices.value = list
                _activeConnectDeviceId.value = activeId
                _remoteSession.value = reduceRemoteSessionFromDevices(
                    current = _remoteSession.value,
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
        val remote = _remoteSession.value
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
            val client = newSpotikHttpClient()
            try {
                PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                    .transferPlayback(url, token, req)
                _remoteSession.value = null
                Unit
            } finally {
                runCatching { client.close() }
            }
        }
    }

    override suspend fun transferPlaybackTo(targetDeviceId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val url = resolveServerUrl() ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull() ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        val localId = currentLocalDeviceId()
        val player = activePlayerController
        val st = player?.state?.value
        if (targetDeviceId != localId && player != null && st?.isPlaying == true) {
            suppressPushUntilElapsedMs = ponifyMonotonicNowMs() + 2_000L
            player.pause(immediate = true)
        }
        val track = st?.currentTrack
        val manifestSnapshot = lastLoadedTracks
        val queueIds = st?.queue?.mapNotNull { PonifyConnectController.resolveManifestTrackId(it, manifestSnapshot) }.orEmpty()
        val trackId = track?.let { PonifyConnectController.resolveManifestTrackId(it, manifestSnapshot) }
            ?: queueIds.firstOrNull() ?: ""
        val queueIdx = queueIds.indexOfFirst { it == trackId }.coerceAtLeast(0)
        runCatching {
            val client = newSpotikHttpClient()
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
                            sourceDeviceId = if (targetDeviceId == localId) _remoteSession.value?.targetDeviceId else localId,
                        ),
                    )
                if (targetDeviceId == localId) {
                    _remoteSession.value = null
                }
                Unit
            } finally {
                runCatching { client.close() }
            }
        }
    }

    override suspend fun sendRemoteSeek(positionMs: Long): Result<Unit> {
        val current = _remoteSession.value
            ?: return Result.failure(IllegalStateException("no active remote session"))
        val safePos = positionMs.coerceAtLeast(0L)
        _remoteSession.value = current.withOptimisticSeek(safePos, ponifyMonotonicNowMs())
        val payload = buildJsonObject { put("position_ms", safePos) }.toString()
        return sendRemoteCommand(current.targetDeviceId, "seek", payload)
    }

    override suspend fun sendRemoteVolume(volume: Float): Result<Unit> {
        val current = _remoteSession.value
            ?: return Result.failure(IllegalStateException("no active remote session"))
        val clamped = volume.coerceIn(0f, 1f)
        _remoteSession.value = current.withOptimisticVolume(clamped)
        synchronized(volumeThrottleLock) {
            pendingVolumeTarget = current.targetDeviceId
            pendingVolumeLevel = clamped
            if (volumeThrottleJob?.isActive == true) {
                return Result.success(Unit)
            }
            volumeThrottleJob = downloadScope.launch {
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
        val remote = _remoteSession.value
        if (remote != null) {
            val target = tracks[idx]
            val payload = buildPlayTrackCommandPayload(
                trackId = target.id,
                queueTrackIds = tracks.map { it.id },
                queueIndex = idx,
            )
            downloadScope.launch {
                sendRemoteCommand(remote.targetDeviceId, "play_track", payload)
            }
            return
        }
        val locals = resolveAllLocalTracks()
        val mapped = tracks.withIndex().mapNotNull { (origIndex, mt) ->
            val ft = ponifyPlayableTrack(mt, locals) ?: ponifyTrackToFullTrack(mt)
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
        val url = resolveServerUrl() ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull() ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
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
        _missingTrackPrompt.value = null
    }

    // --- Listening Stats ---

    override suspend fun setStatsEnabled(enabled: Boolean) = withContext(Dispatchers.IO) {
        _statsEnabled.value = enabled
        runCatching {
            statsStore.setStatsEnabled(enabled)
            _statsPendingCount.value = statsStore.pendingListeningEvents(limit = 500).size
        }
        Unit
    }

    override suspend fun recordListeningSegment(segment: PonifyListeningSegment): Boolean = withContext(Dispatchers.IO) {
        if (!_statsEnabled.value) return@withContext false
        val url = resolveServerUrl()
        val allowInsecure = url?.let(::allowInsecureFor) ?: false
        try {
            val tracker = getOrCreateStatsTracker(allowInsecure)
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
            _statsPendingCount.value = statsStore.pendingListeningEvents(limit = 500).size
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
        val hasDb = Files.isRegularFile(dbPath)
        if (!hasDb && !hasServer) return@withContext PonifyStatsSummary(period = period.key)
        runCatching {
            val tracker = if (hasDb) getOrCreateStatsTracker(allowInsecure) else null
            if (hasServer) {
                if (tracker != null) {
                    runCatching {
                        withTimeoutOrNull(4_000L) { tracker.flushPending(url, token) }
                    }
                    _statsPendingCount.value = runCatching { statsStore.pendingListeningEvents(limit = 500).size }.getOrDefault(0)
                }
                val serverSummary = runCatching {
                    val api = getOrCreateStatsApi(allowInsecure)
                    api.fetchServerSummary(url!!, token!!, corePeriod)
                }.getOrNull()
                if (serverSummary != null) {
                    return@runCatching serverSummary.toPonifySummary(fromServer = true)
                }
            }
            tracker?.localSummary(corePeriod)?.toPonifySummary(fromServer = false)
                ?: PonifyStatsSummary(period = period.key, fromServer = false)
        }.onFailure {
            log("stats summary failed: ${it.message}")
        }.getOrElse { PonifyStatsSummary(period = period.key, fromServer = false) }
    }

    override suspend fun flushStatsNow(): Int = withContext(Dispatchers.IO) {
        if (!Files.isRegularFile(dbPath)) return@withContext 0
        val url = resolveServerUrl() ?: return@withContext 0
        val token = readTokenOrNull() ?: return@withContext 0
        try {
            val tracker = getOrCreateStatsTracker(allowInsecureFor(url))
            val flushed = tracker.flushPending(url, token)
            _statsPendingCount.value = statsStore.pendingListeningEvents(limit = 500).size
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
            if (Files.isRegularFile(dbPath)) {
                val tracker = getOrCreateStatsTracker(allowInsecure)
                tracker.clearStats(serverUrl = url, token = token, includeServer = includeServer)
                _statsPendingCount.value = 0
            } else if (includeServer && !url.isNullOrBlank() && !token.isNullOrBlank()) {
                getOrCreateStatsApi(allowInsecure).clearServerStats(url, token)
            }
            Unit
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
            val client = newSpotikHttpClient()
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

            val existingTracks = if (Files.isRegularFile(dbPath)) {
                runCatching { SqliteSpotikStore(dbPath).use { it.loadTracks().filter { t -> !t.deleted } } }
                    .getOrDefault(emptyList())
            } else emptyList()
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
            dbPath.parent?.let { Files.createDirectories(it) }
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
            val plan = SqliteSpotikStore(dbPath).use { store ->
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
                val client = newSpotikHttpClient()
                try {
                    val api = SpotikApi(client, url, { token }, maxAttempts = 2, allowInsecureHttp = allowInsecureFor(url))
                    for (batch in plan.newTrackOps.chunked(IMPORT_OPS_BATCH_SIZE)) {
                        runCatching {
                            val resp = api.postOps(batch)
                            val acked = (resp.accepted + resp.duplicates).distinct()
                            if (acked.isNotEmpty()) {
                                SqliteSpotikStore(dbPath).use { it.markOutboxAcked(acked, nowIso) }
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
            SqliteSpotikStore(dbPath).use { it.upsertPlaylist(row) }

            if (url != null && token != null) {
                val client = newSpotikHttpClient()
                try {
                    val api = PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                    runCatching {
                        val saved = api.createPlaylist(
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
                        SqliteSpotikStore(dbPath).use { it.markPlaylistSynced(row.playlistId, saved.updatedAt.ifBlank { nowIso }) }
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

            val tracksById = lastLoadedTracks.associateBy { it.id }
            row.toInfo(tracksById)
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
            dbPath.parent?.let { Files.createDirectories(it) }
            var row = PlaylistRow(
                playlistId = playlistId,
                name = cleanName,
                trackIds = trackIds.distinct(),
                updatedAt = nowIso,
                updatedBy = deviceId,
                deleted = false,
                syncState = PlaylistRow.SYNC_STATE_PENDING_UPSERT,
            )
            SqliteSpotikStore(dbPath).use { it.upsertPlaylist(row) }
            val url = resolveServerUrl()
            val token = readTokenOrNull()
            if (url != null && token != null) {
                val client = newSpotikHttpClient()
                try {
                    runCatching {
                        val saved = PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                            .createPlaylist(
                                CreatePlaylistRequest(playlistId = playlistId, name = cleanName, trackIds = row.trackIds),
                                token = token,
                            )
                        SqliteSpotikStore(dbPath).use { it.markPlaylistSynced(playlistId, saved.updatedAt.ifBlank { nowIso }) }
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
        if (!Files.isRegularFile(dbPath)) return@withContext Result.failure(IllegalStateException("database not initialized"))
        val nowIso = Hlc.format(System.currentTimeMillis())
        runCatching {
            val existing = SqliteSpotikStore(dbPath).use { store ->
                val cur = store.getPlaylist(playlistId) ?: throw NoSuchElementException("playlist not found")
                val updated = cur.copy(name = cleanName, updatedAt = nowIso, syncState = PlaylistRow.SYNC_STATE_PENDING_UPSERT)
                store.upsertPlaylist(updated)
                updated
            }
            val url = resolveServerUrl()
            val token = readTokenOrNull()
            if (url != null && token != null) {
                val client = newSpotikHttpClient()
                try {
                    runCatching {
                        val saved = PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                            .updatePlaylist(playlistId, UpdatePlaylistRequest(name = existing.name), token = token)
                        SqliteSpotikStore(dbPath).use { it.markPlaylistSynced(playlistId, saved.updatedAt.ifBlank { nowIso }) }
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
        if (!Files.isRegularFile(dbPath)) return@withContext Result.failure(IllegalStateException("database not initialized"))
        val nowIso = Hlc.format(System.currentTimeMillis())
        runCatching {
            SqliteSpotikStore(dbPath).use { it.markPlaylistDeleted(playlistId, nowIso) }
            val url = resolveServerUrl()
            val token = readTokenOrNull()
            if (url != null && token != null) {
                val client = newSpotikHttpClient()
                try {
                    runCatching {
                        PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                            .deletePlaylist(playlistId, token = token)
                        SqliteSpotikStore(dbPath).use { it.markPlaylistSynced(playlistId, nowIso) }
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
        if (!Files.isRegularFile(dbPath)) return@withContext Result.failure(IllegalStateException("database not initialized"))
        val nowIso = Hlc.format(System.currentTimeMillis())
        runCatching {
            val updated = SqliteSpotikStore(dbPath).use { store ->
                val cur = store.getPlaylist(playlistId) ?: throw NoSuchElementException("playlist not found")
                val ids = if (trackId in cur.trackIds) cur.trackIds else cur.trackIds + trackId
                val next = cur.copy(trackIds = ids, updatedAt = nowIso, syncState = PlaylistRow.SYNC_STATE_PENDING_UPSERT)
                store.upsertPlaylist(next)
                next
            }
            val url = resolveServerUrl()
            val token = readTokenOrNull()
            if (url != null && token != null) {
                val client = newSpotikHttpClient()
                try {
                    runCatching {
                        val saved = PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                            .patchPlaylistTracks(playlistId, addTrackIds = listOf(trackId), token = token)
                        SqliteSpotikStore(dbPath).use { it.markPlaylistSynced(playlistId, saved.updatedAt.ifBlank { nowIso }) }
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
        if (!Files.isRegularFile(dbPath)) return@withContext Result.failure(IllegalStateException("database not initialized"))
        val nowIso = Hlc.format(System.currentTimeMillis())
        runCatching {
            val updated = SqliteSpotikStore(dbPath).use { store ->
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
                val client = newSpotikHttpClient()
                try {
                    runCatching {
                        val saved = PonifyPlaylistApi(client, url, { token }, allowInsecureFor(url))
                            .patchPlaylistTracks(playlistId, removeTrackIds = listOf(trackId), token = token)
                        SqliteSpotikStore(dbPath).use { it.markPlaylistSynced(playlistId, saved.updatedAt.ifBlank { nowIso }) }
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
    ): PonifyMessage = startDownload(writeM3u, quality) { status ->
        val pl = status.playlists.firstOrNull { it.id == playlistId } ?: return@startDownload null
        val idSet = pl.trackIds.toSet()
        val plTracks = status.tracks.filter { it.id in idSet }
        val selected = plTracks.filter { !it.onDevice }.ifEmpty { plTracks }
        if (selected.isEmpty()) null
        else DownloadTarget(
            only = selected.joinToString(",") { it.id },
            total = selected.size,
            tracks = status.tracks,
            targetTracks = selected,
            first = selected.firstOrNull(),
        )
    }

    override fun openExternalUrl(url: String): Boolean {
        val trimmed = url.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https" && scheme != "tg") return false
        val desktopOk = runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(uri)
                true
            } else false
        }.getOrDefault(false)
        if (desktopOk) return true
        return runCatching {
            ProcessBuilder("xdg-open", trimmed).start()
            true
        }.getOrDefault(false)
    }

    override suspend fun fetchExternalPlaylists(
        auth: PonifyExternalAuthResult,
    ): Result<Pair<PonifyExternalAccount, List<PonifyExternalPlaylistItem>>> = withContext(Dispatchers.IO) {
        val credential = auth.toCoreCredential()
        registerExternalCredentialSecrets(credential)
        val serviceClient = newExternalServiceClient(credential.service)
        try {
            val client = newSpotikHttpClient()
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
            dbPath.parent?.let { Files.createDirectories(it) }
            val fetched = ArrayList<ExternalPlaylistTracks>(playlists.size)
            val failures = ArrayList<Pair<String, String>>()
            val extHttpClient = newSpotikHttpClient()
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

            val plan = SqliteSpotikStore(dbPath).use { store ->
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
                val client = newSpotikHttpClient()
                try {
                    val api = SpotikApi(client, url, { token }, maxAttempts = 2, allowInsecureHttp = allowInsecureFor(url))
                    for (batch in plan.ops.chunked(EXTERNAL_IMPORT_OPS_BATCH_SIZE)) {
                        runCatching {
                            val resp = api.postOps(batch)
                            val acked = (resp.accepted + resp.duplicates).distinct()
                            if (acked.isNotEmpty()) {
                                SqliteSpotikStore(dbPath).use { it.markOutboxAcked(acked, nowIso) }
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
            val createdInfos = ArrayList<PonifyPlaylistInfo>(plan.playlistItems.size)
            val tracksById = lastLoadedTracks.associateBy { it.id }
            val remoteClient = if (url != null && token != null) newSpotikHttpClient() else null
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
                    SqliteSpotikStore(dbPath).use { it.upsertPlaylist(row) }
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
                            SqliteSpotikStore(dbPath).use { it.markPlaylistSynced(row.playlistId, updatedAt) }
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
                val allIds = createdRows.flatMapTo(LinkedHashSet()) { it.trackIds }
                runCatching {
                    startDownload(writeM3u = true, quality = PonifyDownloadQuality.BEST_AVAILABLE) { status ->
                        val plTracks = status.tracks.filter { it.id in allIds }
                        val selected = plTracks.filter { !it.onDevice }
                        if (selected.isEmpty()) null
                        else DownloadTarget(
                            only = selected.joinToString(",") { it.id },
                            total = selected.size,
                            tracks = status.tracks,
                            targetTracks = selected,
                            first = selected.firstOrNull(),
                        )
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
        dbPath.parent?.let { Files.createDirectories(it) }
        val deviceId = currentLocalDeviceId()
        val nowMs = System.currentTimeMillis()
        val nowIso = Hlc.format(nowMs)
        val resultIds = ArrayList<String>(tracks.size)
        val wantedToAdd = ArrayList<WantedRow>()
        var addedAnyOp = false

        SqliteSpotikStore(dbPath).use { store ->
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
                            state = "pending",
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
                activePool += Track(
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
                resultIds += newId
                if (downloadNow) {
                    wantedToAdd += WantedRow(
                        trackId = newId,
                        relPath = "$newId.flac",
                        state = "pending",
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
            }
        }

        if (addedAnyOp) {
            runCatching { syncNow(runFetcher = false, writeM3u = false) }.onFailure { err ->
                log("discover syncNow failed (kept in outbox): ${SpotikLog.redact(err.message ?: err.javaClass.simpleName)}")
            }
        }

        if (downloadNow && resultIds.isNotEmpty()) {
            if (resultIds.size == 1) {
                runCatching { downloadTrack(resultIds.first(), writeM3u = true, quality = PonifyDownloadQuality.BEST_AVAILABLE) }
            } else {
                val idSet = resultIds.toSet()
                runCatching {
                    startDownload(writeM3u = true, quality = PonifyDownloadQuality.BEST_AVAILABLE) { status ->
                        val selected = status.tracks.filter { it.id in idSet && !it.onDevice }
                        if (selected.isEmpty()) null
                        else DownloadTarget(
                            only = selected.joinToString(",") { it.id },
                            total = selected.size,
                            tracks = status.tracks,
                            targetTracks = selected,
                            first = selected.firstOrNull(),
                        )
                    }
                }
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
}
