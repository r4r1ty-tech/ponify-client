package com.varuna.rustify.ui.spotik

import com.varuna.rustify.spotik.core.AlbumCompletion
import com.varuna.rustify.spotik.core.RuntimeOptions
import com.varuna.rustify.spotik.core.SpotikConfig
import com.varuna.rustify.spotik.core.SpotikSyncRunner
import com.varuna.rustify.spotik.core.SqliteSpotikStore
import com.varuna.rustify.spotik.core.Track
import com.varuna.rustify.spotik.core.WantedRow
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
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
                lyrics = "[00:01.00]Строка 1\nСтрока 2",
                artworkUrl = "https://cdn.example/cover.jpg",
            )
            SqliteSpotikStore(db).use { store -> store.saveMaterialized(listOf(track), emptyList(), cursor = 1L) }
            assertEquals(track.lyrics, bridge.lyricsForPath(abs.toString()))
            assertNull(bridge.lyricsForPath(lib.resolve("other.flac").toString()))
            assertNull(bridge.lyricsForPath(tmp.resolve("outside.flac").toString()))
            assertNull(bridge.lyricsForPath(null))
        } finally {
            tmp.toFile().deleteRecursively()
        }
    }
}
