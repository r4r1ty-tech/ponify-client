package com.varuna.rustify.ui.spotik

import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.bridge.SimpleArtist
import com.varuna.rustify.player.AudioPlayerState
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PonifyPlaybackStatsObserverTest {
    private fun fullTrack(id: String, name: String, artist: String = "Artist") = FullTrack(
        id = id,
        name = name,
        artists = listOf(SimpleArtist(name = artist)),
        durationMs = 120_000,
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
    fun disabledObserverEmitsNothing() = runBlocking {
        var now = 0L
        val emitted = ArrayList<PonifyListeningSegment>()
        val observer = PonifyPlaybackStatsObserver(
            enabled = { false },
            onSegment = { emitted += it },
            nowMs = { now },
        )
        observer.onPlayerState(AudioPlayerState(currentTrack = fullTrack("t1", "Song 1"), isPlaying = true, durationMs = 120_000))
        now = 60_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = fullTrack("t2", "Song 2"), isPlaying = true, durationMs = 120_000))
        assertTrue(emitted.isEmpty())
    }

    @Test
    fun accumulatesPlayAcrossShortPauseAndFlushesOnTrackChangeWithGenres() = runBlocking {
        var now = 0L
        val emitted = ArrayList<PonifyListeningSegment>()
        val manifest = listOf(manifestTrack("t1", "Song 1", listOf("Post-Punk", "Rock")))
        val observer = PonifyPlaybackStatsObserver(
            enabled = { true },
            onSegment = { emitted += it },
            nowMs = { now },
        )
        val t1 = fullTrack("t1", "Song 1")
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = true, durationMs = 120_000), manifest)
        now = 10_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = false, durationMs = 120_000), manifest)
        now = 12_000L // pause only 2s -> should NOT flush yet
        observer.tick()
        assertTrue(emitted.isEmpty())
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = true, durationMs = 120_000), manifest)
        now = 22_000L // +10s => total 20s
        observer.onPlayerState(AudioPlayerState(currentTrack = fullTrack("t2", "Song 2"), isPlaying = true, durationMs = 120_000), manifest)

        assertEquals(1, emitted.size)
        val seg = emitted.single()
        assertEquals("t1", seg.trackId)
        assertEquals(20_000L, seg.listenedMs)
        assertEquals(listOf("Post-Punk", "Rock"), seg.genres)
    }

    @Test
    fun longPauseFlushesAccumulatedSegment() = runBlocking {
        var now = 0L
        val emitted = ArrayList<PonifyListeningSegment>()
        val observer = PonifyPlaybackStatsObserver(
            enabled = { true },
            onSegment = { emitted += it },
            nowMs = { now },
        )
        val t1 = fullTrack("t1", "Song 1")
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = true, durationMs = 120_000))
        now = 8_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = t1, isPlaying = false, durationMs = 120_000))
        now = 14_000L // paused 6s >= 5s threshold
        observer.tick()

        assertEquals(1, emitted.size)
        assertEquals(8_000L, emitted.single().listenedMs)
    }

    @Test
    fun ignoresSegmentsShorterThanMinimum() = runBlocking {
        var now = 0L
        val emitted = ArrayList<PonifyListeningSegment>()
        val observer = PonifyPlaybackStatsObserver(
            enabled = { true },
            onSegment = { emitted += it },
            nowMs = { now },
        )
        observer.onPlayerState(AudioPlayerState(currentTrack = fullTrack("t1", "Song 1"), isPlaying = true))
        now = 3_000L
        observer.onPlayerState(AudioPlayerState(currentTrack = fullTrack("t2", "Song 2"), isPlaying = true))
        assertTrue(emitted.isEmpty())
    }

    @Test
    fun marksCompletedTrueWhenPlayedContinuouslyPastNinetyPercent() = runBlocking {
        var now = 0L
        val emitted = ArrayList<PonifyListeningSegment>()
        val observer = PonifyPlaybackStatsObserver(
            enabled = { true },
            onSegment = { emitted += it },
            nowMs = { now },
        )
        observer.onPlayerState(AudioPlayerState(currentTrack = fullTrack("t1", "Song 1"), isPlaying = true, durationMs = 100_000))
        now = 95_000L // 95% listened without any pauses
        observer.onPlayerState(AudioPlayerState(currentTrack = fullTrack("t2", "Song 2"), isPlaying = true, durationMs = 100_000))

        assertEquals(1, emitted.size)
        val seg = emitted.single()
        assertEquals(95_000L, seg.listenedMs)
        assertTrue(seg.completed)
    }
}
