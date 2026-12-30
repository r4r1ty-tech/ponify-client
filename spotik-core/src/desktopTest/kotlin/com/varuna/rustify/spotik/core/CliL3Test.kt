package com.varuna.rustify.spotik.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CliL3Test {
    private class FakeSpotikServer(private val validToken: String = "tok-a", private val device: String = "linux-a") : AutoCloseable {
        val ops = ArrayList<StoredOp>()
        private val byId = HashMap<String, StoredOp>()
        var forceStatus: Int? = null
        var forceOnPath: String? = null
        @Volatile var dropPostResponse: Boolean = false
        @Volatile var lastTime: Long = 0L
        val server = MockSpotikServer { req, _ ->
            val forced = forceStatus
            if (forced != null && (forceOnPath == null || req.path == forceOnPath)) {
                MockResponse(forced, """{"error":{"code":"unauthorized","message":"denied"}}""")
            } else when {
                req.path == "/healthz" -> MockResponse(200, SpotikStorageJson.encodeToString(
                    HealthResponse.serializer(), HealthResponse("ok", "0.2.0", ops.size.toLong(), 2, listOf("album_completion")),
                ))
                req.path == "/v1/time" -> {
                    val now = System.currentTimeMillis()
                    lastTime = now
                    MockResponse(200, SpotikStorageJson.encodeToString(TimeResponse.serializer(), TimeResponse(Hlc.format(now), now)))
                }
                req.headers["authorization"] != "Bearer $validToken" -> MockResponse(401, """{"error":{"code":"unauthorized","message":"bad token"}}""")
                req.path == "/v1/snapshot" -> {
                    val snap = Reducer.reduce(ops.toList())
                    val includeDeleted = req.query["include_deleted"] == "1"
                    val tracks = if (includeDeleted) snap.tracks else snap.tracks.filter { !it.deleted }
                    MockResponse(200, SpotikStorageJson.encodeToString(Snapshot.serializer(), Snapshot(snap.seq, tracks)))
                }
                req.path == "/v1/ops" && req.method == "POST" -> {
                    if (req.body.size > SpotikApi.MAX_BODY_BYTES) {
                        MockResponse(413, """{"error":{"code":"payload_too_large","message":"too big"}}""")
                    } else {
                        val arr = SpotikJson.parseToJsonElement(req.bodyText).jsonObject["ops"]!!.let { it as JsonArray }
                        if (arr.size > 500) {
                            MockResponse(400, """{"error":{"code":"too_many_ops","message":"too many"}}""")
                        } else {
                            val accepted = ArrayList<String>()
                            val duplicates = ArrayList<String>()
                            for (el in arr) {
                                val obj = el.jsonObject
                                val opId = obj["op_id"]!!.jsonPrimitive.content
                                if (opId in byId) {
                                    duplicates += opId
                                } else {
                                    val stored = StoredOp(
                                        seq = ops.size + 1L,
                                        opId = opId,
                                        deviceId = device,
                                        trackId = obj["track_id"]!!.jsonPrimitive.content,
                                        ts = obj["ts"]!!.jsonPrimitive.content,
                                        set = obj["set"]!! as JsonObject,
                                    )
                                    ops += stored
                                    byId[opId] = stored
                                    accepted += opId
                                }
                            }
                            val responseBody = SpotikStorageJson.encodeToString(
                                PostOpsResponse.serializer(),
                                PostOpsResponse(accepted, duplicates, ops.size.toLong()),
                            )
                            if (dropPostResponse) MockResponse(200, "", dropConnection = true)
                            else MockResponse(200, responseBody)
                        }
                    }
                }
                req.path == "/v1/ops" && req.method == "GET" -> {
                    val since = req.query["since"]?.toLongOrNull() ?: 0L
                    val limit = (req.query["limit"]?.toIntOrNull() ?: 500).coerceIn(1, 500)
                    val matching = ops.filter { it.seq > since }.sortedBy { it.seq }
                    val page = matching.take(limit)
                    val next = page.lastOrNull()?.seq ?: since
                    val hasMore = matching.size > page.size
                    MockResponse(200, SpotikStorageJson.encodeToString(OpsPage.serializer(), OpsPage(page, next, hasMore)))
                }
                else -> MockResponse(404, """{"error":{"code":"not_found","message":"x"}}""")
            }
        }
        val url get() = server.url
        val requests get() = server.requests
        override fun close() = server.close()
    }

    private data class Fixture(
        val root: Path,
        val lib: Path,
        val configFile: Path,
        val tokenFile: Path,
        val db: Path,
        val trash: Path,
        val playlists: Path,
        val stateDir: Path,
    )

    private fun fixture(serverUrl: String, token: String? = "tok-a", tokenPerms: String = "rw-------"): Fixture {
        val root = Files.createTempDirectory("ponify-cli")
        val lib = root.resolve("lib")
        Files.createDirectories(lib)
        val tokenFile = root.resolve("config/ponify/token")
        Files.createDirectories(tokenFile.parent)
        if (token != null) {
            Files.writeString(tokenFile, token + "\n")
            Files.setPosixFilePermissions(tokenFile, PosixFilePermissions.fromString(tokenPerms))
        }
        val db = root.resolve("data/ponify/ponify.sqlite")
        val trash = root.resolve("data/ponify/trash")
        val playlists = root.resolve("data/ponify/playlists")
        val stateDir = root.resolve("state/ponify")
        val configFile = root.resolve("config/ponify/config.json")
        Files.writeString(
            configFile,
            """{
              "server_url": "$serverUrl",
              "device_id": "linux-a",
              "library_root": "${lib.toAbsolutePath()}",
              "token_file": "${tokenFile.toAbsolutePath()}",
              "auto_download": false,
              "state": "${stateDir.toAbsolutePath()}"
            }""",
        )
        return Fixture(root, lib, configFile, tokenFile, db, trash, playlists, stateDir)
    }

    private fun options(f: Fixture, dryRun: Boolean = false, only: String? = null, restore: String? = null, delete: String? = null, runFetcher: Boolean = false, fetcher: String? = null) = SpotikSyncCli.Options(
        configFile = f.configFile,
        dryRun = dryRun,
        only = only,
        runFetcher = runFetcher,
        fetcherPath = fetcher,
        restoreTrack = restore,
        deleteTrack = delete,
        databasePath = f.db,
        trashDir = f.trash,
        playlistsDir = f.playlists,
        stateDir = f.stateDir,
    )

    @Test
    fun configAndParserCoverNewFlagsDefaultsAndValidation() {
        val dir = Files.createTempDirectory("ponify-config")
        val cfgPath = dir.resolve("config.json")
        Files.writeString(
            cfgPath,
            """{
              "server_url": "http://127.0.0.1:8787",
              "device_id": "linux-laptop",
              "library_root": "~/Music/Ponify",
              "token_file": "~/token-secret",
              "auto_download": true,
              "fetcher_path": "/usr/local/bin/ponify-fetcher",
              "state": "~/state/ponify",
              "ui_scale": 1.5,
              "unknown_future": 1
            }""",
        )
        val raw = SpotikConfigLoader.readFile(cfgPath)
        val cfg = SpotikConfigLoader.resolve(raw, cfgPath)
        assertEquals("http://127.0.0.1:8787", cfg.serverUrl)
        assertEquals("linux-laptop", cfg.deviceId)
        assertEquals(1.5, raw.uiScale)
        assertEquals(java.nio.file.Paths.get(System.getProperty("user.home"), "Music", "Ponify"), cfg.libraryRoot)
        assertEquals(java.nio.file.Paths.get(System.getProperty("user.home"), "token-secret"), cfg.tokenFile)
        assertTrue(cfg.autoDownload)
        assertEquals("/usr/local/bin/ponify-fetcher", cfg.fetcherPath)
        assertEquals(java.nio.file.Paths.get(System.getProperty("user.home"), "state/ponify"), cfg.stateDir)
        val homeFetcher = SpotikConfigLoader.resolve(
            SpotikConfigFile(
                serverUrl = "http://127.0.0.1:8787", deviceId = "linux-laptop",
                libraryRoot = "/lib", fetcherPath = "~/.local/bin/ponify-fetcher",
            ),
            cfgPath,
        )
        assertEquals(
            java.nio.file.Paths.get(System.getProperty("user.home"), ".local/bin/ponify-fetcher").toString(),
            homeFetcher.fetcherPath,
        )
        val bareFetcher = SpotikConfigLoader.resolve(
            SpotikConfigFile(
                serverUrl = "http://127.0.0.1:8787", deviceId = "linux-laptop",
                libraryRoot = "/lib", fetcherPath = "ponify-fetcher",
            ),
            cfgPath,
        )
        assertEquals("ponify-fetcher", bareFetcher.fetcherPath)

        assertFailsWith<ConfigException> { SpotikConfigLoader.resolve(SpotikConfigFile(), null) }
        assertFailsWith<ConfigException> { SpotikConfigLoader.resolve(SpotikConfigFile(serverUrl = "http://example.com", deviceId = "d"), null) }
        assertFailsWith<ConfigException> { SpotikConfigLoader.resolve(SpotikConfigFile(serverUrl = "https://x", deviceId = "bad id!"), null) }
        assertFailsWith<ConfigException> { SpotikConfigLoader.readFile(dir.resolve("missing.json")) }
        // CLI overrides win; insecure http needs explicit opt-in only for non-local addresses.
        val override = SpotikConfigLoader.resolve(
            raw, cfgPath, serverOverride = "https://player.r4r1ty.fun", deviceIdOverride = "dev2",
            allowInsecureHttp = true,
        )
        assertEquals("https://player.r4r1ty.fun", override.serverUrl)
        assertEquals("dev2", override.deviceId)
        SpotikConfigLoader.resolve(SpotikConfigFile(serverUrl = "http://example.com", deviceId = "d"), null, allowInsecureHttp = true)

        val defaults = SpotikSyncCli.parse(arrayOf("--config", cfgPath.toString()))
        assertTrue(defaults.once && !defaults.watch && !defaults.dryRun)
        val all = SpotikSyncCli.parse(arrayOf(
            "--config", cfgPath.toString(), "--server", "https://s", "--device-id", "d", "--library", "/lib",
            "--token-file", "/tok", "--only", "USABC1234567", "--watch", "--dry-run", "--run-fetcher",
            "--fetcher", "/bin/true", "--allow-insecure-http", "--restore", "trk_X",
        ))
        assertTrue(all.watch && !all.once && all.dryRun && all.runFetcher && all.allowInsecureHttp)
        assertEquals("https://s", all.server)
        assertEquals("USABC1234567", all.only)
        assertEquals("/lib", all.libraryRoot.toString())
        assertEquals("trk_X", all.restoreTrack)
        val once = SpotikSyncCli.parse(arrayOf("--config", cfgPath.toString(), "--watch", "--once"))
        assertTrue(once.once && !once.watch)
        assertFailsWith<IllegalArgumentException> { SpotikSyncCli.parse(arrayOf("--unknown")) }
        assertFailsWith<IllegalArgumentException> { SpotikSyncCli.parse(arrayOf("--config")) }
        assertFailsWith<SpotikSyncCli.HelpRequested> { SpotikSyncCli.parse(arrayOf("--help")) }
    }

    @Test
    fun tokenErrorsAndDryRunExitCodesNeverLeakOrMutate() {
        val fMissing = fixture("http://127.0.0.1:1", token = null)
        val logs1 = ArrayList<String>()
        assertEquals(2, SpotikSyncCli.execute(options(fMissing), { logs1 += it }).exitCode)
        assertTrue(logs1.any { "config_error" in it }, logs1.toString())

        val fBadPerm = fixture("http://127.0.0.1:1", token = "super-secret-token-value", tokenPerms = "rw-r--r--")
        val logs2 = ArrayList<String>()
        assertEquals(2, SpotikSyncCli.execute(options(fBadPerm), { logs2 += it }).exitCode)
        assertTrue(logs2.none { "super-secret-token-value" in it }, logs2.toString())

        val fGood = fixture("http://127.0.0.1:1", token = "super-secret-token-value")
        TestAudio.flac(fGood.lib.resolve("A/song.flac"), isrc = "CLI123456789", title = "Dry Song", artist = "Artist")
        val logs3 = ArrayList<String>()
        val dry = SpotikSyncCli.execute(options(fGood, dryRun = true), { logs3 += it })
        assertEquals(0, dry.exitCode, logs3.toString())
        assertTrue(logs3.any { "dry_run" in it }, logs3.toString())
        assertTrue(logs3.all { it.startsWith("[Ponify]") })
        assertTrue(logs3.none { "super-secret-token-value" in it })
        SqliteSpotikStore(fGood.db).use { store ->
            assertEquals(0, store.pendingOutboxCount(), "dry-run must not enqueue outbox")
            assertTrue(store.loadLocalTracks().isEmpty())
        }
        assertFalse(Files.exists(fGood.lib.resolve(".ponify/playlists/liked_newest.m3u8")))
        val logText = Files.readString(fGood.stateDir.resolve("app.log"))
        assertFalse("super-secret-token-value" in logText)
        assertTrue("[Ponify]" in logText)

        // Invalid CLI args are config errors (2).
        assertEquals(2, SpotikSyncCli.execute(SpotikSyncCli.parse(arrayOf("--config", "/definitely/missing.json")), { }).exitCode)
    }

    @Test
    fun lockPreventsConcurrentSyncAndReleases() {
        val dir = Files.createTempDirectory("spotik-lock")
        val lockFile = dir.resolve("sync.lock")
        val lock = SyncLock.acquire(lockFile)
        assertFailsWith<SyncLockBusyException> { SyncLock.acquire(lockFile) }
        lock.close()
        SyncLock.acquire(lockFile).use { }
        // CLI returns 1 when the lock is held by another process (before any network call).
        val f = fixture("http://127.0.0.1:1")
        SyncLock.acquire(f.stateDir.resolve("sync.lock")).use {
            val logs = ArrayList<String>()
            val out = SpotikSyncCli.execute(options(f), { logs += it })
            assertEquals(1, out.exitCode, logs.toString())
            assertTrue(logs.any { "locked" in it || "another sync" in it }, logs.toString())
        }
    }

    @Test
    fun fullRuntimeLifecycleScanPushPullTombstoneTrashWantedRestore() {
        FakeSpotikServer().use { server ->
            val f = fixture(server.url)
            val song = TestAudio.flac(f.lib.resolve("Artist/Album/Song.flac"), isrc = "CLI123456789", title = "Cli Song", artist = "Artist", album = "Album", durationMs = 2000)
            val logs = ArrayList<String>()
            val first = SpotikSyncCli.execute(options(f), { logs += it })
            assertEquals(0, first.exitCode, logs.joinToString("\n"))
            assertEquals(1, server.ops.size)
            val addSet = server.ops.single().set
            assertTrue("add" in addSet)
            assertNotNull(first.report)
            assertTrue(first.report!!.firstSync)
            assertEquals(Hlc.format(server.lastTime), first.report!!.serverTime.time, "report must carry the actual /v1/time handshake value")
            assertEquals(1, first.report!!.pulledOps, "report must carry the actual pulled ops count")
            val trackId = "trk_CLI123456789"
            SqliteSpotikStore(f.db).use { store ->
                assertEquals(1, store.loadTracks().size)
                assertTrue(store.loadTracks().single().id == trackId)
                assertFalse(store.loadTracks().single().deleted)
                assertEquals(0, store.pendingOutboxCount())
                assertEquals(1, store.loadLocalTracks().size)
                assertTrue(Files.isRegularFile(f.lib.resolve(".ponify/playlists/liked_newest.m3u8")))
                assertTrue(Files.isRegularFile(f.lib.resolve(".ponify/playlists/liked_oldest.m3u8")))
                assertTrue(Files.isRegularFile(f.lib.resolve(".ponify/playlists/top_2026.m3u8")))
                val wanted = SpotikJson.parseToJsonElement(Files.readString(f.playlists.resolve("wanted.json"))).jsonObject
                assertEquals(0, wanted["count"]!!.jsonPrimitive.content.toInt())
            }
            assertTrue(logs.none { "tok-a" in it })
            assertFalse("tok-a" in Files.readString(f.stateDir.resolve("app.log")))

            // Second sync is idempotent: cache, no new server ops.
            val second = SpotikSyncCli.execute(options(f), { logs += it })
            assertEquals(0, second.exitCode, logs.joinToString("\n"))
            assertEquals(1, server.ops.size)
            assertEquals(0, second.report!!.pulledOps)
            assertEquals(Hlc.format(server.lastTime), second.report!!.serverTime.time)

            // Remove file: first scan marks missing (no delete yet), second scan deletes after grace=2 scans.
            Files.delete(song)
            val miss1 = SpotikSyncCli.execute(options(f), { logs += it })
            assertEquals(0, miss1.exitCode, logs.joinToString("\n"))
            assertEquals(1, server.ops.size)
            val miss2 = SpotikSyncCli.execute(options(f), { logs += it })
            assertEquals(0, miss2.exitCode, logs.joinToString("\n"))
            assertTrue(server.ops.any { "deleted" in it.set })
            SqliteSpotikStore(f.db).use { store ->
                assertTrue(store.loadTracks().single().deleted)
                assertTrue(store.loadLocalTracks().isEmpty())
            }
            // Active track missing -> wanted pending/needs_manual? Deleted now so wanted excludes it.
            var wanted = SpotikJson.parseToJsonElement(Files.readString(f.playlists.resolve("wanted.json"))).jsonObject
            assertEquals(0, wanted["count"]!!.jsonPrimitive.content.toInt())

            // Explicit restore with no file: server becomes active, wanted lists it.
            val restore = SpotikSyncCli.execute(options(f, restore = trackId), { logs += it })
            assertEquals(0, restore.exitCode, logs.joinToString("\n"))
            SqliteSpotikStore(f.db).use { store ->
                assertFalse(store.loadTracks().single().deleted)
                assertNull(store.loadLocalTracks()["Artist/Album/Song.flac"])
            }
            wanted = SpotikJson.parseToJsonElement(Files.readString(f.playlists.resolve("wanted.json"))).jsonObject
            assertEquals(1, wanted["count"]!!.jsonPrimitive.content.toInt())
            val wt = wanted["tracks"]!!.let { it as JsonArray }[0].jsonObject
            assertEquals(trackId, wt["id"]!!.jsonPrimitive.content)
            assertEquals("missing_file", wt["reason"]!!.jsonPrimitive.content)
            SqliteSpotikStore(f.db).use { store ->
                val row = store.loadWanted().single()
                assertEquals("needs_manual", row.state)
            }

            // Recreate file, sync to index it; then explicit delete moves it to trash outside library.
            TestAudio.flac(song, isrc = "CLI123456789", title = "Cli Song", artist = "Artist", album = "Album", durationMs = 2000)
            val reindex = SpotikSyncCli.execute(options(f), { logs += it })
            assertEquals(0, reindex.exitCode, logs.joinToString("\n"))
            SqliteSpotikStore(f.db).use { store -> assertTrue(store.loadLocalTracks().containsKey("Artist/Album/Song.flac")) }
            val del = SpotikSyncCli.execute(options(f, delete = trackId), { logs += it })
            assertEquals(0, del.exitCode, logs.joinToString("\n"))
            assertFalse(Files.exists(song))
            val trashed = f.trash.resolve("$trackId/Song.flac")
            assertTrue(Files.isRegularFile(trashed), "file must be in trash/$trackId")
            SqliteSpotikStore(f.db).use { store ->
                assertTrue(store.loadTracks().single().deleted)
                assertTrue(store.loadLocalTracks().isEmpty())
                assertEquals("trashed", store.loadTrash().single().state)
            }
            // Trash is not resurrected by a rescan.
            val opsBeforeRescan = server.ops.size
            val rescan = SpotikSyncCli.execute(options(f), { logs += it })
            assertEquals(0, rescan.exitCode, logs.joinToString("\n"))
            assertEquals(opsBeforeRescan, server.ops.size, "no auto-add/restore after tombstone")
            // Explicit restore moves the file back from trash and marks trash restored.
            val restore2 = SpotikSyncCli.execute(options(f, restore = trackId), { logs += it })
            assertEquals(0, restore2.exitCode, logs.joinToString("\n"))
            assertTrue(Files.isRegularFile(song))
            assertFalse(Files.exists(trashed))
            SqliteSpotikStore(f.db).use { store ->
                assertFalse(store.loadTracks().single().deleted)
                assertEquals("restored", store.loadTrash().single().state)
                assertTrue(store.loadLocalTracks().containsKey("Artist/Album/Song.flac"))
            }
        }
    }

    @Test
    fun authErrorExits1AndOfflineFirstSyncExits3WithoutScanning() {
        FakeSpotikServer().use { server ->
            val f = fixture(server.url)
            TestAudio.flac(f.lib.resolve("A/song.flac"), isrc = "CLI223456789", title = "Auth Song")
            // Handshake succeeds; snapshot returns 401 -> sync error exit 1, no scan/outbox.
            server.forceStatus = 401
            server.forceOnPath = "/v1/snapshot"
            val logs = ArrayList<String>()
            val out = SpotikSyncCli.execute(options(f), { logs += it })
            assertEquals(1, out.exitCode, logs.joinToString("\n"))
            assertTrue(logs.none { "tok-a" in it })
            SqliteSpotikStore(f.db).use { store ->
                assertTrue(store.pendingOutbox().isEmpty())
                assertTrue(store.loadTracks().isEmpty())
            }
        }
        // Offline fresh client: exit 3, strict first snapshot means no scan/add.
        val offline = fixture("http://127.0.0.1:1")
        TestAudio.flac(offline.lib.resolve("A/song.flac"), isrc = "CLI323456789", title = "Offline Song")
        val logs = ArrayList<String>()
        val started = System.currentTimeMillis()
        val out = SpotikSyncCli.execute(options(offline), { logs += it })
        val elapsed = System.currentTimeMillis() - started
        assertEquals(3, out.exitCode, logs.joinToString("\n"))
        assertTrue(logs.any { "offline" in it }, logs.toString())
        SqliteSpotikStore(offline.db).use { store ->
            assertFalse(store.initialized)
            assertEquals(0, store.pendingOutboxCount(), "fresh client must not scan/enqueue before first snapshot")
        }
        assertTrue(elapsed < 15_000, "offline retry backoff took too long: $elapsed ms")
    }

    @Test
    fun lostPostResponseDoesNotCoalesceNewPayloadUnderDeliveredOpId() {
        FakeSpotikServer().use { server ->
            val f = fixture(server.url)
            val song = TestAudio.flac(
                f.lib.resolve("Artist/Album/Lost.flac"), isrc = "LOST12345678",
                title = "Before", artist = "Artist", album = "Album", durationMs = 2000,
            )
            server.dropPostResponse = true
            val logs = ArrayList<String>()
            val first = SpotikSyncCli.execute(options(f), { logs += it })
            assertEquals(3, first.exitCode, "lost POST reply must keep outbox offline: ${logs.joinToString("\n")}")
            assertEquals(1, server.ops.size, "server accepted the first POST before the reply was lost")
            val oldOpId: String
            SqliteSpotikStore(f.db).use { store ->
                val pending = store.pendingOutbox().single()
                oldOpId = pending.opId
                assertTrue(pending.attempts > 0, "the lost POST attempt must be recorded on the outbox row")
                assertEquals("Before", pending.payload["add"]!!.jsonObject["title"]!!.jsonPrimitive.content)
            }
            // Reply works again; the local file changes before the next scan.
            server.dropPostResponse = false
            TestAudio.flac(
                song, isrc = "LOST12345678", title = "After", artist = "Artist",
                album = "Album", durationMs = 3500,
            )
            Files.setLastModifiedTime(song, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() + 5000))
            val second = SpotikSyncCli.execute(options(f), { logs += it })
            assertEquals(0, second.exitCode, logs.joinToString("\n"))
            assertEquals(2, server.ops.size, "old duplicate + new payload under a new op_id")
            val oldServerOp = server.ops.first { it.opId == oldOpId }
            assertEquals("Before", (oldServerOp.set["add"] as JsonObject)["title"]!!.jsonPrimitive.content)
            val newServerOp = server.ops.single { it.opId != oldOpId }
            assertEquals("After", (newServerOp.set["add"] as JsonObject)["title"]!!.jsonPrimitive.content)
            SqliteSpotikStore(f.db).use { store ->
                assertEquals(0, store.pendingOutboxCount())
                val all = store.allOutbox()
                assertEquals(2, all.size)
                val oldRow = all.single { it.opId == oldOpId }
                assertEquals("Before", oldRow.payload["add"]!!.jsonObject["title"]!!.jsonPrimitive.content)
                assertTrue(oldRow.attempts > 0)
                assertTrue(all.all { it.state == "acked" })
                assertEquals("After", store.loadTracks().single().title)
            }
        }
    }

    @Test
    fun runtimeLastErrorIsRedactedAndLegacyPathRequiresExplicitFlag() {
        val root = Files.createTempDirectory("spotik-redact")
        val marker = "SYNTHETIC_SECRET_MARKER_12345"
        SpotikLog.registerSecret(marker)
        val config = SpotikConfig(
            serverUrl = "http://127.0.0.1:1",
            deviceId = "linux-a",
            libraryRoot = root.resolve("lib"),
            tokenFile = root.resolve("token"),
            autoDownload = false,
            fetcherPath = null,
            stateDir = root.resolve("state"),
            intervalSeconds = null,
            configPath = null,
        )
        val paths = RuntimePaths(
            database = root.resolve("data/ponify/ponify.sqlite"),
            trashDir = root.resolve("data/ponify/trash"),
            playlistsDir = root.resolve("data/ponify/playlists"),
            stateDir = root.resolve("state"),
            lockFile = root.resolve("state/sync.lock"),
            logFile = root.resolve("state/app.log"),
        )
        val runner = SpotikSyncRunner(config, paths, "tok", log = {})
        val redacted = runner.safeStoreError("pull_failed: Bearer $marker $marker")
        assertFalse(marker in redacted, redacted)
        assertTrue("<скрыто>" in redacted, redacted)
        assertTrue(redacted.length <= 500)
        // Even an unregistered bearer-shaped token is masked.
        val other = runner.safeStoreError("offline: Bearer abcdef123456.xyz")
        assertFalse("abcdef123456" in other, other)
        // The same redaction is applied before writing sync_state.last_error.
        SqliteSpotikStore(root.resolve("db.sqlite")).use { store ->
            runner.recordError(store, "pull_failed: Bearer $marker leak=$marker")
            val stored = store.getMeta("last_error").orEmpty()
            assertFalse(marker in stored, stored)
            assertTrue("<скрыто>" in stored, stored)
            assertTrue(stored.length <= 500)
        }

        // Legacy in-memory flags without the explicit opt-in go through production config parsing
        // and fail as a config error instead of silently using the in-memory spike.
        val legacyArgs = arrayOf("--base-url", "http://127.0.0.1:1", "--device-id", "dev")
        val parsed = SpotikSyncCli.parse(legacyArgs)
        assertFalse(parsed.legacyInMemory)
        val logs = ArrayList<String>()
        assertEquals(2, SpotikSyncCli.execute(parsed, { logs += it }).exitCode, logs.toString())
        assertTrue(SpotikSyncCli.parse(legacyArgs + "--legacy-in-memory").legacyInMemory)
        assertFailsWith<IllegalArgumentException> { SpotikSyncCli.parse(arrayOf("--legacy-in-memory=true")) }

        // Legacy path validates base URL before logging: userinfo/password must never reach the log.
        val f = fixture("https://example.com")
        val secretMarker = "legacy-userinfo-secret-marker"
        val leakLogs = ArrayList<String>()
        val leakOptions = SpotikSyncCli.Options(
            baseUrl = "http://user:$secretMarker@example.com:8080",
            deviceId = "dev",
            tokenFile = f.tokenFile,
            legacyInMemory = true,
        )
        val leakOut = SpotikSyncCli.execute(leakOptions, { leakLogs += it })
        assertEquals(2, leakOut.exitCode, leakLogs.toString())
        assertTrue(leakLogs.none { secretMarker in it || "user:" in it || "example.com:8080" in it }, leakLogs.toString())
        assertFalse(leakLogs.any { "start device=" in it }, "URL must be validated before start log: $leakLogs")
        assertTrue(leakLogs.any { "config_error" in it }, leakLogs.toString())
    }

}
