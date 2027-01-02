package com.varuna.rustify.ui.spotik

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlin.time.TimeSource

private val ponifyMonotonicOrigin = TimeSource.Monotonic.markNow()

/** Monotonic elapsed milliseconds suitable for remote playback interpolation and seek windows. */
fun ponifyMonotonicNowMs(): Long = ponifyMonotonicOrigin.elapsedNow().inWholeMilliseconds

/** Snapshot of playback on another active Ponify Connect device. */
data class PonifyRemoteSession(
    val targetDeviceId: String,
    val targetDeviceName: String,
    val targetPlatform: String = "",
    val state: PonifyConnectPlaybackState,
    val activeEpoch: Long = 0L,
    val receivedAtElapsedMs: Long = 0L,
    val optimisticSeekMs: Long? = null,
    val optimisticSeekUntilElapsedMs: Long = 0L,
)

internal fun computeInterpolatedRemotePositionMs(
    session: PonifyRemoteSession?,
    nowElapsedMs: Long,
): Long {
    if (session == null) return 0L
    val durationMs = session.state.durationMs?.takeIf { it > 0L }
    val optSeek = session.optimisticSeekMs
    val raw = if (optSeek != null && nowElapsedMs < session.optimisticSeekUntilElapsedMs) {
        optSeek
    } else if (session.state.isPlaying) {
        val elapsed = (nowElapsedMs - session.receivedAtElapsedMs).coerceAtLeast(0L)
        session.state.positionMs + elapsed
    } else {
        session.state.positionMs
    }
    val nonNegative = raw.coerceAtLeast(0L)
    return if (durationMs != null) nonNegative.coerceAtMost(durationMs) else nonNegative
}

/**
 * Returns a smoothly interpolated playback position (ms) for a remote Ponify Connect session.
 *
 * - While [PonifyRemoteSession.optimisticSeekMs] is active (`now < optimisticSeekUntilElapsedMs`),
 *   returns the optimistic seek position.
 * - While playing, advances from `state.positionMs` by monotonic time elapsed since
 *   `receivedAtElapsedMs`, clamped to `[0, durationMs]`.
 * - While paused, returns `state.positionMs` strictly (clamped to `[0, durationMs]`).
 */
@Composable
fun rememberInterpolatedRemotePositionMs(
    session: PonifyRemoteSession?,
    tickMs: Long = 250L,
): Long {
    var nowMs by remember { mutableLongStateOf(ponifyMonotonicNowMs()) }
    LaunchedEffect(session, tickMs) {
        nowMs = ponifyMonotonicNowMs()
        if (session == null) return@LaunchedEffect
        val safeTick = tickMs.coerceAtLeast(16L)
        while (
            session.state.isPlaying ||
            (session.optimisticSeekMs != null && nowMs < session.optimisticSeekUntilElapsedMs)
        ) {
            delay(safeTick)
            nowMs = ponifyMonotonicNowMs()
        }
    }
    return computeInterpolatedRemotePositionMs(session, nowMs)
}
