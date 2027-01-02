package com.varuna.rustify.spotik.core

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject

/**
 * Android SQLite implementation of [SpotikStore] built directly on [SQLiteOpenHelper] (no Room/KSP).
 * Schema v1..v5 matches Desktop `SqliteSpotikStore` identically. Tokens are never stored here.
 */
class AndroidSqliteSpotikStore(
    context: Context,
    name: String = DEFAULT_DB_NAME,
) : SpotikStore, ListeningEventRejectStore {

    private val helper = SpotikOpenHelper(context.applicationContext, name)
    private val listSer = ListSerializer(String.serializer())

    private val db: SQLiteDatabase
        get() = helper.writableDatabase

    override val schemaVersion: Int
        get() = getMeta(SpotikStore.META_SCHEMA_VERSION)?.toIntOrNull() ?: 0

    private fun <T> transaction(block: (SQLiteDatabase) -> T): T {
        val database = db
        database.beginTransaction()
        try {
            val result = block(database)
            database.setTransactionSuccessful()
            return result
        } finally {
            database.endTransaction()
        }
    }

    private fun putMetaUnsafe(database: SQLiteDatabase, key: String, value: String) {
        val values = ContentValues(2).apply {
            put("key", key)
            put("value", value)
        }
        database.insertWithOnConflict("sync_state", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun getMeta(key: String): String? =
        db.rawQuery("SELECT value FROM sync_state WHERE key=?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    override fun setMeta(key: String, value: String) {
        transaction { putMetaUnsafe(it, key, value) }
    }

    override fun setMetaBatch(values: Map<String, String>) {
        transaction { database ->
            values.forEach { (k, v) -> putMetaUnsafe(database, k, v) }
        }
    }

    override fun removeMeta(key: String) {
        transaction { it.delete("sync_state", "key=?", arrayOf(key)) }
    }

    override fun isInitialized(): Boolean = getMeta("first_sync_completed") == "1"

    override fun cursorValue(): Long = getMeta("cursor")?.toLongOrNull() ?: 0L

    override var cursor: Long
        get() = cursorValue()
        set(value) { setMeta("cursor", value.toString()) }

    override var initialized: Boolean
        get() = isInitialized()
        set(value) {
            if (value) setMeta("first_sync_completed", "1") else removeMeta("first_sync_completed")
        }

    override val tracks: Map<String, Track>
        get() = loadTracks().associateByTo(LinkedHashMap()) { it.id }

    override fun loadTracks(): List<Track> {
        val out = ArrayList<Track>()
        db.rawQuery("SELECT payload, lyrics, synced_lyrics FROM tracks ORDER BY track_id", null).use { c ->
            while (c.moveToNext()) {
                var track = SpotikStorageJson.decodeFromString(Track.serializer(), c.getString(0))
                val lyricsCol = c.getStringOrNull(1)
                val syncedCol = c.getStringOrNull(2)
                if (track.lyrics == null && lyricsCol != null) track = track.copy(lyrics = lyricsCol)
                if (track.syncedLyrics == null && syncedCol != null) track = track.copy(syncedLyrics = syncedCol)
                out += track
            }
        }
        return out
    }

    override fun loadFieldClocks(): List<FieldClock> {
        val out = ArrayList<FieldClock>()
        db.rawQuery(
            "SELECT track_id, field, ts, device_id, op_id FROM field_clocks ORDER BY track_id, field",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out += FieldClock(
                    trackId = c.getString(0),
                    field = c.getString(1),
                    ts = c.getString(2),
                    deviceId = c.getString(3),
                    opId = c.getString(4),
                )
            }
        }
        return out
    }

    override fun fieldClocks(): List<FieldClock> = loadFieldClocks()

    private fun writeTracksUnsafe(
        database: SQLiteDatabase,
        tracks: List<Track>,
        clocks: List<FieldClock>,
    ) {
        database.delete("tracks", null, null)
        database.delete("field_clocks", null, null)
        for (t in tracks) {
            val cv = ContentValues(17).apply {
                put("track_id", t.id)
                putNullableString("path", t.path)
                put("deleted", if (t.deleted) 1 else 0)
                putNullableString("updated_ts", t.updatedAt)
                putNullableString("updated_by", t.updatedBy)
                putNullableString("isrc", t.isrc)
                putNullableString("title", t.title)
                put("artists_json", SpotikStorageJson.encodeToString(listSer, t.artists))
                putNullableString("album", t.album)
                putNullableLong("duration_ms", t.durationMs)
                putNullableLong("size_bytes", t.sizeBytes)
                putNullableString("sha256", t.sha256)
                putNullableString("format", t.format)
                putNullableString("source_json", t.source?.let(CanonicalJson::compact))
                put("payload", SpotikStorageJson.encodeToString(Track.serializer(), t))
                putNullableString("lyrics", t.lyrics)
                putNullableString("synced_lyrics", t.syncedLyrics)
            }
            database.insertOrThrow("tracks", null, cv)
        }
        for (c in clocks) {
            val cv = ContentValues(5).apply {
                put("track_id", c.trackId)
                put("field", c.field)
                put("ts", c.ts)
                put("device_id", c.deviceId)
                put("op_id", c.opId)
            }
            database.insertOrThrow("field_clocks", null, cv)
        }
    }

    override fun saveMaterialized(
        tracks: List<Track>,
        clocks: List<FieldClock>,
        cursor: Long,
        firstSyncCompleted: Boolean,
    ) {
        transaction { database ->
            writeTracksUnsafe(database, tracks, clocks)
            putMetaUnsafe(database, "cursor", cursor.toString())
            if (firstSyncCompleted) putMetaUnsafe(database, "first_sync_completed", "1")
        }
    }

    override fun saveState(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long) {
        transaction { database ->
            writeTracksUnsafe(database, tracks, clocks)
            putMetaUnsafe(database, "cursor", cursor.toString())
        }
    }

    override fun replaceState(
        tracks: List<Track>,
        clocks: List<FieldClock>,
        cursor: Long,
        initialized: Boolean,
    ) {
        saveMaterialized(tracks, clocks, cursor, initialized)
    }

    override fun loadLocalTracks(): Map<String, LocalTrackRow> {
        val out = LinkedHashMap<String, LocalTrackRow>()
        db.rawQuery(
            "SELECT rel_path,track_id,abs_path,size_bytes,mtime_ms,sha256,format,duration_ms,isrc,updated_at,state,missing_scans,missing_since FROM local_tracks",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val row = LocalTrackRow(
                    relPath = c.getString(0),
                    trackId = c.getStringOrNull(1).orEmpty(),
                    absPath = c.getString(2),
                    sizeBytes = c.getLong(3),
                    mtimeMs = c.getLong(4),
                    sha256 = c.getStringOrNull(5),
                    format = c.getStringOrNull(6),
                    durationMs = c.getLongOrNull(7),
                    isrc = c.getStringOrNull(8),
                    updatedAt = c.getString(9),
                    state = c.getString(10),
                    missingScans = c.getInt(11),
                    missingSince = c.getStringOrNull(12),
                )
                out[row.relPath] = row
            }
        }
        return out
    }

    override fun upsertLocalTrack(row: LocalTrackRow) {
        transaction { database ->
            val cv = ContentValues(13).apply {
                put("rel_path", row.relPath)
                put("track_id", row.trackId)
                put("abs_path", row.absPath)
                put("size_bytes", row.sizeBytes)
                put("mtime_ms", row.mtimeMs)
                putNullableString("sha256", row.sha256)
                putNullableString("format", row.format)
                putNullableLong("duration_ms", row.durationMs)
                putNullableString("isrc", row.isrc)
                put("updated_at", row.updatedAt)
                put("state", row.state)
                put("missing_scans", row.missingScans)
                putNullableString("missing_since", row.missingSince)
            }
            database.insertWithOnConflict("local_tracks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    override fun deleteLocalTrack(relPath: String) {
        transaction { it.delete("local_tracks", "rel_path=?", arrayOf(relPath)) }
    }

    override fun localTrackByTrackId(trackId: String): LocalTrackRow? =
        loadLocalTracks().values.firstOrNull { it.trackId == trackId }

    override fun enqueueOutbox(op: WireOp, createdAt: String): Boolean = transaction { database ->
        val cv = ContentValues(7).apply {
            put("op_id", op.opId)
            put("track_id", op.trackId)
            put("ts_hlc", op.ts)
            put("payload", CanonicalJson.compact(op.set))
            put("created_at", createdAt)
            put("state", "pending")
            put("attempts", 0)
        }
        database.insertWithOnConflict("outbox_ops", null, cv, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    override fun pendingOutbox(): List<OutboxRow> = outboxByState("pending")

    override fun outboxByState(state: String): List<OutboxRow> {
        val out = ArrayList<OutboxRow>()
        db.rawQuery(
            "SELECT op_id,track_id,ts_hlc,payload,created_at,state,attempts,last_error FROM outbox_ops WHERE state=? ORDER BY rowid",
            arrayOf(state),
        ).use { c ->
            while (c.moveToNext()) out += readOutboxRow(c)
        }
        return out
    }

    override fun allOutbox(): List<OutboxRow> {
        val out = ArrayList<OutboxRow>()
        db.rawQuery(
            "SELECT op_id,track_id,ts_hlc,payload,created_at,state,attempts,last_error FROM outbox_ops ORDER BY rowid",
            null,
        ).use { c ->
            while (c.moveToNext()) out += readOutboxRow(c)
        }
        return out
    }

    override fun pendingOutboxCount(): Int =
        db.rawQuery("SELECT COUNT(*) FROM outbox_ops WHERE state='pending'", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }

    override fun markOutboxAttempt(opIds: List<String>) {
        if (opIds.isEmpty()) return
        transaction { database ->
            for (id in opIds) {
                database.execSQL(
                    "UPDATE outbox_ops SET attempts=attempts+1 WHERE op_id=? AND state='pending'",
                    arrayOf(id),
                )
            }
        }
    }

    override fun markOutboxAcked(opIds: List<String>, nowIso: String) {
        if (opIds.isEmpty()) return
        transaction { database ->
            val cv = ContentValues(3).apply {
                put("state", "acked")
                put("sent_at", nowIso)
                putNull("last_error")
            }
            for (id in opIds) {
                database.update("outbox_ops", cv, "op_id=?", arrayOf(id))
            }
        }
    }

    override fun markOutboxFailure(opId: String, error: String, state: String) {
        transaction { database ->
            database.execSQL(
                "UPDATE outbox_ops SET attempts=attempts+1, last_error=?, state=? WHERE op_id=?",
                arrayOf(SpotikLog.redact(error).take(500), state, opId),
            )
        }
    }

    override fun deleteOutboxForTrack(trackId: String, pendingOnly: Boolean) {
        transaction { database ->
            if (pendingOnly) {
                database.delete("outbox_ops", "track_id=? AND state='pending'", arrayOf(trackId))
            } else {
                database.delete("outbox_ops", "track_id=?", arrayOf(trackId))
            }
        }
    }

    override fun replaceWanted(rows: List<WantedRow>) {
        transaction { database ->
            database.delete("wanted", null, null)
            for (r in rows) {
                val cv = ContentValues(7).apply {
                    put("track_id", r.trackId)
                    put("rel_path", r.relPath)
                    put("state", r.state)
                    put("recipe_json", r.recipeJson)
                    put("attempts", r.attempts)
                    putNullableString("next_at", r.nextAt)
                    putNullableString("last_error", r.lastError)
                }
                database.insertOrThrow("wanted", null, cv)
            }
        }
    }

    override fun loadWanted(): List<WantedRow> {
        val out = ArrayList<WantedRow>()
        db.rawQuery(
            "SELECT track_id,rel_path,state,recipe_json,attempts,next_at,last_error FROM wanted ORDER BY track_id",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out += WantedRow(
                    trackId = c.getString(0),
                    relPath = c.getString(1),
                    state = c.getString(2),
                    recipeJson = c.getString(3),
                    attempts = c.getInt(4),
                    nextAt = c.getStringOrNull(5),
                    lastError = c.getStringOrNull(6),
                )
            }
        }
        return out
    }

    override fun insertTrash(row: TrashRow) {
        transaction { database ->
            val cv = ContentValues(7).apply {
                put("rel_path", row.relPath)
                put("track_id", row.trackId)
                putNullableString("trash_path", row.trashPath)
                put("state", row.state)
                put("trashed_at", row.trashedAt)
                put("expires_at", row.expiresAt)
                putNullableString("restored_at", row.restoredAt)
            }
            database.insertWithOnConflict("trash_index", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    override fun loadTrash(): List<TrashRow> {
        val out = ArrayList<TrashRow>()
        db.rawQuery(
            "SELECT rel_path,track_id,trash_path,state,trashed_at,expires_at,restored_at FROM trash_index ORDER BY rel_path",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out += TrashRow(
                    relPath = c.getString(0),
                    trackId = c.getString(1),
                    trashPath = c.getStringOrNull(2).orEmpty(),
                    state = c.getString(3),
                    trashedAt = c.getString(4),
                    expiresAt = c.getString(5),
                    restoredAt = c.getStringOrNull(6),
                )
            }
        }
        return out
    }

    override fun updateTrashState(relPath: String, state: String, restoredAt: String?) {
        transaction { database ->
            val cv = ContentValues(2).apply {
                put("state", state)
                putNullableString("restored_at", restoredAt)
            }
            database.update("trash_index", cv, "rel_path=?", arrayOf(relPath))
        }
    }

    override fun deleteTrash(relPath: String) {
        transaction { it.delete("trash_index", "rel_path=?", arrayOf(relPath)) }
    }

    override fun recordListeningEvent(event: ListeningEvent) {
        transaction { database ->
            database.execSQL(
                """INSERT INTO listening_events(
                    event_id, track_id, title, artists_json, album, genres_json,
                    started_at, listened_ms, duration_ms, completed, source_context, synced
                ) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)
                ON CONFLICT(event_id) DO UPDATE SET
                    track_id=excluded.track_id, title=excluded.title, artists_json=excluded.artists_json,
                    album=excluded.album, genres_json=excluded.genres_json, started_at=excluded.started_at,
                    listened_ms=excluded.listened_ms, duration_ms=excluded.duration_ms,
                    completed=excluded.completed, source_context=excluded.source_context,
                    synced=MAX(listening_events.synced, excluded.synced)""",
                arrayOf<Any?>(
                    event.eventId,
                    event.trackId,
                    event.title,
                    SpotikStorageJson.encodeToString(listSer, event.artists),
                    event.album,
                    SpotikStorageJson.encodeToString(listSer, event.genres),
                    event.startedAt,
                    event.listenedMs,
                    event.durationMs,
                    if (event.completed) 1 else 0,
                    event.sourceContext,
                    if (event.synced) 1 else 0,
                ),
            )
        }
    }

    override fun pendingListeningEvents(limit: Int): List<ListeningEvent> {
        val cap = limit.coerceIn(1, 5_000)
        val out = ArrayList<ListeningEvent>()
        db.rawQuery(
            "SELECT event_id,track_id,title,artists_json,album,genres_json,started_at,listened_ms,duration_ms,completed,source_context,synced " +
                "FROM listening_events WHERE synced=0 ORDER BY started_at, event_id LIMIT ?",
            arrayOf(cap.toString()),
        ).use { c ->
            while (c.moveToNext()) out += readListeningEvent(c)
        }
        return out
    }

    override fun markListeningEventsSynced(eventIds: List<String>) {
        if (eventIds.isEmpty()) return
        transaction { database ->
            val cv = ContentValues(1).apply { put("synced", 1) }
            for (id in eventIds) {
                database.update("listening_events", cv, "event_id=?", arrayOf(id))
            }
        }
    }

    override fun markListeningEventsRejected(eventIds: List<String>) {
        if (eventIds.isEmpty()) return
        transaction { database ->
            val cv = ContentValues(1).apply { put("synced", -1) }
            for (id in eventIds) {
                database.update("listening_events", cv, "event_id=?", arrayOf(id))
            }
        }
    }

    override fun loadListeningEvents(sinceMs: Long?, untilMs: Long?): List<ListeningEvent> {
        val out = ArrayList<ListeningEvent>()
        db.rawQuery(
            "SELECT event_id,track_id,title,artists_json,album,genres_json,started_at,listened_ms,duration_ms,completed,source_context,synced " +
                "FROM listening_events ORDER BY started_at, event_id",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val ev = readListeningEvent(c)
                if (sinceMs != null || untilMs != null) {
                    val ms = ListeningStatsTracker.parseIsoUtcMs(ev.startedAt) ?: continue
                    if (sinceMs != null && ms < sinceMs) continue
                    if (untilMs != null && ms > untilMs) continue
                }
                out += ev
            }
        }
        return out
    }

    override fun clearListeningEvents() {
        transaction { it.delete("listening_events", null, null) }
    }

    // --- Schema v5: playlists ---

    private fun loadPlaylistTracksUnsafe(database: SQLiteDatabase, playlistId: String): List<String> {
        val ids = ArrayList<String>()
        database.rawQuery(
            "SELECT track_id FROM playlist_tracks WHERE playlist_id=? ORDER BY position ASC",
            arrayOf(playlistId),
        ).use { c ->
            while (c.moveToNext()) ids += c.getString(0)
        }
        return ids
    }

    private fun upsertPlaylistUnsafe(database: SQLiteDatabase, row: PlaylistRow) {
        database.execSQL(
            """INSERT INTO playlists(
                playlist_id, name, description, cover_url, source_type, source_url,
                updated_at, updated_by, deleted, sync_state
            ) VALUES(?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(playlist_id) DO UPDATE SET
                name=excluded.name, description=excluded.description, cover_url=excluded.cover_url,
                source_type=excluded.source_type, source_url=excluded.source_url,
                updated_at=excluded.updated_at, updated_by=excluded.updated_by,
                deleted=excluded.deleted, sync_state=excluded.sync_state""",
            arrayOf<Any?>(
                row.playlistId,
                row.name,
                row.description,
                row.coverUrl,
                row.sourceType,
                row.sourceUrl,
                row.updatedAt,
                row.updatedBy,
                if (row.deleted) 1 else 0,
                row.syncState,
            ),
        )
        database.delete("playlist_tracks", "playlist_id=?", arrayOf(row.playlistId))
        row.trackIds.forEachIndexed { idx, trackId ->
            val cv = ContentValues(3).apply {
                put("playlist_id", row.playlistId)
                put("position", idx)
                put("track_id", trackId)
            }
            database.insertOrThrow("playlist_tracks", null, cv)
        }
    }

    override fun listPlaylists(includeDeleted: Boolean): List<PlaylistRow> {
        val sql = if (includeDeleted) {
            "SELECT playlist_id,name,description,cover_url,source_type,source_url,updated_at,updated_by,deleted,sync_state FROM playlists ORDER BY lower(name), playlist_id"
        } else {
            "SELECT playlist_id,name,description,cover_url,source_type,source_url,updated_at,updated_by,deleted,sync_state FROM playlists WHERE deleted=0 ORDER BY lower(name), playlist_id"
        }
        val rows = ArrayList<PlaylistRow>()
        val database = db
        database.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) rows += readPlaylistRow(c)
        }
        return rows.map { it.copy(trackIds = loadPlaylistTracksUnsafe(database, it.playlistId)) }
    }

    override fun getPlaylist(playlistId: String): PlaylistRow? {
        val database = db
        val row = database.rawQuery(
            "SELECT playlist_id,name,description,cover_url,source_type,source_url,updated_at,updated_by,deleted,sync_state FROM playlists WHERE playlist_id=?",
            arrayOf(playlistId),
        ).use { c ->
            if (c.moveToFirst()) readPlaylistRow(c) else null
        } ?: return null
        return row.copy(trackIds = loadPlaylistTracksUnsafe(database, playlistId))
    }

    override fun upsertPlaylist(row: PlaylistRow) {
        transaction { database -> upsertPlaylistUnsafe(database, row) }
    }

    override fun markPlaylistDeleted(playlistId: String, updatedAt: String) {
        transaction { database ->
            val cv = ContentValues(3).apply {
                put("deleted", 1)
                put("updated_at", updatedAt)
                put("sync_state", PlaylistRow.SYNC_STATE_PENDING_DELETE)
            }
            database.update("playlists", cv, "playlist_id=?", arrayOf(playlistId))
        }
    }

    override fun replacePlaylistsFromServer(rows: List<PlaylistRow>) {
        transaction { database ->
            val pendingIds = HashSet<String>()
            database.rawQuery(
                "SELECT playlist_id FROM playlists WHERE sync_state<>?",
                arrayOf(PlaylistRow.SYNC_STATE_SYNCED),
            ).use { c ->
                while (c.moveToNext()) pendingIds += c.getString(0)
            }
            val serverIds = rows.mapTo(HashSet()) { it.playlistId }
            val existingSyncedIds = ArrayList<String>()
            database.rawQuery(
                "SELECT playlist_id FROM playlists WHERE sync_state=?",
                arrayOf(PlaylistRow.SYNC_STATE_SYNCED),
            ).use { c ->
                while (c.moveToNext()) existingSyncedIds += c.getString(0)
            }
            for (id in existingSyncedIds) {
                if (id !in serverIds) {
                    database.delete("playlists", "playlist_id=?", arrayOf(id))
                }
            }
            for (row in rows) {
                if (row.playlistId in pendingIds) continue
                upsertPlaylistUnsafe(database, row.copy(syncState = PlaylistRow.SYNC_STATE_SYNCED))
            }
        }
    }

    override fun listPendingPlaylists(): List<PlaylistRow> {
        val rows = ArrayList<PlaylistRow>()
        val database = db
        database.rawQuery(
            "SELECT playlist_id,name,description,cover_url,source_type,source_url,updated_at,updated_by,deleted,sync_state FROM playlists WHERE sync_state<>? ORDER BY updated_at, playlist_id",
            arrayOf(PlaylistRow.SYNC_STATE_SYNCED),
        ).use { c ->
            while (c.moveToNext()) rows += readPlaylistRow(c)
        }
        return rows.map { it.copy(trackIds = loadPlaylistTracksUnsafe(database, it.playlistId)) }
    }

    override fun markPlaylistSynced(playlistId: String, serverUpdatedAt: String?) {
        transaction { database ->
            val cv = ContentValues(2).apply {
                put("sync_state", PlaylistRow.SYNC_STATE_SYNCED)
                if (serverUpdatedAt != null) put("updated_at", serverUpdatedAt)
            }
            database.update("playlists", cv, "playlist_id=?", arrayOf(playlistId))
        }
    }

    private fun readPlaylistRow(c: Cursor): PlaylistRow = PlaylistRow(
        playlistId = c.getString(0),
        name = c.getString(1),
        description = c.getStringOrNull(2),
        coverUrl = c.getStringOrNull(3),
        sourceType = c.getStringOrNull(4),
        sourceUrl = c.getStringOrNull(5),
        trackIds = emptyList(),
        updatedAt = c.getString(6),
        updatedBy = c.getString(7),
        deleted = c.getInt(8) != 0,
        syncState = c.getString(9),
    )

    override fun close() {
        helper.close()
    }

    private fun readOutboxRow(c: Cursor): OutboxRow = OutboxRow(
        opId = c.getString(0),
        trackId = c.getString(1),
        ts = c.getString(2),
        payload = SpotikJson.parseToJsonElement(c.getString(3)) as JsonObject,
        createdAt = c.getString(4),
        state = c.getString(5),
        attempts = c.getInt(6),
        lastError = c.getStringOrNull(7),
    )

    private fun readListeningEvent(c: Cursor): ListeningEvent = ListeningEvent(
        eventId = c.getString(0),
        trackId = c.getString(1),
        title = c.getStringOrNull(2),
        artists = runCatching { SpotikStorageJson.decodeFromString(listSer, c.getString(3)) }.getOrDefault(emptyList()),
        album = c.getStringOrNull(4),
        genres = runCatching { SpotikStorageJson.decodeFromString(listSer, c.getString(5)) }.getOrDefault(emptyList()),
        startedAt = c.getString(6),
        listenedMs = c.getLong(7),
        durationMs = c.getLongOrNull(8),
        completed = c.getInt(9) != 0,
        sourceContext = c.getStringOrNull(10),
        synced = c.getInt(11) == 1,
    )

    private fun Cursor.getStringOrNull(index: Int): String? = if (isNull(index)) null else getString(index)
    private fun Cursor.getLongOrNull(index: Int): Long? = if (isNull(index)) null else getLong(index)

    private fun ContentValues.putNullableString(key: String, value: String?) {
        if (value == null) putNull(key) else put(key, value)
    }

    private fun ContentValues.putNullableLong(key: String, value: Long?) {
        if (value == null) putNull(key) else put(key, value)
    }

    private class SpotikOpenHelper(
        context: Context,
        name: String,
    ) : SQLiteOpenHelper(context, name, null, SpotikStore.CURRENT_SCHEMA_VERSION) {

        override fun onConfigure(db: SQLiteDatabase) {
            super.onConfigure(db)
            db.enableWriteAheadLogging()
            db.setForeignKeyConstraintsEnabled(true)
            db.rawQuery("PRAGMA busy_timeout=5000", null).use { it.moveToFirst() }
            db.rawQuery("PRAGMA synchronous=NORMAL", null).use { it.moveToFirst() }
        }

        override fun onCreate(db: SQLiteDatabase) {
            migrateSchema(db)
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            migrateSchema(db)
        }

        private fun migrateSchema(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS sync_state (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
            db.execSQL("""CREATE TABLE IF NOT EXISTS local_tracks (
                rel_path TEXT PRIMARY KEY, track_id TEXT, abs_path TEXT NOT NULL,
                size_bytes INTEGER NOT NULL, mtime_ms INTEGER NOT NULL, sha256 TEXT,
                format TEXT, duration_ms INTEGER, isrc TEXT, updated_at TEXT NOT NULL,
                state TEXT NOT NULL DEFAULT 'present', missing_scans INTEGER NOT NULL DEFAULT 0,
                missing_since TEXT
            )""")
            db.execSQL("""CREATE TABLE IF NOT EXISTS outbox_ops (
                op_id TEXT PRIMARY KEY, track_id TEXT NOT NULL, ts_hlc TEXT NOT NULL,
                payload TEXT NOT NULL, created_at TEXT NOT NULL, sent_at TEXT,
                attempts INTEGER NOT NULL DEFAULT 0, last_error TEXT, state TEXT NOT NULL DEFAULT 'pending'
            )""")
            db.execSQL("""CREATE TABLE IF NOT EXISTS tracks (
                track_id TEXT PRIMARY KEY, path TEXT, deleted INTEGER NOT NULL DEFAULT 0,
                updated_ts TEXT, updated_by TEXT, isrc TEXT, title TEXT, artists_json TEXT,
                album TEXT, duration_ms INTEGER, size_bytes INTEGER, sha256 TEXT, format TEXT,
                source_json TEXT, payload TEXT NOT NULL, lyrics TEXT, synced_lyrics TEXT
            )""")
            db.execSQL("""CREATE TABLE IF NOT EXISTS field_clocks (
                track_id TEXT NOT NULL, field TEXT NOT NULL, ts TEXT NOT NULL,
                device_id TEXT NOT NULL, op_id TEXT NOT NULL,
                PRIMARY KEY(track_id, field)
            )""")
            db.execSQL("""CREATE TABLE IF NOT EXISTS wanted (
                track_id TEXT PRIMARY KEY, rel_path TEXT NOT NULL, state TEXT NOT NULL,
                recipe_json TEXT NOT NULL, attempts INTEGER NOT NULL DEFAULT 0,
                next_at TEXT, last_error TEXT
            )""")
            db.execSQL("""CREATE TABLE IF NOT EXISTS trash_index (
                rel_path TEXT PRIMARY KEY, track_id TEXT NOT NULL, trash_path TEXT,
                state TEXT NOT NULL DEFAULT 'trashed', trashed_at TEXT NOT NULL,
                expires_at TEXT NOT NULL, restored_at TEXT
            )""")
            db.execSQL("""CREATE TABLE IF NOT EXISTS listening_events (
                event_id TEXT PRIMARY KEY, track_id TEXT NOT NULL, title TEXT,
                artists_json TEXT NOT NULL DEFAULT '[]', album TEXT,
                genres_json TEXT NOT NULL DEFAULT '[]', started_at TEXT NOT NULL,
                listened_ms INTEGER NOT NULL, duration_ms INTEGER,
                completed INTEGER NOT NULL DEFAULT 0, source_context TEXT,
                synced INTEGER NOT NULL DEFAULT 0
            )""")
            db.execSQL("""CREATE TABLE IF NOT EXISTS playlists (
                playlist_id TEXT PRIMARY KEY, name TEXT NOT NULL,
                description TEXT, cover_url TEXT,
                source_type TEXT, source_url TEXT,
                updated_at TEXT NOT NULL DEFAULT '', updated_by TEXT NOT NULL DEFAULT '',
                deleted INTEGER NOT NULL DEFAULT 0, sync_state TEXT NOT NULL DEFAULT 'synced'
            )""")
            db.execSQL("""CREATE TABLE IF NOT EXISTS playlist_tracks (
                playlist_id TEXT NOT NULL, position INTEGER NOT NULL, track_id TEXT NOT NULL,
                PRIMARY KEY(playlist_id, position),
                FOREIGN KEY(playlist_id) REFERENCES playlists(playlist_id) ON DELETE CASCADE
            )""")

            ensureColumn(db, "local_tracks", "state", "TEXT NOT NULL DEFAULT 'present'")
            ensureColumn(db, "local_tracks", "missing_scans", "INTEGER NOT NULL DEFAULT 0")
            ensureColumn(db, "local_tracks", "missing_since", "TEXT")
            ensureColumn(db, "outbox_ops", "attempts", "INTEGER NOT NULL DEFAULT 0")
            ensureColumn(db, "outbox_ops", "last_error", "TEXT")
            ensureColumn(db, "outbox_ops", "state", "TEXT NOT NULL DEFAULT 'pending'")
            ensureColumn(db, "tracks", "lyrics", "TEXT")
            ensureColumn(db, "tracks", "synced_lyrics", "TEXT")

            db.execSQL("CREATE INDEX IF NOT EXISTS idx_tracks_deleted ON tracks(deleted)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_tracks_path ON tracks(path)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_tracks_isrc ON tracks(isrc)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_outbox_state ON outbox_ops(state)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_trash_track ON trash_index(track_id)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_listening_events_synced ON listening_events(synced)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_listening_events_started_at ON listening_events(started_at)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_playlist_tracks_track ON playlist_tracks(track_id)")
            db.execSQL(
                "INSERT OR IGNORE INTO sync_state(key,value) VALUES(?,?)",
                arrayOf(SpotikStore.META_STATS_ENABLED, "true"),
            )
            db.execSQL(
                "INSERT INTO sync_state(key,value) VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
                arrayOf(SpotikStore.META_SCHEMA_VERSION, SpotikStore.CURRENT_SCHEMA_VERSION.toString()),
            )
        }

        private fun ensureColumn(db: SQLiteDatabase, table: String, column: String, definition: String) {
            val exists = db.rawQuery("PRAGMA table_info($table)", null).use { c ->
                val nameIdx = c.getColumnIndex("name")
                var found = false
                while (c.moveToNext()) {
                    if (nameIdx >= 0 && c.getString(nameIdx) == column) {
                        found = true
                        break
                    }
                }
                found
            }
            if (!exists) {
                db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
            }
        }
    }

    companion object {
        const val DEFAULT_DB_NAME = "ponify.sqlite"
    }
}
