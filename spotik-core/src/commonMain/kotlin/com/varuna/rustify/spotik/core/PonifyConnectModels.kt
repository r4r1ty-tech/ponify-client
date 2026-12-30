package com.varuna.rustify.spotik.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class ConnectPlaybackState(
    @SerialName("track_id") val trackId: String? = null,
    val title: String? = null,
    val artists: List<String>? = null,
    val album: String? = null,
    @SerialName("artwork_url") val artworkUrl: String? = null,
    @SerialName("position_ms") val positionMs: Long = 0L,
    @SerialName("duration_ms") val durationMs: Long? = null,
    @SerialName("is_playing") val isPlaying: Boolean = false,
    val volume: Double? = null,
    val shuffle: Boolean? = null,
    @SerialName("repeat_mode") val repeatMode: String? = null,
    @SerialName("queue_track_ids") val queueTrackIds: List<String>? = null,
    @SerialName("queue_index") val queueIndex: Int? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class ConnectDevice(
    @SerialName("device_id") val deviceId: String,
    @SerialName("device_name") val deviceName: String = "",
    val platform: String = "unknown",
    val status: String = "offline",
    @SerialName("is_active") val isActive: Boolean = false,
    val current: Boolean = false,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
    @SerialName("playback_state") val playbackState: ConnectPlaybackState? = null,
)

@Serializable
data class ConnectCommand(
    @SerialName("cmd_id") val cmdId: String? = null,
    @SerialName("from_device_id") val fromDeviceId: String? = null,
    @SerialName("target_device_id") val targetDeviceId: String? = null,
    val type: String,
    val payload: JsonElement? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
)

@Serializable
data class ConnectTransferEvent(
    @SerialName("cmd_id") val cmdId: String? = null,
    @SerialName("from_device_id") val fromDeviceId: String? = null,
    @SerialName("target_device_id") val targetDeviceId: String? = null,
    val type: String = "transfer",
    @SerialName("track_id") val trackId: String = "",
    @SerialName("position_ms") val positionMs: Long = 0L,
    @SerialName("is_playing") val isPlaying: Boolean = false,
    @SerialName("queue_track_ids") val queueTrackIds: List<String>? = null,
    @SerialName("queue_index") val queueIndex: Int = 0,
    val shuffle: Boolean = false,
    @SerialName("repeat_mode") val repeatMode: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
)

@Serializable
data class ConnectTransferRequest(
    @SerialName("target_device_id") val targetDeviceId: String,
    @SerialName("track_id") val trackId: String,
    @SerialName("position_ms") val positionMs: Long = 0L,
    @SerialName("is_playing") val isPlaying: Boolean = true,
    @SerialName("queue_track_ids") val queueTrackIds: List<String>? = null,
    @SerialName("queue_index") val queueIndex: Int = 0,
    val shuffle: Boolean = false,
    @SerialName("repeat_mode") val repeatMode: String? = null,
)

@Serializable
data class ConnectCommandResult(
    val status: String? = null,
    @SerialName("cmd_id") val cmdId: String? = null,
    @SerialName("woke_via_push") val wokeViaPush: Boolean? = null,
    @SerialName("is_active") val isActive: Boolean? = null,
)

sealed interface ConnectEvent {
    data class DevicesUpdated(val devices: List<ConnectDevice>) : ConnectEvent
    data class StateUpdated(
        val deviceId: String,
        val isActive: Boolean,
        val state: ConnectPlaybackState,
    ) : ConnectEvent
    data class CommandReceived(val command: ConnectCommand) : ConnectEvent
    data class TransferReceived(val transfer: ConnectTransferEvent) : ConnectEvent
    data class TrackMissing(
        val fromDeviceId: String? = null,
        val trackId: String? = null,
        val title: String? = null,
        val skippedToTrackId: String? = null,
        val ts: String? = null,
        val payload: JsonElement? = null,
    ) : ConnectEvent
    data class Disconnected(val reason: String? = null, val retryInMs: Long? = null) : ConnectEvent
}

@Serializable
internal data class ConnectDevicesResponse(
    val devices: List<ConnectDevice> = emptyList(),
)

@Serializable
internal data class ConnectPendingCommandsResponse(
    val commands: List<ConnectCommand> = emptyList(),
)

@Serializable
internal data class ConnectStateUpdatedEnvelope(
    @SerialName("device_id") val deviceId: String,
    @SerialName("is_active") val isActive: Boolean = false,
    val state: ConnectPlaybackState,
)

@Serializable
internal data class ConnectCommandRequest(
    @SerialName("target_device_id") val targetDeviceId: String,
    val type: String,
    val payload: JsonElement? = null,
)

@Serializable
internal data class ConnectClientEventRequest(
    val type: String,
    @SerialName("track_id") val trackId: String? = null,
    val title: String? = null,
    @SerialName("skipped_to_track_id") val skippedToTrackId: String? = null,
    val payload: JsonElement? = null,
)

@Serializable
internal data class ConnectTrackMissingEventWire(
    val type: String? = null,
    @SerialName("from_device_id") val fromDeviceId: String? = null,
    @SerialName("track_id") val trackId: String? = null,
    val title: String? = null,
    @SerialName("skipped_to_track_id") val skippedToTrackId: String? = null,
    val ts: String? = null,
    val payload: JsonElement? = null,
)

@Serializable
internal data class ConnectPushEndpointRequest(
    val endpoint: String,
)
