package com.varuna.rustify.spotik.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.nio.file.Files
import java.nio.file.Paths
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class StoreL3Test {
    private fun tempDir(prefix: String) = Files.createTempDirectory(prefix)

    private fun tableNames(db: java.nio.file.Path): Set<String> =
        DriverManager.getConnection("jdbc:sqlite:$db").use { c ->
            c.createStatement().use { st ->
                st.executeQuery("SELECT name FROM sqlite_master WHERE type='table'").use { rs ->
                    val out = HashSet<String>()
                    while (rs.next()) out += rs.getString(1)
                    out
                }
            }
        }

    private fun columns(db: java.nio.file.Path, table: String): Set<String> =
        DriverManager.getConnection("jdbc:sqlite:$db").use { c ->
            c.createStatement().use { st ->
                st.executeQuery("PRAGMA table_info($table)").use { rs ->
                    val out = HashSet<String>()
                    while (rs.next()) out += rs.getString("name")
                    out
                }
            }
        }

    @Test
    fun schemaHasRequiredTablesWalAndBusyTimeout() {
        val dir = tempDir("spotik-store-schema")
        val db = dir.resolve("ponify.sqlite")
        SqliteSpotikStore(db).use { store ->
            assertEquals("wal", store.pragmaValue("journal_mode")!!.lowercase())
            assertEquals("5000", store.pragmaValue("busy_timeout"))
            assertEquals(SqliteSpotikStore.CURRENT_SCHEMA_VERSION, store.schemaVersion)
            assertEquals("5", store.getMeta("schema_version"))
            assertFalse(store.initialized)
            assertEquals(0L, store.cursor)
        }
        val tables = tableNames(db)
        assertTrue(tables.containsAll(setOf("local_tracks", "outbox_ops", "sync_state", "tracks", "field_clocks", "wanted", "trash_index", "listening_events", "playlists", "playlist_tracks")), "tables=$tables")
        val cols = columns(db, "local_tracks")
        assertTrue(cols.containsAll(setOf("rel_path", "track_id", "abs_path", "size_bytes", "mtime_ms", "sha256", "format", "duration_ms", "isrc", "updated_at", "state", "missing_scans", "missing_since")))
        assertTrue(columns(db, "tracks").contains("lyrics"), "tracks.lyrics missing")
        assertTrue(columns(db, "tracks").contains("synced_lyrics"), "tracks.synced_lyrics missing")
        // Reopening an already migrated DB is idempotent.
        SqliteSpotikStore(db).use { store -> assertEquals(5, store.schemaVersion) }
    }

    @Test
    fun migratesLegacyV1SchemaAdditivelyAndIdempotently() {
        val dir = tempDir("spotik-store-migrate")
        val db = dir.resolve("legacy.sqlite")
        DriverManager.getConnection("jdbc:sqlite:$db").use { c ->
            c.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE local_tracks (rel_path TEXT PRIMARY KEY, track_id TEXT, abs_path TEXT NOT NULL, size_bytes INTEGER NOT NULL, mtime_ms INTEGER NOT NULL, sha256 TEXT, format TEXT, duration_ms INTEGER, isrc TEXT, updated_at TEXT NOT NULL)")
                st.executeUpdate("CREATE TABLE outbox_ops (op_id TEXT PRIMARY KEY, track_id TEXT NOT NULL, ts_hlc TEXT NOT NULL, payload TEXT NOT NULL, created_at TEXT NOT NULL, sent_at TEXT)")
                st.executeUpdate("CREATE TABLE sync_state (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
                st.executeUpdate("INSERT INTO sync_state(key,value) VALUES('schema_version','1')")
            }
        }
        SqliteSpotikStore(db).use { store ->
            assertEquals(5, store.schemaVersion)
            store.upsertLocalTrack(LocalTrackRow("a.flac", "trk_A", "/lib/a.flac", 1, 2, "00", "flac", 3, null, "2026-01-01T00:00:00.000Z"))
            assertEquals("present", store.loadLocalTracks().getValue("a.flac").state)
        }
        val cols = columns(db, "local_tracks")
        assertTrue(cols.containsAll(setOf("state", "missing_scans", "missing_since")))
        val outboxCols = columns(db, "outbox_ops")
        assertTrue(outboxCols.containsAll(setOf("state", "attempts", "last_error")))
        assertTrue(tableNames(db).containsAll(setOf("tracks", "field_clocks", "wanted", "trash_index", "playlists", "playlist_tracks")))
        SqliteSpotikStore(db).use { store -> store.upsertLocalTrack(LocalTrackRow("b.flac", "trk_B", "/lib/b.flac", 1, 2, null, "flac", null, null, "2026-01-01T00:00:00.000Z")) }
        assertEquals(5, SqliteSpotikStore(db).use { it.schemaVersion })
    }

    @Test
    fun transactionRollsBackAllWritesOnFailure() {
        val dir = tempDir("spotik-store-tx")
        SqliteSpotikStore(dir.resolve("db.sqlite")).use { store ->
            val op = WireOp("op-1", "dev", "trk_X", Hlc.format(1_700_000_000_000L), Sets.add(buildJsonObject { put("title", "T") }))
            assertFailsWith<IllegalStateException> {
                store.atomic<Unit> {
                    upsertLocalTrackUnsafe(LocalTrackRow("a.flac", "trk_X", "/lib/a.flac", 1, 2, null, "flac", 3, null, Hlc.format(0)))
                    enqueueOutboxUnsafe(op, Hlc.format(0))
                    throw IllegalStateException("boom")
                }
            }
            assertTrue(store.loadLocalTracks().isEmpty())
            assertEquals(0, store.allOutbox().size)
            store.atomic {
                upsertLocalTrackUnsafe(LocalTrackRow("a.flac", "trk_X", "/lib/a.flac", 1, 2, null, "flac", 3, null, Hlc.format(0)))
                enqueueOutboxUnsafe(op, Hlc.format(0))
            }
            assertEquals(1, store.loadLocalTracks().size)
            assertEquals(1, store.allOutbox().size)
        }
    }

    @Test
    fun materializedTracksAndFieldClocksRoundTripAtomically() {
        val dir = tempDir("spotik-store-roundtrip")
        val db = dir.resolve("db.sqlite")
        val ac = AlbumCompletion("Album", null, true, 2, listOf("trk_A", "trk_B"))
        val track = Track(
            id = "trk_A", isrc = "USABC1234567", title = "Title", artists = listOf("Artist"),
            album = "Album", albumArtist = null, durationMs = 1234, trackNo = 2, path = "a/b.flac",
            format = "flac", sizeBytes = 99, sha256 = "a".repeat(64), source = buildJsonObject { put("type", "http") },
            altSources = listOf(buildJsonObject { put("type", "youtube") }),
            ids = mapOf("spotify_track_id" to "sp123", "deezer_id" to null),
            contexts = listOf("liked"), topRank = 7, addedAt = "2026-01-01T00:00:00Z",
            aliases = listOf(Alias("spotify:track:x", "sp123", "Alias", listOf("A"), "Al", 100, listOf("liked"), 3)),
            albumCompletion = ac, artworkUrl = "https://cdn.example/cover.jpg",
            lyrics = "[00:01.00]Первая строка\nВторая строка",
            deleted = false, deletedAt = null,
            updatedAt = "2026-01-02T03:04:05.006Z", updatedBy = "dev",
        )
        val clocks = listOf(
            FieldClock("trk_A", "title", "2026-01-02T03:04:05.006Z", "dev", "op-1"),
            FieldClock("trk_A", "album_completion", "2026-01-02T03:04:05.006Z", "dev", "op-2"),
        )
        SqliteSpotikStore(db).use { store ->
            store.saveMaterialized(listOf(track), clocks, 42L)
            assertTrue(store.initialized)
            assertEquals(42L, store.cursor)
            val loaded = store.loadTracks()
            assertEquals(listOf(track), loaded)
            assertEquals(clocks.sortedBy { it.field }, store.fieldClocks())
            // saveState atomically replaces tracks + clocks + cursor.
            val tomb = track.copy(deleted = true, deletedAt = "2026-01-03T00:00:00.000Z")
            store.saveState(listOf(tomb), emptyList(), 43L)
            assertEquals(43L, store.cursor)
            assertEquals(listOf(tomb), store.loadTracks())
            assertTrue(store.fieldClocks().isEmpty())
            // Reopen persists everything.
        }
        SqliteSpotikStore(db).use { store ->
            assertEquals(43L, store.cursor)
            assertTrue(store.initialized)
            assertEquals(1, store.loadTracks().size)
            assertTrue(store.loadTracks()[0].deleted)
            assertNotNull(store.loadTracks()[0].deletedAt)
        }
    }

    @Test
    fun outboxIdIsIdempotentAndAckPollingWorks() {
        val dir = tempDir("spotik-store-outbox")
        SqliteSpotikStore(dir.resolve("db.sqlite")).use { store ->
            val ts = Hlc.format(1_700_000_000_000L)
            val op = WireOp("op-1", "dev", "trk_X", ts, Sets.add(buildJsonObject { put("title", "T") }))
            assertTrue(store.enqueueOutbox(op, ts))
            assertFalse(store.enqueueOutbox(op, ts), "same op_id must be de-duplicated")
            assertEquals(1, store.pendingOutboxCount())
            val pending = store.pendingOutbox()
            assertEquals("op-1", pending[0].opId)
            assertEquals("T", pending[0].payload["add"]!!.let { (it as JsonObject)["title"]!!.toString().trim('"') })
            store.markOutboxFailure("op-1", "temporary", "pending")
            assertEquals(1, store.pendingOutbox()[0].attempts)
            // An attempted pending op must never be rewritten under the same op_id.
            val changed = op.copy(set = Sets.add(buildJsonObject { put("title", "Changed") }))
            assertFalse(store.upsertPendingOutboxUnsafe(changed, ts))
            val preserved = store.pendingOutbox()[0]
            assertEquals("T", (preserved.payload["add"] as JsonObject)["title"]!!.toString().trim('"'))
            assertEquals(1, preserved.attempts)
            store.markOutboxAttempt(listOf("op-1"))
            assertEquals(2, store.pendingOutbox()[0].attempts)
            store.markOutboxAcked(listOf("op-1"), Hlc.format(1_700_000_001_000L))
            assertEquals(0, store.pendingOutboxCount())
            assertEquals("acked", store.allOutbox()[0].state)
            assertTrue(store.allOutbox()[0].lastError == null)
        }
    }

    @Test
    fun migratesV2TracksTableAddsLyricsColumnAndRoundTripsLyrics() {
        val dir = tempDir("spotik-store-v2-lyrics")
        val db = dir.resolve("v2.sqlite")
        val legacyPayload = """{"id":"trk_A","isrc":"USABC1234567","title":"Old","artists":["A"],"album":"","album_artist":"","release_date":"","duration_ms":1000,"track_no":null,"disc_no":null,"label":"","path":"a.mp3","format":"mp3","size_bytes":1,"sha256":"","source":null,"alt_sources":[],"ids":{},"contexts":[],"top_rank":null,"added_at":null,"aliases":[],"album_completion":null,"deleted":false,"deleted_at":null,"updated_at":"2026-01-01T00:00:00.000Z","updated_by":"dev"}"""
        DriverManager.getConnection("jdbc:sqlite:$db").use { c ->
            c.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE sync_state (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
                st.executeUpdate("""CREATE TABLE tracks (
                    track_id TEXT PRIMARY KEY, path TEXT, deleted INTEGER NOT NULL DEFAULT 0,
                    updated_ts TEXT, updated_by TEXT, isrc TEXT, title TEXT, artists_json TEXT,
                    album TEXT, duration_ms INTEGER, size_bytes INTEGER, sha256 TEXT, format TEXT,
                    source_json TEXT, payload TEXT NOT NULL)""")
                st.executeUpdate("CREATE TABLE field_clocks (track_id TEXT NOT NULL, field TEXT NOT NULL, ts TEXT NOT NULL, device_id TEXT NOT NULL, op_id TEXT NOT NULL, PRIMARY KEY(track_id, field))")
                st.executeUpdate("CREATE TABLE local_tracks (rel_path TEXT PRIMARY KEY, track_id TEXT, abs_path TEXT NOT NULL, size_bytes INTEGER NOT NULL, mtime_ms INTEGER NOT NULL, sha256 TEXT, format TEXT, duration_ms INTEGER, isrc TEXT, updated_at TEXT NOT NULL)")
                st.executeUpdate("CREATE TABLE outbox_ops (op_id TEXT PRIMARY KEY, track_id TEXT NOT NULL, ts_hlc TEXT NOT NULL, payload TEXT NOT NULL, created_at TEXT NOT NULL, sent_at TEXT)")
                st.executeUpdate("CREATE TABLE wanted (track_id TEXT PRIMARY KEY, rel_path TEXT NOT NULL, state TEXT NOT NULL, recipe_json TEXT NOT NULL, attempts INTEGER NOT NULL DEFAULT 0, next_at TEXT, last_error TEXT)")
                st.executeUpdate("CREATE TABLE trash_index (rel_path TEXT PRIMARY KEY, track_id TEXT NOT NULL, trash_path TEXT, state TEXT NOT NULL DEFAULT 'trashed', trashed_at TEXT NOT NULL, expires_at TEXT NOT NULL, restored_at TEXT)")
                st.executeUpdate("INSERT INTO sync_state(key,value) VALUES('schema_version','2')")
                val ps = c.prepareStatement("INSERT INTO tracks(track_id,path,deleted,updated_ts,updated_by,isrc,title,artists_json,album,duration_ms,size_bytes,sha256,format,source_json,payload) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")
                ps.setString(1, "trk_A"); ps.setString(2, "a.mp3"); ps.setInt(3, 0)
                ps.setString(4, "2026-01-01T00:00:00.000Z"); ps.setString(5, "dev")
                ps.setString(6, "USABC1234567"); ps.setString(7, "Old"); ps.setString(8, "[\"A\"]")
                ps.setString(9, ""); ps.setLong(10, 1000); ps.setLong(11, 1)
                ps.setString(12, ""); ps.setString(13, "mp3"); ps.setString(14, null)
                ps.setString(15, legacyPayload)
                ps.executeUpdate()
                ps.close()
            }
        }
        SqliteSpotikStore(db).use { store ->
            assertEquals(5, store.schemaVersion)
            assertTrue(columns(db, "tracks").contains("lyrics"))
            val old = store.loadTracks().single()
            assertEquals("Old", old.title)
            assertTrue(columns(db, "tracks").contains("synced_lyrics"))
            val withLyrics = old.copy(
                lyrics = "Строка 1\nСтрока 2",
                syncedLyrics = "[00:01.00]Строка 1\n[00:02.00]Строка 2",
                artworkUrl = "https://cdn.example/a.jpg",
            )
            store.saveMaterialized(listOf(withLyrics), emptyList(), 5L)
            assertEquals(withLyrics, store.loadTracks().single())
            DriverManager.getConnection("jdbc:sqlite:$db").use { c ->
                c.createStatement().use { st ->
                    st.executeQuery("SELECT lyrics, synced_lyrics FROM tracks WHERE track_id='trk_A'").use { rs ->
                        assertTrue(rs.next())
                        assertEquals("Строка 1\nСтрока 2", rs.getString(1))
                        assertEquals("[00:01.00]Строка 1\n[00:02.00]Строка 2", rs.getString(2))
                    }
                }
            }
        }
        // Повторное открытие идемпотентно.
        SqliteSpotikStore(db).use { store ->
            assertEquals(5, store.schemaVersion)
            assertEquals("Строка 1\nСтрока 2", store.loadTracks().single().lyrics)
            assertEquals("[00:01.00]Строка 1\n[00:02.00]Строка 2", store.loadTracks().single().syncedLyrics)
        }
    }
}
