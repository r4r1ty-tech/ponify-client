package com.varuna.rustify.ui.spotik

import com.varuna.rustify.spotik.core.AlbumCompletion
import com.varuna.rustify.spotik.core.RunOutcome
import com.varuna.rustify.spotik.core.RuntimeOptions
import com.varuna.rustify.spotik.core.RuntimePaths
import com.varuna.rustify.spotik.core.SpotikConfig
import com.varuna.rustify.spotik.core.SpotikConfigFile
import com.varuna.rustify.spotik.core.SpotikConfigLoader
import com.varuna.rustify.spotik.core.SpotikSyncRunner
import com.varuna.rustify.spotik.core.SqliteSpotikStore
import com.varuna.rustify.spotik.core.Track
import com.varuna.rustify.spotik.core.WantedRow
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpotikBridgeTest {
    private fun bridgeFor(tmp: Path): DesktopPonifyBridge {
        val configDir = tmp.resolve("config/ponify")
        Files.createDirectories(configDir)
        val lib = tmp.resolve("lib")
        Files.createDirectories(lib)
        return DesktopPonifyBridge(
            log = {},
            configPath = configDir.resolve("config.json"),
            tokenPath = configDir.resolve("token"),
            dbPath = tmp.resolve("data/ponify/ponify/ponify.sqlite"),
            defaultLibraryRoot = lib,
        )
    }

    @Test
    fun saveConfigIs0644WithoutTokenAndTokenIs0600() = runBlocking {
        val tmp = Files.createTempDirectory("ponify-bridge-test")
        try {
            val bridge = bridgeFor(tmp)
            val configPath = tmp.resolve("config/ponify/config.json")
            val tokenPath = tmp.resolve("config/ponify/token")
            assertNull(bridge.saveConfig("http://127.0.0.1:8787", "linux-test"))
            val text = Files.readString(configPath)
            assertTrue("\"server_url\": \"http://127.0.0.1:8787\"" in text)
            assertTrue("\"device_id\": \"linux-test\"" in text)
            assertFalse("secret-token-value" in text)
            assertFalse("\"token\":" in text)
            assertEquals(PosixFilePermissions.fromString("rw-r--r--"), Files.getPosixFilePermissions(configPath))

            val msg = bridge.saveToken("secret-token-value")
            assertNull(msg)
            assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(tokenPath))
            assertTrue("secret-token-value" in Files.readString(tokenPath))
            val status = bridge.load()
            assertTrue(status.configured)
            assertTrue(status.hasToken)
            assertTrue(status.serverUrl == "http://127.0.0.1:8787")
            assertEquals("linux-test", status.deviceId)
            bridge.clearToken()
            assertFalse(Files.exists(tokenPath))
        } finally {
            tmp.toFile().deleteRecursively()
        }
    }

    @Test
    fun loadGroupsAlbumsWithV2CompletionAndPresentCount() = runBlocking {
        val tmp = Files.createTempDirectory("ponify-bridge-albums")
        try {
            val bridge = bridgeFor(tmp)
            val lib = tmp.resolve("lib")
            val db = tmp.resolve("data/ponify/ponify/ponify.sqlite")
            Files.createDirectories(db.parent)
            Files.createDirectories(tmp.resolve("config/ponify"))
            Files.writeString(tmp.resolve("config/ponify/config.json"), """{"server_url":"http://127.0.0.1:8787","device_id":"linux-test","library_root":"$lib","token_file":"${tmp.resolve("config/ponify/token")}"}""")
            Files.writeString(lib.resolve("a1.flac"), "x")
            val completion = AlbumCompletion("Album A", "Artist A", complete = true, expectedTotal = 2, expectedTrackIds = listOf("t1", "t2"))
            val t1 = Track(id = "t1", title = "One", artists = listOf("Artist A"), album = "Album A", albumArtist = "Artist A", path = "a1.flac", contexts = listOf("liked"), addedAt = "2026-01-01T00:00:00Z", albumCompletion = completion)
            val t2 = Track(id = "t2", title = "Two", artists = listOf("Artist A"), album = "Album A", albumArtist = "Artist A", path = "a2.flac", contexts = listOf("liked"), addedAt = "2026-01-02T00:00:00Z")
            SqliteSpotikStore(db).use { store -> store.saveMaterialized(listOf(t1, t2), emptyList(), cursor = 42L) }

            val status = bridge.load()
            assertEquals(42L, status.cursor)
            assertEquals(2, status.tracks.size)
            assertEquals(2, status.tracks.count { it.isLiked })
            assertEquals(1, status.tracks.count { it.onDevice })
            assertEquals(1, status.albums.size)
            val album = status.albums.single()
            assertEquals("Album A", album.title)
            assertTrue(album.complete)
            assertEquals(2, album.expectedTotal)
            assertEquals(1, album.presentCount)
            assertEquals(setOf("t1", "t2"), album.trackIds.toSet())
            assertFalse(album.legacyV1)
        } finally {
            tmp.toFile().deleteRecursively()
        }
    }

    @Test
    fun syncRunnerDryRunDoesNotTouchNetworkAndScansLibrary() {
        val tmp = Files.createTempDirectory("ponify-runner-dry")
        try {
            val lib = tmp.resolve("lib")
            Files.createDirectories(lib)
            val db = tmp.resolve("data/ponify/ponify/ponify.sqlite")
            val state = tmp.resolve("state/ponify")
            Files.createDirectories(db.parent)
            Files.createDirectories(state)
            val config = SpotikConfig(
                serverUrl = "http://127.0.0.1:1",
                deviceId = "linux-test",
                libraryRoot = lib,
                tokenFile = tmp.resolve("token"),
                autoDownload = false,
                fetcherPath = null,
                stateDir = state,
                intervalSeconds = null,
                configPath = null,
            )
            val paths = com.varuna.rustify.spotik.core.RuntimePaths(
                database = db,
                trashDir = tmp.resolve("trash"),
                playlistsDir = tmp.resolve("playlists"),
                stateDir = state,
                lockFile = state.resolve("sync.lock"),
                logFile = state.resolve("app.log"),
            )
            val logs = ArrayList<String>()
            val outcome = SpotikSyncRunner(
                config = config,
                paths = paths,
                token = "unused-in-dry-run",
                options = RuntimeOptions(dryRun = true, writeM3u = false),
                log = { logs += it },
            ).run()
            assertEquals(0, outcome.exitCode)
            assertTrue(Files.isRegularFile(db))
            assertTrue(logs.any { it.startsWith("dry_run") }, logs.joinToString("\n"))
        } finally {
            tmp.toFile().deleteRecursively()
        }
    }

    @Test
    fun updateWantedHandlesRetryManualAndCancel() = runBlocking {
        val tmp = Files.createTempDirectory("ponify-bridge-wanted")
        try {
            val bridge = bridgeFor(tmp)
            val db = tmp.resolve("data/ponify/ponify/ponify.sqlite")
            Files.createDirectories(db.parent)
            SqliteSpotikStore(db).use { store ->
                store.replaceWanted(
                    listOf(WantedRow("t1", "Artist/Album/01.flac", "failed", "{}", attempts = 3, lastError = "boom")),
                )
            }
            assertEquals(PonifyMessageCode.WANTED_RETRY, bridge.updateWanted("t1", "retry").code)
            SqliteSpotikStore(db).use { store ->
                val row = store.loadWanted().single()
                assertEquals("pending", row.state)
                assertEquals(0, row.attempts)
                assertNull(row.lastError)
            }
            assertEquals(PonifyMessageCode.WANTED_MANUAL, bridge.updateWanted("t1", "manual").code)
            SqliteSpotikStore(db).use { store -> assertEquals("needs_manual", store.loadWanted().single().state) }
            assertEquals(PonifyMessageCode.WANTED_CANCEL, bridge.updateWanted("t1", "cancel").code)
            SqliteSpotikStore(db).use { store -> assertTrue(store.loadWanted().isEmpty()) }
            assertEquals(PonifyMessageCode.WANTED_NOT_FOUND, bridge.updateWanted("missing", "retry").code)
        } finally {
            tmp.toFile().deleteRecursively()
        }
    }

    @Test
    fun testConnectionReportsFailureWithoutConfig() = runBlocking {
        val tmp = Files.createTempDirectory("ponify-bridge-testconn")
        try {
            val result = bridgeFor(tmp).testConnection()
            assertFalse(result.ok)
            assertEquals(PonifyMessageCode.CONNECTION_CONFIG_MISSING, result.message.code)
        } finally {
            tmp.toFile().deleteRecursively()
        }
    }

    @Test
    fun bridgeValidationAndEmptyBridgeReturnTypedCodes() = runBlocking {
        val tmp = Files.createTempDirectory("ponify-bridge-codes")
        try {
            val bridge = bridgeFor(tmp)
            assertEquals(PonifyMessageCode.MISSING_SERVER, bridge.saveConfig("", "linux-test")?.code)
            assertEquals(PonifyMessageCode.INVALID_DEVICE_ID, bridge.saveConfig("http://127.0.0.1:8787", "bad id")?.code)
            assertEquals(PonifyMessageCode.INVALID_SERVER_URL, bridge.saveConfig("not a url", "linux-test")?.code)
            assertEquals(PonifyMessageCode.EMPTY_TOKEN, bridge.saveToken("   ")?.code)
            assertEquals(PonifyMessageCode.BRIDGE_UNAVAILABLE, EmptyPonifyBridge.saveConfig("http://127.0.0.1:8787", "linux-test")?.code)
            assertEquals(PonifyMessageCode.BRIDGE_UNAVAILABLE, EmptyPonifyBridge.syncNow().code)
            assertEquals(PonifyMessageCode.BRIDGE_UNAVAILABLE, EmptyPonifyBridge.testConnection().message.code)
        } finally {
            tmp.toFile().deleteRecursively()
        }
    }

    @Test
    fun everyBridgeCodeHasResourcesAndEnglishBaseIsFreeOfCyrillic() {
        var dir: java.io.File? = java.io.File(System.getProperty("user.dir"))
        while (dir != null && !java.io.File(dir, "settings.gradle.kts").isFile) dir = dir.parentFile
        val root = dir ?: error("repo root not found")
        val resRoot = java.io.File(root, "sharedUi/src/commonMain/composeResources")
        val cyrillic = Regex("[А-Яа-яЁё]")
        val locales = listOf("values", "values-de", "values-es", "values-fr", "values-it", "values-ja", "values-pt", "values-ru", "values-zh")
        for (locale in locales) {
            val text = java.io.File(resRoot, "$locale/strings_ponify.xml").readText()
            for (code in PonifyMessageCode.entries) {
                assertTrue("name=\"${code.key}\"" in text, "$locale missing ${code.key}")
            }
            if (locale == "values-ru") {
                assertTrue(cyrillic.containsMatchIn(text), "Russian locale should contain Russian text")
            } else {
                assertFalse(cyrillic.containsMatchIn(text), "$locale must not contain Russian text")
            }
        }
    }

    @Test
    fun loadMapsArtworkUrlForManifestTracksAndAlbums() = runBlocking {
        val tmp = Files.createTempDirectory("ponify-bridge-artwork")
        try {
            val bridge = bridgeFor(tmp)
            val lib = tmp.resolve("lib")
            val db = tmp.resolve("data/ponify/ponify/ponify.sqlite")
            Files.createDirectories(db.parent)
            Files.createDirectories(tmp.resolve("config/ponify"))
            Files.writeString(tmp.resolve("config/ponify/config.json"), """{"server_url":"http://127.0.0.1:8787","device_id":"linux-test","library_root":"$lib","token_file":"${tmp.resolve("config/ponify/token")}"}""")
            val t1 = Track(
                id = "t1", title = "One", artists = listOf("Artist A"), album = "Album A", albumArtist = "Artist A",
                artworkUrl = "https://cdn.example/a1.jpg",
            )
            val t2 = Track(
                id = "t2", title = "Two", artists = listOf("Artist A"), album = "Album A", albumArtist = "Artist A",
                artworkUrl = null,
            )
            val t3 = Track(
                id = "t3", title = "Three", artists = listOf("Artist B"), album = "Album B", albumArtist = "Artist B",
                artworkUrl = "https://cdn.example/b1.jpg",
            )
            SqliteSpotikStore(db).use { store -> store.saveMaterialized(listOf(t1, t2, t3), emptyList(), cursor = 7L) }

            val status = bridge.load()
            assertEquals("https://cdn.example/a1.jpg", status.tracks.first { it.id == "t1" }.artworkUrl)
            assertNull(status.tracks.first { it.id == "t2" }.artworkUrl)
            assertEquals("https://cdn.example/b1.jpg", status.tracks.first { it.id == "t3" }.artworkUrl)
            assertEquals("https://cdn.example/a1.jpg", status.albums.first { it.key == "Artist A|Album A" }.artworkUrl)
            assertEquals("https://cdn.example/b1.jpg", status.albums.first { it.key == "Artist B|Album B" }.artworkUrl)
        } finally {
            tmp.toFile().deleteRecursively()
        }
    }

    @Test
    fun lyricsForPathReadsManifestLyricsFromSqliteForLocalFile() = runBlocking {
        val tmp = Files.createTempDirectory("ponify-bridge-lyrics")
        try {
            val bridge = bridgeFor(tmp)
            val lib = tmp.resolve("lib")
            val db = tmp.resolve("data/ponify/ponify/ponify.sqlite")
            Files.createDirectories(db.parent)
            val rel = "Artist/Album/01 - Track.flac"
            val abs = lib.resolve(rel)
            Files.createDirectories(abs.parent)
            Files.writeString(abs, "audio")
            val track = Track(
                id = "trk_A", title = "Track", artists = listOf("Artist"), path = rel,
                lyrics = "Строка 1\nСтрока 2",
                syncedLyrics = "[00:01.00]Строка 1\n[00:05.00]Строка 2",
                artworkUrl = "https://cdn.example/cover.jpg",
            )
            SqliteSpotikStore(db).use { store -> store.saveMaterialized(listOf(track), emptyList(), cursor = 1L) }
            assertEquals(PonifyLyrics(plain = track.lyrics, synced = track.syncedLyrics), bridge.lyricsForPath(abs.toString()))
            assertEquals(PonifyLyrics(plain = track.lyrics, synced = track.syncedLyrics), bridge.lyricsForTrack("trk_A"))
            assertTrue(bridge.lyricsForPath(lib.resolve("other.flac").toString()).isEmpty)
            assertTrue(bridge.lyricsForPath(tmp.resolve("outside.flac").toString()).isEmpty)
            assertTrue(bridge.lyricsForPath(null).isEmpty)
            assertTrue(bridge.lyricsForTrack("trk_missing").isEmpty)
        } finally {
            tmp.toFile().deleteRecursively()
        }
    }
    @Test
    fun downloadTrackAndAlbumUseOnlyListAndSingleFlight() = runBlocking {
        val tmp = Files.createTempDirectory("ponify-bridge-download")
        try {
            val configDir = tmp.resolve("config/ponify")
            Files.createDirectories(configDir)
            val lib = tmp.resolve("lib")
            Files.createDirectories(lib)
            val db = tmp.resolve("data/ponify/ponify/ponify.sqlite")
            Files.createDirectories(db.parent)
            val fetcher = tmp.resolve("ponify-fetcher")
            Files.writeString(fetcher, "#!/bin/sh\nexit 0\n")
            fetcher.toFile().setExecutable(true)
            Files.writeString(
                configDir.resolve("config.json"),
                """{"server_url":"http://127.0.0.1:8787","device_id":"linux-test","library_root":"$lib","token_file":"${configDir.resolve("token")}","fetcher_path":"$fetcher"}""",
            )
            val t1 = Track(id = "trk_A", isrc = "AAA111111111", title = "One", artists = listOf("Artist"), album = "Album", albumArtist = "Artist", durationMs = 1000, source = kotlinx.serialization.json.buildJsonObject { put("type", kotlinx.serialization.json.JsonPrimitive("http")) })
            val t2 = Track(id = "trk_B", isrc = "BBB111111111", title = "Two", artists = listOf("Artist"), album = "Album", albumArtist = "Artist", durationMs = 1000, source = kotlinx.serialization.json.buildJsonObject { put("type", kotlinx.serialization.json.JsonPrimitive("youtube")) })
            SqliteSpotikStore(db).use { store -> store.saveMaterialized(listOf(t1, t2), emptyList(), cursor = 1L) }

            val calls = AtomicInteger()
            val onlys = ConcurrentLinkedQueue<String?>()
            val firstStarted = CountDownLatch(1)
            val release = CountDownLatch(1)
            val runner: (SpotikConfig, RuntimePaths, String, RuntimeOptions, (String) -> Unit) -> RunOutcome =
                { _, _, _, options, _ ->
                    val n = calls.incrementAndGet()
                    onlys += options.only
                    if (n == 1) {
                        firstStarted.countDown()
                        release.await(5, TimeUnit.SECONDS)
                        options.onFetcherLine?.invoke("""{"msg":"старт загрузки","isrc":"trk_A"}""")
                        options.onFetcherLine?.invoke("""{"msg":"трек импортирован","isrc":"trk_A"}""")
                        options.onFetcherLine?.invoke("""{"msg":"проход завершён","processed":1,"done":1,"needs_manual":0,"failed":0,"retry_scheduled":0}""")
                        options.onFetcherLine?.invoke("fetcher_exit code=0")
                    }
                    RunOutcome(0)
                }
            val bridge = DesktopPonifyBridge(
                log = {},
                configPath = configDir.resolve("config.json"),
                tokenPath = configDir.resolve("token"),
                dbPath = db,
                defaultLibraryRoot = lib,
                syncRunner = runner,
            )
            assertNull(bridge.saveToken("test-token"))
            val first = bridge.downloadTrack("trk_A", quality = PonifyDownloadQuality.LOSSLESS_ONLY)
            assertEquals(PonifyMessageCode.DOWNLOAD_STARTED, first.code)
            val second = bridge.downloadTrack("trk_B", quality = PonifyDownloadQuality.LOSSY_HIGH)
            assertEquals(PonifyMessageCode.DOWNLOAD_QUEUED, second.code)
            // Дубликат trk_B с тем же качеством не увеличивает total повторно.
            val dup = bridge.downloadTrack("trk_B", quality = PonifyDownloadQuality.LOSSY_HIGH)
            assertEquals(PonifyMessageCode.DOWNLOAD_QUEUED, dup.code)
            assertTrue(firstStarted.await(2, TimeUnit.SECONDS))
            assertEquals(1, calls.get(), "second click must be queued, not run concurrently")
            assertEquals(2, bridge.downloadProgress.value.total)
            // Предзаполненные items должны содержать оба трека в статусе QUEUED и с source из manifest.
            val queuedItems = bridge.downloadProgress.value.items
            assertEquals(listOf("trk_A", "trk_B"), queuedItems.map { it.trackId })
            assertEquals(listOf(PonifyDownloadItemPhase.QUEUED, PonifyDownloadItemPhase.QUEUED), queuedItems.map { it.phase })
            assertEquals(listOf("HTTP", "Opus/AAC (YouTube)"), queuedItems.map { it.source })
            release.countDown()
            val deadline = System.currentTimeMillis() + 3000
            while (bridge.downloadProgress.value.running && System.currentTimeMillis() < deadline) Thread.sleep(20)
            val p1 = bridge.downloadProgress.value
            assertFalse(p1.running)
            assertEquals(2, calls.get(), "queued trk_B should run after trk_A")
            assertEquals("trk_A", onlys.poll())
            assertEquals("trk_B", onlys.poll())
            assertEquals(2, p1.total)
            assertTrue(p1.finishedAt != null)

            val album = bridge.downloadAlbum("Artist|Album", quality = PonifyDownloadQuality.BEST_AVAILABLE)
            assertEquals(PonifyMessageCode.DOWNLOAD_STARTED, album.code)
            val deadline2 = System.currentTimeMillis() + 3000
            while (bridge.downloadProgress.value.running && System.currentTimeMillis() < deadline2) Thread.sleep(20)
            assertEquals("trk_A,trk_B", onlys.poll())
            assertEquals(2, bridge.downloadProgress.value.total)
            assertEquals(PonifyDownloadQuality.ASK_EVERY_TIME, PonifyDownloadQuality.fromPref(null))
            assertEquals(PonifyDownloadQuality.LOSSLESS_ONLY, PonifyDownloadQuality.fromPref("lossless"))
            assertEquals("lossy", PonifyDownloadQuality.LOSSY_HIGH.cliValue)
        } finally {
            tmp.toFile().deleteRecursively()
        }
    }

    @Test
    fun newProfileOnboardingSavesConfigTokenAndRunsFirstSync() = runBlocking {
        val tmp = Files.createTempDirectory("ponify-bridge-newprofile")
        try {
            val configDir = tmp.resolve("config/ponify")
            val lib = tmp.resolve("lib")
            Files.createDirectories(lib)
            var syncCalls = 0
            val runner: (SpotikConfig, RuntimePaths, String, RuntimeOptions, (String) -> Unit) -> RunOutcome =
                { _, _, _, options, _ ->
                    syncCalls += 1
                    if (options.runFetcher) options.onFetcherLine?.invoke("""{"msg":"проход завершён","processed":0,"done":0,"needs_manual":0,"failed":0,"retry_scheduled":0}""")
                    RunOutcome(0)
                }
            val bridge = DesktopPonifyBridge(
                log = {},
                configPath = configDir.resolve("config.json"),
                tokenPath = configDir.resolve("token"),
                dbPath = tmp.resolve("data/ponify/ponify/ponify.sqlite"),
                defaultLibraryRoot = lib,
                syncRunner = runner,
            )
            assertFalse(bridge.load().configured)
            assertNull(bridge.saveConfig("http://127.0.0.1:8787", "linux-new"))
            assertNull(bridge.saveToken("new-profile-token"))
            val status = bridge.load()
            assertTrue(status.configured)
            assertTrue(status.hasToken)
            assertEquals("http://127.0.0.1:8787", status.serverUrl)
            // Онбординг после сохранения запускает первый синк; без фетчера это обычный syncNow.
            assertEquals(PonifyMessageCode.SYNC_DONE, bridge.syncNow(runFetcher = false).code)
            assertEquals(1, syncCalls)
            // Докачка после синка использует рецепты манифеста через --only, без ручных метаданных.
            assertTrue(Files.readString(configDir.resolve("config.json")).contains("linux-new"))
        } finally {
            tmp.toFile().deleteRecursively()
        }
    }

    @Test
    fun resolveFetcherExecutableExpandsTildeAndFindsBareName() {
        val tmp = Files.createTempDirectory("ponify-fetcher-resolve")
        val oldHome = System.getProperty("user.home")
        try {
            val home = tmp.resolve("home")
            val tildeExe = home.resolve(".local/bin/ponify-fetcher")
            Files.createDirectories(tildeExe.parent)
            Files.writeString(tildeExe, "#!/bin/sh\nexit 0\n")
            tildeExe.toFile().setExecutable(true)
            System.setProperty("user.home", home.toString())

            assertEquals(tildeExe.toFile().canonicalFile, resolveFetcherExecutable("~/.local/bin/ponify-fetcher")?.canonicalFile)
            assertNull(resolveFetcherExecutable("~/.local/bin/missing-fetcher"))

            val pathDir = tmp.resolve("bin-on-path")
            Files.createDirectories(pathDir)
            val bareExe = pathDir.resolve("ponify-fetcher")
            Files.writeString(bareExe, "#!/bin/sh\nexit 0\n")
            bareExe.toFile().setExecutable(true)
            assertEquals(bareExe.toFile().canonicalFile, resolveFetcherExecutable("ponify-fetcher", pathDir.toString())?.canonicalFile)
            assertNull(resolveFetcherExecutable("ponify-fetcher", tmp.resolve("empty-bin").toString()))

            val tildeCfg = SpotikConfigLoader.resolve(
                SpotikConfigFile(
                    serverUrl = "http://127.0.0.1:8787", deviceId = "linux-test",
                    libraryRoot = tmp.resolve("lib").toString(), fetcherPath = "~/.local/bin/ponify-fetcher",
                ),
                tmp.resolve("config/ponify/config.json"),
            )
            assertEquals(tildeExe.toString(), tildeCfg.fetcherPath)
            val bareCfg = SpotikConfigLoader.resolve(
                SpotikConfigFile(
                    serverUrl = "http://127.0.0.1:8787", deviceId = "linux-test",
                    libraryRoot = tmp.resolve("lib").toString(), fetcherPath = "ponify-fetcher",
                ),
                tmp.resolve("config/ponify/config.json"),
            )
            assertEquals("ponify-fetcher", bareCfg.fetcherPath)
        } finally {
            if (oldHome != null) System.setProperty("user.home", oldHome) else System.clearProperty("user.home")
            tmp.toFile().deleteRecursively()
        }
    }

    private fun downloadFixture(tmp: Path, runner: (SpotikConfig, RuntimePaths, String, RuntimeOptions, (String) -> Unit) -> RunOutcome): DesktopPonifyBridge {
        val configDir = tmp.resolve("config/ponify")
        Files.createDirectories(configDir)
        val lib = tmp.resolve("lib")
        Files.createDirectories(lib)
        val db = tmp.resolve("data/ponify/ponify/ponify.sqlite")
        Files.createDirectories(db.parent)
        val fetcher = tmp.resolve("ponify-fetcher")
        Files.writeString(fetcher, "#!/bin/sh\nexit 0\n")
        fetcher.toFile().setExecutable(true)
        Files.writeString(
            configDir.resolve("config.json"),
            """{"server_url":"http://127.0.0.1:8787","device_id":"linux-test","library_root":"$lib","token_file":"${configDir.resolve("token")}","fetcher_path":"$fetcher"}""",
        )
        val t1 = Track(id = "trk_A", isrc = "AAA111111111", title = "One", artists = listOf("Artist"), album = "Album", albumArtist = "Artist", durationMs = 1000)
        SqliteSpotikStore(db).use { store -> store.saveMaterialized(listOf(t1), emptyList(), cursor = 1L) }
        val bridge = DesktopPonifyBridge(
            log = {},
            configPath = configDir.resolve("config.json"),
            tokenPath = configDir.resolve("token"),
            dbPath = db,
            defaultLibraryRoot = lib,
            syncRunner = runner,
        )
        runBlocking { assertNull(bridge.saveToken("test-token")) }
        return bridge
    }

    @Test
    fun cancelDownloadBeforeFetcherStartsMarksCancelledAndFinishes() = runBlocking {
        val tmp = Files.createTempDirectory("ponify-cancel-pre")
        try {
            val started = CountDownLatch(1)
            val release = CountDownLatch(1)
            val bridge = downloadFixture(tmp) { _, _, _, options, _ ->
                started.countDown()
                release.await(5, TimeUnit.SECONDS)
                if (options.cancelRequested()) RunOutcome(130) else RunOutcome(0)
            }
            assertEquals(PonifyMessageCode.DOWNLOAD_STARTED, bridge.downloadTrack("trk_A").code)
            assertTrue(started.await(2, TimeUnit.SECONDS))
            assertTrue(bridge.cancelDownload())
            assertTrue(bridge.downloadProgress.value.cancelled)
            release.countDown()
            val deadline = System.currentTimeMillis() + 3000
            while (bridge.downloadProgress.value.running && System.currentTimeMillis() < deadline) Thread.sleep(20)
            val p = bridge.downloadProgress.value
            assertFalse(p.running)
            assertTrue(p.cancelled)
            assertEquals(PonifyDownloadErrorKind.CANCELLED.name, p.lastErrorCode)
            assertTrue(p.finishedAt != null)
            assertFalse(bridge.cancelDownload())
        } finally {
            tmp.toFile().deleteRecursively()
        }
    }

    @Test
    fun cancelDownloadForceKillsProcessIgnoringTerm() = runBlocking {
        val tmp = Files.createTempDirectory("ponify-cancel-kill")
        var procRef: Process? = null
        try {
            val started = CountDownLatch(1)
            val bridge = downloadFixture(tmp) { _, _, _, options, _ ->
                // Python ignores SIGTERM, so only destroyForcibly after the bounded wait stops it.
                val proc = ProcessBuilder(
                    "python3", "-c",
                    "import signal,time; signal.signal(signal.SIGTERM, signal.SIG_IGN); time.sleep(30)",
                ).start()
                procRef = proc
                options.onFetcherProcess?.invoke(proc)
                started.countDown()
                runCatching { proc.waitFor(10, TimeUnit.SECONDS) }
                options.onFetcherProcess?.invoke(null)
                RunOutcome(1)
            }
            assertEquals(PonifyMessageCode.DOWNLOAD_STARTED, bridge.downloadTrack("trk_A").code)
            assertTrue(started.await(3, TimeUnit.SECONDS))
            val proc = procRef ?: error("process not started")
            assertTrue(proc.isAlive)
            val t0 = System.currentTimeMillis()
            assertTrue(bridge.cancelDownload())
            val deadline = System.currentTimeMillis() + 6000
            while (bridge.downloadProgress.value.running && System.currentTimeMillis() < deadline) Thread.sleep(50)
            while (proc.isAlive && System.currentTimeMillis() < deadline) Thread.sleep(50)
            assertFalse(proc.isAlive, "process ignoring SIGTERM must be force-killed")
            assertTrue(System.currentTimeMillis() - t0 >= 2000, "graceful wait before destroyForcibly")
            val p = bridge.downloadProgress.value
            assertFalse(p.running)
            assertTrue(p.cancelled)
            assertEquals(PonifyDownloadErrorKind.CANCELLED.name, p.lastErrorCode)
            assertTrue(p.finishedAt != null)
        } finally {
            runCatching { procRef?.destroyForcibly() }
            tmp.toFile().deleteRecursively()
        }
    }

}
