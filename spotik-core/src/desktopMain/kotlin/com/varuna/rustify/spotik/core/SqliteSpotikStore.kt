package com.varuna.rustify.spotik.core

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager

/**
 * Production SQLite store for the Linux CLI/GUI sync (`docs/spec/03-DATA-AND-SYNC.md` §12).
 *
 * WAL mode, `busy_timeout=5000`, transactional multi-row writes and idempotent schema migrations.
 * Tokens are never written here. The on-disk file is `ponify.sqlite`; internal module/class and
 * table names (`spotik-core`, `SqliteSpotikStore`, `tracks`, `local_tracks`, `outbox_ops`, ...)
 * are legacy internal identifiers kept unchanged for compatibility.
 */
class SqliteSpotikStore(val path: Path) : SpotikStore, ListeningEventRejectStore {
    private val connection: Connection
    private var txDepth = 0

    init {
        path.toAbsolutePath().parent?.let { Files.createDirectories(it) }
        connection = DriverManager.getConnection("jdbc:sqlite:${path.toAbsolutePath()}")
        connection.createStatement().use { st ->
            st.execute("PRAGMA journal_mode=WAL")
            st.execute("PRAGMA busy_timeout=5000")
            st.execute("PRAGMA synchronous=NORMAL")
            st.execute("PRAGMA foreign_keys=ON")
        }
        migrate()
    }

    override val schemaVersion: Int
        get() = getMeta(SpotikStore.META_SCHEMA_VERSION)?.toIntOrNull() ?: 0

    private fun migrate() {
        transaction {
            connection.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE IF NOT EXISTS sync_state (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
                st.executeUpdate("""CREATE TABLE IF NOT EXISTS local_tracks (
                    rel_path TEXT PRIMARY KEY, track_id TEXT, abs_path TEXT NOT NULL,
                    size_bytes INTEGER NOT NULL, mtime_ms INTEGER NOT NULL, sha256 TEXT,
                    format TEXT, duration_ms INTEGER, isrc TEXT, updated_at TEXT NOT NULL,
                    state TEXT NOT NULL DEFAULT 'present', missing_scans INTEGER NOT NULL DEFAULT 0,
                    missing_since TEXT
                )""")
                st.executeUpdate("""CREATE TABLE IF NOT EXISTS outbox_ops (
                    op_id TEXT PRIMARY KEY, track_id TEXT NOT NULL, ts_hlc TEXT NOT NULL,
                    payload TEXT NOT NULL, created_at TEXT NOT NULL, sent_at TEXT,
                    attempts INTEGER NOT NULL DEFAULT 0, last_error TEXT, state TEXT NOT NULL DEFAULT 'pending'
                )""")
                st.executeUpdate("""CREATE TABLE IF NOT EXISTS tracks (
                    track_id TEXT PRIMARY KEY, path TEXT, deleted INTEGER NOT NULL DEFAULT 0,
                    updated_ts TEXT, updated_by TEXT, isrc TEXT, title TEXT, artists_json TEXT,
                    album TEXT, duration_ms INTEGER, size_bytes INTEGER, sha256 TEXT, format TEXT,
                    source_json TEXT, payload TEXT NOT NULL, lyrics TEXT, synced_lyrics TEXT
                )""")
                st.executeUpdate("""CREATE TABLE IF NOT EXISTS field_clocks (
                    track_id TEXT NOT NULL, field TEXT NOT NULL, ts TEXT NOT NULL,
                    device_id TEXT NOT NULL, op_id TEXT NOT NULL,
                    PRIMARY KEY(track_id, field)
                )""")
                st.executeUpdate("""CREATE TABLE IF NOT EXISTS wanted (
                    track_id TEXT PRIMARY KEY, rel_path TEXT NOT NULL, state TEXT NOT NULL,
                    recipe_json TEXT NOT NULL, attempts INTEGER NOT NULL DEFAULT 0,
                    next_at TEXT, last_error TEXT
                )""")
                st.executeUpdate("""CREATE TABLE IF NOT EXISTS trash_index (
                    rel_path TEXT PRIMARY KEY, track_id TEXT NOT NULL, trash_path TEXT,
                    state TEXT NOT NULL DEFAULT 'trashed', trashed_at TEXT NOT NULL,
                    expires_at TEXT NOT NULL, restored_at TEXT
                )""")
                st.executeUpdate("""CREATE TABLE IF NOT EXISTS listening_events (
                    event_id TEXT PRIMARY KEY, track_id TEXT NOT NULL, title TEXT,
                    artists_json TEXT NOT NULL DEFAULT '[]', album TEXT,
                    genres_json TEXT NOT NULL DEFAULT '[]', started_at TEXT NOT NULL,
                    listened_ms INTEGER NOT NULL, duration_ms INTEGER,
                    completed INTEGER NOT NULL DEFAULT 0, source_context TEXT,
                    synced INTEGER NOT NULL DEFAULT 0
                )""")
                st.executeUpdate("""CREATE TABLE IF NOT EXISTS playlists (
                    playlist_id TEXT PRIMARY KEY, name TEXT NOT NULL,
                    description TEXT, cover_url TEXT,
                    source_type TEXT, source_url TEXT,
                    updated_at TEXT NOT NULL DEFAULT '', updated_by TEXT NOT NULL DEFAULT '',
                    deleted INTEGER NOT NULL DEFAULT 0, sync_state TEXT NOT NULL DEFAULT 'synced'
                )""")
                st.executeUpdate("""CREATE TABLE IF NOT EXISTS playlist_tracks (
                    playlist_id TEXT NOT NULL, position INTEGER NOT NULL, track_id TEXT NOT NULL,
                    PRIMARY KEY(playlist_id, position),
                    FOREIGN KEY(playlist_id) REFERENCES playlists(playlist_id) ON DELETE CASCADE
                )""")
            }
            // Additive migrations for databases created by earlier spike schemas.
            ensureColumn("local_tracks", "state", "TEXT NOT NULL DEFAULT 'present'")
            ensureColumn("local_tracks", "missing_scans", "INTEGER NOT NULL DEFAULT 0")
            ensureColumn("local_tracks", "missing_since", "TEXT")
            ensureColumn("outbox_ops", "attempts", "INTEGER NOT NULL DEFAULT 0")
            ensureColumn("outbox_ops", "last_error", "TEXT")
            ensureColumn("outbox_ops", "state", "TEXT NOT NULL DEFAULT 'pending'")
            ensureColumn("tracks", "lyrics", "TEXT")
            ensureColumn("tracks", "synced_lyrics", "TEXT")
            connection.createStatement().use { st ->
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_tracks_deleted ON tracks(deleted)")
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_tracks_path ON tracks(path)")
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_tracks_isrc ON tracks(isrc)")
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_outbox_state ON outbox_ops(state)")
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_trash_track ON trash_index(track_id)")
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_listening_events_synced ON listening_events(synced)")
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_listening_events_started_at ON listening_events(started_at)")
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_playlist_tracks_track ON playlist_tracks(track_id)")
                st.executeUpdate("INSERT OR IGNORE INTO sync_state(key,value) VALUES('${SpotikStore.META_STATS_ENABLED}','true')")
            }
            putMetaUnsafe(SpotikStore.META_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION.toString())
        }
    }

    private fun ensureColumn(table: String, column: String, definition: String) {
        val exists = connection.prepareStatement("PRAGMA table_info($table)").use { ps ->
            ps.executeQuery().use { rs ->
                var found = false
                while (rs.next()) {
                    if (rs.getString("name") == column) { found = true; break }
                }
                found
            }
        }
        if (!exists) {
            connection.createStatement().use { it.executeUpdate("ALTER TABLE $table ADD COLUMN $column $definition") }
        }
    }

    /** Reentrant transaction helper; nested calls join the outer transaction. */
    fun <T> transaction(block: () -> T): T {
        if (txDepth > 0) {
            txDepth += 1
            try {
                return block()
            } finally {
                txDepth -= 1
            }
        }
        val old = connection.autoCommit
        connection.autoCommit = false
        txDepth = 1
        try {
            val result = block()
            connection.commit()
            return result
        } catch (e: Throwable) {
            runCatching { connection.rollback() }
            throw e
        } finally {
            txDepth = 0
            connection.autoCommit = old
        }
    }

    fun <T> atomic(block: SqliteSpotikStore.() -> T): T = transaction { block() }

    private fun putMetaUnsafe(key: String, value: String) {
        connection.prepareStatement("INSERT INTO sync_state(key,value) VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value").use { ps ->
            ps.setString(1, key); ps.setString(2, value); ps.executeUpdate()
        }
    }

    override fun getMeta(key: String): String? =
        connection.prepareStatement("SELECT value FROM sync_state WHERE key=?").use { ps ->
            ps.setString(1, key)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
        }

    override fun setMeta(key: String, value: String) = transaction { putMetaUnsafe(key, value) }

    override fun setMetaBatch(values: Map<String, String>) = transaction {
        values.forEach { (k, v) -> putMetaUnsafe(k, v) }
    }

    override fun removeMeta(key: String) {
        transaction {
            connection.prepareStatement("DELETE FROM sync_state WHERE key=?").use { it.setString(1, key); it.executeUpdate() }
        }
    }

    override fun isInitialized(): Boolean = getMeta("first_sync_completed") == "1"

    override fun cursorValue(): Long = getMeta("cursor")?.toLongOrNull() ?: 0L

    override var cursor: Long
        get() = cursorValue()
        set(value) { setMeta("cursor", value.toString()) }

    override var initialized: Boolean
        get() = isInitialized()
        set(value) { if (value) setMeta("first_sync_completed", "1") else removeMeta("first_sync_completed") }

    override val tracks: Map<String, Track>
        get() = loadTracks().associateByTo(LinkedHashMap()) { it.id }

    override fun loadTracks(): List<Track> {
        val out = ArrayList<Track>()
        connection.prepareStatement("SELECT payload, lyrics, synced_lyrics FROM tracks ORDER BY track_id").use { ps ->
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    var track = SpotikStorageJson.decodeFromString(Track.serializer(), rs.getString(1))
                    val lyricsCol = rs.getString(2)
                    val syncedCol = rs.getString(3)
                    if (track.lyrics == null && lyricsCol != null) track = track.copy(lyrics = lyricsCol)
                    if (track.syncedLyrics == null && syncedCol != null) track = track.copy(syncedLyrics = syncedCol)
                    out += track
                }
            }
        }
        return out
    }

    override fun loadFieldClocks(): List<FieldClock> {
        val out = ArrayList<FieldClock>()
        connection.prepareStatement("SELECT track_id, field, ts, device_id, op_id FROM field_clocks ORDER BY track_id, field").use { ps ->
            ps.executeQuery().use { rs ->
                while (rs.next()) out += FieldClock(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5))
            }
        }
        return out
    }

    override fun fieldClocks(): List<FieldClock> = loadFieldClocks()

    private fun writeTracksUnsafe(tracks: List<Track>, clocks: List<FieldClock>) {
        connection.createStatement().use { it.executeUpdate("DELETE FROM tracks"); it.executeUpdate("DELETE FROM field_clocks") }
        connection.prepareStatement("""INSERT INTO tracks(track_id,path,deleted,updated_ts,updated_by,isrc,title,artists_json,album,duration_ms,size_bytes,sha256,format,source_json,payload,lyrics,synced_lyrics)
            VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""").use { ps ->
            for (t in tracks) {
                ps.setString(1, t.id); ps.setString(2, t.path); ps.setInt(3, if (t.deleted) 1 else 0)
                ps.setString(4, t.updatedAt); ps.setString(5, t.updatedBy); ps.setString(6, t.isrc); ps.setString(7, t.title)
                ps.setString(8, SpotikStorageJson.encodeToString(ListSerializer(String.serializer()), t.artists))
                ps.setString(9, t.album); ps.setObject(10, t.durationMs); ps.setObject(11, t.sizeBytes)
                ps.setString(12, t.sha256); ps.setString(13, t.format); ps.setString(14, t.source?.let(CanonicalJson::compact))
                ps.setString(15, SpotikStorageJson.encodeToString(Track.serializer(), t))
                ps.setString(16, t.lyrics)
                ps.setString(17, t.syncedLyrics)
                ps.executeUpdate()
            }
        }
        connection.prepareStatement("INSERT INTO field_clocks(track_id,field,ts,device_id,op_id) VALUES(?,?,?,?,?)").use { ps ->
            for (c in clocks) {
                ps.setString(1, c.trackId); ps.setString(2, c.field); ps.setString(3, c.ts); ps.setString(4, c.deviceId); ps.setString(5, c.opId)
                ps.executeUpdate()
            }
        }
    }

    /** First sync or full materialized replace + cursor in one transaction. */
    override fun saveMaterialized(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long, firstSyncCompleted: Boolean) {
        transaction {
            writeTracksUnsafe(tracks, clocks)
            putMetaUnsafe("cursor", cursor.toString())
            if (firstSyncCompleted) putMetaUnsafe("first_sync_completed", "1")
        }
    }

    /** Apply pulled ops/cursor atomically (materialized state replaced in the same transaction). */
    override fun saveState(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long) {
        transaction {
            writeTracksUnsafe(tracks, clocks)
            putMetaUnsafe("cursor", cursor.toString())
        }
    }

    override fun replaceState(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long, initialized: Boolean) {
        transaction {
            writeTracksUnsafe(tracks, clocks)
            putMetaUnsafe("cursor", cursor.toString())
            if (initialized) putMetaUnsafe("first_sync_completed", "1")
        }
    }

    override fun loadLocalTracks(): Map<String, LocalTrackRow> {
        val out = LinkedHashMap<String, LocalTrackRow>()
        connection.prepareStatement("SELECT rel_path,track_id,abs_path,size_bytes,mtime_ms,sha256,format,duration_ms,isrc,updated_at,state,missing_scans,missing_since FROM local_tracks").use { ps ->
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    val row = LocalTrackRow(
                        relPath = rs.getString(1), trackId = rs.getString(2), absPath = rs.getString(3),
                        sizeBytes = rs.getLong(4), mtimeMs = rs.getLong(5), sha256 = rs.getString(6),
                        format = rs.getString(7), durationMs = (rs.getObject(8) as? Number)?.toLong(),
                        isrc = rs.getString(9), updatedAt = rs.getString(10), state = rs.getString(11),
                        missingScans = rs.getInt(12), missingSince = rs.getString(13),
                    )
                    out[row.relPath] = row
                }
            }
        }
        return out
    }

    override fun upsertLocalTrack(row: LocalTrackRow) = transaction { upsertLocalTrackUnsafe(row) }

    fun upsertLocalTrackUnsafe(row: LocalTrackRow) {
        connection.prepareStatement("""INSERT INTO local_tracks(rel_path,track_id,abs_path,size_bytes,mtime_ms,sha256,format,duration_ms,isrc,updated_at,state,missing_scans,missing_since)
            VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(rel_path) DO UPDATE SET
            track_id=excluded.track_id, abs_path=excluded.abs_path, size_bytes=excluded.size_bytes, mtime_ms=excluded.mtime_ms,
            sha256=excluded.sha256, format=excluded.format, duration_ms=excluded.duration_ms, isrc=excluded.isrc,
            updated_at=excluded.updated_at, state=excluded.state, missing_scans=excluded.missing_scans, missing_since=excluded.missing_since""").use { ps ->
            ps.setString(1, row.relPath); ps.setString(2, row.trackId); ps.setString(3, row.absPath)
            ps.setLong(4, row.sizeBytes); ps.setLong(5, row.mtimeMs); ps.setString(6, row.sha256)
            ps.setString(7, row.format); ps.setObject(8, row.durationMs); ps.setString(9, row.isrc)
            ps.setString(10, row.updatedAt); ps.setString(11, row.state); ps.setInt(12, row.missingScans)
            ps.setString(13, row.missingSince)
            ps.executeUpdate()
        }
    }

    override fun deleteLocalTrack(relPath: String) = transaction { deleteLocalTrackUnsafe(relPath) }

    fun deleteLocalTrackUnsafe(relPath: String) {
        connection.prepareStatement("DELETE FROM local_tracks WHERE rel_path=?").use { it.setString(1, relPath); it.executeUpdate() }
    }

    override fun localTrackByTrackId(trackId: String): LocalTrackRow? =
        loadLocalTracks().values.firstOrNull { it.trackId == trackId }

    fun deleteLocalTrackByTrackIdUnsafe(trackId: String, keep: String? = null) {
        val rows = loadLocalTracks().values.filter { it.trackId == trackId && it.relPath != keep }
        for (row in rows) deleteLocalTrackUnsafe(row.relPath)
    }

    override fun enqueueOutbox(op: WireOp, createdAt: String): Boolean = transaction { enqueueOutboxUnsafe(op, createdAt) }

    fun enqueueOutboxUnsafe(op: WireOp, createdAt: String): Boolean =
        connection.prepareStatement("""INSERT OR IGNORE INTO outbox_ops(op_id,track_id,ts_hlc,payload,created_at,state,attempts)
            VALUES(?,?,?,?,?,'pending',0)""").use { ps ->
            ps.setString(1, op.opId); ps.setString(2, op.trackId); ps.setString(3, op.ts)
            ps.setString(4, CanonicalJson.compact(op.set)); ps.setString(5, createdAt)
            ps.executeUpdate() > 0
        }

    /**
     * Insert a new outbox op or coalesce it into an existing pending op (same op_id) only when
     * that op has never been attempted (`attempts == 0`). An attempted op may have reached the
     * server with a lost response, so its payload must stay immutable under its op_id.
     */
    fun upsertPendingOutboxUnsafe(op: WireOp, createdAt: String): Boolean =
        connection.prepareStatement("""INSERT INTO outbox_ops(op_id,track_id,ts_hlc,payload,created_at,state,attempts)
            VALUES(?,?,?,?,?,'pending',0)
            ON CONFLICT(op_id) DO UPDATE SET track_id=excluded.track_id, ts_hlc=excluded.ts_hlc,
                payload=excluded.payload, created_at=excluded.created_at, last_error=NULL
            WHERE outbox_ops.state='pending' AND outbox_ops.attempts=0""").use { ps ->
            ps.setString(1, op.opId); ps.setString(2, op.trackId); ps.setString(3, op.ts)
            ps.setString(4, CanonicalJson.compact(op.set)); ps.setString(5, createdAt)
            ps.executeUpdate() > 0
        }

    fun enqueueOutboxIfNoPending(trackId: String, op: WireOp, createdAt: String): Boolean = transaction {
        val existing = connection.prepareStatement("SELECT 1 FROM outbox_ops WHERE track_id=? AND state IN ('pending','sending') LIMIT 1").use { ps ->
            ps.setString(1, trackId); ps.executeQuery().use { it.next() }
        }
        if (existing) false else enqueueOutboxUnsafe(op, createdAt)
    }

    override fun pendingOutbox(): List<OutboxRow> = outboxByState("pending")

    override fun outboxByState(state: String): List<OutboxRow> {
        val out = ArrayList<OutboxRow>()
        connection.prepareStatement("SELECT op_id,track_id,ts_hlc,payload,created_at,state,attempts,last_error FROM outbox_ops WHERE state=? ORDER BY rowid").use { ps ->
            ps.setString(1, state)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    out += OutboxRow(
                        opId = rs.getString(1), trackId = rs.getString(2), ts = rs.getString(3),
                        payload = SpotikJson.parseToJsonElement(rs.getString(4)) as JsonObject,
                        createdAt = rs.getString(5), state = rs.getString(6), attempts = rs.getInt(7), lastError = rs.getString(8),
                    )
                }
            }
        }
        return out
    }

    override fun allOutbox(): List<OutboxRow> {
        val out = ArrayList<OutboxRow>()
        connection.prepareStatement("SELECT op_id,track_id,ts_hlc,payload,created_at,state,attempts,last_error FROM outbox_ops ORDER BY rowid").use { ps ->
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    out += OutboxRow(
                        opId = rs.getString(1), trackId = rs.getString(2), ts = rs.getString(3),
                        payload = SpotikJson.parseToJsonElement(rs.getString(4)) as JsonObject,
                        createdAt = rs.getString(5), state = rs.getString(6), attempts = rs.getInt(7), lastError = rs.getString(8),
                    )
                }
            }
        }
        return out
    }

    override fun pendingOutboxCount(): Int =
        connection.createStatement().use { st -> st.executeQuery("SELECT COUNT(*) FROM outbox_ops WHERE state='pending'").use { rs -> if (rs.next()) rs.getInt(1) else 0 } }

    /** Record that a batch was about to be posted (may reach the server even if the reply is lost). */
    override fun markOutboxAttempt(opIds: List<String>) {
        if (opIds.isEmpty()) return
        transaction {
            connection.prepareStatement("UPDATE outbox_ops SET attempts=attempts+1 WHERE op_id=? AND state='pending'").use { ps ->
                for (id in opIds) { ps.setString(1, id); ps.addBatch() }
                ps.executeBatch()
            }
        }
    }

    override fun markOutboxAcked(opIds: List<String>, nowIso: String) {
        if (opIds.isEmpty()) return
        transaction {
            connection.prepareStatement("UPDATE outbox_ops SET state='acked', sent_at=?, last_error=NULL WHERE op_id=?").use { ps ->
                for (id in opIds) { ps.setString(1, nowIso); ps.setString(2, id); ps.addBatch() }
                ps.executeBatch()
            }
        }
    }

    fun markOutboxAckedUnsafe(opIds: List<String>, nowIso: String) {
        if (opIds.isEmpty()) return
        connection.prepareStatement("UPDATE outbox_ops SET state='acked', sent_at=?, last_error=NULL WHERE op_id=?").use { ps ->
            for (id in opIds) { ps.setString(1, nowIso); ps.setString(2, id); ps.addBatch() }
            ps.executeBatch()
        }
    }

    override fun markOutboxFailure(opId: String, error: String, state: String) {
        transaction {
            connection.prepareStatement("UPDATE outbox_ops SET attempts=attempts+1, last_error=?, state=? WHERE op_id=?").use { ps ->
                ps.setString(1, SpotikLog.redact(error).take(500)); ps.setString(2, state); ps.setString(3, opId); ps.executeUpdate()
            }
        }
    }

    fun cancelPendingOutboxUnsafe(trackId: String, action: String, onlyUnattempted: Boolean = false) {
        val rows = pendingOutbox().filter {
            it.trackId == trackId && SpotikScanner.actionOf(it.payload) == action &&
                (!onlyUnattempted || it.attempts == 0)
        }
        if (rows.isEmpty()) return
        connection.prepareStatement("DELETE FROM outbox_ops WHERE op_id=?").use { ps ->
            for (row in rows) { ps.setString(1, row.opId); ps.addBatch() }
            ps.executeBatch()
        }
    }

    override fun deleteOutboxForTrack(trackId: String, pendingOnly: Boolean) {
        transaction {
            val sql = if (pendingOnly) "DELETE FROM outbox_ops WHERE track_id=? AND state='pending'" else "DELETE FROM outbox_ops WHERE track_id=?"
            connection.prepareStatement(sql).use { ps -> ps.setString(1, trackId); ps.executeUpdate() }
        }
    }

    override fun replaceWanted(rows: List<WantedRow>) = transaction {
        connection.createStatement().use { it.executeUpdate("DELETE FROM wanted") }
        connection.prepareStatement("INSERT INTO wanted(track_id,rel_path,state,recipe_json,attempts,next_at,last_error) VALUES(?,?,?,?,?,?,?)").use { ps ->
            for (r in rows) {
                ps.setString(1, r.trackId); ps.setString(2, r.relPath); ps.setString(3, r.state)
                ps.setString(4, r.recipeJson); ps.setInt(5, r.attempts); ps.setString(6, r.nextAt); ps.setString(7, r.lastError)
                ps.executeUpdate()
            }
        }
    }

    override fun loadWanted(): List<WantedRow> {
        val out = ArrayList<WantedRow>()
        connection.prepareStatement("SELECT track_id,rel_path,state,recipe_json,attempts,next_at,last_error FROM wanted ORDER BY track_id").use { ps ->
            ps.executeQuery().use { rs ->
                while (rs.next()) out += WantedRow(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getInt(5), rs.getString(6), rs.getString(7))
            }
        }
        return out
    }

    override fun insertTrash(row: TrashRow) = transaction { insertTrashUnsafe(row) }

    fun insertTrashUnsafe(row: TrashRow) {
        connection.prepareStatement("""INSERT INTO trash_index(rel_path,track_id,trash_path,state,trashed_at,expires_at,restored_at)
            VALUES(?,?,?,?,?,?,?) ON CONFLICT(rel_path) DO UPDATE SET track_id=excluded.track_id, trash_path=excluded.trash_path,
            state=excluded.state, trashed_at=excluded.trashed_at, expires_at=excluded.expires_at, restored_at=excluded.restored_at""").use { ps ->
            ps.setString(1, row.relPath); ps.setString(2, row.trackId); ps.setString(3, row.trashPath)
            ps.setString(4, row.state); ps.setString(5, row.trashedAt); ps.setString(6, row.expiresAt); ps.setString(7, row.restoredAt)
            ps.executeUpdate()
        }
    }

    override fun loadTrash(): List<TrashRow> {
        val out = ArrayList<TrashRow>()
        connection.prepareStatement("SELECT rel_path,track_id,trash_path,state,trashed_at,expires_at,restored_at FROM trash_index ORDER BY rel_path").use { ps ->
            ps.executeQuery().use { rs ->
                while (rs.next()) out += TrashRow(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7))
            }
        }
        return out
    }

    override fun updateTrashState(relPath: String, state: String, restoredAt: String?) {
        transaction {
            connection.prepareStatement("UPDATE trash_index SET state=?, restored_at=? WHERE rel_path=?").use { ps ->
                ps.setString(1, state); ps.setString(2, restoredAt); ps.setString(3, relPath); ps.executeUpdate()
            }
        }
    }

    override fun deleteTrash(relPath: String) {
        transaction {
            connection.prepareStatement("DELETE FROM trash_index WHERE rel_path=?").use { it.setString(1, relPath); it.executeUpdate() }
        }
    }

    override fun recordListeningEvent(event: ListeningEvent) {
        transaction {
            val listSer = ListSerializer(String.serializer())
            connection.prepareStatement("""INSERT INTO listening_events(
                    event_id, track_id, title, artists_json, album, genres_json,
                    started_at, listened_ms, duration_ms, completed, source_context, synced
                ) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)
                ON CONFLICT(event_id) DO UPDATE SET
                    track_id=excluded.track_id, title=excluded.title, artists_json=excluded.artists_json,
                    album=excluded.album, genres_json=excluded.genres_json, started_at=excluded.started_at,
                    listened_ms=excluded.listened_ms, duration_ms=excluded.duration_ms,
                    completed=excluded.completed, source_context=excluded.source_context,
                    synced=MAX(listening_events.synced, excluded.synced)""").use { ps ->
                ps.setString(1, event.eventId)
                ps.setString(2, event.trackId)
                ps.setString(3, event.title)
                ps.setString(4, SpotikStorageJson.encodeToString(listSer, event.artists))
                ps.setString(5, event.album)
                ps.setString(6, SpotikStorageJson.encodeToString(listSer, event.genres))
                ps.setString(7, event.startedAt)
                ps.setLong(8, event.listenedMs)
                ps.setObject(9, event.durationMs)
                ps.setInt(10, if (event.completed) 1 else 0)
                ps.setString(11, event.sourceContext)
                ps.setInt(12, if (event.synced) 1 else 0)
                ps.executeUpdate()
            }
        }
    }

    override fun pendingListeningEvents(limit: Int): List<ListeningEvent> {
        val cap = limit.coerceIn(1, 5_000)
        val out = ArrayList<ListeningEvent>()
        val listSer = ListSerializer(String.serializer())
        connection.prepareStatement(
            "SELECT event_id,track_id,title,artists_json,album,genres_json,started_at,listened_ms,duration_ms,completed,source_context,synced " +
                "FROM listening_events WHERE synced=0 ORDER BY started_at, event_id LIMIT ?",
        ).use { ps ->
            ps.setInt(1, cap)
            ps.executeQuery().use { rs ->
                while (rs.next()) out += readListeningEvent(rs, listSer)
            }
        }
        return out
    }

    override fun markListeningEventsSynced(eventIds: List<String>) {
        if (eventIds.isEmpty()) return
        transaction {
            connection.prepareStatement("UPDATE listening_events SET synced=1 WHERE event_id=?").use { ps ->
                for (id in eventIds) { ps.setString(1, id); ps.addBatch() }
                ps.executeBatch()
            }
        }
    }

    override fun markListeningEventsRejected(eventIds: List<String>) {
        if (eventIds.isEmpty()) return
        transaction {
            connection.prepareStatement("UPDATE listening_events SET synced=-1 WHERE event_id=?").use { ps ->
                for (id in eventIds) { ps.setString(1, id); ps.addBatch() }
                ps.executeBatch()
            }
        }
    }

    override fun loadListeningEvents(sinceMs: Long?, untilMs: Long?): List<ListeningEvent> {
        val out = ArrayList<ListeningEvent>()
        val listSer = ListSerializer(String.serializer())
        connection.prepareStatement(
            "SELECT event_id,track_id,title,artists_json,album,genres_json,started_at,listened_ms,duration_ms,completed,source_context,synced " +
                "FROM listening_events ORDER BY started_at, event_id",
        ).use { ps ->
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    val ev = readListeningEvent(rs, listSer)
                    if (sinceMs != null || untilMs != null) {
                        val ms = ListeningStatsTracker.parseIsoUtcMs(ev.startedAt) ?: continue
                        if (sinceMs != null && ms < sinceMs) continue
                        if (untilMs != null && ms > untilMs) continue
                    }
                    out += ev
                }
            }
        }
        return out
    }

    override fun clearListeningEvents() {
        transaction {
            connection.createStatement().use { it.executeUpdate("DELETE FROM listening_events") }
        }
    }

    // --- Schema v5: playlists ---

    private fun loadPlaylistTracksUnsafe(playlistId: String): List<String> {
        val ids = ArrayList<String>()
        connection.prepareStatement(
            "SELECT track_id FROM playlist_tracks WHERE playlist_id=? ORDER BY position ASC",
        ).use { ps ->
            ps.setString(1, playlistId)
            ps.executeQuery().use { rs ->
                while (rs.next()) ids += rs.getString(1)
            }
        }
        return ids
    }

    private fun upsertPlaylistUnsafe(row: PlaylistRow) {
        connection.prepareStatement("""INSERT INTO playlists(
                playlist_id, name, description, cover_url, source_type, source_url,
                updated_at, updated_by, deleted, sync_state
            ) VALUES(?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(playlist_id) DO UPDATE SET
                name=excluded.name, description=excluded.description, cover_url=excluded.cover_url,
                source_type=excluded.source_type, source_url=excluded.source_url,
                updated_at=excluded.updated_at, updated_by=excluded.updated_by,
                deleted=excluded.deleted, sync_state=excluded.sync_state""").use { ps ->
            ps.setString(1, row.playlistId)
            ps.setString(2, row.name)
            ps.setString(3, row.description)
            ps.setString(4, row.coverUrl)
            ps.setString(5, row.sourceType)
            ps.setString(6, row.sourceUrl)
            ps.setString(7, row.updatedAt)
            ps.setString(8, row.updatedBy)
            ps.setInt(9, if (row.deleted) 1 else 0)
            ps.setString(10, row.syncState)
            ps.executeUpdate()
        }
        connection.prepareStatement("DELETE FROM playlist_tracks WHERE playlist_id=?").use { ps ->
            ps.setString(1, row.playlistId)
            ps.executeUpdate()
        }
        if (row.trackIds.isNotEmpty()) {
            connection.prepareStatement(
                "INSERT INTO playlist_tracks(playlist_id, position, track_id) VALUES(?,?,?)",
            ).use { ps ->
                row.trackIds.forEachIndexed { idx, trackId ->
                    ps.setString(1, row.playlistId)
                    ps.setInt(2, idx)
                    ps.setString(3, trackId)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
    }

    override fun listPlaylists(includeDeleted: Boolean): List<PlaylistRow> {
        val sql = if (includeDeleted) {
            "SELECT playlist_id,name,description,cover_url,source_type,source_url,updated_at,updated_by,deleted,sync_state FROM playlists ORDER BY lower(name), playlist_id"
        } else {
            "SELECT playlist_id,name,description,cover_url,source_type,source_url,updated_at,updated_by,deleted,sync_state FROM playlists WHERE deleted=0 ORDER BY lower(name), playlist_id"
        }
        val rows = ArrayList<PlaylistRow>()
        connection.prepareStatement(sql).use { ps ->
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    rows += PlaylistRow(
                        playlistId = rs.getString(1),
                        name = rs.getString(2),
                        description = rs.getString(3),
                        coverUrl = rs.getString(4),
                        sourceType = rs.getString(5),
                        sourceUrl = rs.getString(6),
                        trackIds = emptyList(),
                        updatedAt = rs.getString(7),
                        updatedBy = rs.getString(8),
                        deleted = rs.getInt(9) != 0,
                        syncState = rs.getString(10),
                    )
                }
            }
        }
        return rows.map { it.copy(trackIds = loadPlaylistTracksUnsafe(it.playlistId)) }
    }

    override fun getPlaylist(playlistId: String): PlaylistRow? {
        val row = connection.prepareStatement(
            "SELECT playlist_id,name,description,cover_url,source_type,source_url,updated_at,updated_by,deleted,sync_state FROM playlists WHERE playlist_id=?",
        ).use { ps ->
            ps.setString(1, playlistId)
            ps.executeQuery().use { rs ->
                if (!rs.next()) null else PlaylistRow(
                    playlistId = rs.getString(1),
                    name = rs.getString(2),
                    description = rs.getString(3),
                    coverUrl = rs.getString(4),
                    sourceType = rs.getString(5),
                    sourceUrl = rs.getString(6),
                    trackIds = emptyList(),
                    updatedAt = rs.getString(7),
                    updatedBy = rs.getString(8),
                    deleted = rs.getInt(9) != 0,
                    syncState = rs.getString(10),
                )
            }
        } ?: return null
        return row.copy(trackIds = loadPlaylistTracksUnsafe(playlistId))
    }

    override fun upsertPlaylist(row: PlaylistRow) {
        transaction { upsertPlaylistUnsafe(row) }
    }

    override fun markPlaylistDeleted(playlistId: String, updatedAt: String) {
        transaction {
            connection.prepareStatement(
                "UPDATE playlists SET deleted=1, updated_at=?, sync_state=? WHERE playlist_id=?",
            ).use { ps ->
                ps.setString(1, updatedAt)
                ps.setString(2, PlaylistRow.SYNC_STATE_PENDING_DELETE)
                ps.setString(3, playlistId)
                ps.executeUpdate()
            }
        }
    }

    override fun replacePlaylistsFromServer(rows: List<PlaylistRow>) {
        transaction {
            val pendingIds = HashSet<String>()
            connection.prepareStatement("SELECT playlist_id FROM playlists WHERE sync_state<>?").use { ps ->
                ps.setString(1, PlaylistRow.SYNC_STATE_SYNCED)
                ps.executeQuery().use { rs ->
                    while (rs.next()) pendingIds += rs.getString(1)
                }
            }
            val serverIds = rows.mapTo(HashSet()) { it.playlistId }
            val existingSyncedIds = ArrayList<String>()
            connection.prepareStatement("SELECT playlist_id FROM playlists WHERE sync_state=?").use { ps ->
                ps.setString(1, PlaylistRow.SYNC_STATE_SYNCED)
                ps.executeQuery().use { rs ->
                    while (rs.next()) existingSyncedIds += rs.getString(1)
                }
            }
            for (id in existingSyncedIds) {
                if (id !in serverIds) {
                    connection.prepareStatement("DELETE FROM playlists WHERE playlist_id=?").use { ps ->
                        ps.setString(1, id)
                        ps.executeUpdate()
                    }
                }
            }
            for (row in rows) {
                if (row.playlistId in pendingIds) continue
                upsertPlaylistUnsafe(row.copy(syncState = PlaylistRow.SYNC_STATE_SYNCED))
            }
        }
    }

    override fun listPendingPlaylists(): List<PlaylistRow> {
        val rows = ArrayList<PlaylistRow>()
        connection.prepareStatement(
            "SELECT playlist_id,name,description,cover_url,source_type,source_url,updated_at,updated_by,deleted,sync_state FROM playlists WHERE sync_state<>? ORDER BY updated_at, playlist_id",
        ).use { ps ->
            ps.setString(1, PlaylistRow.SYNC_STATE_SYNCED)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    rows += PlaylistRow(
                        playlistId = rs.getString(1),
                        name = rs.getString(2),
                        description = rs.getString(3),
                        coverUrl = rs.getString(4),
                        sourceType = rs.getString(5),
                        sourceUrl = rs.getString(6),
                        trackIds = emptyList(),
                        updatedAt = rs.getString(7),
                        updatedBy = rs.getString(8),
                        deleted = rs.getInt(9) != 0,
                        syncState = rs.getString(10),
                    )
                }
            }
        }
        return rows.map { it.copy(trackIds = loadPlaylistTracksUnsafe(it.playlistId)) }
    }

    override fun markPlaylistSynced(playlistId: String, serverUpdatedAt: String?) {
        transaction {
            if (serverUpdatedAt != null) {
                connection.prepareStatement(
                    "UPDATE playlists SET sync_state=?, updated_at=? WHERE playlist_id=?",
                ).use { ps ->
                    ps.setString(1, PlaylistRow.SYNC_STATE_SYNCED)
                    ps.setString(2, serverUpdatedAt)
                    ps.setString(3, playlistId)
                    ps.executeUpdate()
                }
            } else {
                connection.prepareStatement(
                    "UPDATE playlists SET sync_state=? WHERE playlist_id=?",
                ).use { ps ->
                    ps.setString(1, PlaylistRow.SYNC_STATE_SYNCED)
                    ps.setString(2, playlistId)
                    ps.executeUpdate()
                }
            }
        }
    }

    private fun readListeningEvent(
        rs: java.sql.ResultSet,
        listSer: kotlinx.serialization.KSerializer<List<String>>,
    ): ListeningEvent = ListeningEvent(
        eventId = rs.getString(1),
        trackId = rs.getString(2),
        title = rs.getString(3),
        artists = runCatching { SpotikStorageJson.decodeFromString(listSer, rs.getString(4)) }.getOrDefault(emptyList()),
        album = rs.getString(5),
        genres = runCatching { SpotikStorageJson.decodeFromString(listSer, rs.getString(6)) }.getOrDefault(emptyList()),
        startedAt = rs.getString(7),
        listenedMs = rs.getLong(8),
        durationMs = (rs.getObject(9) as? Number)?.toLong(),
        completed = rs.getInt(10) != 0,
        sourceContext = rs.getString(11),
        synced = rs.getInt(12) == 1,
    )

    fun updateTrashStateUnsafe(relPath: String, state: String, restoredAt: String?) {
        connection.prepareStatement("UPDATE trash_index SET state=?, restored_at=? WHERE rel_path=?").use { ps ->
            ps.setString(1, state); ps.setString(2, restoredAt); ps.setString(3, relPath); ps.executeUpdate()
        }
    }

    fun cursor(): Long = cursorValue()

    /** Test/diagnostic helper: returns a scalar pragma value from the active connection. */
    fun pragmaValue(name: String): String? {
        if (!Regex("^[a-zA-Z_]+$").matches(name)) throw IllegalArgumentException("invalid pragma name")
        return connection.createStatement().use { st ->
            st.executeQuery("PRAGMA $name").use { rs -> if (rs.next()) rs.getString(1) else null }
        }
    }

    override fun close() {
        runCatching { connection.close() }
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = SpotikStore.CURRENT_SCHEMA_VERSION
    }
}
