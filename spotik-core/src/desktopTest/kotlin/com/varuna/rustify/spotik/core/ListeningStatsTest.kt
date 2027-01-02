package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.nio.file.Files
import java.sql.DriverManager
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ListeningStatsTest {
    @Test
    fun migratesV3SchemaToV4WithListeningEventsAndStatsEnabledDefault() {
        val dir = Files.createTempDirectory("spotik-store-v3-v4")
        val db = dir.resolve("v3.sqlite")
        DriverManager.getConnection("jdbc:sqlite:$db").use { c ->
            c.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE sync_state (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
                st.executeUpdate("""CREATE TABLE tracks (
                    track_id TEXT PRIMARY KEY, path TEXT, deleted INTEGER NOT NULL DEFAULT 0,
                    updated_ts TEXT, updated_by TEXT, isrc TEXT, title TEXT, artists_json TEXT,
                    album TEXT, duration_ms INTEGER, size_bytes INTEGER, sha256 TEXT, format TEXT,
                    source_json TEXT, payload TEXT NOT NULL, lyrics TEXT, synced_lyrics TEXT)""")
                st.executeUpdate("CREATE TABLE field_clocks (track_id TEXT NOT NULL, field TEXT NOT NULL, ts TEXT NOT NULL, device_id TEXT NOT NULL, op_id TEXT NOT NULL, PRIMARY KEY(track_id, field))")
                st.executeUpdate("CREATE TABLE local_tracks (rel_path TEXT PRIMARY KEY, track_id TEXT, abs_path TEXT NOT NULL, size_bytes INTEGER NOT NULL, mtime_ms INTEGER NOT NULL, sha256 TEXT, format TEXT, duration_ms INTEGER, isrc TEXT, updated_at TEXT NOT NULL, state TEXT NOT NULL DEFAULT 'present', missing_scans INTEGER NOT NULL DEFAULT 0, missing_since TEXT)")
                st.executeUpdate("CREATE TABLE outbox_ops (op_id TEXT PRIMARY KEY, track_id TEXT NOT NULL, ts_hlc TEXT NOT NULL, payload TEXT NOT NULL, created_at TEXT NOT NULL, sent_at TEXT, attempts INTEGER NOT NULL DEFAULT 0, last_error TEXT, state TEXT NOT NULL DEFAULT 'pending')")
                st.executeUpdate("CREATE TABLE wanted (track_id TEXT PRIMARY KEY, rel_path TEXT NOT NULL, state TEXT NOT NULL, recipe_json TEXT NOT NULL, attempts INTEGER NOT NULL DEFAULT 0, next_at TEXT, last_error TEXT)")
                st.executeUpdate("CREATE TABLE trash_index (rel_path TEXT PRIMARY KEY, track_id TEXT NOT NULL, trash_path TEXT, state TEXT NOT NULL DEFAULT 'trashed', trashed_at TEXT NOT NULL, expires_at TEXT NOT NULL, restored_at TEXT)")
                st.executeUpdate("INSERT INTO sync_state(key,value) VALUES('schema_version','3')")
            }
        }
        SqliteSpotikStore(db).use { store ->
            assertEquals(5, store.schemaVersion)
            assertTrue(store.isStatsEnabled())
            assertEquals("true", store.getMeta(SpotikStore.META_STATS_ENABLED))
            store.setStatsEnabled(false)
            assertFalse(store.isStatsEnabled())
        }
        SqliteSpotikStore(db).use { store ->
            assertEquals(5, store.schemaVersion)
            assertFalse(store.isStatsEnabled())
        }
    }

    @Test
    fun offlineFirstBuffersSendsStrictWireWithoutSyncedAndMatchesServerSummary() = runBlocking {
        val dir = Files.createTempDirectory("spotik-stats-offline")
        val db = dir.resolve("ponify.sqlite")
        val failServer = AtomicBoolean(true)
        val postCalls = AtomicInteger(0)
        val deleteCalls = AtomicInteger(0)
        var lastUploadedCount = 0

        val allowedEventFields = setOf(
            "event_id", "track_id", "title", "artists", "album",
            "genres", "started_at", "listened_ms", "duration_ms",
            "completed", "source_context",
        )

        MockSpotikServer { req, _ ->
            when {
                req.method == "POST" && req.path == "/v1/stats/events" -> {
                    postCalls.incrementAndGet()
                    val root = SpotikJson.parseToJsonElement(req.bodyText).jsonObject
                    assertEquals(setOf("events"), root.keys)
                    val eventsArr = root.getValue("events").jsonArray
                    for (el in eventsArr) {
                        val evObj = el.jsonObject
                        assertFalse("synced" in evObj, "wire DTO must NOT contain synced field")
                        assertTrue(evObj.keys.all { it in allowedEventFields }, "unexpected fields: ${evObj.keys}")
                    }
                    if (failServer.get()) {
                        MockResponse(503, """{"error":{"code":"unavailable","message":"offline"}}""")
                    } else {
                        lastUploadedCount = eventsArr.size
                        MockResponse(200, """{"accepted":${eventsArr.size},"duplicates":0}""")
                    }
                }
                req.method == "GET" && req.path == "/v1/stats/summary" -> {
                    val period = req.query["period"]
                    assertTrue(period in setOf("7d", "30d", "365d", "all"), "invalid period: $period")
                    MockResponse(
                        200,
                        """{
                            "period":"$period",
                            "total_listened_ms":90000,
                            "total_plays":2,
                            "top_tracks":[{"track_id":"trk_2","title":"Song Two","artists":["Artist A"],"album":"Album Y","plays":1,"listened_ms":60000}],
                            "top_artists":[{"name":"Artist A","plays":2,"listened_ms":90000}],
                            "top_albums":[{"name":"Album Y","plays":1,"listened_ms":60000}],
                            "top_genres":[{"name":"Rock","plays":2,"listened_ms":90000}],
                            "by_device":[{"device_id":"dev_1","plays":2,"listened_ms":90000}]
                        }""",
                    )
                }
                req.method == "DELETE" && req.path == "/v1/stats/events" -> {
                    deleteCalls.incrementAndGet()
                    MockResponse(200, """{"status":"deleted","deleted":2}""")
                }
                else -> MockResponse(404, """{"error":{"code":"not_found","message":"unexpected ${req.method} ${req.path}"}}""")
            }
        }.use { server ->
            HttpClient(OkHttp).use { client ->
                SqliteSpotikStore(db).use { store ->
                    val now = 1_800_000_000_000L
                    val api = ListeningStatsApi(client, allowInsecureHttp = true)
                    val tracker = ListeningStatsTracker(
                        store = store,
                        api = api,
                        serverUrlProvider = { server.url },
                        tokenProvider = { "tok_stats_test" },
                        nowMs = { now },
                    )

                    assertFalse(tracker.recordSegment(trackId = "trk_short", listenedMs = 4_999L))
                    assertEquals(0, store.loadListeningEvents().size)
                    assertEquals(0, postCalls.get())

                    assertTrue(
                        tracker.recordSegment(
                            trackId = "trk_1",
                            title = "Song One",
                            artists = listOf("Artist A", "Artist B"),
                            album = "Album X",
                            genres = listOf("Rock", "Indie"),
                            listenedMs = 30_000L,
                            durationMs = 180_000L,
                            completed = false,
                        ),
                    )
                    assertEquals(1, store.pendingListeningEvents().size)
                    assertFalse(store.loadListeningEvents().single().synced)

                    assertTrue(
                        tracker.recordSegment(
                            trackId = "trk_2",
                            title = "Song Two",
                            artists = listOf("Artist A"),
                            album = "Album Y",
                            genres = listOf("Rock"),
                            listenedMs = 60_000L,
                            durationMs = 60_000L,
                            completed = true,
                        ),
                    )
                    assertEquals(2, store.pendingListeningEvents().size)

                    failServer.set(false)
                    val flushed = tracker.flushPending()
                    assertEquals(2, flushed)
                    assertEquals(2, lastUploadedCount)
                    assertEquals(0, store.pendingListeningEvents().size)
                    assertTrue(store.loadListeningEvents().all { it.synced })

                    val summary = tracker.localSummary(StatsPeriod.DAYS_7)
                    assertEquals("7d", summary.period)
                    assertEquals(90_000L, summary.totalListenedMs)
                    assertEquals(2L, summary.totalPlays)
                    assertEquals("trk_2", summary.topTracks.first().trackId)
                    assertEquals(1L, summary.topTracks.first().plays)
                    assertEquals("Artist A", summary.topArtists.first().name)
                    assertEquals(90_000L, summary.topArtists.first().listenedMs)
                    assertEquals("Rock", summary.topGenres.first().name)
                    assertEquals(2L, summary.topGenres.first().plays)

                    val callsBeforeOff = postCalls.get()
                    tracker.statsEnabled = false
                    assertFalse(tracker.statsEnabled)
                    assertFalse(tracker.recordSegment(trackId = "trk_3", listenedMs = 45_000L))
                    assertEquals(2, store.loadListeningEvents().size)
                    assertEquals(0, tracker.flushPending())
                    assertEquals(callsBeforeOff, postCalls.get())

                    val remote = tracker.fetchServerSummary(StatsPeriod.DAYS_30)
                    assertEquals("30d", remote.period)
                    assertEquals(90_000L, remote.totalListenedMs)
                    assertEquals(2L, remote.totalPlays)
                    assertEquals("trk_2", remote.topTracks.single().trackId)
                    assertEquals("dev_1", remote.byDevice.single().deviceId)

                    tracker.clearStats(includeServer = true)
                    assertTrue(store.loadListeningEvents().isEmpty())
                    assertEquals(1, deleteCalls.get())
                }
            }
        }
    }

    @Test
    fun trackGenresAreNullableAndPreserveJsonOmissionAndAudioMetadataReadsGenre() {
        val withoutGenres = Track(id = "trk_no_g", title = "No Genre")
        val encodedWithout = SpotikJson.encodeToString(Track.serializer(), withoutGenres)
        assertFalse("genres" in encodedWithout, "null genres must be omitted for v1/v2 parity: $encodedWithout")

        val withGenres = Track(id = "trk_g", title = "With Genre", genres = listOf("Post-Punk", "Coldwave"))
        val encodedWith = SpotikJson.encodeToString(Track.serializer(), withGenres)
        val decodedWith = SpotikJson.decodeFromString(Track.serializer(), encodedWith)
        assertEquals(listOf("Post-Punk", "Coldwave"), decodedWith.genres)

        val dir = Files.createTempDirectory("spotik-genre-tags")
        val flac = dir.resolve("g.flac")
        TestAudio.flac(flac, title = "G", artist = "A")
        val vendor = "test".toByteArray()
        val c1 = "TITLE=G".toByteArray()
        val c2 = "GENRE=Rock; Indie".toByteArray()
        val c3 = "GENRE=(17)Rock".toByteArray()
        fun le32(v: Int) = byteArrayOf(
            (v and 0xFF).toByte(),
            ((v ushr 8) and 0xFF).toByte(),
            ((v ushr 16) and 0xFF).toByte(),
            ((v ushr 24) and 0xFF).toByte(),
        )
        val vc = java.io.ByteArrayOutputStream().apply {
            write(le32(vendor.size)); write(vendor)
            write(le32(3))
            write(le32(c1.size)); write(c1)
            write(le32(c2.size)); write(c2)
            write(le32(c3.size)); write(c3)
        }.toByteArray()
        val flacBytes = java.io.ByteArrayOutputStream().apply {
            write("fLaC".toByteArray(Charsets.US_ASCII))
            write(0x84)
            write(byteArrayOf(((vc.size ushr 16) and 0xFF).toByte(), ((vc.size ushr 8) and 0xFF).toByte(), (vc.size and 0xFF).toByte()))
            write(vc)
        }.toByteArray()
        Files.write(flac, flacBytes)
        val tags = AudioMetadataParser.read(flac)
        assertEquals(listOf("Rock", "Indie"), tags.genres)
    }

    @Test
    fun partialAccept200AndPoisoned400NeverBlockQueue() = runBlocking {
        val dir = Files.createTempDirectory("spotik-stats-poison")
        val db = dir.resolve("ponify.sqlite")
        val calls = AtomicInteger(0)

        MockSpotikServer { req, _ ->
            if (req.method == "POST" && req.path == "/v1/stats/events") {
                calls.incrementAndGet()
                val root = SpotikJson.parseToJsonElement(req.bodyText).jsonObject
                val arr = root.getValue("events").jsonArray
                val ids = arr.map { it.jsonObject.getValue("event_id").toString().trim('"') }
                when {
                    // Case 1: partial accept 200 with rejected_event_ids
                    "ev_partial_bad" in ids -> MockResponse(
                        200,
                        """{"accepted":${ids.size - 1},"duplicates":0,"rejected":1,"rejected_event_ids":["ev_partial_bad"]}""",
                    )
                    // Case 2: 400 with explicit rejected_event_ids
                    "ev_explicit_bad" in ids -> MockResponse(
                        400,
                        """{"error":{"code":"invalid_event","message":"bad event"},"rejected_event_ids":["ev_explicit_bad"]}""",
                    )
                    // Case 3: legacy 400 without rejected_event_ids -> client binary-splits
                    "ev_split_bad" in ids -> MockResponse(
                        400,
                        """{"error":{"code":"invalid_event","message":"bad event"}}""",
                    )
                    else -> MockResponse(200, """{"accepted":${ids.size},"duplicates":0}""")
                }
            } else {
                MockResponse(404, """{"error":{"code":"not_found","message":"unexpected"}}""")
            }
        }.use { server ->
            HttpClient(OkHttp).use { client ->
                SqliteSpotikStore(db).use { store ->
                    val now = 1_800_000_000_000L
                    val tracker = ListeningStatsTracker(
                        store = store,
                        api = ListeningStatsApi(client, allowInsecureHttp = true),
                        serverUrlProvider = { server.url },
                        tokenProvider = { "tok_poison" },
                        nowMs = { now },
                    )

                    fun insert(id: String, track: String) {
                        store.recordListeningEvent(
                            ListeningEvent(
                                eventId = id,
                                trackId = track,
                                title = "T $id",
                                startedAt = ListeningStatsTracker.formatIsoUtc(now),
                                listenedMs = 40_000L,
                                durationMs = 120_000L,
                                completed = false,
                            ),
                        )
                    }

                    // 1) Partial accept 200
                    insert("ev_partial_ok", "trk_1")
                    insert("ev_partial_bad", "trk_2")
                    assertEquals(1, tracker.flushPending())
                    assertEquals(0, store.pendingListeningEvents().size)
                    val rows1 = store.loadListeningEvents().associateBy { it.eventId }
                    assertTrue(rows1.getValue("ev_partial_ok").synced)
                    assertFalse(rows1.getValue("ev_partial_bad").synced)

                    // Verify raw SQLite synced column is -1 for rejected and 1 for accepted.
                    java.sql.DriverManager.getConnection("jdbc:sqlite:$db").use { c ->
                        c.createStatement().use { st ->
                            st.executeQuery("SELECT event_id, synced FROM listening_events").use { rs ->
                                val state = mutableMapOf<String, Int>()
                                while (rs.next()) state[rs.getString(1)] = rs.getInt(2)
                                assertEquals(1, state["ev_partial_ok"])
                                assertEquals(-1, state["ev_partial_bad"])
                            }
                        }
                    }

                    // 2) 400 with explicit rejected_event_ids
                    insert("ev_explicit_ok", "trk_3")
                    insert("ev_explicit_bad", "trk_4")
                    assertEquals(1, tracker.flushPending())
                    assertEquals(0, store.pendingListeningEvents().size)

                    // 3) 400 without rejected_event_ids -> binary split isolates poison event
                    insert("ev_split_ok1", "trk_5")
                    insert("ev_split_bad", "trk_6")
                    insert("ev_split_ok2", "trk_7")
                    assertEquals(2, tracker.flushPending())
                    assertEquals(0, store.pendingListeningEvents().size)

                    java.sql.DriverManager.getConnection("jdbc:sqlite:$db").use { c ->
                        c.createStatement().use { st ->
                            st.executeQuery("SELECT event_id, synced FROM listening_events").use { rs ->
                                val state = mutableMapOf<String, Int>()
                                while (rs.next()) state[rs.getString(1)] = rs.getInt(2)
                                assertEquals(1, state["ev_explicit_ok"])
                                assertEquals(-1, state["ev_explicit_bad"])
                                assertEquals(1, state["ev_split_ok1"])
                                assertEquals(-1, state["ev_split_bad"])
                                assertEquals(1, state["ev_split_ok2"])
                            }
                        }
                    }
                    assertTrue(calls.get() >= 5)
                }
            }
        }
    }

    @Test
    fun badRequestWithDisjointRejectedIdsFallsBackToBinarySplitWithoutInfiniteRecursion() = runBlocking {
        val dir = Files.createTempDirectory("spotik-stats-disjoint")
        val db = dir.resolve("ponify.sqlite")
        val calls = AtomicInteger(0)

        MockSpotikServer { req, _ ->
            if (req.method == "POST" && req.path == "/v1/stats/events") {
                val n = calls.incrementAndGet()
                assertTrue(n <= 10, "possible infinite recursion detected ($n calls)")
                val root = SpotikJson.parseToJsonElement(req.bodyText).jsonObject
                val arr = root.getValue("events").jsonArray
                val ids = arr.map { it.jsonObject.getValue("event_id").toString().trim('"') }
                if ("ev_poison" in ids) {
                    MockResponse(
                        400,
                        """{"error":{"code":"invalid_event","message":"bad"},"rejected_event_ids":["ev_unrelated_from_proxy"]}""",
                    )
                } else {
                    MockResponse(200, """{"accepted":${ids.size},"duplicates":0}""")
                }
            } else {
                MockResponse(404, """{"error":{"code":"not_found","message":"unexpected"}}""")
            }
        }.use { server ->
            HttpClient(OkHttp).use { client ->
                SqliteSpotikStore(db).use { store ->
                    val now = 1_800_000_000_000L
                    val tracker = ListeningStatsTracker(
                        store = store,
                        api = ListeningStatsApi(client, allowInsecureHttp = true),
                        serverUrlProvider = { server.url },
                        tokenProvider = { "tok_disjoint" },
                        nowMs = { now },
                    )
                    listOf("ev_ok_a", "ev_poison", "ev_ok_b").forEach { id ->
                        store.recordListeningEvent(
                            ListeningEvent(
                                eventId = id,
                                trackId = "trk_$id",
                                startedAt = ListeningStatsTracker.formatIsoUtc(now),
                                listenedMs = 35_000L,
                                durationMs = 120_000L,
                            ),
                        )
                    }
                    assertEquals(2, tracker.flushPending())
                    assertEquals(0, store.pendingListeningEvents().size)
                    java.sql.DriverManager.getConnection("jdbc:sqlite:$db").use { c ->
                        c.createStatement().use { st ->
                            st.executeQuery("SELECT event_id, synced FROM listening_events").use { rs ->
                                val state = mutableMapOf<String, Int>()
                                while (rs.next()) state[rs.getString(1)] = rs.getInt(2)
                                assertEquals(1, state["ev_ok_a"])
                                assertEquals(-1, state["ev_poison"])
                                assertEquals(1, state["ev_ok_b"])
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun isCountablePlayAndSanitizationMatchServerRules() {
        // isCountablePlay rules
        assertFalse(ListeningStatsTracker.isCountablePlay(listenedMs = 5_000L, durationMs = 180_000L, completed = false))
        assertTrue(ListeningStatsTracker.isCountablePlay(listenedMs = 30_000L, durationMs = 180_000L, completed = false))
        assertTrue(ListeningStatsTracker.isCountablePlay(listenedMs = 10_000L, durationMs = 20_000L, completed = false))
        assertTrue(ListeningStatsTracker.isCountablePlay(listenedMs = 5_000L, durationMs = 180_000L, completed = true))

        // Aggregate counts totalListenedMs always, but totalPlays/plays only for countable segments
        val events = listOf(
            ListeningEvent("e1", "trk_1", "Short", listOf("A"), "Alb", listOf("Rock"), "2026-01-01T00:00:00.000Z", 10_000L, 180_000L, false),
            ListeningEvent("e2", "trk_1", "Full", listOf("A"), "Alb", listOf("Rock"), "2026-01-01T00:01:00.000Z", 40_000L, 180_000L, false),
            ListeningEvent("e3", "trk_2", "Half", listOf("B"), "Alb2", listOf("Pop"), "2026-01-01T00:02:00.000Z", 12_000L, 24_000L, false),
        )
        val sum = ListeningStatsTracker.aggregate(StatsPeriod.ALL, events)
        assertEquals(62_000L, sum.totalListenedMs)
        assertEquals(2L, sum.totalPlays)
        assertEquals(1L, sum.topTracks.first { it.trackId == "trk_1" }.plays)
        assertEquals(50_000L, sum.topTracks.first { it.trackId == "trk_1" }.listenedMs)
        assertEquals(1L, sum.topTracks.first { it.trackId == "trk_2" }.plays)

        // Sanitization strips NUL/control chars, drops blanks, caps counts & UTF-8 bytes safely
        val dirty = ListeningEvent(
            eventId = "ev_\u0000\u0007ok",
            trackId = "trk_\u001f1",
            title = "Hello\u0000World\u007f" + "Я".repeat(600),
            artists = listOf("  ", "\u0000", "Artist\nOne") + (1..60).map { "A$it" },
            album = "  \t  ",
            genres = listOf("Rock\u0000", "") + (1..25).map { "G$it" },
            startedAt = "2026-01-01T00:00:00.000Z",
            listenedMs = 99_999_999L,
            durationMs = -5L,
            sourceContext = "manifest\u0000" + "x".repeat(200),
        )
        val clean = ListeningStatsTracker.sanitizeEvent(dirty)
        assertEquals("ev_ok", clean.eventId)
        assertEquals("trk_1", clean.trackId)
        assertFalse(clean.title!!.any { it.code < 0x20 || it.code == 0x7f })
        assertTrue(clean.title.encodeToByteArray().size <= ListeningStatsTracker.MAX_TEXT_BYTES)
        assertEquals(null, clean.album)
        assertEquals(null, clean.durationMs)
        assertEquals(ListeningStatsTracker.MAX_LISTENED_MS, clean.listenedMs)
        assertEquals(ListeningStatsTracker.MAX_ARTISTS, clean.artists.size)
        assertEquals("ArtistOne", clean.artists.first())
        assertEquals(ListeningStatsTracker.MAX_GENRES, clean.genres.size)
        assertEquals("Rock", clean.genres.first())
        assertTrue(clean.sourceContext!!.encodeToByteArray().size <= ListeningStatsTracker.MAX_SOURCE_CONTEXT_BYTES)
    }
}
