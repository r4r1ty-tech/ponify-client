package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaylistImportTest {
    @Test
    fun migratesV4SchemaToV5AndSupportsPlaylistCrudAndSyncProtection() {
        val dir = Files.createTempDirectory("ponify-v4-v5")
        val db = dir.resolve("v4.sqlite")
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
                st.executeUpdate("CREATE TABLE listening_events (event_id TEXT PRIMARY KEY, track_id TEXT NOT NULL, title TEXT, artists_json TEXT NOT NULL DEFAULT '[]', album TEXT, genres_json TEXT NOT NULL DEFAULT '[]', started_at TEXT NOT NULL, listened_ms INTEGER NOT NULL, duration_ms INTEGER, completed INTEGER NOT NULL DEFAULT 0, source_context TEXT, synced INTEGER NOT NULL DEFAULT 0)")
                st.executeUpdate("INSERT INTO sync_state(key,value) VALUES('schema_version','4')")
            }
        }

        SqliteSpotikStore(db).use { store ->
            assertEquals(5, store.schemaVersion)
            assertTrue(store.listPlaylists().isEmpty())

            val localPending = PlaylistRow(
                playlistId = "pl_local",
                name = "Local Pending",
                trackIds = listOf("trk_1", "trk_2"),
                updatedAt = "2026-12-30T10:00:00.000Z",
                syncState = PlaylistRow.SYNC_STATE_PENDING_UPSERT,
            )
            val syncedOld = PlaylistRow(
                playlistId = "pl_old",
                name = "Old Synced",
                trackIds = listOf("trk_3"),
                updatedAt = "2026-12-30T09:00:00.000Z",
                syncState = PlaylistRow.SYNC_STATE_SYNCED,
            )
            store.upsertPlaylist(localPending)
            store.upsertPlaylist(syncedOld)

            // Updating tracks preserves order.
            store.upsertPlaylist(localPending.copy(trackIds = listOf("trk_2", "trk_1")))
            assertEquals(listOf("trk_2", "trk_1"), store.getPlaylist("pl_local")?.trackIds)

            // Server pull replaces synced playlists, removes missing synced ones, preserves pending local edits.
            store.replacePlaylistsFromServer(
                listOf(
                    PlaylistRow(
                        playlistId = "pl_server",
                        name = "From Server",
                        trackIds = listOf("trk_9"),
                        updatedAt = "2026-12-30T11:00:00.000Z",
                    ),
                    PlaylistRow(
                        playlistId = "pl_local",
                        name = "Stale Server Copy",
                        trackIds = emptyList(),
                        updatedAt = "2026-12-30T08:00:00.000Z",
                    ),
                ),
            )
            assertNull(store.getPlaylist("pl_old"))
            assertEquals("Local Pending", store.getPlaylist("pl_local")?.name)
            assertEquals(PlaylistRow.SYNC_STATE_PENDING_UPSERT, store.getPlaylist("pl_local")?.syncState)
            assertEquals("From Server", store.getPlaylist("pl_server")?.name)
            assertEquals(listOf("pl_local"), store.listPendingPlaylists().map { it.playlistId })

            // Mark synced + soft delete.
            store.markPlaylistSynced("pl_local", "2026-12-30T12:00:00.000Z")
            assertEquals(PlaylistRow.SYNC_STATE_SYNCED, store.getPlaylist("pl_local")?.syncState)
            store.markPlaylistDeleted("pl_local", "2026-12-30T12:05:00.000Z")
            assertNull(store.listPlaylists(includeDeleted = false).firstOrNull { it.playlistId == "pl_local" })
            assertEquals(
                PlaylistRow.SYNC_STATE_PENDING_DELETE,
                store.getPlaylist("pl_local")?.syncState,
            )
        }
    }

    @Test
    fun authMeAndPlaylistApiSyncGracefullyHandleOldServers() = runBlocking {
        MockSpotikServer { req, _ ->
            when {
                req.method == "GET" && req.path == "/v1/auth/me" -> MockResponse(
                    200,
                    """{"user_id":"usr_42","display_name":"Alex","role":"admin","telegram_username":"alex_dev","device_id":"lnx_12345678","device_name":"Fedora","platform":"linux"}""",
                )
                req.method == "GET" && req.path == "/v1/playlists" -> MockResponse(
                    404,
                    """{"error":{"code":"not_found","message":"legacy server"}}""",
                )
                else -> MockResponse(404, """{"error":{"code":"not_found","message":"unexpected"}}""")
            }
        }.use { server ->
            val dir = Files.createTempDirectory("ponify-api-sync")
            HttpClient(OkHttp).use { client ->
                val me = PonifyAuthApi(client, server.url, { "tok_abc" }, allowInsecureHttp = true).me()
                assertEquals("usr_42", me.userId)
                assertEquals("Alex", me.displayName)
                assertEquals("admin", me.role)
                assertEquals("lnx_12345678", me.deviceId)

                SqliteSpotikStore(dir.resolve("db.sqlite")).use { store ->
                    val ok = PonifyPlaylistApi(client, server.url, { "tok_abc" }, allowInsecureHttp = true)
                        .syncWithStore(store)
                    assertFalse(ok)
                }
            }
        }
    }

    @Test
    fun importParserHandlesExportifyCsvM3uPlainTextAndYandexJson() {
        val exportifyCsv = "\uFEFF" + """
            "Track URI","Track Name","Album Name","Artist Name(s)","Duration (ms)","ISRC"
            "spotify:track:4uLU6hMCjMI75M1A2tKUQC","Never Gonna Give You Up","Whenever You Need Somebody","Rick Astley","213573","GBARL9300135"
            "spotify:track:3n3Ppam7vgaVa1iaRUc9Lp","Mr. Brightside","Hot Fuss","The Killers; Brandon Flowers","222973","USIR20400274"
        """.trimIndent()
        assertEquals(ImportInputKind.CSV, PonifyImportParser.detectInputKind(exportifyCsv))
        val csvRes = PonifyImportParser.parseCsv(exportifyCsv)
        assertEquals(2, csvRes.tracks.size)
        assertEquals("Never Gonna Give You Up", csvRes.tracks[0].title)
        assertEquals(listOf("Rick Astley"), csvRes.tracks[0].artists)
        assertEquals("GBARL9300135", csvRes.tracks[0].isrc)
        assertEquals("4uLU6hMCjMI75M1A2tKUQC", csvRes.tracks[0].externalId)
        assertEquals("spotify", csvRes.tracks[0].externalSource)
        assertEquals(213_573L, csvRes.tracks[0].durationMs)
        assertEquals(listOf("The Killers", "Brandon Flowers"), csvRes.tracks[1].artists)

        val semiCsv = "Название;Исполнитель;Длительность\nГруппа крови;Кино;4:45"
        val semiRes = PonifyImportParser.parseCsv(semiCsv)
        assertEquals(1, semiRes.tracks.size)
        assertEquals("Группа крови", semiRes.tracks[0].title)
        assertEquals(listOf("Кино"), semiRes.tracks[0].artists)
        assertEquals(285_000L, semiRes.tracks[0].durationMs)

        val m3u = """
            #EXTM3U
            #PLAYLIST:Roadtrip
            #EXTINF:180,Daft Punk - One More Time
            /music/daft/one_more_time.flac
            #EXTINF:-1,Massive Attack - Teardrop
            /music/massive/teardrop.mp3
        """.trimIndent()
        assertEquals(ImportInputKind.M3U, PonifyImportParser.detectInputKind(m3u))
        val m3uRes = PonifyImportParser.parseM3u(m3u)
        assertEquals("Roadtrip", m3uRes.name)
        assertEquals(2, m3uRes.tracks.size)
        assertEquals(180_000L, m3uRes.tracks[0].durationMs)
        assertNull(m3uRes.tracks[1].durationMs)
        assertEquals("Teardrop", m3uRes.tracks[1].title)

        val plain = """
            1. Radiohead - Creep
            2) Порнофильмы – Я так соскучился
            Linkin Park — Numb
        """.trimIndent()
        assertEquals(ImportInputKind.PLAIN_TEXT, PonifyImportParser.detectInputKind(plain))
        val plainRes = PonifyImportParser.parsePlainText(plain)
        assertEquals(3, plainRes.tracks.size)
        assertEquals("Creep", plainRes.tracks[0].title)
        assertEquals(listOf("Порнофильмы"), plainRes.tracks[1].artists)
        assertEquals("Numb", plainRes.tracks[2].title)

        // Yandex Music URL parsing & SSRF guard
        val yUser = PonifyImportParser.parseYandexUrl("https://music.yandex.ru/users/yamusic-top/playlists/1076")
        assertTrue(yUser is YandexPlaylistTarget.UserPlaylist)
        assertEquals("yamusic-top", yUser.owner)
        assertEquals("1076", yUser.kinds)
        assertTrue(PonifyImportParser.parseYandexUrl("https://music.yandex.com/playlists/lk.abc-123") is YandexPlaylistTarget.UuidPlaylist)
        assertNull(PonifyImportParser.parseYandexUrl("https://evil.example/users/a/playlists/1"))
        assertNull(PonifyImportParser.parseYandexUrl("https://music.yandex.ru/playlists/foo..bar"))
        assertNull(PonifyImportParser.parseYandexUrl("https://user:pass@music.yandex.ru/playlists/abc"))
        assertNull(PonifyImportParser.parseDeezerUrl("https://127.0.0.1/playlist/123"))
        assertNull(PonifyImportParser.parseDeezerUrl("https://user:pass@api.deezer.com/playlist/123"))
        assertNotNull(PonifyImportParser.parseDeezerUrl("https://www.deezer.com/ru/playlist/908622995"))
        val encodedOwner = PonifyImportParser.parseYandexUrl("https://music.yandex.ru/users/my%20user/playlists/42")
        assertTrue(encodedOwner is YandexPlaylistTarget.UserPlaylist)
        assertEquals("my user", encodedOwner.owner)

        val yandexJson = """
            {
              "playlist": {
                "title": "Любимое",
                "description": "Тест",
                "cover": {"uri": "avatars.yandex.net/get-music-content/1/2/%%"},
                "tracks": [
                  {
                    "id": "12345",
                    "title": "Спокойная ночь",
                    "durationMs": 366000,
                    "artists": [{"name": "Кино"}],
                    "albums": [{"title": "Группа крови", "coverUri": "avatars.yandex.net/get-music-content/3/4/%%"}]
                  }
                ]
              }
            }
        """.trimIndent()
        val yParsed = PonifyImportParser.parseYandexPlaylistJson(yandexJson)
        assertEquals("yandex", yParsed.source)
        assertEquals("Любимое", yParsed.name)
        assertEquals("https://avatars.yandex.net/get-music-content/1/2/400x400", yParsed.coverUrl)
        assertEquals(1, yParsed.tracks.size)
        assertEquals("12345", yParsed.tracks[0].externalId)
        assertEquals("yandex", yParsed.tracks[0].externalSource)
    }

    @Test
    fun importMatcherMatchesIsrcExternalIdAndNormalizedTitleArtistWithinSevenSeconds() {
        val existing = listOf(
            Track(
                id = "trk_01ISRC",
                isrc = "USIR20400274",
                title = "Mr. Brightside",
                artists = listOf("The Killers"),
                durationMs = 222_000L,
            ),
            Track(
                id = "trk_02EXT",
                title = "External Song",
                artists = listOf("Artist B"),
                ids = mapOf("deezer_id" to "777888"),
                durationMs = 180_000L,
            ),
            Track(
                id = "trk_03NORM",
                title = "Creep (Remastered 2020)",
                artists = listOf("Radiohead"),
                durationMs = 238_000L,
            ),
        )
        val imported = listOf(
            ImportedTrackDto(title = "Other Name", artists = listOf("Someone"), isrc = "usir20400274"),
            ImportedTrackDto(title = "Different Title", artists = listOf("Other"), externalId = "777888", externalSource = "deezer"),
            ImportedTrackDto(title = "Creep (feat. Nobody)", artists = listOf("Radiohead"), durationMs = 244_000L), // +6s ok
            ImportedTrackDto(title = "Creep", artists = listOf("Radiohead"), durationMs = 250_000L), // +12s -> new
            ImportedTrackDto(title = "Brand New Song", artists = listOf("Fresh Artist"), durationMs = 200_000L),
            ImportedTrackDto(title = "Brand New Song", artists = listOf("Fresh Artist"), durationMs = 201_000L), // dedup in batch
        )
        val hlc = HlcClock { 1_750_000_000_000L }
        val plan = PonifyImportMatcher.buildMatchPlan(
            imported = imported,
            existingTracks = existing,
            deviceId = "lnx_test",
            hlc = hlc,
            nowMs = 1_750_000_000_000L,
            random = Random(42),
        )

        assertEquals("isrc", plan.results[0].matchKind)
        assertEquals("trk_01ISRC", plan.results[0].assignedTrackId)

        assertEquals("external_id", plan.results[1].matchKind)
        assertEquals("trk_02EXT", plan.results[1].assignedTrackId)

        assertEquals("title_artist", plan.results[2].matchKind)
        assertEquals("trk_03NORM", plan.results[2].assignedTrackId)

        assertEquals("new", plan.results[3].matchKind)
        assertTrue(SpotikValidation.isValidTrackId(plan.results[3].assignedTrackId))
        assertEquals(30, plan.results[3].assignedTrackId.length) // "trk_" (4) + ULID (26)

        assertEquals("new", plan.results[4].matchKind)
        assertEquals(plan.results[4].assignedTrackId, plan.results[5].assignedTrackId) // deduped

        assertEquals(2, plan.newTrackOps.size)
        plan.newTrackOps.forEach { op ->
            assertTrue(SpotikValidation.isValidTrackId(op.trackId))
            assertTrue(SpotikValidation.isValidOpId(op.opId))
            assertTrue("add" in op.set)
        }
    }

    @Test
    fun playlistApiMatchesStrictServerContractMethodsAndJson() = runBlocking {
        val requests = ArrayList<Triple<String, String, String>>()
        MockSpotikServer { req, _ ->
            requests += Triple(req.method, req.path, req.bodyText)
            when {
                req.method == "POST" && req.path == "/v1/playlists" && "pl_new_fallback" in req.bodyText -> {
                    assertTrue("source_kind" in req.bodyText, "expected source_kind: ${req.bodyText}")
                    assertFalse("source_type" in req.bodyText, "must not contain source_type: ${req.bodyText}")
                    MockResponse(201, """{"playlist_id":"pl_new_fallback","name":"Local"}""")
                }
                req.method == "POST" && req.path == "/v1/playlists" -> {
                    assertTrue("source_kind" in req.bodyText, "expected source_kind: ${req.bodyText}")
                    assertFalse("source_type" in req.bodyText, "must not contain source_type: ${req.bodyText}")
                    MockResponse(
                        201,
                        """{"playlist_id":"pl_12345678","name":"Road","description":"","cover_url":"","source_kind":"yandex","source_url":"https://music.yandex.ru/playlists/abc","track_ids":["trk_1"],"track_count":1,"created_at":"2026-12-30T10:00:00.000Z","updated_at":"2026-12-30T10:00:00.000Z","version":1}""",
                    )
                }
                req.method == "PUT" && req.path == "/v1/playlists/pl_12345678" -> {
                    assertTrue("source_kind" in req.bodyText || "\"name\"" in req.bodyText)
                    assertFalse("source_type" in req.bodyText, "must not contain source_type: ${req.bodyText}")
                    MockResponse(
                        200,
                        """{"playlist_id":"pl_12345678","name":"Road 2","description":"d","cover_url":"","source_kind":"yandex","source_url":"","track_ids":["trk_1","trk_2"],"track_count":2,"created_at":"2026-12-30T10:00:00.000Z","updated_at":"2026-12-30T11:00:00.000Z","version":2}""",
                    )
                }
                req.method == "POST" && req.path == "/v1/playlists/pl_12345678/tracks" -> {
                    assertTrue("add_track_ids" in req.bodyText, req.bodyText)
                    assertTrue("remove_track_ids" in req.bodyText, req.bodyText)
                    MockResponse(
                        200,
                        """{"playlist_id":"pl_12345678","name":"Road 2","track_ids":["trk_2","trk_3"],"track_count":2,"created_at":"2026-12-30T10:00:00.000Z","updated_at":"2026-12-30T12:00:00.000Z","version":3}""",
                    )
                }
                req.method == "DELETE" && req.path == "/v1/playlists/pl_12345678" ->
                    MockResponse(200, """{"status":"deleted","playlist_id":"pl_12345678"}""")
                req.method == "POST" && req.path == "/v1/import/parse" -> {
                    assertFalse("source_hint" in req.bodyText, "strict import req must not contain source_hint: ${req.bodyText}")
                    MockResponse(200, """{"source":"spotify","name":"Mix","tracks":[]}""")
                }
                req.method == "PUT" && req.path == "/v1/playlists/pl_new_fallback" ->
                    MockResponse(404, """{"error":{"code":"playlist_not_found","message":"missing"}}""")
                req.method == "GET" && req.path == "/v1/playlists" ->
                    MockResponse(
                        200,
                        """{"playlists":[{"playlist_id":"pl_new_fallback","name":"Local","source_kind":"manual","track_ids":["trk_9"],"track_count":1,"created_at":"2026-12-30T13:00:00.000Z","updated_at":"2026-12-30T13:00:00.000Z","version":1}]}""",
                    )
                else -> MockResponse(404, """{"error":{"code":"not_found","message":"unexpected ${req.method} ${req.path}"}}""")
            }
        }.use { server ->
            HttpClient(OkHttp).use { client ->
                val api = PonifyPlaylistApi(client, server.url, { "tok_test" }, allowInsecureHttp = true)

                val created = api.createPlaylist(
                    CreatePlaylistRequest(
                        playlistId = "pl_12345678",
                        name = "Road",
                        sourceKind = "yandex",
                        sourceUrl = "https://music.yandex.ru/playlists/abc",
                        trackIds = listOf("trk_1"),
                    ),
                )
                assertEquals("pl_12345678", created.playlistId)
                assertEquals("yandex", created.sourceKind)
                assertEquals(1, created.trackCount)
                assertEquals(1, created.version)

                val updated = api.updatePlaylist(
                    "pl_12345678",
                    UpdatePlaylistRequest(name = "Road 2", description = "d", sourceKind = "yandex", trackIds = listOf("trk_1", "trk_2")),
                )
                assertEquals(2, updated.version)

                val patched = api.patchPlaylistTracks(
                    "pl_12345678",
                    addTrackIds = listOf("trk_3"),
                    removeTrackIds = listOf("trk_1"),
                )
                assertEquals(listOf("trk_2", "trk_3"), patched.trackIds)

                val deleted = api.deletePlaylist("pl_12345678")
                assertEquals("deleted", deleted.status)

                val parsed = api.parseImportUrl("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M")
                assertEquals("spotify", parsed.source)

                // Verify syncWithStore uses single PUT and falls back to POST on 404.
                val dir = Files.createTempDirectory("ponify-sync-put-fallback")
                SqliteSpotikStore(dir.resolve("db.sqlite")).use { store ->
                    store.upsertPlaylist(
                        PlaylistRow(
                            playlistId = "pl_new_fallback",
                            name = "Local",
                            sourceType = "manual",
                            trackIds = listOf("trk_9"),
                            syncState = PlaylistRow.SYNC_STATE_PENDING_UPSERT,
                        ),
                    )
                    val synced = api.syncWithStore(store)
                    assertTrue(synced)
                    assertEquals(PlaylistRow.SYNC_STATE_SYNCED, store.getPlaylist("pl_new_fallback")?.syncState)
                }
            }
        }
        assertTrue(requests.any { it.first == "POST" && it.second == "/v1/playlists" })
        assertTrue(requests.any { it.first == "PUT" && it.second == "/v1/playlists/pl_12345678" })
        assertTrue(requests.any { it.first == "POST" && it.second == "/v1/playlists/pl_12345678/tracks" })
        assertTrue(requests.any { it.first == "DELETE" && it.second == "/v1/playlists/pl_12345678" })
        assertTrue(requests.any { it.first == "PUT" && it.second == "/v1/playlists/pl_new_fallback" })
    }
}
