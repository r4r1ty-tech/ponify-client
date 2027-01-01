package com.varuna.rustify.ponify.download

import com.varuna.rustify.spotik.core.FieldClock
import com.varuna.rustify.spotik.core.ListeningEvent
import com.varuna.rustify.spotik.core.LocalTrackRow
import com.varuna.rustify.spotik.core.OutboxRow
import com.varuna.rustify.spotik.core.SpotikStore
import com.varuna.rustify.spotik.core.Track
import com.varuna.rustify.spotik.core.TrashRow
import com.varuna.rustify.spotik.core.WantedRow
import com.varuna.rustify.spotik.core.WireOp
import com.varuna.rustify.ui.spotik.PonifyProxyMode
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotikDownloadEngineFailoverTest {

    private fun fakeVerifier(): SpotikAudioVerifier = SpotikAudioVerifier(
        probe = object : SpotikAudioProbe {
            override suspend fun probe(file: File): SpotikProbedAudio =
                SpotikProbedAudio(format = "flac", codec = "flac", durationMs = 120_000L)
        },
        decoder = object : SpotikAudioDecoder {
            override suspend fun decodeFully(file: File): Boolean = true
        },
    )

    private fun fakeWriter(outRoot: File): SpotikMediaStoreWriter = object : SpotikMediaStoreWriter {
        override suspend fun cleanupPending() = Unit
        override suspend fun publish(
            track: Track,
            stagingFile: File,
            format: String,
            volumeName: String,
        ): SpotikPublishOutcome {
            outRoot.mkdirs()
            val dst = File(outRoot, "${track.id}.$format")
            stagingFile.copyTo(dst, overwrite = true)
            return SpotikPublishOutcome.Written(
                SpotikPublishedFile(
                    trackId = track.id,
                    relativePath = "Artist/Album/${track.id}.$format",
                    relativeDir = "Artist/Album",
                    displayName = "${track.id}.$format",
                    absolutePath = dst.absolutePath,
                    contentUri = "file://${dst.absolutePath}",
                    mediaStoreId = 1L,
                    volumeName = volumeName,
                    sizeBytes = dst.length(),
                )
            )
        }
        override suspend fun deleteOwnedTrack(localUri: String?): Boolean = false
    }

    private fun fakeTagWriter(): SpotikTagWriter = object : SpotikTagWriter {
        override suspend fun writeTags(file: File, track: Track, cover: SpotikTagCover?): Boolean = true
    }

    private fun fakeCoverDownloader(): SpotikCoverDownloader = object : SpotikCoverDownloader {
        override suspend fun fetch(track: Track, targetDir: File): SpotikTagCover? = null
    }

    @Test
    fun torrentExecutorMapsNoPeersAndDownloadTimeoutProperly() = runBlocking {
        assertEquals(20_000L, TorrentDownloadExecutor.DEFAULT_METADATA_TIMEOUT_MS)
        assertEquals(25_000L, TorrentDownloadExecutor.DEFAULT_NO_PEERS_TIMEOUT_MS)

        fun executorReturning(result: TorrentEngineResult) = TorrentDownloadExecutor(
            engine = object : TorrentEngine {
                override suspend fun download(
                    jobId: String,
                    magnet: String?,
                    torrentBytes: ByteArray?,
                    saveDir: File,
                    wantedFiles: List<String>?,
                    metadataTimeoutMs: Long,
                    downloadTimeoutMs: Long,
                    noPeersTimeoutMs: Long,
                    onProgress: (Long, Long?) -> Unit,
                ): TorrentEngineResult = result
                override fun cancel(jobId: String) = Unit
            },
        )

        val tempDir = File(System.getProperty("java.io.tmpdir"), "ponify-torrent-map-${System.nanoTime()}")
        try {
            val recipe = RecipeDto(type = "torrent", infohash = "a".repeat(40))
            val noPeers = executorReturning(TorrentEngineResult.Failure("torrent_no_peers"))
                .download("j1", recipe, null, tempDir) { _, _ -> }
            assertEquals(DownloadOutcome.NeedsManual("torrent_no_peers"), noPeers)

            val dlTimeout = executorReturning(TorrentEngineResult.Failure("torrent_download_timeout"))
                .download("j2", recipe, null, tempDir) { _, _ -> }
            assertTrue(dlTimeout is DownloadOutcome.Retry)
            assertEquals("torrent_download_timeout", (dlTimeout as DownloadOutcome.Retry).reason)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun enginePrefersHttpBeforeTorrentAndSwitchesImmediatelyOnRetryError() = runBlocking {
        val store = TestSpotikStore()
        val track = Track(
            id = "trk_multi",
            title = "Multi Source",
            artists = listOf("Artist"),
            format = "flac",
            source = buildJsonObject {
                put("type", "torrent")
                put("infohash", "b".repeat(40))
            },
            altSources = listOf<JsonObject>(
                buildJsonObject {
                    put("type", "http")
                    put("url", "https://example.com/multi.flac")
                    put("quality", "flac")
                },
            ),
        )
        store.replaceState(listOf(track), emptyList(), 1L, true)
        store.replaceWanted(
            listOf(
                WantedRow(
                    trackId = track.id,
                    relPath = "Artist/Multi.flac",
                    state = SpotikWantedStates.PENDING,
                    recipeJson = """{"type":"torrent","infohash":"${"b".repeat(40)}"}""",
                    attempts = 0,
                )
            )
        )
        val calls = mutableListOf<String>()
        val httpFail = object : SpotikDownloadExecutor {
            override val type: String = "http"
            override suspend fun download(
                jobId: String,
                recipe: RecipeDto,
                pinned: PinnedRecipe?,
                targetDir: File,
                onProgress: (Long, Long?) -> Unit,
            ): DownloadOutcome {
                calls += "http"
                return DownloadOutcome.Retry("timeout", 30_000L)
            }
            override fun cancel(jobId: String) = Unit
        }
        val torrentOk = object : SpotikDownloadExecutor {
            override val type: String = "torrent"
            override suspend fun download(
                jobId: String,
                recipe: RecipeDto,
                pinned: PinnedRecipe?,
                targetDir: File,
                onProgress: (Long, Long?) -> Unit,
            ): DownloadOutcome {
                calls += "torrent"
                targetDir.mkdirs()
                val f = File(targetDir, "audio.flac")
                f.writeBytes(byteArrayOf(0x66, 0x4C, 0x61, 0x43, 0, 0, 0, 34))
                val sha = SpotikDigest.sha256(f)!!
                return DownloadOutcome.Done(
                    DownloadResult(
                        stagingFile = f,
                        format = "flac",
                        quality = "flac",
                        sha256 = sha,
                        sizeBytes = f.length(),
                        durationMs = 120_000L,
                        lossy = false,
                        recipe = recipe.canonical(),
                    )
                )
            }
            override fun cancel(jobId: String) = Unit
        }
        val baseDir = File(System.getProperty("java.io.tmpdir"), "ponify-failover-${System.nanoTime()}")
        try {
            val engine = SpotikDownloadEngine(
                store = store,
                resolver = SpotikSourceResolver(),
                executors = SpotikDownloadExecutorRegistry(mapOf("torrent" to torrentOk, "http" to httpFail)),
                verifier = fakeVerifier(),
                writer = fakeWriter(File(baseDir, "out")),
                tagWriter = fakeTagWriter(),
                coverDownloader = fakeCoverDownloader(),
            ).apply {
                stagingRoot = File(baseDir, "staging")
            }
            val result = engine.processTrack(track.id)
            assertEquals(SpotikDownloadRunAction.SUCCESS, result.action)
            assertEquals(listOf("http", "torrent"), calls)
        } finally {
            baseDir.deleteRecursively()
        }
    }

    @Test
    fun autoModeFallsBackToProxyMirrorImmediatelyWhenPrimaryReturns502() = runBlocking {
        val store = TestSpotikStore()
        val track = Track(
            id = "trk_mirror",
            title = "Mirror Track",
            artists = listOf("Artist"),
            format = "flac",
            source = buildJsonObject {
                put("type", "http")
                put("url", "https://example.com/fail.flac")
                put("quality", "flac")
            },
        )
        store.replaceState(listOf(track), emptyList(), 1L, true)
        store.replaceWanted(
            listOf(
                WantedRow(
                    trackId = track.id,
                    relPath = "Artist/Mirror.flac",
                    state = SpotikWantedStates.PENDING,
                    recipeJson = """{"type":"http","url":"https://example.com/fail.flac"}""",
                    attempts = 0,
                )
            )
        )
        val events = mutableListOf<String>()
        val retryingDirect = object : SpotikDownloadExecutor {
            override val type: String = "http"
            override suspend fun download(
                jobId: String,
                recipe: RecipeDto,
                pinned: PinnedRecipe?,
                targetDir: File,
                onProgress: (Long, Long?) -> Unit,
            ): DownloadOutcome {
                events += "direct"
                return DownloadOutcome.Retry("timeout", 30_000L)
            }
            override fun cancel(jobId: String) = Unit
        }
        val interceptClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val host = req.url.host
                events += "proxy:$host:${req.url.encodedPath}"
                if (host == "primary.example.com") {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(502)
                        .message("Bad Gateway")
                        .body("".toResponseBody("text/plain".toMediaType()))
                        .build()
                } else {
                    val payload = byteArrayOf(0x66, 0x4C, 0x61, 0x43, 0, 0, 0, 34)
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header(ChunkedDownloadClient.HEADER_PROXY_SOURCE, "soulseek")
                        .body(payload.toResponseBody("audio/flac".toMediaType()))
                        .build()
                }
            }
            .build()
        val baseDir = File(System.getProperty("java.io.tmpdir"), "ponify-mirror-${System.nanoTime()}")
        try {
            val engine = SpotikDownloadEngine(
                store = store,
                resolver = SpotikSourceResolver(),
                executors = SpotikDownloadExecutorRegistry(mapOf("http" to retryingDirect)),
                verifier = fakeVerifier(),
                writer = fakeWriter(File(baseDir, "out")),
                tagWriter = fakeTagWriter(),
                coverDownloader = fakeCoverDownloader(),
                proxyModeProvider = { PonifyProxyMode.AUTO },
                proxyConfigProvider = {
                    PonifyProxyConfig(
                        serverUrl = "https://primary.example.com",
                        token = "tok",
                        mirrorUrls = listOf("https://mirror.example.com"),
                    )
                },
                proxyClient = interceptClient,
                proxyChunkedClient = ChunkedDownloadClient(client = interceptClient, delayFn = {}),
            ).apply {
                stagingRoot = File(baseDir, "staging")
            }
            val result = engine.processTrack(track.id)
            assertEquals(SpotikDownloadRunAction.SUCCESS, result.action)
            assertEquals(
                listOf(
                    "direct",
                    "proxy:primary.example.com:/v1/proxy/download",
                    "proxy:mirror.example.com:/v1/proxy/download",
                ),
                events,
            )
        } finally {
            baseDir.deleteRecursively()
        }
    }

    @Test
    fun proxyModeAlwaysAutoAndDirectBehaveAsSpecified() = runBlocking {
        suspend fun runWithMode(mode: PonifyProxyMode): Pair<SpotikDownloadRunResult, List<String>> {
            val store = TestSpotikStore()
            val track = Track(
                id = "trk_proxy",
                title = "Proxy Track",
                artists = listOf("Artist"),
                format = "flac",
                source = buildJsonObject {
                    put("type", "http")
                    put("url", "https://example.com/fail.flac")
                    put("quality", "flac")
                },
            )
            store.replaceState(listOf(track), emptyList(), 1L, true)
            store.replaceWanted(
                listOf(
                    WantedRow(
                        trackId = track.id,
                        relPath = "Artist/Proxy.flac",
                        state = SpotikWantedStates.PENDING,
                        recipeJson = """{"type":"http","url":"https://example.com/fail.flac"}""",
                        attempts = 0,
                    )
                )
            )
            val events = mutableListOf<String>()
            val failingDirect = object : SpotikDownloadExecutor {
                override val type: String = "http"
                override suspend fun download(
                    jobId: String,
                    recipe: RecipeDto,
                    pinned: PinnedRecipe?,
                    targetDir: File,
                    onProgress: (Long, Long?) -> Unit,
                ): DownloadOutcome {
                    events += "direct"
                    return DownloadOutcome.NeedsManual("http_403")
                }
                override fun cancel(jobId: String) = Unit
            }
            val interceptClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    events += "proxy:${req.url.encodedPath}:${req.header("Authorization")}"
                    val payload = byteArrayOf(0x66, 0x4C, 0x61, 0x43, 0, 0, 0, 34)
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(payload.toResponseBody("audio/flac".toMediaType()))
                        .build()
                }
                .build()
            val baseDir = File(System.getProperty("java.io.tmpdir"), "ponify-proxy-${System.nanoTime()}")
            return try {
                val engine = SpotikDownloadEngine(
                    store = store,
                    resolver = SpotikSourceResolver(),
                    executors = SpotikDownloadExecutorRegistry(mapOf("http" to failingDirect)),
                    verifier = fakeVerifier(),
                    writer = fakeWriter(File(baseDir, "out")),
                    tagWriter = fakeTagWriter(),
                    coverDownloader = fakeCoverDownloader(),
                    proxyModeProvider = { mode },
                    proxyConfigProvider = { PonifyProxyConfig("https://player.r4r1ty.fun", "secret-tok") },
                    proxyClient = interceptClient,
                ).apply {
                    stagingRoot = File(baseDir, "staging")
                }
                engine.processTrack(track.id) to events
            } finally {
                baseDir.deleteRecursively()
            }
        }

        val (alwaysRes, alwaysEvents) = runWithMode(PonifyProxyMode.ALWAYS)
        assertEquals(SpotikDownloadRunAction.SUCCESS, alwaysRes.action)
        assertEquals(listOf("proxy:/v1/proxy/download:Bearer secret-tok"), alwaysEvents)

        val (autoRes, autoEvents) = runWithMode(PonifyProxyMode.AUTO)
        assertEquals(SpotikDownloadRunAction.SUCCESS, autoRes.action)
        assertEquals(listOf("direct", "proxy:/v1/proxy/download:Bearer secret-tok"), autoEvents)

        val (directRes, directEvents) = runWithMode(PonifyProxyMode.DIRECT)
        assertEquals(SpotikDownloadRunAction.NEEDS_MANUAL, directRes.action)
        assertEquals(listOf("direct"), directEvents)
    }

    @Test
    fun statusAggregatorIsNotRunningWhenActiveCountAndActiveProgressAreEmpty() {
        val staleWanted = listOf(
            WantedRow(
                trackId = "trk_stale",
                relPath = "Artist/Stale.flac",
                state = SpotikWantedStates.DOWNLOADING,
                recipeJson = """{"type":"http","url":"https://example.com/a.flac"}""",
                attempts = 0,
            )
        )
        val banner = SpotikDownloadStatusAggregator.build(
            wanted = staleWanted,
            progress = emptyMap(),
            activeCount = 0,
            tracksById = emptyMap(),
        )
        assertFalse(banner.running)
        assertEquals(null, banner.currentTrackId)
    }

    private class TestSpotikStore : SpotikStore {
        override val schemaVersion: Int = SpotikStore.CURRENT_SCHEMA_VERSION
        private val meta = LinkedHashMap<String, String>()
        private var trackList: List<Track> = emptyList()
        private var clockList: List<FieldClock> = emptyList()
        private val localMap = LinkedHashMap<String, LocalTrackRow>()
        private var wantedList: List<WantedRow> = emptyList()
        override var cursor: Long = 0L
        override var initialized: Boolean = false
        override val tracks: Map<String, Track> get() = trackList.associateBy { it.id }

        override fun fieldClocks(): List<FieldClock> = clockList
        override fun replaceState(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long, initialized: Boolean) {
            trackList = tracks; clockList = clocks; this.cursor = cursor; this.initialized = initialized
        }
        override fun getMeta(key: String): String? = meta[key]
        override fun setMeta(key: String, value: String) { meta[key] = value }
        override fun setMetaBatch(values: Map<String, String>) { meta.putAll(values) }
        override fun removeMeta(key: String) { meta.remove(key) }
        override fun isInitialized(): Boolean = initialized
        override fun cursorValue(): Long = cursor
        override fun loadTracks(): List<Track> = trackList
        override fun loadFieldClocks(): List<FieldClock> = clockList
        override fun saveMaterialized(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long, firstSyncCompleted: Boolean) =
            replaceState(tracks, clocks, cursor, firstSyncCompleted)
        override fun saveState(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long) =
            replaceState(tracks, clocks, cursor, initialized)
        override fun loadLocalTracks(): Map<String, LocalTrackRow> = localMap
        override fun upsertLocalTrack(row: LocalTrackRow) { localMap[row.relPath] = row }
        override fun deleteLocalTrack(relPath: String) { localMap.remove(relPath) }
        override fun localTrackByTrackId(trackId: String): LocalTrackRow? = localMap.values.firstOrNull { it.trackId == trackId }
        override fun enqueueOutbox(op: WireOp, createdAt: String): Boolean = true
        override fun pendingOutbox(): List<OutboxRow> = emptyList()
        override fun outboxByState(state: String): List<OutboxRow> = emptyList()
        override fun allOutbox(): List<OutboxRow> = emptyList()
        override fun pendingOutboxCount(): Int = 0
        override fun markOutboxAttempt(opIds: List<String>) = Unit
        override fun markOutboxAcked(opIds: List<String>, nowIso: String) = Unit
        override fun markOutboxFailure(opId: String, error: String, state: String) = Unit
        override fun deleteOutboxForTrack(trackId: String, pendingOnly: Boolean) = Unit
        override fun replaceWanted(rows: List<WantedRow>) { wantedList = rows }
        override fun loadWanted(): List<WantedRow> = wantedList
        override fun insertTrash(row: TrashRow) = Unit
        override fun loadTrash(): List<TrashRow> = emptyList()
        override fun updateTrashState(relPath: String, state: String, restoredAt: String?) = Unit
        override fun deleteTrash(relPath: String) = Unit
        override fun recordListeningEvent(event: ListeningEvent) = Unit
        override fun pendingListeningEvents(limit: Int): List<ListeningEvent> = emptyList()
        override fun markListeningEventsSynced(eventIds: List<String>) = Unit
        override fun loadListeningEvents(sinceMs: Long?, untilMs: Long?): List<ListeningEvent> = emptyList()
        override fun clearListeningEvents() = Unit
        override fun close() = Unit
    }
}
