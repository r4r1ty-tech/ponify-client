package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HlcTest {
    @Test
    fun parseAndFormatRoundTrip() {
        val ts = "2026-12-29T12:00:00.123Z"
        val ms = Hlc.parseMs(ts)
        assertEquals(1798545600123L, ms)
        assertEquals(ts, Hlc.format(ms!!))
        assertEquals(1704164645000L, Hlc.parseMs("2024-01-02T03:04:05.000Z"))
        assertTrue(Hlc.isValid(ts))
        assertFalse(Hlc.isValid("2026-12-29T12:00:00Z"))
        assertFalse(Hlc.isValid("2026-02-30T12:00:00.000Z"))
        assertFalse(Hlc.isValid("2026-12-29T25:00:00.000Z"))
    }

    @Test
    fun nextIsMonotonicAndClampedByNow() {
        var last: String? = null
        var now = 1798545600000L
        val seen = mutableListOf<String>()
        repeat(5) {
            last = Hlc.next(last, now)
            seen += last!!
        }
        assertEquals(
            listOf(
                "2026-12-29T12:00:00.000Z",
                "2026-12-29T12:00:00.001Z",
                "2026-12-29T12:00:00.002Z",
                "2026-12-29T12:00:00.003Z",
                "2026-12-29T12:00:00.004Z",
            ),
            seen,
        )
        assertEquals("2026-12-29T12:01:00.000Z", Hlc.next(last, now + 60_000))
        assertTrue(Hlc.isWithinFutureSkew("2026-12-29T12:05:00.000Z", now))
        assertFalse(Hlc.isWithinFutureSkew("2026-12-29T12:05:00.001Z", now))
        assertTrue(Hlc.isWithinFutureSkew("2026-12-29T11:00:00.000Z", now))
    }
}

class TokenStoreTest {
    @Test
    fun tokenFileIsOwnerOnlyAndUnsafePermsAreRejected() {
        val dir = Files.createTempDirectory("ponify-token-test")
        val path = dir.resolve("config/ponify/token")
        val secret = "test-token-value-should-never-appear-in-logs"
        TokenStore.writeTokenFile(path, secret)
        val ownerOnly = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
        val dirOwnerOnly = ownerOnly + PosixFilePermission.OWNER_EXECUTE
        assertEquals(ownerOnly, Files.getPosixFilePermissions(path))
        // Newly created parent directories are 0700; the pre-existing temp root is untouched.
        assertEquals(dirOwnerOnly, Files.getPosixFilePermissions(path.parent))
        assertEquals(dirOwnerOnly, Files.getPosixFilePermissions(path.parent.parent))
        assertEquals(secret, TokenStore.readTokenFile(path))

        // 0644: group/other readable -> rejected.
        Files.setPosixFilePermissions(path, ownerOnly + PosixFilePermission.GROUP_READ + PosixFilePermission.OTHERS_READ)
        assertFailsWith<IllegalStateException> { TokenStore.readTokenFile(path) }
        // 0700: owner execute is not the 0600 contract -> rejected.
        Files.setPosixFilePermissions(path, dirOwnerOnly)
        assertFailsWith<IllegalStateException> { TokenStore.readTokenFile(path) }
        // 0400: missing owner write -> rejected (strictly OWNER_READ|OWNER_WRITE).
        Files.setPosixFilePermissions(path, setOf(PosixFilePermission.OWNER_READ))
        assertFailsWith<IllegalStateException> { TokenStore.readTokenFile(path) }

        // Logs and fingerprints never expose the token.
        Files.setPosixFilePermissions(path, ownerOnly)
        val line = SpotikLog.line("Authorization: Bearer $secret call")
        assertFalse(secret in line)
        assertTrue("<скрыто>" in line)
        assertFalse(secret in TokenStore.fingerprint(secret))
        assertTrue("len=${secret.length}" in TokenStore.fingerprint(secret))
        val withRaw = SpotikLog.line("leaked=$secret")
        assertFalse(secret in withRaw)
        val other = "another-ephemeral-secret"
        SpotikLog.registerSecret(other)
        assertFalse(other in SpotikLog.line("value $other"))
        Files.deleteIfExists(path)
    }
}

class ScannerDiffTest {
    private fun track(id: String, isrc: String, title: String, path: String? = null, deleted: Boolean = false) = Track(
        id = id,
        isrc = isrc,
        title = title,
        path = path,
        deleted = deleted,
        deletedAt = if (deleted) "2026-12-29T12:00:00.000Z" else null,
        updatedAt = "2026-12-29T12:00:00.000Z",
        updatedBy = "laptop",
    )

    @Test
    fun tombstoneIsNeverResurrectedByScan() {
        val tomb = track("trk_TOMB00000001", "TOMB00000001", "Deleted", deleted = true)
        val active = track("trk_ACTV00000001", "ACTV00000001", "Active", path = "a/b.flac")
        val files = listOf(
            LocalFile("spike/ghost.flac", isrc = "TOMB00000001"),
            LocalFile("a/b.flac", isrc = "ACTV00000001"),
            LocalFile("new/song.flac", isrc = "NEW000000001"),
        )
        val result = ScannerDiff.diff(listOf(tomb, active), files)
        assertTrue(result.any { it is ScannerDiff.Result.SkippedTombstone && it.trackId == "trk_TOMB00000001" })
        assertTrue(result.none { it is ScannerDiff.Result.Add && it.trackId == "trk_TOMB00000001" })
        assertTrue(result.any { it is ScannerDiff.Result.Unchanged && it.trackId == "trk_ACTV00000001" })
        assertTrue(result.any { it is ScannerDiff.Result.Add && it.relPath == "new/song.flac" })
    }

    @Test
    fun renamedFileWithSameIsrcProducesUpdatePathNotAdd() {
        val active = track("trk_REN000000001", "REN000000001", "Renamed", path = "old/song.flac")
        val result = ScannerDiff.diff(listOf(active), listOf(LocalFile("new/song.flac", isrc = "REN000000001")))
        assertEquals(
            listOf(ScannerDiff.Result.UpdatePath("trk_REN000000001", "new/song.flac")),
            result,
        )
    }
}

class SyncHelpersTest {
    @Test
    fun toggleContextOpSortsDeduplicatesAndUsesNewerHlc() {
        val client = HttpClient(OkHttp)
        try {
            val api = SpotikApi(client, "http://127.0.0.1:1", { null })
            val engine = SpotikSyncEngine(api, InMemorySpotikStore(), "dev-a", { 1798545600000L })
            val track = Track(id = "trk_TEST00000001", title = "T", contexts = listOf("liked", "top2026"))
            val removed = engine.toggleContextOp(track, "liked", add = false)
            assertEquals("dev-a", removed.deviceId)
            assertTrue(Hlc.isValid(removed.ts))
            assertTrue(removed.opId.startsWith("op-dev-a-"))
            val removedFields = removed.set.getValue("update").jsonObject
            assertEquals(
                listOf("top2026"),
                removedFields.getValue("contexts").jsonArray.map { it.jsonPrimitive.content },
            )
            val added = engine.toggleContextOp(track, "new", add = true)
            assertTrue(added.ts > removed.ts, "HLC must advance between ops")
            assertEquals(
                listOf("liked", "new", "top2026"),
                added.set.getValue("update").jsonObject.getValue("contexts").jsonArray.map { it.jsonPrimitive.content },
            )
            val deduped = engine.contextOp(track, listOf("b", "a", "a"))
            assertEquals(
                listOf("a", "b"),
                deduped.set.getValue("update").jsonObject.getValue("contexts").jsonArray.map { it.jsonPrimitive.content },
            )
        } finally {
            client.close()
        }
    }
}

class SpotikPathsTest {
    @Test
    fun pathsAndKeyringConstantsMatchP0Contract() {
        assertEquals("ponify", SpotikPaths.DATA_DIR_NAME)
        assertEquals("ponify", SpotikPaths.CONFIG_DIR_NAME)
        assertEquals("ponify", SpotikPaths.STATE_DIR_NAME)
        assertEquals("fun.r4r1ty.ponify", SpotikPaths.KEYRING_SERVICE)
        assertTrue(SpotikPaths.configDir.endsWith("ponify"))
        assertTrue(SpotikPaths.dataDir.endsWith("ponify"))
        assertTrue(SpotikPaths.stateDir.endsWith("ponify"))
        assertEquals(SpotikPaths.configDir.resolve("token"), SpotikPaths.tokenFile)
        assertEquals(SpotikPaths.configDir.resolve("config.json"), SpotikPaths.configFile)
        assertEquals(SpotikPaths.stateDir.resolve("sync.lock"), SpotikPaths.syncLock)
        assertEquals(SpotikPaths.stateDir.resolve("app.log"), SpotikPaths.logFile)
        assertEquals("ponify", SpotikPaths.ponifyDataDir.fileName.toString())
        assertEquals(SpotikPaths.ponifyDataDir.resolve("ponify.sqlite"), SpotikPaths.database)
        assertEquals(SpotikPaths.ponifyDataDir.resolve("trash"), SpotikPaths.trashDir)
        assertEquals(SpotikPaths.ponifyDataDir.resolve("playlists"), SpotikPaths.playlistsDir)
        assertFalse(SpotikPaths.dataDir.toString().contains("/rustify"))
        val missing = assertFailsWith<IllegalArgumentException> {
            TokenStore.readTokenFile(java.nio.file.Paths.get("/tmp/ponify-definitely-missing-token-file"))
        }
        val msg = missing.message.orEmpty()
        assertTrue("fun.r4r1ty.ponify" in msg && "0600" in msg && "Secret Service" in msg, msg)
    }
}
