package com.varuna.rustify.ui.spotik

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PonifyRemoteSessionTest {
    private val sampleState = PonifyConnectPlaybackState(
        trackId = "t1",
        title = "Track 1",
        positionMs = 12_000L,
        durationMs = 60_000L,
        isPlaying = true,
        volume = 0.7,
        canVolume = true,
    )

    private val remotePc = PonifyConnectDevice(
        deviceId = "pc-1",
        deviceName = "Linux PC",
        platform = "linux",
        status = "online",
        isActive = true,
        playbackState = sampleState,
    )

    private fun initialSession(receivedAtElapsedMs: Long = 1_000L, epoch: Long = 5L) =
        PonifyRemoteSession(
            targetDeviceId = "pc-1",
            targetDeviceName = "Linux PC",
            targetPlatform = "linux",
            state = sampleState,
            activeEpoch = epoch,
            receivedAtElapsedMs = receivedAtElapsedMs,
        )

    @Test
    fun nullPlaybackStateKeepsSessionUntilStaleWindowThenClears() {
        val current = initialSession(receivedAtElapsedMs = 1_000L, epoch = 5L)
        val deviceWithoutState = remotePc.copy(playbackState = null)

        val kept = reduceRemoteSessionFromDevices(
            current = current,
            devices = listOf(deviceWithoutState),
            activeDeviceId = "pc-1",
            localDeviceId = "phone-1",
            activeEpoch = 5L,
            nowElapsedMs = 1_000L + REMOTE_SESSION_NULL_STATE_STALE_MS,
        )
        assertNotNull(kept)
        assertEquals("pc-1", kept.targetDeviceId)

        val cleared = reduceRemoteSessionFromDevices(
            current = current,
            devices = listOf(deviceWithoutState),
            activeDeviceId = "pc-1",
            localDeviceId = "phone-1",
            activeEpoch = 5L,
            nowElapsedMs = 1_000L + REMOTE_SESSION_NULL_STATE_STALE_MS + 1L,
        )
        assertNull(cleared)
    }

    @Test
    fun olderEpochHoldsOnlyWithinGraceWindowForDevicesReducer() {
        val current = initialSession(receivedAtElapsedMs = 2_000L, epoch = 10L)

        // Within 30s grace window: older epoch must NOT roll back / clear
        val held = reduceRemoteSessionFromDevices(
            current = current,
            devices = emptyList(),
            activeDeviceId = "phone-1",
            localDeviceId = "phone-1",
            activeEpoch = 9L,
            nowElapsedMs = 2_000L + REMOTE_SESSION_EPOCH_HOLD_MS,
        )
        assertEquals(current, held)

        // Past 30s grace window: stale session must NOT stick forever
        val released = reduceRemoteSessionFromDevices(
            current = current,
            devices = emptyList(),
            activeDeviceId = "phone-1",
            localDeviceId = "phone-1",
            activeEpoch = 9L,
            nowElapsedMs = 2_000L + REMOTE_SESSION_EPOCH_HOLD_MS + 1L,
        )
        assertNull(released)
    }

    @Test
    fun olderEpochHoldsOnlyWithinGraceWindowForStateReducer() {
        val current = initialSession(receivedAtElapsedMs = 2_000L, epoch = 10L)
        val newState = sampleState.copy(trackId = "t2", positionMs = 5_000L)

        val held = reduceRemoteSessionFromState(
            current = current,
            devices = listOf(remotePc),
            eventDeviceId = "pc-1",
            eventIsActive = true,
            eventActiveDeviceId = "pc-1",
            state = newState,
            localDeviceId = "phone-1",
            activeEpoch = 9L,
            nowElapsedMs = 2_000L + REMOTE_SESSION_EPOCH_HOLD_MS,
        )
        assertEquals(current, held)

        val released = reduceRemoteSessionFromState(
            current = current,
            devices = listOf(remotePc),
            eventDeviceId = "pc-1",
            eventIsActive = true,
            eventActiveDeviceId = "pc-1",
            state = newState,
            localDeviceId = "phone-1",
            activeEpoch = 9L,
            nowElapsedMs = 2_000L + REMOTE_SESSION_EPOCH_HOLD_MS + 1L,
        )
        assertNotNull(released)
        assertEquals("t2", released.state.trackId)
        assertEquals(9L, released.activeEpoch)
    }
}
