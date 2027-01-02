package com.varuna.rustify.ui.spotik

import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.bridge.LyricsResult
import com.varuna.rustify.bridge.SimpleArtist
import com.varuna.rustify.player.AbRepeat
import com.varuna.rustify.player.AudioPlayerState
import com.varuna.rustify.player.PlaybackContext
import com.varuna.rustify.player.PlayerController
import com.varuna.rustify.player.PlayerFeature
import com.varuna.rustify.player.RepeatMode
import com.varuna.rustify.player.SavedQueues
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakePlayerController(initialQueue: List<FullTrack> = emptyList()) : PlayerController {
    override val state = MutableStateFlow(AudioPlayerState(queue = initialQueue))
    override val preloadedLyrics: StateFlow<LyricsResult?> = MutableStateFlow(null)
    override val preloadedLyricsTrackId: String? = null
    override val resumedAt: StateFlow<Pair<String, Long>?> = MutableStateFlow(null)
    override val abRepeat: StateFlow<AbRepeat> = MutableStateFlow(AbRepeat())
    override val savedQueues: StateFlow<List<SavedQueues.SavedQueue>> = MutableStateFlow(emptyList())
    override val activeSavedQueue: StateFlow<String?> = MutableStateFlow(null)
    override val sleepTracks: StateFlow<Int> = MutableStateFlow(0)
    override val sleepTimer: StateFlow<Long?> = MutableStateFlow(null)
    override val isWebPlayerMode: Boolean = false

    val calls = ArrayList<String>()
    var lastLoadedIds: List<String> = emptyList()
    var lastLoadedIndex: Int = -1
    var lastStartPosMs: Long = -1L

    override fun can(feature: PlayerFeature): Boolean = false
    override fun loadPlaylist(
        tracks: List<FullTrack>,
        initialIndex: Int,
        keepShuffle: Boolean,
        context: PlaybackContext?,
        startPositionMs: Long,
    ) {
        calls += "loadPlaylist:$initialIndex:$startPositionMs"
        lastLoadedIds = tracks.mapNotNull { it.id }
        lastLoadedIndex = initialIndex
        lastStartPosMs = startPositionMs
        state.value = state.value.copy(
            queue = tracks,
            currentTrack = tracks.getOrNull(initialIndex),
            isPlaying = true,
            positionMs = startPositionMs,
        )
    }

    override fun loadAndPlay(track: FullTrack) { calls += "loadAndPlay:${track.id}" }
    override fun shufflePlay(tracks: List<FullTrack>, context: PlaybackContext?) {}
    override fun playPreview(track: FullTrack, youtubeVideoId: String) {}
    override fun playSample(track: FullTrack, startMs: Long) {}
    override fun endSample() {}
    override fun playSpecificTrackInQueue(trackId: String, youtubeId: String?, queueIndex: Int?) {
        calls += "skipToIndex:$queueIndex:$trackId"
    }
    override fun retryCurrentTrack(youtubeId: String?, fallbackTrackId: String?, isAutoRetry: Boolean) {}
    override fun play() { calls += "play" }
    override fun pause(immediate: Boolean) { calls += "pause:$immediate"; state.value = state.value.copy(isPlaying = false) }
    override fun togglePlayPause() { calls += "toggle" }
    override fun seekTo(positionMs: Long) { calls += "seek:$positionMs" }
    override fun skipToNext() { calls += "next" }
    override fun skipToPrevious() { calls += "prev" }
    override fun cyclePlaybackMode() { calls += "cycleMode" }
    override fun toggleShuffle() { calls += "shuffle" }
    override fun setShuffle(enabled: Boolean) { calls += "setShuffle:$enabled"; state.value = state.value.copy(isShuffle = enabled) }
    override fun cycleRepeatMode() { calls += "repeat" }
    override fun setRepeatMode(mode: RepeatMode) {
        calls += "setRepeat:${mode.wire()}"
        state.value = state.value.copy(repeatMode = mode, isRepeat = mode != RepeatMode.OFF)
    }
    override val canControlVolume: Boolean = true
    override fun setVolume(volume: Float) { calls += "volume:$volume"; state.value = state.value.copy(volume = volume) }
    override fun applyPlaybackSpeed() {}
    override fun currentQueuePosition(st: AudioPlayerState): Int = 0
    override fun enqueue(track: FullTrack) { calls += "enqueue:${track.id}" }
    override fun enqueueAll(tracks: List<FullTrack>) {}
    override fun moveQueueItem(fromIndex: Int, toIndex: Int) {}
    override fun removeFromQueue(index: Int) {}
    override fun undoRemoval() {}
    override fun removeCachedStreamUrl(trackId: String) {}
    override fun replaceQueuePreservingCurrent(tracks: List<FullTrack>, keepPlayingId: String?, playOrder: List<FullTrack>?) {}
    override fun replaceAutoQueueAfterCurrent(tracks: List<FullTrack>) {}
    override fun chooseRecording(trackId: String, youtubeId: String) {}
    override fun clearRecording(trackId: String) {}
    override fun startOver() {}
    override fun dismissResumed() {}
    override fun pressAbRepeat() {}
    override fun refreshSavedQueues() {}
    override fun saveQueueAs(name: String, defaultPrefix: String) {}
    override fun switchToSavedQueue(name: String) {}
    override fun deleteSavedQueue(name: String) {}
    override fun setSleepTimer(minutes: Int) {}
    override fun setSleepAfterTracks(songs: Int) {}
    override fun switchToVideoStream(videoUrl: String, audioUrl: String?) {}
    override fun switchToAudioStream() {}
    override fun setWebPlayerMode(enabled: Boolean) {}
    override fun saveNow() {}
}

class PonifyConnectControllerTest {
    private fun fullTrack(id: String, name: String, artist: String = "Artist") = FullTrack(
        id = id,
        name = name,
        artists = listOf(SimpleArtist(name = artist)),
        durationMs = 180_000,
    )

    private fun manifestTrack(id: String, title: String, onDevice: Boolean, artist: String = "Artist") = PonifyTrackInfo(
        id = id,
        title = title,
        artists = listOf(artist),
        album = "Album",
        albumKey = "$artist|Album",
        addedAt = null,
        topRank = null,
        contexts = emptyList(),
        relPath = "$id.flac",
        localPath = if (onDevice) "/music/$id.flac" else null,
        durationMs = 180_000,
        onDevice = onDevice,
        isLiked = false,
    )

    @Test
    fun transferPresentTrackPlaysAtRequestedPosition() = runBlocking {
        val local = listOf(fullTrack("t1", "Song 1"), fullTrack("t2", "Song 2"))
        val manifest = listOf(manifestTrack("t1", "Song 1", true), manifestTrack("t2", "Song 2", true))
        val reported = ArrayList<Triple<String, String, String?>>()
        var prompt: PonifyMissingTrackPrompt? = null
        val player = FakePlayerController(local)
        val controller = PonifyConnectController(
            localDeviceName = { "Linux PC" },
            localDeviceId = { "linux-1" },
            manifestTracksProvider = { manifest },
            localTracksProvider = { local },
            onReportTrackMissing = { id, title, next -> reported += Triple(id, title, next) },
            onMissingPrompt = { prompt = it },
        )

        val res = controller.handleTransfer(
            PonifyConnectTransferPayload(
                trackId = "t2",
                positionMs = 45_000L,
                isPlaying = true,
                queueTrackIds = listOf("t1", "t2"),
                queueIndex = 1,
            ),
            player,
        )

        assertTrue(res is PonifyTransferResolution.PlayTrack)
        assertEquals(listOf("t1", "t2"), player.lastLoadedIds)
        assertEquals(1, player.lastLoadedIndex)
        assertEquals(45_000L, player.lastStartPosMs)
        assertTrue(reported.isEmpty())
        assertNull(prompt)
    }

    @Test
    fun transferMissingTrackSkipsToNextLocalReportsAndRaisesPrompt() = runBlocking {
        val local = listOf(fullTrack("t2", "Song 2"))
        val manifest = listOf(
            manifestTrack("t1", "Missing Song", onDevice = false),
            manifestTrack("t2", "Song 2", onDevice = true),
        )
        val reported = ArrayList<Triple<String, String, String?>>()
        var prompt: PonifyMissingTrackPrompt? = null
        val player = FakePlayerController(local)
        val controller = PonifyConnectController(
            localDeviceName = { "Pixel 9" },
            localDeviceId = { "android-1" },
            manifestTracksProvider = { manifest },
            localTracksProvider = { local },
            onReportTrackMissing = { id, title, next -> reported += Triple(id, title, next) },
            onMissingPrompt = { prompt = it },
        )

        val res = controller.handleTransfer(
            PonifyConnectTransferPayload(
                trackId = "t1",
                positionMs = 12_000L,
                isPlaying = true,
                queueTrackIds = listOf("t1", "t2"),
                queueIndex = 0,
            ),
            player,
        )

        assertTrue(res is PonifyTransferResolution.MissingAndSkipped)
        assertEquals(listOf("t2"), player.lastLoadedIds)
        assertEquals(0, player.lastLoadedIndex)
        assertEquals(listOf(Triple<String, String, String?>("t1", "Missing Song", "t2")), reported)
        assertNotNull(prompt)
        assertEquals("t1", prompt.trackId)
        assertEquals("Missing Song", prompt.title)
        assertEquals("Pixel 9", prompt.deviceName)
        assertEquals("t2", prompt.skippedToTrackId)
        assertFalse(prompt.fromRemote)
    }

    @Test
    fun transferMissingTrackWithNoLocalTracksPausesAndReports() = runBlocking {
        val manifest = listOf(manifestTrack("t1", "Only Missing", onDevice = false))
        val reported = ArrayList<Triple<String, String, String?>>()
        var prompt: PonifyMissingTrackPrompt? = null
        val player = FakePlayerController(emptyList())
        val controller = PonifyConnectController(
            localDeviceName = { "Linux PC" },
            localDeviceId = { "linux-1" },
            manifestTracksProvider = { manifest },
            localTracksProvider = { emptyList() },
            onReportTrackMissing = { id, title, next -> reported += Triple(id, title, next) },
            onMissingPrompt = { prompt = it },
        )

        controller.handleTransfer(
            PonifyConnectTransferPayload(trackId = "t1", queueTrackIds = listOf("t1")),
            player,
        )

        assertTrue("pause:true" in player.calls)
        assertEquals(listOf(Triple<String, String, String?>("t1", "Only Missing", null)), reported)
        assertNotNull(prompt)
        assertNull(prompt.skippedToTrackId)
    }

    @Test
    fun remoteCommandsAndRemoteMissingEventAreHandled() = runBlocking {
        val manifest = listOf(manifestTrack("t9", "Remote Missing", onDevice = false))
        var prompt: PonifyMissingTrackPrompt? = null
        val player = FakePlayerController(emptyList())
        val controller = PonifyConnectController(
            localDeviceName = { "Linux PC" },
            localDeviceId = { "linux-1" },
            manifestTracksProvider = { manifest },
            localTracksProvider = { emptyList() },
            onReportTrackMissing = { _, _, _ -> },
            onMissingPrompt = { prompt = it },
        )

        controller.handleCommand(PonifyConnectCommandPayload("play"), player)
        controller.handleCommand(PonifyConnectCommandPayload("pause"), player)
        controller.handleCommand(PonifyConnectCommandPayload("toggle"), player)
        controller.handleCommand(PonifyConnectCommandPayload("next"), player)
        controller.handleCommand(PonifyConnectCommandPayload("prev"), player)
        controller.handleCommand(PonifyConnectCommandPayload("seek", payloadJson = """{"position_ms":12345}"""), player)
        controller.handleCommand(PonifyConnectCommandPayload("shuffle"), player)
        controller.handleCommand(PonifyConnectCommandPayload("repeat"), player)

        assertEquals(
            listOf("play", "pause:false", "toggle", "next", "prev", "seek:12345", "shuffle", "repeat"),
            player.calls,
        )

        controller.handleRemoteTrackMissing(
            trackId = "t9",
            title = null,
            fromDeviceId = "android-1",
            fromDeviceName = "Phone",
            skippedToTrackId = "t10",
        )
        assertNotNull(prompt)
        assertTrue(prompt.fromRemote)
        assertEquals("Remote Missing", prompt.title)
        assertEquals("Phone", prompt.deviceName)
    }

    @Test
    fun resolveManifestTrackIdAndFallbackMatchWorkCorrectly() {
        val manifest = listOf(
            manifestTrack("trk_100", "Track One (Remastered 2021)", onDevice = true, artist = "Daft Punk").copy(
                localPath = "/music/daft/one.flac",
                playbackUri = "file:///music/daft/one.flac",
            ),
            manifestTrack("trk_200", "Second Song", onDevice = true, artist = "Кино").copy(
                localPath = "/music/kino/second.flac",
                playbackUri = "file:///music/kino/second.flac",
            ),
        )
        // 1) Already trk_*
        assertEquals("trk_direct", PonifyConnectController.resolveManifestTrackId(fullTrack("trk_direct", "X"), manifest))
        // 2) local:<playbackUri>
        assertEquals(
            "trk_100",
            PonifyConnectController.resolveManifestTrackId(
                fullTrack("local:file:///music/daft/one.flac", "Something Else"),
                manifest,
            ),
        )
        // 2b) local:<localPath>
        assertEquals(
            "trk_200",
            PonifyConnectController.resolveManifestTrackId(
                fullTrack("local:/music/kino/second.flac", "Other"),
                manifest,
            ),
        )
        // 3) Normalized title + primary artist
        assertEquals(
            "trk_100",
            PonifyConnectController.resolveManifestTrackId(
                fullTrack("local:unknown.mp3", "Track One (feat. Someone)", "Daft Punk"),
                manifest,
            ),
        )
        // 4) Fallback to original id
        assertEquals(
            "unknown_id",
            PonifyConnectController.resolveManifestTrackId(
                fullTrack("unknown_id", "No Match At All", "Unknown"),
                manifest,
            ),
        )

        // Fallback resolveLocalPlayable via PonifyConnectPlaybackState title+artists
        val locals = listOf(fullTrack("local:file:///music/daft/one.flac", "Track One", "Daft Punk"))
        val controller = PonifyConnectController(
            localDeviceName = { "Linux PC" },
            localDeviceId = { "lnx_12345678" },
            manifestTracksProvider = { manifest },
            localTracksProvider = { locals },
            onReportTrackMissing = { _, _, _ -> },
            onMissingPrompt = { },
        )
        val found = controller.resolveLocalPlayable(
            trackId = "trk_nonexistent",
            fallbackState = PonifyConnectPlaybackState(
                trackId = "trk_nonexistent",
                title = "Track One",
                artists = listOf("Daft Punk"),
            ),
        )
        assertNotNull(found)
        assertEquals("local:file:///music/daft/one.flac", found.id)
    }

    @Test
    fun deviceIdentityFormatsNameAndPersistsId() {
        assertEquals("Samsung SM-S928B", formatPonifyDeviceName("Samsung", "SM-S928B", "Android"))
        assertEquals("Google Pixel 9", formatPonifyDeviceName("Google", "Google Pixel 9", "Android"))
        assertEquals("Android", formatPonifyDeviceName("", "", "Android"))

        val store = HashMap<String, String>()
        val first = resolveOrPersistDeviceId("lnx", { store[it] }, { k, v -> store[k] = v }, { "ab12cd34" })
        val second = resolveOrPersistDeviceId("lnx", { store[it] }, { k, v -> store[k] = v }, { "ffffffff" })
        assertEquals("lnx_ab12cd34", first)
        assertEquals("lnx_ab12cd34", second)
    }

    @Test
    fun connectV2CommandsExecuteAndTriggerCallbacks() = runBlocking {
        val local = listOf(fullTrack("t1", "Song 1"), fullTrack("t2", "Song 2"))
        val manifest = listOf(
            manifestTrack("t1", "Song 1", onDevice = true),
            manifestTrack("t2", "Song 2", onDevice = true),
            manifestTrack("t_missing", "Missing Song", onDevice = false),
        )
        val reported = ArrayList<Triple<String, String, String?>>()
        val downloaded = ArrayList<String>()
        var mutated = 0
        val player = FakePlayerController(local)
        val controller = PonifyConnectController(
            localDeviceName = { "Linux PC" },
            localDeviceId = { "linux-1" },
            manifestTracksProvider = { manifest },
            localTracksProvider = { local },
            onReportTrackMissing = { id, title, next -> reported += Triple(id, title, next) },
            onMissingPrompt = {},
            onDownloadTrack = { downloaded += it },
            onStateMutated = { mutated++ },
        )

        controller.handleCommand(PonifyConnectCommandPayload("pause", payloadJson = """{"immediate":true}"""), player)
        controller.handleCommand(PonifyConnectCommandPayload("volume", payloadJson = """{"level":0.6}"""), player)
        controller.handleCommand(PonifyConnectCommandPayload("volume", payloadJson = """{"volume":1.5}"""), player)
        controller.handleCommand(PonifyConnectCommandPayload("set_shuffle", payloadJson = """{"enabled":true}"""), player)
        controller.handleCommand(PonifyConnectCommandPayload("set_repeat", payloadJson = """{"mode":"all"}"""), player)
        controller.handleCommand(PonifyConnectCommandPayload("set_repeat", payloadJson = """{"mode":"one"}"""), player)
        controller.handleCommand(PonifyConnectCommandPayload("set_repeat", payloadJson = """{"mode":"off"}"""), player)
        controller.handleCommand(PonifyConnectCommandPayload("add_to_queue", payloadJson = """{"track_id":"t2"}"""), player)
        controller.handleCommand(PonifyConnectCommandPayload("add_to_queue", payloadJson = """{"track_id":"t_missing"}"""), player)
        controller.handleCommand(PonifyConnectCommandPayload("skip_to_index", payloadJson = """{"index":1}"""), player)
        controller.handleCommand(PonifyConnectCommandPayload("skip_to_index", payloadJson = """{"index":99}"""), player)
        controller.handleCommand(PonifyConnectCommandPayload("download_track", payloadJson = """{"track_id":"t_missing"}"""), player)
        controller.handleCommand(PonifyConnectCommandPayload("unknown_cmd"), player)

        assertEquals(
            listOf(
                "pause:true",
                "volume:0.6",
                "volume:1.0",
                "setShuffle:true",
                "setRepeat:all",
                "setRepeat:one",
                "setRepeat:off",
                "enqueue:t2",
                "skipToIndex:1:t2",
            ),
            player.calls,
        )
        assertEquals(listOf(Triple<String, String, String?>("t_missing", "Missing Song", null)), reported)
        assertEquals(listOf("t_missing"), downloaded)
        assertEquals(10, mutated)
    }

    @Test
    fun remotePositionInterpolationHonorsPlayPauseClampAndOptimisticSeek() {
        assertEquals(0L, computeInterpolatedRemotePositionMs(null, nowElapsedMs = 1_000L))

        val playing = PonifyRemoteSession(
            targetDeviceId = "dev_2",
            targetDeviceName = "Phone",
            state = PonifyConnectPlaybackState(trackId = "t1", positionMs = 10_000L, durationMs = 20_000L, isPlaying = true),
            receivedAtElapsedMs = 1_000L,
        )
        assertEquals(12_500L, computeInterpolatedRemotePositionMs(playing, nowElapsedMs = 3_500L))
        assertEquals(20_000L, computeInterpolatedRemotePositionMs(playing, nowElapsedMs = 50_000L))
        assertEquals(10_000L, computeInterpolatedRemotePositionMs(playing, nowElapsedMs = 500L))

        val paused = playing.copy(state = playing.state.copy(isPlaying = false))
        assertEquals(10_000L, computeInterpolatedRemotePositionMs(paused, nowElapsedMs = 5_000L))

        val seeking = playing.copy(optimisticSeekMs = 15_000L, optimisticSeekUntilElapsedMs = 2_500L)
        assertEquals(15_000L, computeInterpolatedRemotePositionMs(seeking, nowElapsedMs = 2_000L))
        assertEquals(12_000L, computeInterpolatedRemotePositionMs(seeking, nowElapsedMs = 3_000L))
    }

    @Test
    fun remoteSessionReducersRespectLocalEpochOfflineAndOptimisticSeek() {
        val remoteState = PonifyConnectPlaybackState(
            trackId = "t1",
            title = "Track 1",
            positionMs = 12_000L,
            durationMs = 60_000L,
            isPlaying = true,
            volume = 0.7,
            canVolume = true,
        )
        val pc = PonifyConnectDevice(
            deviceId = "pc-1",
            deviceName = "Linux PC",
            platform = "linux",
            status = "online",
            isActive = true,
            playbackState = remoteState,
        )
        // Active remote online device creates a remote session
        val session1 = reduceRemoteSessionFromDevices(
            current = null,
            devices = listOf(pc),
            activeDeviceId = "pc-1",
            localDeviceId = "phone-1",
            activeEpoch = 5L,
            nowElapsedMs = 1_000L,
        )
        assertNotNull(session1)
        assertEquals("pc-1", session1.targetDeviceId)
        assertEquals(5L, session1.activeEpoch)

        // Older epoch must not roll back
        val ignored = reduceRemoteSessionFromDevices(
            current = session1,
            devices = emptyList(),
            activeDeviceId = "phone-1",
            localDeviceId = "phone-1",
            activeEpoch = 4L,
            nowElapsedMs = 1_100L,
        )
        assertEquals(session1, ignored)

        // Optimistic seek is preserved across StateUpdated during the window
        val seeking = session1.withOptimisticSeek(40_000L, nowElapsedMs = 1_200L, windowMs = 1_500L)
        val updated = reduceRemoteSessionFromState(
            current = seeking,
            devices = listOf(pc),
            eventDeviceId = "pc-1",
            eventIsActive = true,
            eventActiveDeviceId = "pc-1",
            state = remoteState.copy(positionMs = 13_000L),
            localDeviceId = "phone-1",
            activeEpoch = 5L,
            nowElapsedMs = 2_000L,
        )
        assertNotNull(updated)
        assertEquals(40_000L, updated.optimisticSeekMs)

        // Remote device going offline clears session
        val clearedOffline = reduceRemoteSessionFromDevices(
            current = updated,
            devices = listOf(pc.copy(status = "offline")),
            activeDeviceId = "pc-1",
            localDeviceId = "phone-1",
            activeEpoch = 6L,
            nowElapsedMs = 3_000L,
        )
        assertNull(clearedOffline)

        // Active becoming local clears session
        val clearedLocal = reduceRemoteSessionFromDevices(
            current = session1,
            devices = listOf(pc.copy(isActive = false)),
            activeDeviceId = "phone-1",
            localDeviceId = "phone-1",
            activeEpoch = 6L,
            nowElapsedMs = 3_000L,
        )
        assertNull(clearedLocal)
    }

    @Test
    fun statePushTrackerAndPlayTrackPayloadBehaveCorrectly() = runBlocking {
        val tracker = PonifyStatePushTracker()
        val base = AudioPlayerState(isPlaying = true, positionMs = 10_000L, volume = 0.8f, repeatMode = RepeatMode.OFF)
        assertTrue(tracker.shouldPush("t1", base, queueSignature = 1, nowElapsedMs = 1_000L))
        // Small tick and tiny volume delta (< 0.02f) must not push
        assertFalse(tracker.shouldPush("t1", base.copy(positionMs = 12_000L, volume = 0.81f), queueSignature = 1, nowElapsedMs = 3_000L))
        // Volume change >= 0.02f pushes
        assertTrue(tracker.shouldPush("t1", base.copy(positionMs = 12_000L, volume = 0.83f), queueSignature = 1, nowElapsedMs = 3_000L))
        // Seek jump > 1500ms pushes
        assertTrue(tracker.shouldPush("t1", base.copy(positionMs = 15_000L), queueSignature = 1, nowElapsedMs = 2_000L))
        // Pause pushes
        assertTrue(tracker.shouldPush("t1", base.copy(isPlaying = false, positionMs = 11_000L), queueSignature = 1, nowElapsedMs = 2_000L))

        // play_track command honors queue_track_ids and queue_index, preempted pause skips onStateMutated
        val local = listOf(fullTrack("t1", "Song 1"), fullTrack("t2", "Song 2"), fullTrack("t3", "Song 3"))
        val manifest = local.map { manifestTrack(it.id!!, it.name, onDevice = true) }
        var mutated = 0
        val player = FakePlayerController(emptyList())
        val controller = PonifyConnectController(
            localDeviceName = { "PC" },
            localDeviceId = { "pc-1" },
            manifestTracksProvider = { manifest },
            localTracksProvider = { local },
            onReportTrackMissing = { _, _, _ -> },
            onMissingPrompt = {},
            onStateMutated = { mutated++ },
        )
        val payload = buildPlayTrackCommandPayload("t2", listOf("t1", "t2", "t3"), queueIndex = 1)
        controller.handleCommand(PonifyConnectCommandPayload("play_track", payloadJson = payload), player)
        assertEquals(listOf("t1", "t2", "t3"), player.lastLoadedIds)
        assertEquals(1, player.lastLoadedIndex)
        val mutatedAfterPlay = mutated
        controller.handleCommand(PonifyConnectCommandPayload("pause", payloadJson = """{"reason":"preempted"}"""), player)
        assertTrue("pause:true" in player.calls)
        assertEquals(mutatedAfterPlay, mutated)
    }

    @Test
    fun defaultPlayTrackSmartPreservesTargetIndexAcrossMissingTracks() {
        val tracks = listOf(
            manifestTrack("t_missing_1", "Missing 1", onDevice = false),
            manifestTrack("t_local_1", "Local 1", onDevice = true),
            manifestTrack("t_missing_2", "Missing 2", onDevice = false),
            manifestTrack("t_local_2", "Local 2", onDevice = true),
        )
        val player = FakePlayerController()
        EmptyPonifyBridge.playTrackSmart(tracks, startIndex = 3, manifestTracks = tracks, player = player)
        assertEquals(1, player.lastLoadedIndex)
        assertEquals(listOf("local:file:///music/t_local_1.flac", "local:file:///music/t_local_2.flac"), player.lastLoadedIds)
    }
}
