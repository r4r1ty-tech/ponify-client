package com.varuna.rustify.ui.spotik

import com.varuna.rustify.player.PlayerController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/** User preference for download quality policy. */
enum class PonifyDownloadQuality(val prefValue: String, val cliValue: String?) {
    ASK_EVERY_TIME("ask", null),
    BEST_AVAILABLE("best", "best"),
    LOSSLESS_ONLY("lossless", "lossless"),
    LOSSY_HIGH("lossy", "lossy");

    companion object {
        const val PREF_KEY = "ponify_quality_preference"

        fun fromPref(raw: String?): PonifyDownloadQuality =
            entries.firstOrNull { it.prefValue.equals(raw?.trim(), ignoreCase = true) }
                ?: ASK_EVERY_TIME
    }
}

/** Server proxy mode for track downloads. */
enum class PonifyProxyMode(val prefValue: String) {
    AUTO("auto"),
    ALWAYS("always"),
    DIRECT("direct");

    companion object {
        const val PREF_KEY = "ponify_proxy_mode"
        const val MIRRORS_PREF_KEY = "ponify_proxy_mirrors"

        fun fromPref(raw: String?): PonifyProxyMode =
            entries.firstOrNull { it.prefValue.equals(raw?.trim(), ignoreCase = true) }
                ?: AUTO
    }
}

/** Source/format entry extracted from a manifest track's `source`/`alt_sources`. */
data class PonifyTrackSource(
    val type: String,
    val quality: String? = null,
) {
    fun displayLabel(): String {
        val typeName = when (type.lowercase()) {
            "torrent" -> "Torrent"
            "http" -> "HTTP"
            "youtube" -> "YouTube"
            "soundcloud" -> "SoundCloud"
            "soulseek" -> "Soulseek"
            else -> type.replaceFirstChar { it.uppercase() }
        }
        val q = quality?.trim().orEmpty()
        val formatName = when {
            q.startsWith("flac", ignoreCase = true) -> "FLAC"
            q.startsWith("alac", ignoreCase = true) -> "ALAC"
            q.startsWith("wav", ignoreCase = true) -> "WAV"
            q.startsWith("opus", ignoreCase = true) -> "Opus"
            q.startsWith("mp3", ignoreCase = true) -> "MP3"
            q.startsWith("aac", ignoreCase = true) || q.startsWith("m4a", ignoreCase = true) -> "AAC"
            type.equals("youtube", ignoreCase = true) -> "Opus/AAC"
            type.equals("soundcloud", ignoreCase = true) -> "Opus/MP3"
            q.isNotEmpty() -> q.uppercase()
            else -> ""
        }
        return if (formatName.isNotEmpty()) "$formatName ($typeName)" else typeName
    }
}

/** Track row model for the Ponify screens (from spotik-core SQLite + local presence). */
data class PonifyTrackInfo(
    val id: String,
    val title: String,
    val artists: List<String>,
    val album: String?,
    val albumKey: String?,
    val addedAt: String?,
    val topRank: Long?,
    val contexts: List<String>,
    val relPath: String?,
    val localPath: String?,
    val durationMs: Long?,
    val onDevice: Boolean,
    val isLiked: Boolean,
    /** Public CDN cover URL from the synced manifest (`artwork_url`), if any. */
    val artworkUrl: String? = null,
    /** Manifest ISRC (also used to match fetcher logs/lyrics). */
    val isrc: String? = null,
    /** Available manifest sources/formats (`source` + `alt_sources`). */
    val sources: List<PonifyTrackSource> = emptyList(),
    /** Optional genre tags synced from manifest/tags for listening statistics. */
    val genres: List<String> = emptyList(),
    /** Playable local URI (`content://` or `file://`) when `onDevice == true`. */
    val playbackUri: String? = null,
)

data class PonifyAlbumInfo(
    val key: String,
    val title: String,
    val artist: String,
    val complete: Boolean,
    val expectedTotal: Int,
    val expectedTrackIds: List<String>,
    val trackIds: List<String>,
    val presentCount: Int,
    /** True for legacy v1 rows without `album_completion`; the UI renders a localized notice. */
    val legacyV1: Boolean = false,
    /** First non-blank `artwork_url` among the album's manifest tracks. */
    val artworkUrl: String? = null,
)

data class PonifyWantedInfo(
    val trackId: String,
    val relPath: String,
    val state: String,
    val recipeJson: String,
    val attempts: Int,
    val lastError: String?,
)

data class PonifyPlaylistInfo(
    val id: String,
    val name: String,
    val description: String? = null,
    val coverUrl: String? = null,
    val sourceType: String? = null,
    val sourceUrl: String? = null,
    val trackIds: List<String> = emptyList(),
    val trackCount: Int = trackIds.size,
    val presentCount: Int = 0,
    val updatedAt: String = "",
    val syncState: String = "synced",
)

data class PonifyImportTrackPreview(
    val title: String,
    val artists: List<String> = emptyList(),
    val album: String? = null,
    val durationMs: Long? = null,
    val isrc: String? = null,
    val artworkUrl: String? = null,
    val externalId: String? = null,
    val externalSource: String? = null,
    val matchedTrackId: String? = null,
    val onDevice: Boolean = false,
)

data class PonifyImportPreview(
    val source: String,
    val name: String,
    val description: String? = null,
    val coverUrl: String? = null,
    val sourceUrl: String? = null,
    val tracks: List<PonifyImportTrackPreview> = emptyList(),
    val warnings: List<String> = emptyList(),
) {
    val matchedCount: Int get() = tracks.count { it.matchedTrackId != null }
    val newCount: Int get() = tracks.count { it.matchedTrackId == null }
    val onDeviceCount: Int get() = tracks.count { it.onDevice }
}

data class PonifySyncStatus(
    val configured: Boolean = false,
    val serverUrl: String = "",
    val deviceId: String = "",
    val hasToken: Boolean = false,
    val libraryRoot: String = "",
    val cursor: Long = 0,
    val pendingOps: Int = 0,
    val lastSyncAt: String? = null,
    val lastError: String? = null,
    val protocol: Int? = null,
    val features: List<String> = emptyList(),
    val tracks: List<PonifyTrackInfo> = emptyList(),
    val albums: List<PonifyAlbumInfo> = emptyList(),
    val wanted: List<PonifyWantedInfo> = emptyList(),
    val playlistsDir: String = "",
    val m3uFiles: List<String> = emptyList(),
    val accountUserId: String = "",
    val accountDisplayName: String = "",
    val accountRole: String = "",
    val playlists: List<PonifyPlaylistInfo> = emptyList(),
)

/** Result of a connection test; [ok] controls the UI tone without parsing localized text. */
data class PonifyTestResult(val ok: Boolean, val message: PonifyMessage)

/** Lyrics from SQLite/embedded tags: plain text and/or raw LRC (synced). */
data class PonifyLyrics(
    val plain: String? = null,
    val synced: String? = null,
) {
    val isEmpty: Boolean get() = plain.isNullOrBlank() && synced.isNullOrBlank()
}

enum class PonifyDownloadItemPhase {
    QUEUED,
    SEARCHING,
    DOWNLOADING,
    VERIFYING,
    TAGGING,
    IMPORTING,
    DONE,
    FAILED,
    NEEDS_MANUAL,
    CANCELLED,
}

data class PonifyDownloadItem(
    val trackId: String,
    val title: String,
    val artist: String = "",
    val source: String? = null,
    val phase: PonifyDownloadItemPhase = PonifyDownloadItemPhase.QUEUED,
    val progress: Float? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long? = null,
    val speedBytesPerSec: Long? = null,
    val etaSeconds: Long? = null,
    val error: String? = null,
)

/** Live state of the background fetcher/download (one job at a time). */
data class PonifyDownloadProgress(
    val running: Boolean = false,
    val total: Int = 0,
    val processed: Int = 0,
    val done: Int = 0,
    val failed: Int = 0,
    val needsManual: Int = 0,
    val currentTrackId: String? = null,
    val currentTitle: String? = null,
    val currentArtist: String? = null,
    val lastError: String? = null,
    val lastErrorCode: String? = null,
    val lastErrorHint: String? = null,
    val startedAt: Long? = null,
    val finishedAt: Long? = null,
    val cancelled: Boolean = false,
    val items: List<PonifyDownloadItem> = emptyList(),
) {
    val progress: Float get() = when {
        total <= 0 -> if (finishedAt != null) 1f else 0f
        else -> ((done + failed + needsManual).toFloat() / total).coerceIn(0f, 1f)
    }
}

// --- Auth models (commonMain-safe mirrors of spotik-core PonifyAuthApi DTOs) ---

data class PonifyAuthTelegramStart(
    val challengeId: String,
    val pollToken: String,
    val botUsername: String,
    val deepLink: String,
    val expiresAt: String,
)

data class PonifyAuthPairStart(
    val challengeId: String,
    val pollToken: String,
    val pairCode: String,
    val qrUri: String,
    val expiresAt: String,
)

data class PonifyAuthPollResult(
    val status: String,
    val deviceToken: String? = null,
    val deviceId: String? = null,
    val userId: String? = null,
    val expiresAt: String? = null,
)

data class PonifyLinkedDevice(
    val deviceId: String,
    val deviceName: String,
    val platform: String,
    val createdBy: String,
    val createdAt: String,
    val lastSeenAt: String? = null,
    val revoked: Boolean = false,
    val current: Boolean = false,
)

// --- Ponify Connect models ---

data class PonifyConnectPlaybackState(
    val trackId: String? = null,
    val title: String? = null,
    val artists: List<String> = emptyList(),
    val album: String? = null,
    val artworkUrl: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long? = null,
    val isPlaying: Boolean = false,
    val volume: Double? = null,
    val canVolume: Boolean? = null,
    val shuffle: Boolean? = null,
    val repeatMode: String? = null,
    val queueTrackIds: List<String> = emptyList(),
    val queueIndex: Int? = null,
    val updatedAt: String? = null,
    val timestampMs: Long = 0L,
    val stateSeq: Long = 0L,
)

data class PonifyConnectDevice(
    val deviceId: String,
    val deviceName: String = "",
    val platform: String = "unknown",
    val status: String = "offline",
    val isActive: Boolean = false,
    val current: Boolean = false,
    val lastSeenAt: String? = null,
    val playbackState: PonifyConnectPlaybackState? = null,
)

data class PonifyMissingTrackPrompt(
    val trackId: String,
    val title: String,
    val deviceName: String,
    val deviceId: String? = null,
    val skippedToTrackId: String? = null,
    val skippedToTitle: String? = null,
    val fromRemote: Boolean = false,
)

enum class PonifyPushStatus {
    UNAVAILABLE,
    IDLE,
    REGISTERED,
    ERROR,
}

// --- Listening stats models ---

enum class PonifyStatsPeriod(val key: String) {
    DAYS_7("7d"),
    DAYS_30("30d"),
    DAYS_365("365d"),
    ALL("all"),
}

data class PonifyListeningSegment(
    val trackId: String,
    val title: String? = null,
    val artists: List<String> = emptyList(),
    val album: String? = null,
    val genres: List<String> = emptyList(),
    val startedAt: String? = null,
    val listenedMs: Long,
    val durationMs: Long? = null,
    val completed: Boolean = false,
    val sourceContext: String? = null,
)

data class PonifyTopTrackStat(
    val trackId: String,
    val title: String = "",
    val artists: List<String> = emptyList(),
    val album: String = "",
    val plays: Long,
    val listenedMs: Long,
)

data class PonifyTopNameStat(
    val name: String,
    val plays: Long,
    val listenedMs: Long,
)

data class PonifyDeviceStats(
    val deviceId: String,
    val plays: Long,
    val listenedMs: Long,
)

data class PonifyStatsSummary(
    val period: String,
    val totalListenedMs: Long = 0L,
    val totalPlays: Long = 0L,
    val topTracks: List<PonifyTopTrackStat> = emptyList(),
    val topArtists: List<PonifyTopNameStat> = emptyList(),
    val topAlbums: List<PonifyTopNameStat> = emptyList(),
    val topGenres: List<PonifyTopNameStat> = emptyList(),
    val byDevice: List<PonifyDeviceStats> = emptyList(),
    val fromServer: Boolean = false,
)

// --- Discover / Wave & Cookie-less Sources models ---

@Serializable
data class PonifyDiscoverArtistRef(
    val provider: String = "",
    val externalId: String = "",
    val artistKey: String = "",
    val name: String = "",
    val pictureUrl: String? = null,
    val deezerId: String? = null,
    val mbid: String? = null,
    val itunesId: String? = null,
    val inLibrary: Boolean = false,
    val isFollowed: Boolean = false,
)

@Serializable
data class PonifyDiscoverAlbumSummary(
    val provider: String = "",
    val externalId: String = "",
    val title: String = "",
    val artist: String = "",
    val artistId: String? = null,
    val releaseDate: String? = null,
    val recordType: String? = null,
    val artworkUrl: String? = null,
    val trackCount: Int = 0,
    val inLibrary: Boolean = false,
    val inLibraryCount: Int = 0,
)

@Serializable
data class PonifyDiscoverTrack(
    val provider: String = "",
    val externalId: String = "",
    val trackNo: Int = 0,
    val discNo: Int = 0,
    val title: String = "",
    val artists: List<String> = emptyList(),
    val album: String? = null,
    val durationMs: Long = 0L,
    val isrc: String? = null,
    val artworkUrl: String? = null,
    val inLibrary: Boolean = false,
    val matchedTrackId: String? = null,
)

@Serializable
data class PonifyDiscoverAlbumDetail(
    val provider: String = "",
    val externalId: String = "",
    val title: String = "",
    val artist: String = "",
    val releaseDate: String? = null,
    val recordType: String? = null,
    val artworkUrl: String? = null,
    val tracks: List<PonifyDiscoverTrack> = emptyList(),
)

@Serializable
data class PonifyDiscoverArtistDetail(
    val provider: String = "",
    val externalId: String = "",
    val name: String = "",
    val pictureUrl: String? = null,
    val isFollowed: Boolean = false,
    val albums: List<PonifyDiscoverAlbumSummary> = emptyList(),
    val topTracks: List<PonifyDiscoverTrack> = emptyList(),
    val relatedArtists: List<PonifyDiscoverArtistRef> = emptyList(),
)

@Serializable
data class PonifyDiscoverSimilarArtist(
    val provider: String = "",
    val externalId: String = "",
    val artistKey: String = "",
    val name: String = "",
    val pictureUrl: String? = null,
    val reasonArtist: String = "",
    val score: Double = 0.0,
    val topTracks: List<PonifyDiscoverTrack> = emptyList(),
)

@Serializable
data class PonifyDiscoverFeed(
    val generatedAt: String = "",
    val providerStatus: Map<String, String> = emptyMap(),
    val followedArtists: List<PonifyDiscoverArtistRef> = emptyList(),
    val newReleases: List<PonifyDiscoverAlbumSummary> = emptyList(),
    val missingAlbums: List<PonifyDiscoverAlbumSummary> = emptyList(),
    val similarArtists: List<PonifyDiscoverSimilarArtist> = emptyList(),
)

@Serializable
data class PonifyDiscoverSearchResult(
    val query: String = "",
    val provider: String = "",
    val artists: List<PonifyDiscoverArtistRef> = emptyList(),
    val albums: List<PonifyDiscoverAlbumSummary> = emptyList(),
    val tracks: List<PonifyDiscoverTrack> = emptyList(),
)

@Serializable
data class PonifySourceCandidate(
    val provider: String = "",
    val sourceType: String = "",
    val quality: String = "",
    val url: String? = null,
    val infohash: String? = null,
    val magnetUri: String? = null,
    val query: String? = null,
    val files: List<String> = emptyList(),
    val seeders: Int = 0,
    val sizeBytes: Long = 0L,
    val verified: Boolean = false,
)

/**
 * Sync, Auth, Ponify Connect, and Listening Stats bridge.
 * Implemented by `DesktopPonifyBridge` (desktopMain) and `AndroidPonifyBridge` (androidMain);
 * iOS/web keep [EmptyPonifyBridge].
 */
interface PonifyBridge {
    suspend fun load(): PonifySyncStatus
    /** Returns `null` on success or a typed error message. */
    suspend fun saveConfig(serverUrl: String, deviceId: String): PonifyMessage?
    /** Returns `null` on success or a typed error message. */
    suspend fun saveToken(token: String): PonifyMessage?
    suspend fun clearToken()
    suspend fun testConnection(): PonifyTestResult
    suspend fun syncNow(runFetcher: Boolean = false, writeM3u: Boolean = true): PonifyMessage
    /** Starts background download of all missing tracks (wanted); returns immediately. */
    suspend fun downloadMissing(
        writeM3u: Boolean = true,
        quality: PonifyDownloadQuality = PonifyDownloadQuality.BEST_AVAILABLE,
    ): PonifyMessage
    /** Starts background download of only the tracks of [albumKey]; returns immediately. */
    suspend fun downloadAlbum(
        albumKey: String,
        writeM3u: Boolean = true,
        quality: PonifyDownloadQuality = PonifyDownloadQuality.BEST_AVAILABLE,
    ): PonifyMessage
    /** Starts background download of one manifest track; returns immediately. */
    suspend fun downloadTrack(
        trackId: String,
        writeM3u: Boolean = true,
        quality: PonifyDownloadQuality = PonifyDownloadQuality.BEST_AVAILABLE,
    ): PonifyMessage
    suspend fun updateWanted(trackId: String, action: String): PonifyMessage
    suspend fun retryTrack(trackId: String): PonifyMessage = updateWanted(trackId, "retry")
    /** Live fetcher progress/result; collect in Compose for the download banner. */
    val downloadProgress: StateFlow<PonifyDownloadProgress>
    /** Stops the running fetcher process (best effort); true when something was running. */
    fun cancelDownload(): Boolean = false
    /** Manifest/embedded lyrics (plain + raw LRC synced) for a local file inside libraryRoot. */
    suspend fun lyricsForPath(localPath: String?): PonifyLyrics = PonifyLyrics()
    /** Lyrics by manifest track id and/or local path (works for manifest tracks without a file). */
    suspend fun lyricsForTrack(trackId: String?, localPath: String? = null): PonifyLyrics = lyricsForPath(localPath)

    // --- Auth (Telegram + QR pairing + Device management) ---
    suspend fun startTelegramAuth(
        serverUrl: String,
        deviceId: String,
        deviceName: String,
        platform: String,
    ): Result<PonifyAuthTelegramStart> = Result.failure(UnsupportedOperationException("auth unavailable"))

    suspend fun startPairAuth(
        serverUrl: String,
        deviceId: String,
        deviceName: String,
        platform: String,
    ): Result<PonifyAuthPairStart> = Result.failure(UnsupportedOperationException("auth unavailable"))

    suspend fun approvePairAuth(
        serverUrl: String,
        challengeId: String,
        pairCode: String,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("auth unavailable"))

    suspend fun pollAuth(
        serverUrl: String,
        challengeId: String,
        pollToken: String,
    ): Result<PonifyAuthPollResult> = Result.failure(UnsupportedOperationException("auth unavailable"))

    suspend fun listLinkedDevices(): Result<List<PonifyLinkedDevice>> =
        Result.failure(UnsupportedOperationException("auth unavailable"))

    suspend fun revokeLinkedDevice(deviceId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("auth unavailable"))

    suspend fun completeAuthLogin(
        serverUrl: String,
        deviceId: String,
        token: String,
    ): PonifyMessage? {
        val cfgErr = saveConfig(serverUrl, deviceId)
        if (cfgErr != null) return cfgErr
        return saveToken(token)
    }

    // --- Ponify Connect ---
    val connectDevices: StateFlow<List<PonifyConnectDevice>>
        get() = EmptyPonifyBridge.connectDevices

    val activeConnectDeviceId: StateFlow<String?>
        get() = EmptyPonifyBridge.activeConnectDeviceId

    val remotePlaybackState: StateFlow<PonifyConnectPlaybackState?>
        get() = EmptyPonifyBridge.remotePlaybackState

    val remoteSession: StateFlow<PonifyRemoteSession?>
        get() = EmptyPonifyBridge.remoteSession

    val missingTrackPrompt: StateFlow<PonifyMissingTrackPrompt?>
        get() = EmptyPonifyBridge.missingTrackPrompt

    val unifiedPushStatus: StateFlow<PonifyPushStatus>
        get() = EmptyPonifyBridge.unifiedPushStatus

    val connectAuthError: StateFlow<String?>
        get() = EmptyPonifyBridge.connectAuthError

    fun startConnectSession(playerController: PlayerController) {}
    fun stopConnectSession() {}
    /** Updates the cached local library snapshot so Connect resolves tracks outside the active queue. */
    fun updateLocalLibrary(tracks: List<com.varuna.rustify.bridge.FullTrack>) {}
    suspend fun refreshConnectDevices(): Result<List<PonifyConnectDevice>> =
        Result.failure(UnsupportedOperationException("connect unavailable"))

    suspend fun transferPlaybackTo(targetDeviceId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("connect unavailable"))

    fun currentLocalDeviceId(): String = ""

    suspend fun transferToHere(): Result<Unit> =
        Result.failure(UnsupportedOperationException("connect unavailable"))

    suspend fun sendRemoteSeek(positionMs: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException("connect unavailable"))

    suspend fun sendRemoteVolume(volume: Float): Result<Unit> =
        Result.failure(UnsupportedOperationException("connect unavailable"))

    /**
     * Plays [tracks] starting at [startIndex]:
     * - When a remote device is active ([remoteSession] != null), sends `play_track` with
     *   `track_id`, `queue_track_ids`, and `queue_index` to that remote device without taking
     *   over local audio.
     * - Otherwise starts local playback via [player].
     */
    fun playTrackSmart(
        tracks: List<PonifyTrackInfo>,
        startIndex: Int,
        manifestTracks: List<PonifyTrackInfo>,
        player: PlayerController,
    ) {
        if (tracks.isEmpty() || remoteSession.value != null) return
        val idx = startIndex.coerceIn(0, tracks.lastIndex)
        val playableEntries = tracks.mapNotNull { t -> t.toLocalFallbackFullTrack()?.let { t.id to it } }
        val targetId = tracks[idx].id
        val startPlayable = playableEntries.indexOfFirst { it.first == targetId }.coerceAtLeast(0)
        if (playableEntries.isNotEmpty()) {
            player.loadPlaylist(playableEntries.map { it.second }, startPlayable)
        }
    }

    suspend fun sendRemoteCommand(
        targetDeviceId: String,
        type: String,
        payloadJson: String? = null,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("connect unavailable"))

    suspend fun requestDownloadMissingTrack(prompt: PonifyMissingTrackPrompt): PonifyMessage =
        downloadTrack(prompt.trackId)

    fun dismissMissingTrackPrompt() {}

    // --- Listening Stats ---
    val statsEnabled: StateFlow<Boolean>
        get() = EmptyPonifyBridge.statsEnabled

    val statsPendingCount: StateFlow<Int>
        get() = EmptyPonifyBridge.statsPendingCount

    suspend fun setStatsEnabled(enabled: Boolean) {}
    suspend fun recordListeningSegment(segment: PonifyListeningSegment): Boolean = false
    suspend fun loadStatsSummary(period: PonifyStatsPeriod = PonifyStatsPeriod.DAYS_30): PonifyStatsSummary =
        PonifyStatsSummary(period = period.key)

    suspend fun flushStatsNow(): Int = 0
    suspend fun clearStats(includeServer: Boolean = false): Result<Unit> = Result.success(Unit)

    // --- Playlists & Import ---
    suspend fun parsePlaylistImport(
        input: String,
        sourceHint: String? = null,
    ): Result<PonifyImportPreview> = Result.failure(UnsupportedOperationException("import unavailable"))

    suspend fun commitPlaylistImport(
        preview: PonifyImportPreview,
        playlistName: String,
        downloadAfterImport: Boolean = false,
    ): Result<PonifyPlaylistInfo> = Result.failure(UnsupportedOperationException("import unavailable"))

    suspend fun createPlaylist(
        name: String,
        trackIds: List<String> = emptyList(),
    ): Result<PonifyPlaylistInfo> = Result.failure(UnsupportedOperationException("playlists unavailable"))

    suspend fun renamePlaylist(playlistId: String, name: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("playlists unavailable"))

    suspend fun deletePlaylist(playlistId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("playlists unavailable"))

    suspend fun addTrackToPlaylist(playlistId: String, trackId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("playlists unavailable"))

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("playlists unavailable"))

    suspend fun downloadPlaylist(
        playlistId: String,
        writeM3u: Boolean = true,
        quality: PonifyDownloadQuality = PonifyDownloadQuality.BEST_AVAILABLE,
    ): PonifyMessage = PonifyMessage(PonifyMessageCode.BRIDGE_UNAVAILABLE)

    // --- Platform hooks ---
    fun openExternalUrl(url: String): Boolean = false

    // --- External service WebView import ---
    suspend fun fetchExternalPlaylists(
        auth: PonifyExternalAuthResult,
    ): Result<Pair<PonifyExternalAccount, List<PonifyExternalPlaylistItem>>> =
        Result.failure(UnsupportedOperationException("Not implemented"))

    suspend fun importExternalPlaylists(
        auth: PonifyExternalAuthResult,
        playlists: List<PonifyExternalPlaylistItem>,
        addLikedToFavorites: Boolean = true,
        downloadAfterImport: Boolean = false,
        onProgress: (PonifyBatchImportProgress) -> Unit = {},
    ): Result<PonifyBatchImportResult> =
        Result.failure(UnsupportedOperationException("Not implemented"))

    // --- Discover / Wave & Cookie-less Sources ---
    suspend fun loadDiscoverFeed(refresh: Boolean = false): Result<PonifyDiscoverFeed> =
        Result.failure(UnsupportedOperationException("discover unavailable"))

    suspend fun searchDiscover(
        query: String,
        type: String = "all",
        limit: Int = 20,
    ): Result<PonifyDiscoverSearchResult> =
        Result.failure(UnsupportedOperationException("discover unavailable"))

    suspend fun loadDiscoverAlbum(
        provider: String,
        externalId: String,
    ): Result<PonifyDiscoverAlbumDetail> =
        Result.failure(UnsupportedOperationException("discover unavailable"))

    suspend fun loadDiscoverArtist(
        provider: String,
        externalId: String,
    ): Result<PonifyDiscoverArtistDetail> =
        Result.failure(UnsupportedOperationException("discover unavailable"))

    suspend fun followArtist(artist: PonifyDiscoverArtistRef): Result<Unit> =
        Result.failure(UnsupportedOperationException("discover unavailable"))

    suspend fun unfollowArtist(artistKey: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("discover unavailable"))

    suspend fun searchSources(
        artist: String,
        album: String? = null,
        title: String? = null,
        isrc: String? = null,
        durationMs: Long? = null,
        full: Boolean = true,
    ): Result<List<PonifySourceCandidate>> =
        Result.failure(UnsupportedOperationException("sources unavailable"))

    suspend fun addDiscoverTrackToLibrary(
        track: PonifyDiscoverTrack,
        downloadNow: Boolean = false,
    ): Result<String> =
        Result.failure(UnsupportedOperationException("discover unavailable"))

    suspend fun addDiscoverAlbumToLibrary(
        album: PonifyDiscoverAlbumDetail,
        downloadNow: Boolean = false,
    ): Result<List<String>> =
        Result.failure(UnsupportedOperationException("discover unavailable"))
}

object EmptyPonifyBridge : PonifyBridge {
    private val empty = PonifySyncStatus()
    private val unavailable = PonifyMessage(PonifyMessageCode.BRIDGE_UNAVAILABLE)
    override val downloadProgress: StateFlow<PonifyDownloadProgress> =
        MutableStateFlow(PonifyDownloadProgress())
    override val connectDevices: StateFlow<List<PonifyConnectDevice>> =
        MutableStateFlow(emptyList())
    override val activeConnectDeviceId: StateFlow<String?> =
        MutableStateFlow(null)
    override val remotePlaybackState: StateFlow<PonifyConnectPlaybackState?> =
        MutableStateFlow(null)
    override val remoteSession: StateFlow<PonifyRemoteSession?> =
        MutableStateFlow(null)
    override val missingTrackPrompt: StateFlow<PonifyMissingTrackPrompt?> =
        MutableStateFlow(null)
    override val unifiedPushStatus: StateFlow<PonifyPushStatus> =
        MutableStateFlow(PonifyPushStatus.UNAVAILABLE)
    override val connectAuthError: StateFlow<String?> =
        MutableStateFlow(null)
    override val statsEnabled: StateFlow<Boolean> =
        MutableStateFlow(false)
    override val statsPendingCount: StateFlow<Int> =
        MutableStateFlow(0)

    override suspend fun load(): PonifySyncStatus = empty
    override suspend fun saveConfig(serverUrl: String, deviceId: String): PonifyMessage = unavailable
    override suspend fun saveToken(token: String): PonifyMessage = unavailable
    override suspend fun clearToken() = Unit
    override suspend fun testConnection(): PonifyTestResult = PonifyTestResult(false, unavailable)
    override suspend fun syncNow(runFetcher: Boolean, writeM3u: Boolean): PonifyMessage = unavailable
    override suspend fun downloadMissing(writeM3u: Boolean, quality: PonifyDownloadQuality): PonifyMessage = unavailable
    override suspend fun downloadAlbum(albumKey: String, writeM3u: Boolean, quality: PonifyDownloadQuality): PonifyMessage = unavailable
    override suspend fun downloadTrack(trackId: String, writeM3u: Boolean, quality: PonifyDownloadQuality): PonifyMessage = unavailable
    override suspend fun updateWanted(trackId: String, action: String): PonifyMessage = unavailable
    override fun cancelDownload(): Boolean = false
    override suspend fun lyricsForPath(localPath: String?): PonifyLyrics = PonifyLyrics()
    override suspend fun lyricsForTrack(trackId: String?, localPath: String?): PonifyLyrics = PonifyLyrics()
}
