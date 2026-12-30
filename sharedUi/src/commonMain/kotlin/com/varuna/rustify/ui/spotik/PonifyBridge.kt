package com.varuna.rustify.ui.spotik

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
)

/** Result of a connection test; [ok] controls the UI tone without parsing localized text. */
data class PonifyTestResult(val ok: Boolean, val message: PonifyMessage)

/** Desktop sync bridge over spotik-core; Android/iOS/web have no Linux core bridge. */
interface PonifyBridge {
    suspend fun load(): PonifySyncStatus
    /** Returns `null` on success or a typed error message. */
    suspend fun saveConfig(serverUrl: String, deviceId: String): PonifyMessage?
    /** Returns `null` on success or a typed error message. */
    suspend fun saveToken(token: String): PonifyMessage?
    suspend fun clearToken()
    suspend fun testConnection(): PonifyTestResult
    suspend fun syncNow(runFetcher: Boolean = false, writeM3u: Boolean = true): PonifyMessage
    suspend fun downloadMissing(writeM3u: Boolean = true): PonifyMessage
    suspend fun downloadAlbum(albumKey: String, writeM3u: Boolean = true): PonifyMessage
    suspend fun updateWanted(trackId: String, action: String): PonifyMessage
    /** Манифестный текст песни из SQLite для локального файла (fallback, если в файле нет lyrics). */
    suspend fun lyricsForPath(localPath: String?): String? = null
}

object EmptyPonifyBridge : PonifyBridge {
    private val empty = PonifySyncStatus()
    private val unavailable = PonifyMessage(PonifyMessageCode.BRIDGE_UNAVAILABLE)
    override suspend fun load(): PonifySyncStatus = empty
    override suspend fun saveConfig(serverUrl: String, deviceId: String): PonifyMessage = unavailable
    override suspend fun saveToken(token: String): PonifyMessage = unavailable
    override suspend fun clearToken() = Unit
    override suspend fun testConnection(): PonifyTestResult = PonifyTestResult(false, unavailable)
    override suspend fun syncNow(runFetcher: Boolean, writeM3u: Boolean): PonifyMessage = unavailable
    override suspend fun downloadMissing(writeM3u: Boolean): PonifyMessage = unavailable
    override suspend fun downloadAlbum(albumKey: String, writeM3u: Boolean): PonifyMessage = unavailable
    override suspend fun updateWanted(trackId: String, action: String): PonifyMessage = unavailable
}
