package com.varuna.rustify.ui.spotik

import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.bridge.SimpleArtist
import com.varuna.rustify.player.AudioPlayerState
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PonifyPlaybackStatsObserverTest {
    private fun fullTrack(id: String, name: String, artist: String = "Artist", durationMs: Int = 120_000) = FullTrack(
        id = id,
        name = name,
        artists = listOf(SimpleArtist(name = artist)),
        durationMs = durationMs,
    )

    private fun manifestTrack(id: String, title: String, genres: List<String>, artist: String = "Artist") = PonifyTrackInfo(
        id = id,
        title = title,
        artists = listOf(artist),
        album = "Album",
        albumKey = "$artist|Album",
        addedAt = null,
        topRank = null,
        contexts = emptyList(),
        relPath = null,
        localPath = null,
        durationMs = 120_000,
        onDevice = true,
        isLiked = false,
        genres = genres,
    )

    @Test
    fun disabledObserverEmitsNothing(): Unit = runBlocking {
        var now = 0L
        val emitted = ArrayList<PonifyListeningSegment>()
        val observer = PonifyPlaybackStatsObserver(
            enabled = { false },
            onSegment = { emitted += it },
            nowMs = { now },
            wallClockMs = { 1_700_000_000_000L + now },
        )
        observer.onPlayerState(AudioPlayerState(currentTrack = fullTrack("t1", "Song 1"), isPlaying = true, durationMs = 120_000, positionMs = 0))
        now = 60_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = fullTrack("t2", "Song 2"), isPlaying = true, durationMs = 120_000, positionMs = 0))
        assertTrue(emitted.isEmpty())
    }

    @Test
    fun resolvesCanonicalTrackIdSourceContextStartedAtAndGenres(): Unit = runBlocking {
        var mono = 1_000L
        var wall = 1_700_000_000_000L
        val emitted = ArrayList<PonifyListeningSegment>()
        val manifest = listOf(manifestTrack("trk_canonical_1", "Song 1", listOf("Post-Punk", "Rock")))
        val observer = PonifyPlaybackStatsObserver(
            enabled = { true },
            onSegment = { emitted += it },
            nowMs = { mono },
            wallClockMs = { wall },
        )
        val local = fullTrack("local:content://media/external/audio/media/999", "Song 1")
        observer.onPlayerState(
            AudioPlayerState(currentTrack = local, isPlaying = true, durationMs = 120_000, positionMs = 0),
            manifest,
        )
        mono = 11_000L
        wall = 1_700_000_010_000L
        observer.onPlayerState(
            AudioPlayerState(currentTrack = local, isPlaying = false, durationMs = 120_000, positionMs = 10_000),
            manifest,
        )
        mono = 15_000L // pause only 4s (< 30s) -> should NOT flush yet
        wall = 1_700_000_014_000L
        observer.tick()
        assertTrue(emitted.isEmpty())

        observer.onPlayerState(
            AudioPlayerState(currentTrack = local, isPlaying = true, durationMs = 120_000, positionMs = 10_000),
            manifest,
        )
        mono = 25_000L
        wall = 1_700_000_024_000L
        observer.onPlayerState(
            AudioPlayerState(currentTrack = local, isPlaying = true, durationMs = 120_000, positionMs = 20_000),
            manifest,
        )
        mono = 26_000L
        wall = 1_700_000_025_000L
        observer.onPlayerState(
            AudioPlayerState(currentTrack = fullTrack("local:other", "Unmatched"), isPlaying = true, durationMs = 120_000, positionMs = 0),
            manifest,
        )

        assertEquals(1, emitted.size)
        val seg = emitted.single()
        assertEquals("trk_canonical_1", seg.trackId)
        assertEquals("manifest", seg.sourceContext)
        assertEquals(PonifyPlaybackStatsObserver.formatIsoUtc(1_700_000_000_000L), seg.startedAt)
        assertEquals(21_000L, seg.listenedMs)
        assertEquals(listOf("Post-Punk", "Rock"), seg.genres)
    }

    @Test
    fun compactsLongLocalTrackIdDeterministically() {
        val longId = "local:content://com.android.providers.media.documents/document/" + "a".repeat(200)
        val compacted = PonifyPlaybackStatsObserver.compactLocalTrackId(longId)
        val compactedAgain = PonifyPlaybackStatsObserver.compactLocalTrackId(longId)
        assertEquals(compacted, compactedAgain)
        assertTrue(compacted.startsWith("local_h:"))
        assertEquals(40, compacted.length)
        assertTrue(compacted.encodeToByteArray().size <= PonifyPlaybackStatsObserver.MAX_TRACK_ID_BYTES)
    }

    @Test
    fun usesMinOfWallAndPosDeltaAndIgnoresSeeks(): Unit = runBlocking {
        var now = 0L
        val emitted = ArrayList<PonifyListeningSegment>()
        val observer = PonifyPlaybackStatsObserver(
            enabled = { true },
            onSegment = { emitted += it },
            nowMs = { now },
            wallClockMs = { 1_700_000_000_000L + now },
        )
        val t1 = fullTrack("local:t1", "Song 1", durationMs = 200_000)
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = true, durationMs = 200_000, positionMs = 0))

        // Buffering: wall advanced 10s, playback position only 2s -> adds 2s
        now = 10_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = true, durationMs = 200_000, positionMs = 2_000))

        // Forward seek: wall advanced 1s, position jumped +90s -> adds 0s
        now = 11_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = true, durationMs = 200_000, positionMs = 92_000))

        // Normal playback: wall 8s, position +8s -> adds 8s (total 10s)
        now = 19_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = false, durationMs = 200_000, positionMs = 100_000))

        // Backward seek while paused then resume + play 5s -> total 15s
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = true, durationMs = 200_000, positionMs = 10_000))
        now = 24_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = true, durationMs = 200_000, positionMs = 15_000))

        observer.flushNow()
        assertEquals(1, emitted.size)
        assertEquals(15_000L, emitted.single().listenedMs)
        assertEquals("local", emitted.single().sourceContext)
        assertFalse(emitted.single().completed)
    }

    @Test
    fun splitsSegmentOnRepeatOneRestartAndTracksSeparateStartedAt(): Unit = runBlocking {
        var mono = 0L
        var wall = 1_700_000_000_000L
        val emitted = ArrayList<PonifyListeningSegment>()
        val observer = PonifyPlaybackStatsObserver(
            enabled = { true },
            onSegment = { emitted += it },
            nowMs = { mono },
            wallClockMs = { wall },
        )
        val t1 = fullTrack("t1", "Loop Song", durationMs = 60_000)
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = true, durationMs = 60_000, positionMs = 0))

        mono = 55_000L
        wall = 1_700_000_055_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = true, durationMs = 60_000, positionMs = 55_000))

        // Repeat-one jumps back to 1s while playing
        mono = 57_000L
        wall = 1_700_000_057_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = true, durationMs = 60_000, positionMs = 1_000))

        // Second loop listens 20s
        mono = 77_000L
        wall = 1_700_000_077_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = false, durationMs = 60_000, positionMs = 21_000))
        observer.flushNow()

        assertEquals(2, emitted.size)
        assertEquals(55_000L, emitted[0].listenedMs)
        assertTrue(emitted[0].completed) // 55s >= 80% of 60s
        assertEquals(PonifyPlaybackStatsObserver.formatIsoUtc(1_700_000_000_000L), emitted[0].startedAt)

        assertEquals(20_000L, emitted[1].listenedMs)
        assertFalse(emitted[1].completed)
        assertEquals(PonifyPlaybackStatsObserver.formatIsoUtc(1_700_000_057_000L), emitted[1].startedAt)
    }

    @Test
    fun pauseFlushUsesThirtySecondDefault(): Unit = runBlocking {
        assertEquals(30_000L, PonifyPlaybackStatsObserver.DEFAULT_PAUSE_FLUSH_MS)
        var now = 0L
        val emitted = ArrayList<PonifyListeningSegment>()
        val observer = PonifyPlaybackStatsObserver(
            enabled = { true },
            onSegment = { emitted += it },
            nowMs = { now },
            wallClockMs = { 1_700_000_000_000L + now },
        )
        val t1 = fullTrack("t1", "Song 1")
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = true, durationMs = 120_000, positionMs = 0))
        now = 8_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = false, durationMs = 120_000, positionMs = 8_000))
        now = 37_000L // 29s paused -> NOT flushed
        observer.tick()
        assertTrue(emitted.isEmpty())
        now = 38_000L // 30s paused -> flushed
        observer.tick()
        assertEquals(1, emitted.size)
        assertEquals(8_000L, emitted.single().listenedMs)
        assertNotNull(emitted.single().startedAt)
    }

    @Test
    fun marksCompletedTrueAtEightyPercentListenedNotSeekToEnd(): Unit = runBlocking {
        var now = 0L
        val emitted = ArrayList<PonifyListeningSegment>()
        val observer = PonifyPlaybackStatsObserver(
            enabled = { true },
            onSegment = { emitted += it },
            nowMs = { now },
            wallClockMs = { 1_700_000_000_000L + now },
        )
        val t1 = fullTrack("t1", "Song 1", durationMs = 100_000)
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = true, durationMs = 100_000, positionMs = 0))
        // Seek directly to 95s and listen only 5s -> NOT completed
        now = 1_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = true, durationMs = 100_000, positionMs = 95_000))
        now = 6_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = false, durationMs = 100_000, positionMs = 100_000))
        now = 40_000L
        observer.tick()
        assertEquals(1, emitted.size)
        assertEquals(5_000L, emitted.single().listenedMs)
        assertFalse(emitted.single().completed)

        // Continuous play of 82s (82% >= 80%) -> completed = true
        emitted.clear()
        val t2 = fullTrack("t2", "Song 2", durationMs = 100_000)
        now = 50_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = t2, isPlaying = true, durationMs = 100_000, positionMs = 0))
        now = 132_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = t2, isPlaying = false, durationMs = 100_000, positionMs = 82_000))
        observer.flushNow()
        assertEquals(1, emitted.size)
        assertEquals(82_000L, emitted.single().listenedMs)
        assertTrue(emitted.single().completed)
    }
}
