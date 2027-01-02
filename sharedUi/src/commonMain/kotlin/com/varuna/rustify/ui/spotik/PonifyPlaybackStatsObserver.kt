package com.varuna.rustify.ui.spotik

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.platform.currentTimeMillis
import com.varuna.rustify.player.AudioPlayerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Pure-Kotlin state machine that observes [AudioPlayerState] transitions and emits
 * [PonifyListeningSegment] records on track switch, repeat-one restart, pause >= [pauseFlushMs],
 * or explicit flush.
 *
 * When [enabled] returns `false`, nothing is accumulated or emitted.
 */
class PonifyPlaybackStatsObserver(
    private val enabled: () -> Boolean,
    private val onSegment: suspend (PonifyListeningSegment) -> Unit,
    private val nowMs: () -> Long,
    private val wallClockMs: () -> Long = ::currentTimeMillis,
    private val minSegmentMs: Long = DEFAULT_MIN_SEGMENT_MS,
    private val pauseFlushMs: Long = DEFAULT_PAUSE_FLUSH_MS,
) {
    private var activeRawTrackId: String? = null
    private var activeTrackId: String? = null
    private var activeTitle: String? = null
    private var activeArtists: List<String> = emptyList()
    private var activeAlbum: String? = null
    private var activeGenres: List<String> = emptyList()
    private var activeSourceContext: String = SOURCE_LOCAL
    private var activeDurationMs: Long? = null
    private var activeStartedAtEpochMs: Long? = null

    private var playingSinceMs: Long? = null
    private var lastSampleNowMs: Long? = null
    private var lastPositionMs: Long? = null
    private var accumulatedMs: Long = 0L
    private var pausedAtMs: Long? = null
    private val stateMutex = Mutex()

    /** Processes a new player state snapshot and manifest tracks (for canonical id & genre enrichment). */
    suspend fun onPlayerState(
        state: AudioPlayerState,
        manifestTracks: List<PonifyTrackInfo> = emptyList(),
    ): Unit = stateMutex.withLock {
        if (!enabled()) {
            reset()
            return
        }
        val now = nowMs()
        val track = state.currentTrack
        val rawId = track?.id?.takeIf { it.isNotBlank() }

        val match = if (track != null && manifestTracks.isNotEmpty()) {
            resolveManifestTrack(track, manifestTracks)
        } else {
            null
        }
        val canonicalId = if (rawId != null) {
            match?.id ?: compactLocalTrackId(rawId)
        } else {
            null
        }
        val isSameActive = rawId != null && (rawId == activeRawTrackId || canonicalId == activeTrackId)

        // Track changed (or cleared).
        if (!isSameActive) {
            flushInternal(now = now, allowTailWallDelta = true)
            if (rawId != null && canonicalId != null && track != null) {
                startSegment(
                    rawId = rawId,
                    canonicalId = canonicalId,
                    track = track,
                    match = match,
                    state = state,
                    now = now,
                )
            } else {
                reset()
            }
            return
        }

        // Same track: enrich metadata when manifest finishes loading or duration becomes known.
        if (activeDurationMs == null && state.durationMs > 0L) {
            activeDurationMs = state.durationMs
        }
        if (match != null) {
            if (activeSourceContext != SOURCE_MANIFEST) {
                activeTrackId = match.id
                activeSourceContext = SOURCE_MANIFEST
            }
            if (activeGenres.isEmpty() && match.genres.isNotEmpty()) {
                activeGenres = match.genres
            }
        }

        // Detect repeat-one / restart of the same track while playing.
        val prevPos = lastPositionMs
        val currentPos = state.positionMs.coerceAtLeast(0L)
        if (state.isPlaying && prevPos != null && isRepeatRestart(prevPos, currentPos, activeDurationMs) && track != null && rawId != null && canonicalId != null) {
            flushInternal(now = now, allowTailWallDelta = false)
            startSegment(
                rawId = rawId,
                canonicalId = match?.id ?: activeTrackId ?: canonicalId,
                track = track,
                match = match,
                state = state,
                now = now,
            )
            return
        }

        if (state.isPlaying) {
            if (playingSinceMs == null) {
                playingSinceMs = now
                lastSampleNowMs = now
                lastPositionMs = currentPos
            } else {
                advanceWithRealProgress(now = now, currentPosMs = currentPos)
            }
            pausedAtMs = null
        } else {
            if (playingSinceMs != null) {
                advanceWithRealProgress(now = now, currentPosMs = currentPos)
                playingSinceMs = null
                lastSampleNowMs = null
            } else {
                lastPositionMs = currentPos
            }
            val pausedAt = pausedAtMs
            if (pausedAt == null) {
                pausedAtMs = now
            } else if ((now - pausedAt) >= pauseFlushMs && accumulatedMs >= minSegmentMs) {
                flushInternal(now = now, allowTailWallDelta = false)
                pausedAtMs = null
            }
        }
    }

    /** Periodic tick to flush long pauses even when no new state emission arrives. */
    suspend fun tick(): Unit = stateMutex.withLock {
        if (!enabled()) {
            reset()
            return
        }
        val now = nowMs()
        val pausedAt = pausedAtMs ?: return
        if (playingSinceMs == null && (now - pausedAt) >= pauseFlushMs && accumulatedMs >= minSegmentMs) {
            flushInternal(now = now, allowTailWallDelta = false)
            pausedAtMs = null
        }
    }

    /** Explicitly flushes any accumulated listening time (e.g., on screen/app dispose). */
    suspend fun flushNow(completed: Boolean? = null): Unit = stateMutex.withLock {
        if (!enabled()) {
            reset()
            return
        }
        flushInternal(now = nowMs(), completedOverride = completed, allowTailWallDelta = true)
    }

    private fun startSegment(
        rawId: String,
        canonicalId: String,
        track: FullTrack,
        match: PonifyTrackInfo?,
        state: AudioPlayerState,
        now: Long,
    ) {
        activeRawTrackId = rawId
        activeTrackId = canonicalId
        activeTitle = track.name.takeIf { it.isNotBlank() }
        activeArtists = track.artists.map { it.name }.filter { it.isNotBlank() }
        activeAlbum = track.album?.name?.takeIf { it.isNotBlank() }
        activeGenres = match?.genres.orEmpty()
        activeSourceContext = if (match != null) SOURCE_MANIFEST else SOURCE_LOCAL
        activeDurationMs = state.durationMs.takeIf { it > 0L } ?: track.durationMs.toLong().takeIf { it > 0L }
        activeStartedAtEpochMs = wallClockMs()
        accumulatedMs = 0L
        lastPositionMs = state.positionMs.coerceAtLeast(0L)
        if (state.isPlaying) {
            playingSinceMs = now
            lastSampleNowMs = now
            pausedAtMs = null
        } else {
            playingSinceMs = null
            lastSampleNowMs = null
            pausedAtMs = now
        }
    }

    private fun advanceWithRealProgress(now: Long, currentPosMs: Long) {
        val sampleStart = lastSampleNowMs ?: playingSinceMs ?: now
        val wallDelta = (now - sampleStart).coerceAtLeast(0L)
        val prevPos = lastPositionMs
        if (prevPos != null) {
            val posDelta = currentPosMs - prevPos
            if (posDelta in 0L..(wallDelta + SEEK_TOLERANCE_MS)) {
                accumulatedMs += minOf(wallDelta, posDelta)
            }
            // On seek (posDelta < 0 or posDelta > wallDelta + tolerance), just move anchor.
        }
        lastPositionMs = currentPosMs
        lastSampleNowMs = now
    }

    private suspend fun flushInternal(
        now: Long,
        completedOverride: Boolean? = null,
        allowTailWallDelta: Boolean = false,
    ) {
        val id = activeTrackId ?: return
        val start = playingSinceMs
        if (start != null) {
            if (allowTailWallDelta) {
                val sampleStart = lastSampleNowMs ?: start
                val rawTail = (now - sampleStart).coerceAtLeast(0L)
                val maxRemaining = activeDurationMs?.takeIf { it > 0L }?.let { dur ->
                    (dur - (lastPositionMs ?: 0L)).coerceAtLeast(0L)
                }
                val tail = if (maxRemaining != null) minOf(rawTail, maxRemaining) else rawTail
                accumulatedMs += tail
            }
            playingSinceMs = null
            lastSampleNowMs = null
        }
        val total = accumulatedMs
        accumulatedMs = 0L
        val startedEpoch = activeStartedAtEpochMs ?: wallClockMs()
        if (total < minSegmentMs) return
        val completed = completedOverride ?: isCompleted(activeDurationMs, total)
        onSegment(
            PonifyListeningSegment(
                trackId = id,
                title = activeTitle,
                artists = activeArtists,
                album = activeAlbum,
                genres = activeGenres,
                startedAt = formatIsoUtc(startedEpoch),
                listenedMs = total,
                durationMs = activeDurationMs,
                completed = completed,
                sourceContext = activeSourceContext,
            ),
        )
    }

    private fun reset() {
        activeRawTrackId = null
        activeTrackId = null
        activeTitle = null
        activeArtists = emptyList()
        activeAlbum = null
        activeGenres = emptyList()
        activeSourceContext = SOURCE_LOCAL
        activeDurationMs = null
        activeStartedAtEpochMs = null
        playingSinceMs = null
        lastSampleNowMs = null
        lastPositionMs = null
        accumulatedMs = 0L
        pausedAtMs = null
    }

    private fun isCompleted(durationMs: Long?, listenedMs: Long): Boolean {
        val d = durationMs ?: return false
        return d > 0L && listenedMs >= (d * 0.8).toLong()
    }

    private fun isRepeatRestart(prevPosMs: Long, currentPosMs: Long, durationMs: Long?): Boolean {
        if (currentPosMs > REPEAT_RESTART_HEAD_MS) return false
        val halfDur = durationMs?.takeIf { it > 0L }?.let { it / 2L }
        return prevPosMs >= REPEAT_RESTART_MIN_PREV_MS || (halfDur != null && prevPosMs >= halfDur)
    }

    companion object {
        const val DEFAULT_MIN_SEGMENT_MS: Long = 5_000L
        const val DEFAULT_PAUSE_FLUSH_MS: Long = 30_000L
        const val SOURCE_MANIFEST: String = "manifest"
        const val SOURCE_LOCAL: String = "local"
        const val MAX_TRACK_ID_BYTES: Int = 128
        private const val SEEK_TOLERANCE_MS: Long = 2_000L
        private const val REPEAT_RESTART_MIN_PREV_MS: Long = 15_000L
        private const val REPEAT_RESTART_HEAD_MS: Long = 3_000L

        fun resolveManifestTrack(
            track: FullTrack,
            manifestTracks: List<PonifyTrackInfo>,
        ): PonifyTrackInfo? {
            return track.id?.let { id -> manifestTracks.firstOrNull { it.id == id } }
                ?: ponifyManifestTrackForLocal(
                    title = track.name,
                    artists = track.artists.map { it.name },
                    tracks = manifestTracks,
                )
        }

        fun extractGenresForTrack(
            track: FullTrack,
            manifestTracks: List<PonifyTrackInfo>,
        ): List<String> = resolveManifestTrack(track, manifestTracks)?.genres.orEmpty()

        /**
         * Returns [rawId] unchanged when its UTF-8 byte length fits server limit (<= 128 bytes),
         * otherwise returns a deterministic `local_h:<sha256_32hex>` (40 ASCII bytes).
         */
        fun compactLocalTrackId(rawId: String): String {
            val bytes = rawId.encodeToByteArray()
            if (bytes.size <= MAX_TRACK_ID_BYTES) return rawId
            val hashHex = sha256Hex(bytes)
            return "local_h:${hashHex.take(32)}"
        }

        /** Formats UTC epoch milliseconds as ISO-8601 (`YYYY-MM-DDTHH:mm:ss.SSSZ`) without JVM APIs. */
        fun formatIsoUtc(epochMs: Long): String {
            val totalSeconds = floorDiv(epochMs, 1_000L)
            val millis = floorMod(epochMs, 1_000L).toInt()
            val days = floorDiv(totalSeconds, 86_400L)
            val secsOfDay = floorMod(totalSeconds, 86_400L).toInt()
            val hour = secsOfDay / 3600
            val minute = (secsOfDay % 3600) / 60
            val second = secsOfDay % 60
            val (year, month, day) = civilFromDays(days)
            return buildString(24) {
                append(year.toString().padStart(4, '0')).append('-')
                append(month.toString().padStart(2, '0')).append('-')
                append(day.toString().padStart(2, '0')).append('T')
                append(hour.toString().padStart(2, '0')).append(':')
                append(minute.toString().padStart(2, '0')).append(':')
                append(second.toString().padStart(2, '0')).append('.')
                append(millis.toString().padStart(3, '0')).append('Z')
            }
        }

        private fun floorDiv(a: Long, b: Long): Long {
            val q = a / b
            return if ((a xor b) < 0 && q * b != a) q - 1 else q
        }

        private fun floorMod(a: Long, b: Long): Long = a - floorDiv(a, b) * b

        private fun civilFromDays(zIn: Long): Triple<Int, Int, Int> {
            val z = zIn + 719_468
            val era = (if (z >= 0) z else z - 146_096) / 146_097
            val doe = z - era * 146_097
            val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
            val y = yoe + era * 400
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            val d = doy - (153 * mp + 2) / 5 + 1
            val m = mp + if (mp < 10) 3 else -9
            val year = y + if (m <= 2) 1 else 0
            return Triple(year.toInt(), m.toInt(), d.toInt())
        }

        // Pure-Kotlin FIPS 180-4 SHA-256 so compactLocalTrackId works identically on all KMP targets.
        private val SHA256_K = intArrayOf(
            0x428a2f98, 0x71374491, -0x4a3f0431, -0x164a245b, 0x3956c25b, 0x59f111f1, -0x6dc07d5c, -0x54e3a12b,
            -0x27f85568, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, -0x7f214e02, -0x6423f959, -0x3e640e8c,
            -0x1b64963f, -0x1041b87a, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
            -0x67c1aeae, -0x57ce3993, -0x4ffcd838, -0x40a68039, -0x391ff40d, -0x2a586eb9, 0x06ca6351, 0x14292967,
            0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, -0x7e3d36d2, -0x6d8dd37b,
            -0x5d40175f, -0x57e599b5, -0x3db47490, -0x3893ae5d, -0x2e6d17e7, -0x2966f9dc, -0x0bf1ca7b, 0x106aa070,
            0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
            0x748f82ee, 0x78a5636f, -0x7b3787ec, -0x7338fdf8, -0x6f410006, -0x5baf9315, -0x41065c09, -0x398e870e,
        )

        internal fun sha256Hex(input: ByteArray): String {
            var h0 = 0x6a09e667
            var h1 = -0x4498517b
            var h2 = 0x3c6ef372
            var h3 = -0x5ab00ac6
            var h4 = 0x510e527f
            var h5 = -0x64fa9774
            var h6 = 0x1f83d9ab
            var h7 = 0x5be0cd19

            val bitLen = input.size.toLong() * 8L
            val paddedLen = ((input.size + 9 + 63) / 64) * 64
            val padded = ByteArray(paddedLen)
            input.copyInto(padded)
            padded[input.size] = 0x80.toByte()
            for (i in 0 until 8) {
                padded[paddedLen - 1 - i] = ((bitLen ushr (i * 8)) and 0xFFL).toByte()
            }

            val w = IntArray(64)
            var offset = 0
            while (offset < paddedLen) {
                for (i in 0 until 16) {
                    val j = offset + i * 4
                    w[i] = ((padded[j].toInt() and 0xFF) shl 24) or
                        ((padded[j + 1].toInt() and 0xFF) shl 16) or
                        ((padded[j + 2].toInt() and 0xFF) shl 8) or
                        (padded[j + 3].toInt() and 0xFF)
                }
                for (i in 16 until 64) {
                    val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
                    val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
                    w[i] = w[i - 16] + s0 + w[i - 7] + s1
                }
                var a = h0
                var b = h1
                var c = h2
                var d = h3
                var e = h4
                var f = h5
                var g = h6
                var h = h7
                for (i in 0 until 64) {
                    val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                    val ch = (e and f) xor (e.inv() and g)
                    val temp1 = h + s1 + ch + SHA256_K[i] + w[i]
                    val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                    val maj = (a and b) xor (a and c) xor (b and c)
                    val temp2 = s0 + maj
                    h = g
                    g = f
                    f = e
                    e = d + temp1
                    d = c
                    c = b
                    b = a
                    a = temp1 + temp2
                }
                h0 += a
                h1 += b
                h2 += c
                h3 += d
                h4 += e
                h5 += f
                h6 += g
                h7 += h
                offset += 64
            }
            val hex = "0123456789abcdef"
            val words = intArrayOf(h0, h1, h2, h3, h4, h5, h6, h7)
            return buildString(64) {
                for (word in words) {
                    for (shift in 28 downTo 0 step 4) {
                        append(hex[(word ushr shift) and 0xF])
                    }
                }
            }
        }
    }
}

private val statsFlushScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** Attaches [PonifyPlaybackStatsObserver] inside Compose for the lifetime of `PonifyShell`. */
@Composable
internal fun PonifyPlaybackStatsEffect(
    state: AudioPlayerState,
    manifestTracks: List<PonifyTrackInfo>,
    bridge: PonifyBridge,
) {
    val statsEnabled by bridge.statsEnabled.collectAsState()
    val latestState by rememberUpdatedState(state)
    val latestManifest by rememberUpdatedState(manifestTracks)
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
    DisposableEffect(observer) {
        onDispose {
            statsFlushScope.launch(NonCancellable) {
                observer.flushNow()
            }
        }
    }
    LaunchedEffect(state.currentTrack?.id, state.isPlaying, state.durationMs, statsEnabled, manifestTracks.size) {
        observer.onPlayerState(latestState, latestManifest)
    }
    LaunchedEffect(statsEnabled) {
        while (statsEnabled) {
            delay(2_000L)
            observer.onPlayerState(latestState, latestManifest)
            observer.tick()
        }
    }
}
