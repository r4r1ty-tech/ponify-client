package com.varuna.rustify.spotik.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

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
    @SerialName("can_volume") val canVolume: Boolean? = null,
    val shuffle: Boolean? = null,
    @SerialName("repeat_mode") val repeatMode: String? = null,
    @SerialName("queue_track_ids") val queueTrackIds: List<String>? = null,
    @SerialName("queue_index") val queueIndex: Int? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("timestamp_ms") val timestampMs: Long = 0L,
    @SerialName("state_seq") val stateSeq: Long = 0L,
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
    @SerialName("track_id") val trackId: String? = null,
    @SerialName("position_ms") val positionMs: Long? = null,
    @SerialName("is_playing") val isPlaying: Boolean? = null,
    @SerialName("queue_track_ids") val queueTrackIds: List<String>? = null,
    @SerialName("queue_index") val queueIndex: Int? = null,
    val shuffle: Boolean? = null,
    @SerialName("repeat_mode") val repeatMode: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
)

/**
 * Converts a `transfer` [ConnectCommand] to [ConnectTransferEvent], reading fields from the nested
 * `payload` JSON object first and falling back to flat fields on the command envelope for
 * compatibility with both server formats. Returns `null` if [ConnectCommand.type] is not
 * `"transfer"` or if no non-blank `track_id` is present.
 */
fun ConnectCommand.toTransferEventOrNull(): ConnectTransferEvent? {
    if (!type.equals("transfer", ignoreCase = true)) return null
    val obj = payload as? JsonObject
    val resolvedTrackId = obj?.stringFieldOrNull("track_id")?.trim()?.takeIf { it.isNotEmpty() }
        ?: trackId?.trim()?.takeIf { it.isNotEmpty() }
        ?: return null
    val resolvedQueueIds = obj?.get("queue_track_ids")?.let { el ->
        (el as? JsonArray)?.mapNotNull { item ->
            runCatching { item.jsonPrimitive.contentOrNull?.trim() }
                .getOrNull()
                ?.takeIf(String::isNotEmpty)
        }
    } ?: queueTrackIds
    return ConnectTransferEvent(
        cmdId = cmdId,
        fromDeviceId = fromDeviceId,
        targetDeviceId = targetDeviceId,
        type = "transfer",
        trackId = resolvedTrackId,
        positionMs = obj?.longFieldOrNull("position_ms") ?: positionMs ?: 0L,
        isPlaying = obj?.boolFieldOrNull("is_playing") ?: isPlaying ?: false,
        queueTrackIds = resolvedQueueIds,
        queueIndex = obj?.intFieldOrNull("queue_index") ?: queueIndex ?: 0,
        shuffle = obj?.boolFieldOrNull("shuffle") ?: shuffle ?: false,
        repeatMode = obj?.stringFieldOrNull("repeat_mode") ?: repeatMode,
        createdAt = createdAt,
        expiresAt = expiresAt,
    )
}

private fun JsonObject.stringFieldOrNull(key: String): String? =
    runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()

private fun JsonObject.longFieldOrNull(key: String): Long? =
    runCatching { this[key]?.jsonPrimitive?.longOrNull }.getOrNull()

private fun JsonObject.intFieldOrNull(key: String): Int? =
    runCatching { this[key]?.jsonPrimitive?.intOrNull }.getOrNull()

private fun JsonObject.boolFieldOrNull(key: String): Boolean? =
    runCatching { this[key]?.jsonPrimitive?.booleanOrNull }.getOrNull()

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
    @SerialName("source_device_id") val sourceDeviceId: String? = null,
)

@Serializable
data class ConnectCommandResult(
    val status: String? = null,
    @SerialName("cmd_id") val cmdId: String? = null,
    @SerialName("woke_via_push") val wokeViaPush: Boolean? = null,
    @SerialName("is_active") val isActive: Boolean? = null,
)

sealed interface ConnectEvent {
    data class DevicesUpdated(
        val devices: List<ConnectDevice>,
        val activeDeviceId: String? = null,
        val activeEpoch: Long = 0L,
        val serverTimeMs: Long = 0L,
        val reason: String? = null,
    ) : ConnectEvent
    data class StateUpdated(
        val deviceId: String,
        val isActive: Boolean,
        val state: ConnectPlaybackState,
        val activeDeviceId: String? = null,
        val activeEpoch: Long = 0L,
        val serverTimeMs: Long = 0L,
        val reason: String? = null,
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
    @SerialName("active_device_id") val activeDeviceId: String? = null,
    @SerialName("active_epoch") val activeEpoch: Long = 0L,
    @SerialName("server_time_ms") val serverTimeMs: Long = 0L,
    val reason: String? = null,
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
    @SerialName("active_device_id") val activeDeviceId: String? = null,
    @SerialName("active_epoch") val activeEpoch: Long = 0L,
    @SerialName("server_time_ms") val serverTimeMs: Long = 0L,
    val reason: String? = null,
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
