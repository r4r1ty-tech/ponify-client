package com.varuna.rustify.ui.spotik

import com.varuna.rustify.bridge.DesktopLocalFiles
import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.bridge.SimpleAlbum
import com.varuna.rustify.bridge.SimpleArtist
import com.varuna.rustify.bridge.SpotifyImage
import com.varuna.rustify.bridge.TrackRef
import com.varuna.rustify.platform.AppDirs
import com.varuna.rustify.platform.Log
import com.varuna.rustify.player.PlayerController
import com.varuna.rustify.spotik.core.ConnectDevice
import com.varuna.rustify.spotik.core.ConnectEvent
import com.varuna.rustify.spotik.core.ConnectPlaybackState
import com.varuna.rustify.spotik.core.ConnectTransferRequest
import com.varuna.rustify.spotik.core.ListeningStatsApi
import com.varuna.rustify.spotik.core.ListeningStatsTracker
import com.varuna.rustify.spotik.core.PonifyAuthApi
import com.varuna.rustify.spotik.core.PonifyConnectClient
import com.varuna.rustify.spotik.core.SpotikApi
import com.varuna.rustify.spotik.core.SpotikConfig
import com.varuna.rustify.spotik.core.SpotikConfigFile
import com.varuna.rustify.spotik.core.SpotikConfigLoader
import com.varuna.rustify.spotik.core.SpotikJson
import com.varuna.rustify.spotik.core.SpotikPaths
import com.varuna.rustify.spotik.core.SpotikSyncRunner
import com.varuna.rustify.spotik.core.SqliteSpotikStore
import com.varuna.rustify.spotik.core.StatsPeriod
import com.varuna.rustify.spotik.core.TokenStore
import com.varuna.rustify.spotik.core.defaultRuntimePaths
import com.varuna.rustify.spotik.core.newSpotikHttpClient
import com.varuna.rustify.spotik.core.RuntimeOptions
import com.varuna.rustify.spotik.core.RuntimePaths
import com.varuna.rustify.spotik.core.RunOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.awt.Desktop
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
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

    private val _missingTrackPrompt = MutableStateFlow<PonifyMissingTrackPrompt?>(null)
    override val missingTrackPrompt: StateFlow<PonifyMissingTrackPrompt?> get() = _missingTrackPrompt

    private val _unifiedPushStatus = MutableStateFlow(PonifyPushStatus.UNAVAILABLE)
    override val unifiedPushStatus: StateFlow<PonifyPushStatus> get() = _unifiedPushStatus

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
    private var connectStreamJob: Job? = null
    private var connectStatePushJob: Job? = null
    private val connectLock = Any()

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
        val lower = url.trim().lowercase()
        return lower.startsWith("http://127.0.0.1") ||
            lower.startsWith("http://localhost") ||
            lower.startsWith("http://[::1]")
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

    private fun makeConnectController(): PonifyConnectController = PonifyConnectController(
        localDeviceName = { loadedConfig()?.deviceId ?: "linux-desktop" },
        localDeviceId = { loadedConfig()?.deviceId ?: "linux-desktop" },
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
    )

    private companion object {
        const val UNKNOWN_ALBUM_KEY = "__unknown_album__"
        const val UNKNOWN_ARTIST_KEY = "__unknown_artist__"
    }

    override suspend fun load(): PonifySyncStatus = withContext(Dispatchers.IO) {
        val raw = runCatching { SpotikConfigLoader.readFile(configPath) }.getOrNull()
        val config = raw?.let { runCatching { SpotikConfigLoader.resolve(it, configPath) }.getOrNull() }
        val hasToken = Files.isRegularFile(tokenPath)
        val libraryRoot = config?.libraryRoot ?: defaultLibraryRoot
        var cursor = 0L
        var pending = 0
        var lastSync: String? = null
        var lastError: String? = null
        val tracks = ArrayList<PonifyTrackInfo>()
        val albums = ArrayList<PonifyAlbumInfo>()
        val wanted = ArrayList<PonifyWantedInfo>()
        if (Files.isRegularFile(dbPath)) {
            runCatching {
                SqliteSpotikStore(dbPath).use { store ->
                    cursor = store.cursorValue()
                    pending = store.pendingOutboxCount()
                    lastSync = store.getMeta("last_sync_at")
                    lastError = store.getMeta("last_error")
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
                }
            }.onFailure { Log.w("PonifySync", "could not read SQLite ${dbPath}: ${it.message}") }
        }
        val playlistsDir = libraryRoot.resolve(".ponify/playlists")
        lastLoadedTracks = tracks
        val m3uFiles = runCatching {
            playlistsDir.toFile().listFiles { f -> f.isFile && f.extension == "m3u8" }?.map { it.name }?.sorted().orEmpty()
        }.getOrDefault(emptyList())
        PonifySyncStatus(
            configured = raw != null,
            serverUrl = raw?.serverUrl ?: raw?.baseUrl ?: "",
            deviceId = raw?.deviceId ?: "",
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

    @OptIn(ExperimentalSerializationApi::class)
    override suspend fun saveConfig(serverUrl: String, deviceId: String): PonifyMessage? = withContext(Dispatchers.IO) {
        val url = serverUrl.trim()
        val device = deviceId.trim()
        if (url.isEmpty()) return@withContext PonifyMessage(PonifyMessageCode.MISSING_SERVER)
        if (!device.matches(Regex("^[A-Za-z0-9_.-]{1,64}$"))) return@withContext PonifyMessage(PonifyMessageCode.INVALID_DEVICE_ID)
        val loopback = runCatching { SpotikApi.validateBaseUrl(url, allowInsecureHttp = false) }.isSuccess
        if (!loopback) {
            val insecureOk = runCatching { SpotikApi.validateBaseUrl(url, allowInsecureHttp = true) }.isSuccess
            if (!insecureOk) return@withContext PonifyMessage(PonifyMessageCode.INVALID_SERVER_URL)
        }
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
                maybeStartConnectSession()
                null
            },
            onFailure = { log("config save failed: ${it.javaClass.simpleName}"); PonifyMessage(PonifyMessageCode.SAVE_CONFIG_FAILED, it.message) },
        )
    }

    override suspend fun saveToken(token: String): PonifyMessage? = withContext(Dispatchers.IO) {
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
            onSuccess = {
                maybeStartConnectSession()
                null
            },
            onFailure = { PonifyMessage(PonifyMessageCode.SAVE_TOKEN_FAILED, it.message) },
        )
    }

    override suspend fun clearToken() = withContext(Dispatchers.IO) {
        stopConnectSession()
        runCatching { Files.deleteIfExists(tokenPath) }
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
        withContext(Dispatchers.IO) { runSync(runFetcher, writeM3u) }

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

    override fun startConnectSession(playerController: PlayerController) {
        synchronized(connectLock) {
            activePlayerController = playerController
            if (connectStreamJob?.isActive == true) return
            val url = resolveServerUrl() ?: return
            val token = readTokenOrNull() ?: return
            val controller = makeConnectController()
            connectStreamJob = downloadScope.launch {
                val client = newSpotikHttpClient()
                val connectClient = PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                try {
                    runCatching {
                        val initial = connectClient.fetchDevices(url, token).map { it.toUi() }
                        _connectDevices.value = initial
                        _activeConnectDeviceId.value = initial.firstOrNull { it.isActive }?.deviceId
                    }
                    connectClient.streamEvents(url, token).collect { event ->
                        when (event) {
                            is ConnectEvent.DevicesUpdated -> {
                                val uiList = event.devices.map { it.toUi() }
                                _connectDevices.value = uiList
                                _activeConnectDeviceId.value = uiList.firstOrNull { it.isActive }?.deviceId
                            }
                            is ConnectEvent.StateUpdated -> {
                                if (event.isActive) _activeConnectDeviceId.value = event.deviceId
                                _remotePlaybackState.value = event.state.toUi()
                            }
                            is ConnectEvent.TransferReceived -> {
                                val t = event.transfer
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
                                controller.handleCommand(
                                    PonifyConnectCommandPayload(
                                        type = c.type,
                                        fromDeviceId = c.fromDeviceId,
                                        payloadJson = c.payload?.toString(),
                                    ),
                                    playerController,
                                )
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
                            }
                        }
                    }
                } finally {
                    runCatching { client.close() }
                }
            }
            connectStatePushJob?.cancel()
            connectStatePushJob = downloadScope.launch {
                val client = newSpotikHttpClient()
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

    override fun stopConnectSession() {
        synchronized(connectLock) {
            connectStreamJob?.cancel()
            connectStreamJob = null
            connectStatePushJob?.cancel()
            connectStatePushJob = null
        }
    }

    override suspend fun refreshConnectDevices(): Result<List<PonifyConnectDevice>> = withContext(Dispatchers.IO) {
        val url = resolveServerUrl() ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull() ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        runCatching {
            val client = newSpotikHttpClient()
            try {
                val list = PonifyConnectClient(client, allowInsecureHttp = allowInsecureFor(url))
                    .fetchDevices(url, token)
                    .map { it.toUi() }
                _connectDevices.value = list
                _activeConnectDeviceId.value = list.firstOrNull { it.isActive }?.deviceId
                list
            } finally {
                runCatching { client.close() }
            }
        }
    }

    override suspend fun transferPlaybackTo(targetDeviceId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val url = resolveServerUrl() ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull() ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        val st = activePlayerController?.state?.value
        val track = st?.currentTrack
        val queueIds = st?.queue?.mapNotNull { it.id }.orEmpty()
        val trackId = track?.id ?: queueIds.firstOrNull() ?: ""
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
        val url = resolveServerUrl() ?: return@withContext Result.failure(IllegalStateException("server URL is not configured"))
        val token = readTokenOrNull() ?: return@withContext Result.failure(IllegalStateException("token is not saved"))
        val element = payloadJson?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { Json.parseToJsonElement(raw) }.getOrNull()
        }
        runCatching {
            val client = newSpotikHttpClient()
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
        _missingTrackPrompt.value = null
    }

    // --- Listening Stats ---

    override suspend fun setStatsEnabled(enabled: Boolean) = withContext(Dispatchers.IO) {
        _statsEnabled.value = enabled
        runCatching {
            Files.createDirectories(dbPath.parent)
            SqliteSpotikStore(dbPath).use { store ->
                store.setStatsEnabled(enabled)
                _statsPendingCount.value = store.pendingListeningEvents(limit = 500).size
            }
        }
        Unit
    }

    override suspend fun recordListeningSegment(segment: PonifyListeningSegment): Boolean = withContext(Dispatchers.IO) {
        if (!_statsEnabled.value) return@withContext false
        if (!Files.isRegularFile(dbPath)) {
            runCatching { Files.createDirectories(dbPath.parent) }
        }
        val url = resolveServerUrl()
        val token = readTokenOrNull()
        val client = if (url != null && token != null) newSpotikHttpClient() else null
        try {
            SqliteSpotikStore(dbPath).use { store ->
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
            }
        } catch (e: Exception) {
            log("stats record failed: ${e.message}")
            false
        } finally {
            runCatching { client?.close() }
        }
    }

    override suspend fun loadStatsSummary(period: PonifyStatsPeriod): PonifyStatsSummary = withContext(Dispatchers.IO) {
        if (!Files.isRegularFile(dbPath)) return@withContext PonifyStatsSummary(period = period.key)
        val corePeriod = when (period) {
            PonifyStatsPeriod.DAYS_7 -> StatsPeriod.DAYS_7
            PonifyStatsPeriod.DAYS_30 -> StatsPeriod.DAYS_30
            PonifyStatsPeriod.DAYS_365 -> StatsPeriod.DAYS_365
            PonifyStatsPeriod.ALL -> StatsPeriod.ALL
        }
        runCatching {
            SqliteSpotikStore(dbPath).use { store ->
                val tracker = ListeningStatsTracker(store = store)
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
            }
        }.getOrElse { PonifyStatsSummary(period = period.key) }
    }

    override suspend fun flushStatsNow(): Int = withContext(Dispatchers.IO) {
        if (!Files.isRegularFile(dbPath)) return@withContext 0
        val url = resolveServerUrl() ?: return@withContext 0
        val token = readTokenOrNull() ?: return@withContext 0
        val client = newSpotikHttpClient()
        try {
            SqliteSpotikStore(dbPath).use { store ->
                val tracker = ListeningStatsTracker(
                    store = store,
                    api = ListeningStatsApi(client, allowInsecureHttp = allowInsecureFor(url)),
                    serverUrlProvider = { url },
                    tokenProvider = { token },
                )
                val flushed = tracker.flushPending()
                _statsPendingCount.value = store.pendingListeningEvents(limit = 500).size
                flushed
            }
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
        val client = if (includeServer && url != null && token != null) newSpotikHttpClient() else null
        runCatching {
            if (Files.isRegularFile(dbPath)) {
                SqliteSpotikStore(dbPath).use { store ->
                    val tracker = ListeningStatsTracker(
                        store = store,
                        api = client?.let { ListeningStatsApi(it, allowInsecureHttp = allowInsecureFor(url.orEmpty())) },
                        serverUrlProvider = { url },
                        tokenProvider = { token },
                    )
                    tracker.clearStats(includeServer = includeServer)
                    _statsPendingCount.value = 0
                }
            }
            Unit
        }.also {
            runCatching { client?.close() }
        }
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
}
