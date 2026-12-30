package com.varuna.rustify.ui.spotik

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.player.AudioPlayerState
import kotlinx.coroutines.delay

/**
 * Pure-Kotlin state machine that observes [AudioPlayerState] transitions and emits
 * [PonifyListeningSegment] records on track switch, pause >= [pauseFlushMs], or completion.
 *
 * When [enabled] returns `false`, nothing is accumulated or emitted.
 */
class PonifyPlaybackStatsObserver(
    private val enabled: () -> Boolean,
    private val onSegment: suspend (PonifyListeningSegment) -> Unit,
    private val nowMs: () -> Long,
    private val minSegmentMs: Long = DEFAULT_MIN_SEGMENT_MS,
    private val pauseFlushMs: Long = DEFAULT_PAUSE_FLUSH_MS,
) {
    private var activeTrackId: String? = null
    private var activeTitle: String? = null
    private var activeArtists: List<String> = emptyList()
    private var activeAlbum: String? = null
    private var activeGenres: List<String> = emptyList()
    private var activeDurationMs: Long? = null
    private var playingSinceMs: Long? = null
    private var accumulatedMs: Long = 0L
    private var pausedAtMs: Long? = null

    /** Processes a new player state snapshot and manifest tracks (for genre enrichment). */
    suspend fun onPlayerState(
        state: AudioPlayerState,
        manifestTracks: List<PonifyTrackInfo> = emptyList(),
    ) {
        if (!enabled()) {
            reset()
            return
        }
        val now = nowMs()
        val track = state.currentTrack
        val newId = track?.id?.takeIf { it.isNotBlank() }

        // Track changed (or cleared).
        if (newId != activeTrackId) {
            flushInternal(now = now)
            if (newId != null && track != null) {
                activeTrackId = newId
                activeTitle = track.name.takeIf { it.isNotBlank() }
                activeArtists = track.artists.map { it.name }.filter { it.isNotBlank() }
                activeAlbum = track.album?.name?.takeIf { it.isNotBlank() }
                activeGenres = extractGenresForTrack(track, manifestTracks)
                activeDurationMs = (state.durationMs.takeIf { it > 0L } ?: track.durationMs.toLong().takeIf { it > 0L })
                accumulatedMs = 0L
                if (state.isPlaying) {
                    playingSinceMs = now
                    pausedAtMs = null
                } else {
                    playingSinceMs = null
                    pausedAtMs = now
                }
            } else {
                reset()
            }
            return
        }

        // Same track: update duration if newly available.
        if (activeDurationMs == null && state.durationMs > 0L) {
            activeDurationMs = state.durationMs
        }
        if (activeGenres.isEmpty() && track != null && manifestTracks.isNotEmpty()) {
            activeGenres = extractGenresForTrack(track, manifestTracks)
        }

        if (state.isPlaying) {
            if (playingSinceMs == null) {
                playingSinceMs = now
            }
            pausedAtMs = null
        } else {
            val start = playingSinceMs
            if (start != null) {
                accumulatedMs += (now - start).coerceAtLeast(0L)
                playingSinceMs = null
            }
            val pausedAt = pausedAtMs
            if (pausedAt == null) {
                pausedAtMs = now
            } else if ((now - pausedAt) >= pauseFlushMs && accumulatedMs >= minSegmentMs) {
                flushInternal(now = now, completedOverride = isNearEnd(activeDurationMs, maxOf(state.positionMs, accumulatedMs)))
                pausedAtMs = null
            }
        }
    }

    /** Periodic tick to flush long pauses even when no new state emission arrives. */
    suspend fun tick() {
        if (!enabled()) {
            reset()
            return
        }
        val now = nowMs()
        val pausedAt = pausedAtMs ?: return
        if (playingSinceMs == null && (now - pausedAt) >= pauseFlushMs && accumulatedMs >= minSegmentMs) {
            flushInternal(now = now)
            pausedAtMs = null
        }
    }

    /** Explicitly flushes any accumulated listening time (e.g., on screen/app dispose). */
    suspend fun flushNow(completed: Boolean? = null) {
        if (!enabled()) {
            reset()
            return
        }
        flushInternal(now = nowMs(), completedOverride = completed)
    }

    private suspend fun flushInternal(now: Long, completedOverride: Boolean? = null) {
        val id = activeTrackId ?: return
        val start = playingSinceMs
        if (start != null) {
            accumulatedMs += (now - start).coerceAtLeast(0L)
            playingSinceMs = null
        }
        val total = accumulatedMs
        accumulatedMs = 0L
        if (total < minSegmentMs) return
        val completed = completedOverride ?: isNearEnd(activeDurationMs, total)
        onSegment(
            PonifyListeningSegment(
                trackId = id,
                title = activeTitle,
                artists = activeArtists,
                album = activeAlbum,
                genres = activeGenres,
                listenedMs = total,
                durationMs = activeDurationMs,
                completed = completed,
            ),
        )
    }

    private fun reset() {
        activeTrackId = null
        activeTitle = null
        activeArtists = emptyList()
        activeAlbum = null
        activeGenres = emptyList()
        activeDurationMs = null
        playingSinceMs = null
        accumulatedMs = 0L
        pausedAtMs = null
    }

    private fun isNearEnd(durationMs: Long?, positionMs: Long): Boolean {
        val d = durationMs ?: return false
        return d > 0L && positionMs >= (d * 0.9).toLong()
    }

    companion object {
        const val DEFAULT_MIN_SEGMENT_MS: Long = 5_000L
        const val DEFAULT_PAUSE_FLUSH_MS: Long = 5_000L

        fun extractGenresForTrack(
            track: FullTrack,
            manifestTracks: List<PonifyTrackInfo>,
        ): List<String> {
            val match = ponifyManifestTrackForLocal(
                title = track.name,
                artists = track.artists.map { it.name },
                tracks = manifestTracks,
            ) ?: track.id?.let { id -> manifestTracks.firstOrNull { it.id == id } }
            return match?.genres.orEmpty()
        }
    }
}

/** Attaches [PonifyPlaybackStatsObserver] inside Compose for the lifetime of `PonifyShell`. */
@Composable
internal fun PonifyPlaybackStatsEffect(
    state: AudioPlayerState,
    manifestTracks: List<PonifyTrackInfo>,
    bridge: PonifyBridge,
) {
    val statsEnabled by bridge.statsEnabled.collectAsState()
    // Keep a monotonic millisecond clock offset safe across all KMP targets.
    val origin = remember { kotlin.time.TimeSource.Monotonic.markNow() }
    val clock: () -> Long = remember(origin) { { origin.elapsedNow().inWholeMilliseconds } }
    val observer = remember(bridge) {
        PonifyPlaybackStatsObserver(
            enabled = { bridge.statsEnabled.value },
            onSegment = { seg -> runCatching { bridge.recordListeningSegment(seg) } },
            nowMs = clock,
        )
    }
    LaunchedEffect(state.currentTrack?.id, state.isPlaying, state.durationMs, statsEnabled, manifestTracks.size) {
        observer.onPlayerState(state, manifestTracks)
    }
    LaunchedEffect(statsEnabled) {
        while (statsEnabled) {
            delay(2_000L)
            observer.tick()
        }
    }
}
