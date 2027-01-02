package com.varuna.rustify.ui.spotik

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.bridge.SimpleAlbum
import com.varuna.rustify.bridge.SimpleArtist
import com.varuna.rustify.bridge.SpotifyImage
import com.varuna.rustify.bridge.TrackRef
import com.varuna.rustify.player.AudioPlayerState
import com.varuna.rustify.player.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlin.math.abs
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

fun PonifyRemoteSession.withOptimisticSeek(
    positionMs: Long,
    nowElapsedMs: Long,
    windowMs: Long = 1_500L,
): PonifyRemoteSession {
    val safePos = positionMs.coerceAtLeast(0L).let { pos ->
        val dur = state.durationMs?.takeIf { it > 0L }
        if (dur != null) pos.coerceAtMost(dur) else pos
    }
    return copy(
        optimisticSeekMs = safePos,
        optimisticSeekUntilElapsedMs = nowElapsedMs + windowMs,
    )
}

fun PonifyRemoteSession.withOptimisticVolume(volume: Float): PonifyRemoteSession =
    copy(state = state.copy(volume = volume.coerceIn(0f, 1f).toDouble()))

const val REMOTE_SESSION_NULL_STATE_STALE_MS: Long = 15_000L
const val REMOTE_SESSION_EPOCH_HOLD_MS: Long = 30_000L

fun reduceRemoteSessionFromDevices(
    current: PonifyRemoteSession?,
    devices: List<PonifyConnectDevice>,
    activeDeviceId: String?,
    localDeviceId: String,
    activeEpoch: Long = 0L,
    nowElapsedMs: Long,
): PonifyRemoteSession? {
    val epochExpired = activeEpoch > 0L && current != null &&
        activeEpoch < current.activeEpoch &&
        (nowElapsedMs - current.receivedAtElapsedMs) > REMOTE_SESSION_EPOCH_HOLD_MS
    if (activeEpoch > 0L && current != null && activeEpoch < current.activeEpoch && !epochExpired) {
        return current
    }
    val resolvedActiveId = activeDeviceId?.trim()?.takeIf { it.isNotEmpty() }
        ?: devices.firstOrNull { it.isActive }?.deviceId?.trim()?.takeIf { it.isNotEmpty() }
    if (resolvedActiveId.isNullOrBlank() || (localDeviceId.isNotBlank() && resolvedActiveId == localDeviceId)) {
        return null
    }
    val dev = devices.firstOrNull { it.deviceId == resolvedActiveId } ?: return null
    val statusLower = dev.status.lowercase()
    if (statusLower == "offline") return null
    val isAlive = statusLower == "online" || statusLower == "sleeping"
    if (!isAlive) return null
    val mergedEpoch = if (epochExpired) activeEpoch else maxOf(activeEpoch, current?.activeEpoch ?: 0L)
    val pb = dev.playbackState
    if (pb == null) {
        val ageMs = if (current != null) nowElapsedMs - current.receivedAtElapsedMs else Long.MAX_VALUE
        return if (current?.targetDeviceId == dev.deviceId && ageMs <= REMOTE_SESSION_NULL_STATE_STALE_MS) {
            current.copy(
                targetDeviceName = dev.deviceName.ifBlank { dev.deviceId },
                targetPlatform = dev.platform,
                activeEpoch = mergedEpoch,
            )
        } else {
            null
        }
    }
    val keepOpt = current?.targetDeviceId == dev.deviceId &&
        current.optimisticSeekMs != null &&
        nowElapsedMs < current.optimisticSeekUntilElapsedMs
    return PonifyRemoteSession(
        targetDeviceId = dev.deviceId,
        targetDeviceName = dev.deviceName.ifBlank { dev.deviceId },
        targetPlatform = dev.platform,
        state = pb,
        activeEpoch = mergedEpoch,
        receivedAtElapsedMs = nowElapsedMs,
        optimisticSeekMs = if (keepOpt) current?.optimisticSeekMs else null,
        optimisticSeekUntilElapsedMs = if (keepOpt) current?.optimisticSeekUntilElapsedMs ?: 0L else 0L,
    )
}

fun reduceRemoteSessionFromState(
    current: PonifyRemoteSession?,
    devices: List<PonifyConnectDevice>,
    eventDeviceId: String,
    eventIsActive: Boolean,
    eventActiveDeviceId: String?,
    state: PonifyConnectPlaybackState,
    localDeviceId: String,
    activeEpoch: Long = 0L,
    nowElapsedMs: Long,
): PonifyRemoteSession? {
    val epochExpired = activeEpoch > 0L && current != null &&
        activeEpoch < current.activeEpoch &&
        (nowElapsedMs - current.receivedAtElapsedMs) > REMOTE_SESSION_EPOCH_HOLD_MS
    if (activeEpoch > 0L && current != null && activeEpoch < current.activeEpoch && !epochExpired) {
        return current
    }
    val resolvedActiveId = eventActiveDeviceId?.trim()?.takeIf { it.isNotEmpty() }
        ?: if (eventIsActive) eventDeviceId.trim().takeIf { it.isNotEmpty() } else current?.targetDeviceId
    if (resolvedActiveId.isNullOrBlank() || (localDeviceId.isNotBlank() && resolvedActiveId == localDeviceId)) {
        return null
    }
    if (eventDeviceId != resolvedActiveId) return current
    val dev = devices.firstOrNull { it.deviceId == eventDeviceId }
    if (dev != null && dev.status.equals("offline", ignoreCase = true)) {
        return null
    }
    val mergedEpoch = if (epochExpired) activeEpoch else maxOf(activeEpoch, current?.activeEpoch ?: 0L)
    val keepOpt = current?.targetDeviceId == eventDeviceId &&
        current.optimisticSeekMs != null &&
        nowElapsedMs < current.optimisticSeekUntilElapsedMs
    return PonifyRemoteSession(
        targetDeviceId = eventDeviceId,
        targetDeviceName = dev?.deviceName?.ifBlank { eventDeviceId }
            ?: current?.takeIf { it.targetDeviceId == eventDeviceId }?.targetDeviceName
            ?: eventDeviceId,
        targetPlatform = dev?.platform
            ?: current?.takeIf { it.targetDeviceId == eventDeviceId }?.targetPlatform.orEmpty(),
        state = state,
        activeEpoch = mergedEpoch,
        receivedAtElapsedMs = nowElapsedMs,
        optimisticSeekMs = if (keepOpt) current?.optimisticSeekMs else null,
        optimisticSeekUntilElapsedMs = if (keepOpt) current?.optimisticSeekUntilElapsedMs ?: 0L else 0L,
    )
}

/** Tracks significant playback state changes for event-driven Connect state pushes. */
class PonifyStatePushTracker {
    private var initialized = false
    private var lastTrackId: String? = null
    private var lastIsPlaying = false
    private var lastShuffle = false
    private var lastRepeatMode = ""
    private var lastQueueSignature = 0
    private var lastVolume = -1f
    private var lastPosMs = 0L
    private var lastPushElapsedMs = 0L

    fun shouldPush(
        trackId: String?,
        state: AudioPlayerState,
        queueSignature: Int,
        nowElapsedMs: Long,
    ): Boolean {
        val posMs = state.positionMs.coerceAtLeast(0L)
        val repeatWire = state.repeatMode.wire()
        if (!initialized) {
            record(trackId, state, queueSignature, nowElapsedMs)
            return true
        }
        val metaChanged = trackId != lastTrackId ||
            state.isPlaying != lastIsPlaying ||
            state.isShuffle != lastShuffle ||
            repeatWire != lastRepeatMode ||
            queueSignature != lastQueueSignature
        val volumeChanged = abs(state.volume - lastVolume) >= 0.02f
        val expectedPos = if (lastIsPlaying && trackId == lastTrackId) {
            lastPosMs + (nowElapsedMs - lastPushElapsedMs).coerceAtLeast(0L)
        } else {
            lastPosMs
        }
        val seekDetected = trackId == lastTrackId && abs(posMs - expectedPos) > 1_500L
        return metaChanged || volumeChanged || seekDetected
    }

    fun record(
        trackId: String?,
        state: AudioPlayerState,
        queueSignature: Int,
        nowElapsedMs: Long,
    ) {
        initialized = true
        lastTrackId = trackId
        lastIsPlaying = state.isPlaying
        lastShuffle = state.isShuffle
        lastRepeatMode = state.repeatMode.wire()
        lastQueueSignature = queueSignature
        lastVolume = state.volume
        lastPosMs = state.positionMs.coerceAtLeast(0L)
        lastPushElapsedMs = nowElapsedMs
    }

    fun reset() {
        initialized = false
    }
}

/** Builds the JSON payload for Connect `play_track` command. */
fun buildPlayTrackCommandPayload(
    trackId: String,
    queueTrackIds: List<String>,
    queueIndex: Int,
    positionMs: Long = 0L,
): String = buildJsonObject {
    put("track_id", trackId)
    put("queue_track_ids", buildJsonArray {
        queueTrackIds.forEach { add(it) }
    })
    put("queue_index", queueIndex.coerceAtLeast(0))
    if (positionMs > 0L) put("position_ms", positionMs)
}.toString()

internal fun PonifyTrackInfo.toLocalFallbackFullTrack(): FullTrack? {
    val uri = playbackUri?.takeIf { it.isNotBlank() }
        ?: localPath?.takeIf { it.isNotBlank() }?.let { raw ->
            if (raw.startsWith("content://") || raw.startsWith("file://")) raw else "file://$raw"
        }
        ?: return null
    val coverImages = artworkUrl?.takeIf { it.isNotBlank() }?.let { listOf(SpotifyImage(it)) }.orEmpty()
    val albumObj = album?.takeIf { it.isNotBlank() }?.let { SimpleAlbum(name = it, images = coverImages) }
        ?: if (coverImages.isNotEmpty()) SimpleAlbum(name = "", images = coverImages) else null
    return FullTrack(
        id = TrackRef.Local(uri).raw,
        name = title.ifBlank { id },
        artists = artists.map { SimpleArtist(name = it) },
        album = albumObj,
        durationMs = (durationMs ?: 0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        externalUri = artworkUrl.orEmpty(),
    )
}

/** Finds manifest metadata for a remote playback state (by `trackId`, then by normalized title/artist). */
internal fun resolveRemoteManifestTrack(
    state: PonifyConnectPlaybackState,
    manifestTracks: List<PonifyTrackInfo>,
): PonifyTrackInfo? {
    val tid = state.trackId?.trim().orEmpty()
    if (tid.isNotEmpty()) {
        manifestTracks.firstOrNull {
            it.id == tid || it.isrc?.equals(tid, ignoreCase = true) == true || it.id.equals("trk_$tid", ignoreCase = true)
        }?.let { return it }
    }
    val title = state.title?.trim().orEmpty()
    if (title.isNotEmpty()) {
        return ponifyManifestTrackForLocal(title, state.artists, manifestTracks)
    }
    return null
}

/** Resolves display metadata for a remote playback state with fallback into [manifestTracks]. */
internal fun resolveRemoteCoverUrl(
    state: PonifyConnectPlaybackState,
    manifestTracks: List<PonifyTrackInfo>,
): String? {
    val manifest = resolveRemoteManifestTrack(state, manifestTracks)
    return ponifyCoverUrl(
        state.artworkUrl,
        manifest?.artworkUrl ?: state.title?.let { ponifyArtworkForLocalTrack(it, state.artists, manifestTracks) },
    )
}

/** Smart play for screens holding `List<FullTrack>`: routes to remote Connect device when active. */
internal fun ponifyPlayLocalTracksSmart(
    bridge: PonifyBridge,
    scope: CoroutineScope,
    tracks: List<FullTrack>,
    startIndex: Int,
    manifestTracks: List<PonifyTrackInfo>,
    player: PlayerController,
) {
    if (tracks.isEmpty()) return
    val idx = startIndex.coerceIn(0, tracks.lastIndex)
    val remote = bridge.remoteSession.value
    if (remote == null) {
        player.loadPlaylist(tracks, idx)
        return
    }
    val queueIds = tracks.map { PonifyConnectController.resolveManifestTrackId(it, manifestTracks).orEmpty() }
        .filter { it.isNotBlank() }
    val targetId = PonifyConnectController.resolveManifestTrackId(tracks[idx], manifestTracks)
        ?.takeIf { it.isNotBlank() } ?: return
    val remoteIdx = queueIds.indexOfFirst { it == targetId }.coerceAtLeast(0)
    val payload = buildPlayTrackCommandPayload(
        trackId = targetId,
        queueTrackIds = queueIds.ifEmpty { listOf(targetId) },
        queueIndex = remoteIdx,
    )
    scope.launch {
        bridge.sendRemoteCommand(remote.targetDeviceId, "play_track", payload)
            .onFailure { com.varuna.rustify.platform.Log.w("PonifyRemoteSession", "play_track failed: ${it.message}") }
    }
}

/** Smart shuffle play for screens holding `List<FullTrack>`: routes to remote Connect device when active. */
internal fun ponifyShuffleLocalTracksSmart(
    bridge: PonifyBridge,
    scope: CoroutineScope,
    tracks: List<FullTrack>,
    manifestTracks: List<PonifyTrackInfo>,
    player: PlayerController,
) {
    if (tracks.isEmpty()) return
    val remote = bridge.remoteSession.value
    if (remote == null) {
        player.shufflePlay(tracks)
        return
    }
    val shuffled = tracks.shuffled()
    val queueIds = shuffled.mapNotNull { PonifyConnectController.resolveManifestTrackId(it, manifestTracks)?.takeIf(String::isNotBlank) }
    val firstId = queueIds.firstOrNull() ?: return
    val payload = buildPlayTrackCommandPayload(
        trackId = firstId,
        queueTrackIds = queueIds,
        queueIndex = 0,
    )
    scope.launch {
        bridge.sendRemoteCommand(remote.targetDeviceId, "set_shuffle", """{"enabled":true}""")
            .onFailure { com.varuna.rustify.platform.Log.w("PonifyRemoteSession", "set_shuffle failed: ${it.message}") }
        bridge.sendRemoteCommand(remote.targetDeviceId, "play_track", payload)
            .onFailure { com.varuna.rustify.platform.Log.w("PonifyRemoteSession", "play_track (shuffle) failed: ${it.message}") }
    }
}

fun computeInterpolatedRemotePositionMs(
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
