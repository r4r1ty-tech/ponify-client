package com.varuna.rustify.spotik.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Local SQLite listening event row (`synced` is never sent to the server wire format). */
@Serializable
data class ListeningEvent(
    @SerialName("event_id") val eventId: String,
    @SerialName("track_id") val trackId: String,
    val title: String? = null,
    val artists: List<String> = emptyList(),
    val album: String? = null,
    val genres: List<String> = emptyList(),
    @SerialName("started_at") val startedAt: String,
    @SerialName("listened_ms") val listenedMs: Long,
    @SerialName("duration_ms") val durationMs: Long? = null,
    val completed: Boolean = false,
    @SerialName("source_context") val sourceContext: String? = null,
    val synced: Boolean = false,
)

/**
 * Strict wire DTO matching `statsEventWire` in `server/internal/api/stats.go`.
 * Never includes `synced` (server uses `protocol.DecodeStrict`).
 */
@Serializable
internal data class ListeningEventWire(
    @SerialName("event_id") val eventId: String,
    @SerialName("track_id") val trackId: String,
    val title: String? = null,
    val artists: List<String>? = null,
    val album: String? = null,
    val genres: List<String>? = null,
    @SerialName("started_at") val startedAt: String,
    @SerialName("listened_ms") val listenedMs: Long,
    @SerialName("duration_ms") val durationMs: Long? = null,
    val completed: Boolean? = null,
    @SerialName("source_context") val sourceContext: String? = null,
)

internal fun ListeningEvent.toWire(): ListeningEventWire {
    val cleanArtists = artists.map { it.trim() }.filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() }
    val cleanGenres = genres.map { it.trim() }.filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() }
    return ListeningEventWire(
        eventId = eventId,
        trackId = trackId,
        title = title?.takeIf { it.isNotEmpty() },
        artists = cleanArtists,
        album = album?.takeIf { it.isNotEmpty() },
        genres = cleanGenres,
        startedAt = startedAt,
        listenedMs = listenedMs,
        durationMs = durationMs?.takeIf { it > 0L },
        completed = if (completed) true else null,
        sourceContext = sourceContext?.takeIf { it.isNotEmpty() },
    )
}

/** Strict period keys accepted by `GET /v1/stats/summary?period=...`. */
enum class StatsPeriod(val key: String, val windowMs: Long?) {
    DAYS_7("7d", 7L * 86_400_000L),
    DAYS_30("30d", 30L * 86_400_000L),
    DAYS_365("365d", 365L * 86_400_000L),
    ALL("all", null),
}

@Serializable
data class TopTrackStat(
    @SerialName("track_id") val trackId: String,
    val title: String = "",
    val artists: List<String> = emptyList(),
    val album: String = "",
    val plays: Long,
    @SerialName("listened_ms") val listenedMs: Long,
)

@Serializable
data class TopNameStat(
    val name: String,
    val plays: Long,
    @SerialName("listened_ms") val listenedMs: Long,
)

@Serializable
data class DeviceStats(
    @SerialName("device_id") val deviceId: String,
    val plays: Long,
    @SerialName("listened_ms") val listenedMs: Long,
)

@Serializable
data class ListeningStatsSummary(
    val period: String,
    @SerialName("total_listened_ms") val totalListenedMs: Long,
    @SerialName("total_plays") val totalPlays: Long,
    @SerialName("top_tracks") val topTracks: List<TopTrackStat> = emptyList(),
    @SerialName("top_artists") val topArtists: List<TopNameStat> = emptyList(),
    @SerialName("top_albums") val topAlbums: List<TopNameStat> = emptyList(),
    @SerialName("top_genres") val topGenres: List<TopNameStat> = emptyList(),
    @SerialName("by_device") val byDevice: List<DeviceStats> = emptyList(),
)

@Serializable
internal data class StatsEventsBatchRequest(
    val events: List<ListeningEventWire>,
)

@Serializable
data class StatsEventsBatchResponse(
    val accepted: Int = 0,
    val duplicates: Int = 0,
)

@Serializable
data class StatsDeleteResponse(
    val status: String = "deleted",
    val deleted: Long = 0L,
)
