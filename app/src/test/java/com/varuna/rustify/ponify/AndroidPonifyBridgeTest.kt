package com.varuna.rustify.ponify

import android.content.Context
import android.content.ContextWrapper
import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.bridge.TrackRef
import com.varuna.rustify.player.AudioPlayerState
import com.varuna.rustify.player.PlayerController
import com.varuna.rustify.player.RepeatMode
import com.varuna.rustify.ponify.download.DownloadOutcome
import com.varuna.rustify.ponify.download.PinnedRecipe
import com.varuna.rustify.ponify.download.PonifyDownloadQuality
import com.varuna.rustify.ponify.download.PonifyDownloadScheduler
import com.varuna.rustify.ponify.download.RecipeDto
import com.varuna.rustify.ponify.download.SpotikAudioVerifier
import com.varuna.rustify.ponify.download.SpotikDownloadCanceller
import com.varuna.rustify.ponify.download.SpotikDownloadEngine
import com.varuna.rustify.ponify.download.SpotikDownloadExecutor
import com.varuna.rustify.ponify.download.SpotikDownloadExecutorRegistry
import com.varuna.rustify.ponify.download.SpotikDownloadProgress
import com.varuna.rustify.ponify.download.SpotikDownloadProgressStore
import com.varuna.rustify.ponify.download.SpotikDownloadQueueController
import com.varuna.rustify.ponify.download.SpotikDownloadRunAction
import com.varuna.rustify.ponify.download.SpotikDownloadStateRecord
import com.varuna.rustify.ponify.download.SpotikDownloadStateStore
import com.varuna.rustify.ponify.download.SpotikMediaStoreWriter
import com.varuna.rustify.ponify.download.SpotikPublishOutcome
import com.varuna.rustify.ponify.download.SpotikSourceResolver
import com.varuna.rustify.ponify.download.SpotikWantedStates
import com.varuna.rustify.spotik.core.FieldClock
import com.varuna.rustify.spotik.core.ListeningEvent
import com.varuna.rustify.spotik.core.LocalTrackRow
import com.varuna.rustify.spotik.core.OutboxRow
import com.varuna.rustify.spotik.core.SpotikStore
import com.varuna.rustify.spotik.core.Track
import com.varuna.rustify.spotik.core.TrashRow
import com.varuna.rustify.spotik.core.WantedRow
import com.varuna.rustify.spotik.core.WireOp
import com.varuna.rustify.ui.spotik.PonifyConnectCommandPayload
import com.varuna.rustify.ui.spotik.PonifyConnectController
import com.varuna.rustify.ui.spotik.PonifyConnectTransferPayload
import com.varuna.rustify.ui.spotik.PonifyDownloadItemPhase
import com.varuna.rustify.ui.spotik.PonifyListeningSegment
import com.varuna.rustify.ui.spotik.PonifyMessageCode
import com.varuna.rustify.ui.spotik.PonifyPushStatus
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.lang.reflect.Proxy
import java.util.concurrent.Executors

class AndroidPonifyBridgeTest {

    private class FakeMetaPrefs : PonifyMetaPrefs {
        val map = LinkedHashMap<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putString(key: String, value: String?) {
            if (value == null) map.remove(key) else map[key] = value
        }
    }

    private class FakeVault(override val isAvailable: Boolean = true) : PonifyTokenVault {
        var stored: String? = null
        override fun getToken(): String? = stored
        override fun setToken(token: String) { this.stored = token }
        override fun clearToken() { this.stored = null }
    }

    private class InMemorySpotikFullStore : SpotikStore {
        override val schemaVersion: Int = SpotikStore.CURRENT_SCHEMA_VERSION
        private val meta = LinkedHashMap<String, String>()
        private var trackList: List<Track> = emptyList()
        private var clockList: List<FieldClock> = emptyList()
        private val localMap = LinkedHashMap<String, LocalTrackRow>()
        private var wantedList: List<WantedRow> = emptyList()
        private val events = ArrayList<ListeningEvent>()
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
        override fun recordListeningEvent(event: ListeningEvent) { events += event }
        override fun pendingListeningEvents(limit: Int): List<ListeningEvent> = events.filter { !it.synced }.take(limit)
        override fun markListeningEventsSynced(eventIds: List<String>) {
            val ids = eventIds.toSet()
            val updated = events.map { if (it.eventId in ids) it.copy(synced = true) else it }
            events.clear(); events.addAll(updated)
        }
        override fun loadListeningEvents(sinceMs: Long?, untilMs: Long?): List<ListeningEvent> = events.toList()
        override fun clearListeningEvents() { events.clear() }
        override fun close() = Unit
    }

    @Test
    fun `saveConfig validates HTTPS and deviceId`() = runBlocking {
        val store = InMemorySpotikFullStore()
        val account = AndroidPonifyAccountStore(FakeVault(), FakeMetaPrefs())
        val bridge = AndroidPonifyBridge(
            context = null,
            storeProvider = { store },
            accountStore = account,
            downloadRuntimeProvider = null,
            externalUrlOpener = { true },
            debugBuild = false,
        )

        assertEquals(PonifyMessageCode.INVALID_SERVER_URL, bridge.saveConfig("http://player.r4r1ty.fun", "phone-1")?.code)
        assertEquals(PonifyMessageCode.INVALID_DEVICE_ID, bridge.saveConfig("https://player.r4r1ty.fun", "bad id!")?.code)
        assertNull(bridge.saveConfig("https://player.r4r1ty.fun", "phone-1"))
        assertEquals("https://player.r4r1ty.fun", account.serverUrl)
        assertEquals("phone-1", account.deviceId)
    }

    @Test
    fun `stats toggle records offline segments and clears cleanly`() = runBlocking {
        val store = InMemorySpotikFullStore()
        val account = AndroidPonifyAccountStore(FakeVault(), FakeMetaPrefs())
        val bridge = AndroidPonifyBridge(
            context = null,
            storeProvider = { store },
            accountStore = account,
            downloadRuntimeProvider = null,
            externalUrlOpener = { true },
            debugBuild = true,
        )

        bridge.setStatsEnabled(true)
        assertTrue(bridge.recordListeningSegment(
            PonifyListeningSegment(trackId = "trk_1", title = "Song", artists = listOf("Artist"), listenedMs = 30_000L)
        ))
        assertEquals(1, bridge.statsPendingCount.value)
        assertEquals(1L, bridge.loadStatsSummary().totalPlays)

        bridge.setStatsEnabled(false)
        assertFalse(bridge.recordListeningSegment(
            PonifyListeningSegment(trackId = "trk_2", listenedMs = 30_000L)
        ))
        assertEquals(1, bridge.statsPendingCount.value)

        bridge.clearStats(includeServer = false)
        assertEquals(0, bridge.statsPendingCount.value)
        assertEquals(0L, bridge.loadStatsSummary().totalPlays)
    }

    @Test
    fun `scanner excludes trash paths and builds valid m3u8`() {
        assertFalse(PonifyLocalLibraryScanner.shouldIncludeScannedPath(
            "/data/user/0/fun.r4r1ty.ponify/files/ponify/trash/a.flac",
            "Artist/Album/a.flac",
            "/data/user/0/fun.r4r1ty.ponify/files/ponify/trash",
        ))
        assertFalse(PonifyLocalLibraryScanner.shouldIncludeScannedPath(
            "/storage/emulated/0/Music/Ponify/.trash/a.flac",
            ".trash/a.flac",
            "/data/user/0/fun.r4r1ty.ponify/files/ponify/trash",
        ))
        assertTrue(PonifyLocalLibraryScanner.shouldIncludeScannedPath(
            "/storage/emulated/0/Music/Ponify/Artist/Album/a.flac",
            "Artist/Album/a.flac",
            "/data/user/0/fun.r4r1ty.ponify/files/ponify/trash",
        ))

        val m3u = PonifyLocalLibraryScanner.buildM3u8Content(
            "liked",
            listOf(Track(id = "trk_1", path = "Artist/Album/a.flac", title = "Song", artists = listOf("Artist"), durationMs = 120_000L)),
            mapOf("Artist/Album/a.flac" to LocalTrackRow(
                relPath = "Artist/Album/a.flac",
                trackId = "trk_1",
                absPath = "/storage/emulated/0/Music/Ponify/Artist/Album/a.flac",
                sizeBytes = 1000L,
                mtimeMs = 1000L,
                sha256 = null,
                format = "flac",
                durationMs = 120_000L,
                isrc = null,
                updatedAt = "2026-12-30T00:00:00Z",
                state = "present",
            )),
        )
        assertTrue(m3u.startsWith("#EXTM3U"))
        assertTrue(m3u.contains("#EXTINF:120,Artist - Song"))
    }

    @Test
    fun `exposes unifiedPushStatus flow and retry clamping`() {
        PonifyUnifiedPushManager.setStatusForTest(PonifyPushStatus.REGISTERED)
        val bridge = AndroidPonifyBridge(
            context = null,
            storeProvider = { InMemorySpotikFullStore() },
            accountStore = AndroidPonifyAccountStore(FakeVault(), FakeMetaPrefs()),
            downloadRuntimeProvider = null,
            externalUrlOpener = { true },
            debugBuild = true,
        )
        assertEquals(PonifyPushStatus.REGISTERED, bridge.unifiedPushStatus.value)
        assertFalse(bridge.isConnectSessionActive())
        assertEquals(10L, PonifyAndroidSyncExecutor.clampRetryAfterSeconds(1L))
        assertEquals(3_600L, PonifyAndroidSyncExecutor.clampRetryAfterSeconds(99_999L))
        assertEquals(30L, PonifyAndroidSyncExecutor.clampRetryAfterSeconds(null))
        assertFalse(PonifyRuntime.allowInsecureHttp("http://player.r4r1ty.fun", debugBuild = true))
        assertFalse(PonifyRuntime.allowInsecureHttp("http://127.0.0.1:8787", debugBuild = false))
        assertFalse(PonifyRuntime.allowInsecureHttp("http://localhost:8787", debugBuild = false))
        assertFalse(PonifyRuntime.allowInsecureHttp("http://[::1]:8787", debugBuild = false))
        assertFalse(PonifyRuntime.allowInsecureHttp("http://10.0.2.2:8787", debugBuild = false))
        assertTrue(PonifyRuntime.allowInsecureHttp("http://127.0.0.1:8787", debugBuild = true))
        assertTrue(PonifyRuntime.allowInsecureHttp("http://localhost:8787", debugBuild = true))
        assertTrue(PonifyRuntime.allowInsecureHttp("http://[::1]:8787", debugBuild = true))
        assertTrue(PonifyRuntime.allowInsecureHttp("http://10.0.2.2:8787", debugBuild = true))
    }

    @Test
    fun `dispatchConnectCommand and Transfer switch to mainDispatcher`() = runBlocking {
        val fakeMainExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "fake-main-thread")
        }
        val fakeMainDispatcher = fakeMainExecutor.asCoroutineDispatcher()
        try {
            val observedThreads = ArrayList<String>()
            val stateFlow = MutableStateFlow(AudioPlayerState())
            val player = Proxy.newProxyInstance(
                PlayerController::class.java.classLoader,
                arrayOf(PlayerController::class.java),
            ) { _, method, _ ->
                when (method.name) {
                    "getState" -> stateFlow
                    "play", "pause", "togglePlayPause", "skipToNext", "skipToPrevious",
                    "seekTo", "toggleShuffle", "cycleRepeatMode", "loadPlaylist" -> {
                        observedThreads += Thread.currentThread().name
                        Unit
                    }
                    else -> null
                }
            } as PlayerController
            val bridge = AndroidPonifyBridge(
                context = null,
                storeProvider = { InMemorySpotikFullStore() },
                accountStore = AndroidPonifyAccountStore(FakeVault(), FakeMetaPrefs()),
                downloadRuntimeProvider = null,
                externalUrlOpener = { true },
                debugBuild = true,
                mainDispatcher = fakeMainDispatcher,
            )
            val controller = PonifyConnectController(
                localDeviceName = { "android-test" },
                localDeviceId = { "android-test" },
                manifestTracksProvider = { emptyList() },
                localTracksProvider = { emptyList() },
                onReportTrackMissing = { _, _, _ -> },
                onMissingPrompt = {},
            )

            bridge.dispatchConnectCommand(controller, PonifyConnectCommandPayload(type = "play"), player)
            bridge.dispatchConnectTransfer(controller, PonifyConnectTransferPayload(trackId = "missing_trk"), player)

            assertEquals(2, observedThreads.size)
            assertTrue(observedThreads.all { it.startsWith("fake-main-thread") })
        } finally {
            fakeMainDispatcher.close()
        }
    }

    @Test
    fun `load resolves onDevice by trackId fallback when manifest path is null`() = runBlocking {
        val store = InMemorySpotikFullStore()
        store.replaceState(
            tracks = listOf(Track(id = "trk_e2e", path = null, title = "Ponify E2E Tone", artists = listOf("Ponify Tester"))),
            clocks = emptyList(),
            cursor = 1L,
            initialized = true,
        )
        store.upsertLocalTrack(
            LocalTrackRow(
                relPath = "Ponify Tester/E2E Album/Ponify E2E Tone.wav",
                trackId = "trk_e2e",
                absPath = "/storage/emulated/0/Music/Ponify/Ponify Tester/E2E Album/Ponify E2E Tone.wav",
                sizeBytes = 4096L,
                mtimeMs = 1_700_000_000_000L,
                sha256 = "abc",
                format = "wav",
                durationMs = 5_000L,
                isrc = null,
                updatedAt = "2026-12-30T00:00:00Z",
                state = "present",
            )
        )
        val bridge = AndroidPonifyBridge(
            context = null,
            storeProvider = { store },
            accountStore = AndroidPonifyAccountStore(FakeVault(), FakeMetaPrefs()),
            downloadRuntimeProvider = null,
            externalUrlOpener = { true },
            debugBuild = true,
        )
        val status = bridge.load()
        assertEquals(1, status.tracks.size)
        assertTrue(status.tracks.first().onDevice)
        assertEquals("Ponify Tester/E2E Album/Ponify E2E Tone.wav", status.tracks.first().relPath)
    }

    @Test
    fun `load populates playbackUri from download state and localPath fallback and builds TrackRef Local`() = runBlocking {
        val store = InMemorySpotikFullStore()
        store.replaceState(
            tracks = listOf(
                Track(
                    id = "trk_content",
                    path = "Artist/Album/One.flac",
                    title = "One",
                    artists = listOf("Artist"),
                    album = "Album",
                    artworkUrl = "https://cdn.example/one.jpg",
                ),
                Track(
                    id = "trk_file",
                    path = "Artist/Album/Two.flac",
                    title = "Two",
                    artists = listOf("Artist"),
                    album = "Album",
                ),
            ),
            clocks = emptyList(),
            cursor = 1L,
            initialized = true,
        )
        store.upsertLocalTrack(
            LocalTrackRow(
                relPath = "Artist/Album/One.flac",
                trackId = "trk_content",
                absPath = "/storage/emulated/0/Music/Ponify/Artist/Album/One.flac",
                sizeBytes = 100L,
                mtimeMs = 1L,
                sha256 = "a",
                format = "flac",
                durationMs = 1000L,
                isrc = null,
                updatedAt = "2026-12-30T00:00:00Z",
                state = "present",
            ),
        )
        store.upsertLocalTrack(
            LocalTrackRow(
                relPath = "Artist/Album/Two.flac",
                trackId = "trk_file",
                absPath = "/storage/emulated/0/Music/Ponify/Artist/Album/Two.flac",
                sizeBytes = 100L,
                mtimeMs = 1L,
                sha256 = "b",
                format = "flac",
                durationMs = 1000L,
                isrc = null,
                updatedAt = "2026-12-30T00:00:00Z",
                state = "present",
            ),
        )
        SpotikDownloadStateStore.save(
            store,
            SpotikDownloadStateRecord(
                trackId = "trk_content",
                localUri = "content://media/external/audio/media/77",
            ),
        )
        val bridge = AndroidPonifyBridge(
            context = null,
            storeProvider = { store },
            accountStore = AndroidPonifyAccountStore(FakeVault(), FakeMetaPrefs()),
            downloadRuntimeProvider = null,
            externalUrlOpener = { true },
            debugBuild = true,
        )

        val status = bridge.load()
        val first = status.tracks.first { it.id == "trk_content" }
        val second = status.tracks.first { it.id == "trk_file" }
        assertEquals("content://media/external/audio/media/77", first.playbackUri)
        assertEquals("file:/storage/emulated/0/Music/Ponify/Artist/Album/Two.flac", second.playbackUri)

        val fullTracks = bridge.cachedLocalFullTracks()
        val fullFirst = fullTracks.first { it.name == "One" }
        assertEquals(TrackRef.Local("content://media/external/audio/media/77").raw, fullFirst.id)
        assertEquals("https://cdn.example/one.jpg", fullFirst.externalUri)
        assertEquals("https://cdn.example/one.jpg", fullFirst.album?.images?.firstOrNull()?.url)
    }

    @Test
    fun `finished tracker sets finishedAt on transition from running and resets on restart`() {
        var now = 1000L
        val tracker = SpotikDownloadFinishedTracker(nowMs = { now })
        assertNull(tracker.update(running = false, completed = false))

        now = 2000L
        assertNull(tracker.update(running = true, completed = false))

        now = 3000L
        assertEquals(3000L, tracker.update(running = false, completed = true))

        now = 4000L
        assertEquals(3000L, tracker.update(running = false, completed = true))

        now = 5000L
        assertNull(tracker.update(running = true, completed = false))
    }

    @Test
    fun `buildPonifyDownloadItems maps sources sorts phases and caps at 150`() {
        val wanted = buildList {
            add(WantedRow("done_1", "done.flac", SpotikWantedStates.DONE, """{"type":"youtube"}""", 1, lastError = null))
            add(WantedRow("fail_1", "fail.flac", SpotikWantedStates.FAILED, """{"type":"http","quality":"flac"}""", 2, lastError = "network_error"))
            add(WantedRow("active_1", "active.flac", SpotikWantedStates.DOWNLOADING, """{"type":"torrent","quality":"flac"}""", 0, lastError = null))
            repeat(160) { i ->
                add(WantedRow("q_$i", "q_$i.flac", SpotikWantedStates.PENDING, """{"type":"youtube"}""", 0, lastError = null))
            }
        }
        val progress = mapOf(
            "active_1" to SpotikDownloadProgress(
                phase = SpotikWantedStates.DOWNLOADING,
                downloaded = 512L,
                total = 1024L,
                artist = "Artist",
                title = "Active Song",
                source = "Torrent · FLAC",
                speedBytesPerSec = 256_000L,
                etaSeconds = 14L,
            ),
        )
        val tracks = mapOf(
            "fail_1" to Track(id = "fail_1", title = "Failed Song", artists = listOf("Bad Artist")),
        )

        val items = buildPonifyDownloadItems(wanted = wanted, progressMap = progress, tracksById = tracks)
        assertEquals(150, items.size)
        assertEquals("active_1", items.first().trackId)
        assertEquals(PonifyDownloadItemPhase.DOWNLOADING, items.first().phase)
        assertEquals("Torrent · FLAC", items.first().source)
        assertEquals(0.5f, items.first().progress)
        assertEquals(256_000L, items.first().speedBytesPerSec)
        assertEquals(14L, items.first().etaSeconds)

        val failedItem = items.first { it.trackId == "fail_1" }
        assertEquals(PonifyDownloadItemPhase.FAILED, failedItem.phase)
        assertEquals("HTTP · FLAC", failedItem.source)
        assertEquals("network_error", failedItem.error)
    }

    @Test
    fun `progressStore notifyWantedChanged increments revision`() {
        val store = SpotikDownloadProgressStore()
        assertEquals(0L, store.revision.value)
        store.notifyWantedChanged()
        assertEquals(1L, store.revision.value)
        store.notifyWantedChanged()
        assertEquals(2L, store.revision.value)
    }

    @Test
    fun `engine resetStaleActiveToPending resets active states and preserves done`() = runBlocking {
        val store = InMemorySpotikFullStore()
        val recipeJson = """{"type":"http","url":"https://example.com/a.flac"}"""
        store.replaceWanted(
            listOf(
                WantedRow("t_dl", "a.flac", SpotikWantedStates.DOWNLOADING, recipeJson, 0, lastError = null),
                WantedRow("t_sr", "b.flac", SpotikWantedStates.SEARCHING, recipeJson, 0, lastError = null),
                WantedRow("t_vf", "c.flac", SpotikWantedStates.VERIFYING, recipeJson, 0, lastError = null),
                WantedRow("t_im", "d.flac", SpotikWantedStates.IMPORTING, recipeJson, 0, lastError = null),
                WantedRow("t_dn", "e.flac", SpotikWantedStates.DONE, recipeJson, 0, lastError = null),
            ),
        )
        val unusedWriter = object : SpotikMediaStoreWriter {
            override suspend fun cleanupPending() = Unit
            override suspend fun publish(
                track: Track,
                stagingFile: File,
                format: String,
                volumeName: String,
            ): SpotikPublishOutcome = error("unused")
            override suspend fun deleteOwnedTrack(localUri: String?): Boolean = false
        }
        val engine = SpotikDownloadEngine(
            store = store,
            resolver = SpotikSourceResolver(),
            executors = SpotikDownloadExecutorRegistry(emptyMap()),
            verifier = SpotikAudioVerifier(),
            writer = unusedWriter,
        )
        val resetCount = engine.resetStaleActiveToPending()
        assertEquals(4, resetCount)
        val byId = store.loadWanted().associateBy { it.trackId }
        assertEquals(SpotikWantedStates.PENDING, byId["t_dl"]?.state)
        assertEquals(SpotikWantedStates.PENDING, byId["t_sr"]?.state)
        assertEquals(SpotikWantedStates.PENDING, byId["t_vf"]?.state)
        assertEquals(SpotikWantedStates.PENDING, byId["t_im"]?.state)
        assertEquals(SpotikWantedStates.DONE, byId["t_dn"]?.state)
    }

    @Test
    fun `engine processTrack marks failed on LinkageError throwable`() = runBlocking {
        val store = InMemorySpotikFullStore()
        val recipeJson = """{"type":"http","url":"https://example.com/a.flac"}"""
        val track = Track(
            id = "trk_err",
            title = "Crash Track",
            artists = listOf("Artist"),
            source = buildJsonObject {
                put("type", "http")
                put("url", "https://example.com/a.flac")
            },
        )
        store.replaceState(listOf(track), emptyList(), 1L, true)
        store.replaceWanted(
            listOf(
                WantedRow(
                    trackId = track.id,
                    relPath = "Artist/Crash.flac",
                    state = SpotikWantedStates.DOWNLOADING,
                    recipeJson = recipeJson,
                    attempts = 0,
                    lastError = null,
                ),
            ),
        )
        val progressStore = SpotikDownloadProgressStore()
        val throwingExecutor = object : SpotikDownloadExecutor {
            override val type: String = "http"

            override suspend fun download(
                jobId: String,
                recipe: RecipeDto,
                pinned: PinnedRecipe?,
                targetDir: File,
                onProgress: (Long, Long?) -> Unit,
            ): DownloadOutcome {
                throw LinkageError("native lib missing")
            }

            override fun cancel(jobId: String) = Unit
        }
        val engine = SpotikDownloadEngine(
            store = store,
            resolver = SpotikSourceResolver(),
            executors = SpotikDownloadExecutorRegistry(mapOf("http" to throwingExecutor)),
            verifier = SpotikAudioVerifier(),
            writer = object : SpotikMediaStoreWriter {
                override suspend fun cleanupPending() = Unit
                override suspend fun publish(
                    track: Track,
                    stagingFile: File,
                    format: String,
                    volumeName: String,
                ): SpotikPublishOutcome = error("unused")
                override suspend fun deleteOwnedTrack(localUri: String?): Boolean = false
            },
            progressStore = progressStore,
        ).apply {
            stagingRoot = File(System.getProperty("java.io.tmpdir"), "ponify-test-staging-${track.id}")
        }

        val result = engine.processTrack(track.id)
        assertEquals(SpotikDownloadRunAction.FAILED, result.action)
        assertEquals(SpotikWantedStates.FAILED, result.status)
        val row = store.loadWanted().first { it.trackId == track.id }
        assertEquals(SpotikWantedStates.FAILED, row.state)
        assertTrue(progressStore.revision.value > 0L)
    }

    @Test
    fun `scheduler cancelAll cancels active tracks removes non-done rows and bumps revision`() = runBlocking {
        val store = InMemorySpotikFullStore()
        val recipeJson = """{"type":"http","url":"https://example.com/a.flac"}"""
        store.replaceWanted(
            listOf(
                WantedRow("t_active", "a.flac", SpotikWantedStates.DOWNLOADING, recipeJson, 0, lastError = null),
                WantedRow("t_pending", "b.flac", SpotikWantedStates.PENDING, recipeJson, 0, lastError = null),
                WantedRow("t_failed", "c.flac", SpotikWantedStates.FAILED, recipeJson, 1, lastError = "err"),
                WantedRow("t_done", "d.flac", SpotikWantedStates.DONE, recipeJson, 0, lastError = null),
            ),
        )
        val progressStore = SpotikDownloadProgressStore()
        val cancelledIds = mutableListOf<String>()
        val fakeCanceller = object : SpotikDownloadCanceller {
            override fun cancelActive(trackId: String): Boolean {
                cancelledIds += trackId
                return true
            }
            override fun clearCancellation(trackId: String) = Unit
            override fun setTrackQuality(trackId: String, quality: PonifyDownloadQuality) = Unit
            override fun activeCount(): Int = 0
        }
        val fakeContext = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
        }
        val scheduler = PonifyDownloadScheduler(
            context = fakeContext,
            store = store,
            libraryMutex = Mutex(),
            progressStore = progressStore,
            queueController = SpotikDownloadQueueController(),
            canceller = fakeCanceller,
        )

        scheduler.cancelAll()

        assertEquals(listOf("t_active"), cancelledIds)
        val remaining = store.loadWanted()
        assertEquals(1, remaining.size)
        assertEquals("t_done", remaining.first().trackId)
        assertTrue(progressStore.revision.value > 0L)
    }
}
