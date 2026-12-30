package com.varuna.rustify.ui.spotik

import kotlinx.coroutines.flow.StateFlow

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

/** Lyrics from SQLite/embedded tags: plain text and/or raw LRC (synced). */
data class PonifyLyrics(
    val plain: String? = null,
    val synced: String? = null,
) {
    val isEmpty: Boolean get() = plain.isNullOrBlank() && synced.isNullOrBlank()
}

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
) {
    val progress: Float get() = when {
        total <= 0 -> if (finishedAt != null) 1f else 0f
        else -> ((done + failed + needsManual).toFloat() / total).coerceIn(0f, 1f)
    }
}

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
    /** Live fetcher progress/result; collect in Compose for the download banner. */
    val downloadProgress: StateFlow<PonifyDownloadProgress>
    /** Stops the running fetcher process (best effort); true when something was running. */
    fun cancelDownload(): Boolean = false
    /** Manifest/embedded lyrics (plain + raw LRC synced) for a local file inside libraryRoot. */
    suspend fun lyricsForPath(localPath: String?): PonifyLyrics = PonifyLyrics()
    /** Lyrics by manifest track id and/or local path (works for manifest tracks without a file). */
    suspend fun lyricsForTrack(trackId: String?, localPath: String? = null): PonifyLyrics = lyricsForPath(localPath)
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
    override suspend fun downloadMissing(writeM3u: Boolean, quality: PonifyDownloadQuality): PonifyMessage = unavailable
    override suspend fun downloadAlbum(albumKey: String, writeM3u: Boolean, quality: PonifyDownloadQuality): PonifyMessage = unavailable
    override suspend fun downloadTrack(trackId: String, writeM3u: Boolean, quality: PonifyDownloadQuality): PonifyMessage = unavailable
    override suspend fun updateWanted(trackId: String, action: String): PonifyMessage = unavailable
    override val downloadProgress: StateFlow<PonifyDownloadProgress> =
        kotlinx.coroutines.flow.MutableStateFlow(PonifyDownloadProgress())
    override fun cancelDownload(): Boolean = false
    override suspend fun lyricsForPath(localPath: String?): PonifyLyrics = PonifyLyrics()
    override suspend fun lyricsForTrack(trackId: String?, localPath: String?): PonifyLyrics = PonifyLyrics()
}
