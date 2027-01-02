package com.varuna.rustify.spotik.core

import kotlinx.serialization.json.JsonObject

data class LocalTrackRow(
    val relPath: String,
    val trackId: String,
    val absPath: String,
    val sizeBytes: Long,
    val mtimeMs: Long,
    val sha256: String?,
    val format: String?,
    val durationMs: Long?,
    val isrc: String?,
    val updatedAt: String,
    val state: String = "present",
    val missingScans: Int = 0,
    val missingSince: String? = null,
)

data class OutboxRow(
    val opId: String,
    val trackId: String,
    val ts: String,
    val payload: JsonObject,
    val createdAt: String,
    val state: String,
    val attempts: Int,
    val lastError: String?,
)

data class WantedRow(
    val trackId: String,
    val relPath: String,
    val state: String,
    val recipeJson: String,
    val attempts: Int = 0,
    val nextAt: String? = null,
    val lastError: String? = null,
)

data class TrashRow(
    val relPath: String,
    val trackId: String,
    val trashPath: String,
    val state: String,
    val trashedAt: String,
    val expiresAt: String,
    val restoredAt: String? = null,
)

/** Schema v5 playlist row persisted in `playlists` + `playlist_tracks`. */
data class PlaylistRow(
    val playlistId: String,
    val name: String,
    val description: String? = null,
    val coverUrl: String? = null,
    val sourceType: String? = null,
    val sourceUrl: String? = null,
    val trackIds: List<String> = emptyList(),
    val updatedAt: String = "",
    val updatedBy: String = "",
    val deleted: Boolean = false,
    val syncState: String = SYNC_STATE_SYNCED,
) {
    companion object {
        const val SYNC_STATE_SYNCED = "synced"
        const val SYNC_STATE_PENDING_UPSERT = "pending_upsert"
        const val SYNC_STATE_PENDING_DELETE = "pending_delete"
    }
}

/**
 * Shared persistent store contract implemented by Desktop (`SqliteSpotikStore`) and Android
 * (`AndroidSqliteSpotikStore`). Schema v1..v5 stays identical across both platforms.
 * Tokens are never persisted in this store.
 */
interface SpotikStore : SyncStateStore, AutoCloseable {
    val schemaVersion: Int

    fun getMeta(key: String): String?
    fun setMeta(key: String, value: String)
    fun setMetaBatch(values: Map<String, String>)
    fun removeMeta(key: String)

    fun isInitialized(): Boolean
    fun cursorValue(): Long

    fun loadTracks(): List<Track>
    fun loadFieldClocks(): List<FieldClock>
    fun saveMaterialized(
        tracks: List<Track>,
        clocks: List<FieldClock>,
        cursor: Long,
        firstSyncCompleted: Boolean = true,
    )
    fun saveState(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long)

    fun loadLocalTracks(): Map<String, LocalTrackRow>
    fun upsertLocalTrack(row: LocalTrackRow)
    fun deleteLocalTrack(relPath: String)
    fun localTrackByTrackId(trackId: String): LocalTrackRow?

    fun enqueueOutbox(op: WireOp, createdAt: String): Boolean
    fun pendingOutbox(): List<OutboxRow>
    fun outboxByState(state: String): List<OutboxRow>
    fun allOutbox(): List<OutboxRow>
    fun pendingOutboxCount(): Int
    fun markOutboxAttempt(opIds: List<String>)
    fun markOutboxAcked(opIds: List<String>, nowIso: String)
    fun markOutboxFailure(opId: String, error: String, state: String = "pending")
    fun deleteOutboxForTrack(trackId: String, pendingOnly: Boolean = false)

    fun replaceWanted(rows: List<WantedRow>)
    fun loadWanted(): List<WantedRow>

    fun insertTrash(row: TrashRow)
    fun loadTrash(): List<TrashRow>
    fun updateTrashState(relPath: String, state: String, restoredAt: String?)
    fun deleteTrash(relPath: String)

    // Schema v4: offline-first listening stats + opt-out toggle.
    fun recordListeningEvent(event: ListeningEvent)
    fun pendingListeningEvents(limit: Int = 500): List<ListeningEvent>
    fun markListeningEventsSynced(eventIds: List<String>)
    fun loadListeningEvents(sinceMs: Long? = null, untilMs: Long? = null): List<ListeningEvent>
    fun clearListeningEvents()

    fun isStatsEnabled(): Boolean = getMeta(META_STATS_ENABLED)?.let { it != "false" && it != "0" } ?: true
    fun setStatsEnabled(enabled: Boolean) = setMeta(META_STATS_ENABLED, if (enabled) "true" else "false")

    // Schema v5: offline-first playlists.
    fun listPlaylists(includeDeleted: Boolean = false): List<PlaylistRow>
    fun getPlaylist(playlistId: String): PlaylistRow?
    fun upsertPlaylist(row: PlaylistRow)
    fun markPlaylistDeleted(playlistId: String, updatedAt: String)
    fun replacePlaylistsFromServer(rows: List<PlaylistRow>)
    fun listPendingPlaylists(): List<PlaylistRow>
    fun markPlaylistSynced(playlistId: String, serverUpdatedAt: String? = null)

    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 5
        const val META_SCHEMA_VERSION: String = "schema_version"
        const val META_STATS_ENABLED: String = "stats_enabled"
    }
}
