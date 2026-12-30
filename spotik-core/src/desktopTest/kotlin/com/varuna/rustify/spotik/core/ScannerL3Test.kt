package com.varuna.rustify.spotik.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.buildJsonObject
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScannerL3Test {
    private val fixedNow = 1_800_000_000_000L

    private fun sha256(path: Path): String =
        MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)).joinToString("") { "%02x".format(it) }

    private fun promoteOutbox(store: SqliteSpotikStore, device: String = "linux-a"): Snapshot {
        val pending = store.pendingOutbox()
        if (pending.isEmpty()) return Snapshot(store.cursor, store.loadTracks())
        val state = ReducerState.fromSnapshot(Snapshot(store.cursor, store.loadTracks()), store.fieldClocks())
        var seq = store.cursor
        val stored = pending.map { row ->
            seq += 1
            StoredOp(seq, row.opId, device, row.trackId, row.ts, row.payload)
        }
        state.applyAll(stored)
        val snap = state.snapshot()
        store.saveState(snap.tracks, state.fieldClocks(), seq)
        store.markOutboxAcked(pending.map { it.opId }, Hlc.format(fixedNow))
        return snap
    }

    @Test
    fun parsesFlacOpusMp3TagsAndStreamingSha() {
        val dir = Files.createTempDirectory("spotik-tags")
        val flac = TestAudio.flac(dir.resolve("a.flac"), isrc = "usabc1234567", title = "Flac Song", artist = "Artist", album = "Album", durationMs = 2345)
        val ft = AudioMetadataParser.read(flac)
        assertEquals("flac", ft.format)
        assertEquals("USABC1234567", ft.isrc)
        assertEquals("Flac Song", ft.title)
        assertEquals(listOf("Artist"), ft.artists)
        assertEquals("Album", ft.album)
        assertEquals(2345L, ft.durationMs)
        assertEquals(sha256(flac), AudioMetadataParser.sha256(flac))

        val opus = TestAudio.opus(dir.resolve("a.opus"), isrc = "USXYZ1234567", title = "Opus Song", artist = "Opus Artist", durationMs = 1500)
        val ot = AudioMetadataParser.read(opus)
        assertEquals("opus", ot.format)
        assertEquals("USXYZ1234567", ot.isrc)
        assertEquals("Opus Song", ot.title)
        assertEquals("Opus Artist", ot.artists.first())
        assertTrue(kotlin.math.abs((ot.durationMs ?: 0) - 1500) <= 2, "opus duration=${ot.durationMs}")
        assertEquals(sha256(opus), AudioMetadataParser.sha256(opus))

        val mp3 = TestAudio.mp3(dir.resolve("a.mp3"), isrc = "TSTMP3000001", title = "MP3 Song", artist = "MP3 Artist")
        val mt = AudioMetadataParser.read(mp3)
        assertEquals("mp3", mt.format)
        assertEquals("TSTMP3000001", mt.isrc)
        assertEquals("MP3 Song", mt.title)
        assertEquals(listOf("MP3 Artist"), mt.artists)
        assertNotNull(mt.durationMs)
        val txxx = TestAudio.mp3(dir.resolve("txxx.mp3"), isrc = null, txxxIsrc = "TXXX12345678")
        assertEquals("TXXX12345678", AudioMetadataParser.read(txxx).isrc)
        val txxxLower = TestAudio.mp3(dir.resolve("txxx-lower.mp3"), isrc = null, txxxIsrc = "LOWER1234567", txxxDescription = "isrc")
        assertEquals("LOWER1234567", AudioMetadataParser.read(txxxLower).isrc)
        val txxxOther = TestAudio.mp3(dir.resolve("txxx-other.mp3"), isrc = null, txxxIsrc = "OTHER1234567", txxxDescription = "OTHER")
        assertNull(AudioMetadataParser.read(txxxOther).isrc)
        // UTF-16LE/BE with BOM on both description and value; UTF-8 and Latin-1 keep working.
        val txxxUtf16Le = TestAudio.mp3(
            dir.resolve("txxx-utf16le.mp3"), isrc = null, txxxIsrc = "UTF16LE12345",
            txxxEncoding = 1, txxxUtf16BigEndian = false,
        )
        assertEquals("UTF16LE12345", AudioMetadataParser.read(txxxUtf16Le).isrc)
        val txxxUtf16Be = TestAudio.mp3(
            dir.resolve("txxx-utf16be.mp3"), isrc = null, txxxIsrc = "UTF16BE12345",
            txxxDescription = "isrc", txxxEncoding = 1, txxxUtf16BigEndian = true,
        )
        assertEquals("UTF16BE12345", AudioMetadataParser.read(txxxUtf16Be).isrc)
        val txxxLatin1 = TestAudio.mp3(
            dir.resolve("txxx-latin1.mp3"), isrc = null, txxxIsrc = "LATIN1234567", txxxEncoding = 0,
        )
        assertEquals("LATIN1234567", AudioMetadataParser.read(txxxLatin1).isrc)

        val ulid = AudioMetadataParser.deterministicUlid("a".repeat(64))
        assertTrue(Regex("^trk_[0-9A-HJKMNP-TV-Z]{26}$").matches(ulid), ulid)
        assertEquals(ulid, AudioMetadataParser.deterministicUlid("a".repeat(64)))
        assertFalse(ulid == AudioMetadataParser.deterministicUlid("b".repeat(64)))
    }

    @Test
    fun scans25FilesSkipsDotDirsAndCachesSecondScan() {
        val root = Files.createTempDirectory("spotik-scan-25")
        val lib = root.resolve("lib")
        val trash = root.resolve("data/trash")
        val db = root.resolve("ponify.sqlite")
        var now = fixedNow
        for (i in 0 until 20) {
            val isrc = "TST%09d".format(i + 1).takeLast(12)
            TestAudio.flac(lib.resolve("Artist%02d/Album/Track%02d.flac".format(i, i)), isrc = isrc, title = "Song $i", artist = "Artist $i")
        }
        for (i in 0 until 5) {
            val isrc = "OPU%09d".format(i + 1).takeLast(12)
            TestAudio.opus(lib.resolve("Opus/Album/Track%02d.opus".format(i)), isrc = isrc, title = "Opus $i", artist = "Opus Artist")
        }
        // Ignored entries: dot-directory (.ponify playlists), non-audio, hidden file.
        TestAudio.flac(lib.resolve(".ponify/playlists/ignored.flac"), isrc = "IGN000000001", title = "Ignored")
        Files.createDirectories(lib.resolve("notes"))
        Files.writeString(lib.resolve("notes/readme.txt"), "not audio")
        TestAudio.flac(lib.resolve(".hidden.flac"), isrc = "IGN000000002", title = "Hidden")

        SqliteSpotikStore(db).use { store ->
            val clock = HlcClock { now }
            val scanner = SpotikScanner(lib, trash, { now })
            val first = scanner.scanAndApply(store, "linux-a", clock)
            assertEquals(25, first.stats.filesScanned, "warnings=${first.warnings}")
            assertEquals(25, first.stats.adds)
            assertEquals(25, first.outboxEnqueued)
            assertEquals(25, store.pendingOutboxCount())
            assertEquals(25, store.loadLocalTracks().size)
            val outbox = store.pendingOutbox()
            for (row in outbox) {
                val add = row.payload["add"]!!.jsonObject
                assertTrue(add["title"]!!.jsonPrimitive.content.isNotBlank())
                assertTrue(add["isrc"]!!.jsonPrimitive.content.matches(Regex("^[A-Z0-9]{12}$")))
                assertTrue(add["path"]!!.jsonPrimitive.content.endsWith(".flac") || add["path"]!!.jsonPrimitive.content.endsWith(".opus"))
                assertTrue(add.containsKey("sha256") && add["sha256"]!!.jsonPrimitive.content.length == 64)
                assertEquals("local", add["source"]!!.jsonObject["type"]!!.jsonPrimitive.content)
            }
            assertEquals(20, outbox.count { "add" in it.payload && (it.payload["add"] as JsonObject)["format"]!!.jsonPrimitive.content == "flac" })
            assertEquals(5, outbox.count { "add" in it.payload && (it.payload["add"] as JsonObject)["format"]!!.jsonPrimitive.content == "opus" })

            // Second scan: cache by path/size/mtime; no new ops or files rehashed.
            val scan2 = scanner.scanAndApply(store, "linux-a", clock)
            assertEquals(25, scan2.stats.cacheHits)
            assertEquals(0, scan2.stats.adds)
            assertEquals(0, scan2.stats.updates)
            assertEquals(25, store.pendingOutboxCount(), "pending add must not be duplicated")
            assertTrue(Files.exists(lib.resolve(".ponify/playlists/ignored.flac")))

            // After the ops are accepted, update on content change and rename.
            val snap = promoteOutbox(store)
            assertEquals(25, snap.tracks.size)
            val track = snap.tracks.first { it.format == "flac" && it.path!!.contains("Track00") }
            val oldFile = lib.resolve(track.path!!)
            now += 5000
            TestAudio.flac(oldFile, isrc = track.isrc, title = track.title, artist = track.artists.first(), durationMs = 3500)
            Files.setLastModifiedTime(oldFile, java.nio.file.attribute.FileTime.fromMillis(now))
            val scan3 = scanner.scanAndApply(store, "linux-a", clock)
            assertEquals(1, scan3.stats.updates, "warnings=${scan3.warnings}")
            val upd = store.pendingOutbox().single()
            val fields = upd.payload["update"]!!.jsonObject
            assertTrue(fields.containsKey("sha256"))
            assertTrue(fields.containsKey("duration_ms"))
            assertEquals(track.id, upd.trackId)
            promoteOutbox(store)

            // Rename without content change -> update{path}, old local row removed.
            val newRel = "Renamed/${track.title}.flac"
            val newAbs = lib.resolve(newRel)
            Files.createDirectories(newAbs.parent)
            Files.move(oldFile, newAbs, StandardCopyOption.REPLACE_EXISTING)
            now += 1000
            val scan4 = scanner.scanAndApply(store, "linux-a", clock)
            assertEquals(1, scan4.stats.updates)
            val renameOp = store.pendingOutbox().single()
            assertEquals(setOf("path"), renameOp.payload["update"]!!.jsonObject.keys)
            assertEquals(newRel, renameOp.payload["update"]!!.jsonObject["path"]!!.jsonPrimitive.content)
            assertFalse(store.loadLocalTracks().containsKey(track.path!!), "old local row must be removed on rename")
            assertTrue(store.loadLocalTracks().containsKey(newRel))
            assertNull(store.loadLocalTracks().values.firstOrNull { it.relPath == track.path && it.state == "missing" })
        }
    }

    @Test
    fun deduplicatesIsrcByLosslessThenSizeAndSkipsEmptyTitle() {
        val root = Files.createTempDirectory("spotik-scan-dup")
        val lib = root.resolve("lib")
        val trash = root.resolve("trash")
        var now = fixedNow
        val isrc = "DUP123456789"
        TestAudio.opus(lib.resolve("lossy/dup.opus"), isrc = isrc, title = "Dup")
        TestAudio.flac(lib.resolve("lossless/dup.flac"), isrc = isrc, title = "Dup")
        // Same format, larger file wins.
        val isrc2 = "DUP223456789"
        TestAudio.flac(lib.resolve("small.flac"), isrc = isrc2, title = "Dup2")
        TestAudio.flac(lib.resolve("big.flac"), isrc = isrc2, title = "Dup2", durationMs = 9000)
        // Empty title must not be added.
        TestAudio.flac(lib.resolve("empty-title.flac"), isrc = "EPT000000001", title = "")
        SqliteSpotikStore(root.resolve("db.sqlite")).use { store ->
            val clock = HlcClock { now }
            val summary = SpotikScanner(lib, trash, { now }).scanAndApply(store, "dev", clock)
            assertTrue(summary.stats.duplicates >= 2, "stats=${summary.stats}")
            assertEquals(2, summary.stats.adds, "empty title skipped, duplicates collapsed")
            val rows = store.loadLocalTracks()
            assertEquals(2, rows.size)
            assertTrue(rows.containsKey("lossless/dup.flac"), "lossless must win: ${rows.keys}")
            assertFalse(rows.containsKey("lossy/dup.opus"))
            assertTrue(rows.containsKey("big.flac"), "larger file must win: ${rows.keys}")
            assertFalse(rows.containsKey("small.flac"))
            assertFalse(rows.values.any { it.isrc == "EPT000000001" })
        }
    }

    @Test
    fun missingFileGraceIsTwoScansOr24Hours() {
        val root = Files.createTempDirectory("spotik-scan-grace")
        val lib = root.resolve("lib")
        val db = root.resolve("db.sqlite")
        var now = fixedNow
        val file = TestAudio.flac(lib.resolve("a.flac"), isrc = "GRA123456789", title = "Grace")
        SqliteSpotikStore(db).use { store ->
            val clock = HlcClock { now }
            val scanner = SpotikScanner(lib, root.resolve("trash"), { now })
            scanner.scanAndApply(store, "dev", clock)
            promoteOutbox(store)
            Files.delete(file)
            now += 1000
            val miss1 = scanner.scanAndApply(store, "dev", clock)
            assertEquals(1, miss1.stats.missingMarked)
            assertEquals(0, miss1.stats.deletes)
            assertEquals(0, store.pendingOutboxCount())
            val row1 = store.loadLocalTracks().getValue("a.flac")
            assertEquals("missing", row1.state)
            assertEquals(1, row1.missingScans)
            assertNotNull(row1.missingSince)
            // File returns before grace expires -> back to present, no delete op.
            TestAudio.flac(file, isrc = "GRA123456789", title = "Grace")
            now += 1000
            scanner.scanAndApply(store, "dev", clock)
            assertEquals("present", store.loadLocalTracks().getValue("a.flac").state)
            assertEquals(0, store.pendingOutboxCount())
            // Delete again: two scans -> delete op.
            Files.delete(file)
            now += 1000
            scanner.scanAndApply(store, "dev", clock)
            now += 1000
            val miss2 = scanner.scanAndApply(store, "dev", clock)
            assertEquals(1, miss2.stats.deletes)
            val deleteOp = store.pendingOutbox().single()
            assertEquals("true", (deleteOp.payload["deleted"] as kotlinx.serialization.json.JsonPrimitive).content)
            assertFalse(store.loadLocalTracks().containsKey("a.flac"))
        }
        // 24h path with missingSince in the past and missingScans=1.
        val db2 = root.resolve("db2.sqlite")
        val lib2 = root.resolve("lib2")
        val f2 = TestAudio.flac(lib2.resolve("b.flac"), isrc = "GRA223456789", title = "Grace2")
        SqliteSpotikStore(db2).use { store ->
            var now2 = fixedNow
            val clock = HlcClock { now2 }
            val scanner = SpotikScanner(lib2, root.resolve("trash2"), { now2 })
            scanner.scanAndApply(store, "dev", clock)
            val snap = promoteOutbox(store)
            val t = snap.tracks.single()
            store.enqueueOutbox(
                WireOp("op-delete-test", "dev", t.id, Hlc.format(now2 + 10), Sets.delete()),
                Hlc.format(now2),
            )
            // Remove fake pending delete so scanner sees no pending delete.
            store.atomic { cancelPendingOutboxUnsafe(t.id, "delete") }
            Files.delete(f2)
            now2 += 1000
            scanner.scanAndApply(store, "dev", clock)
            val row = store.loadLocalTracks().getValue("b.flac")
            // Simulate 25h elapsed while still missing, scan once -> delete (missingScans becomes 2 anyway, also 24h).
            store.upsertLocalTrack(row.copy(missingSince = Hlc.format(now2 - 25L * 3600 * 1000)))
            now2 += 25L * 3600 * 1000
            val summary = scanner.scanAndApply(store, "dev", clock)
            assertEquals(1, summary.stats.deletes)
            assertTrue(store.pendingOutbox().any { it.trackId == t.id && it.payload.containsKey("deleted") })
        }
    }

    @Test
    fun tombstoneProtectionMovesToTrashAndRestoreCleanupWork() {
        val root = Files.createTempDirectory("spotik-scan-tomb")
        val lib = root.resolve("lib")
        val trash = root.resolve("data/trash")
        var now = fixedNow
        val file = TestAudio.flac(lib.resolve("Artist/Album/deleted.flac"), isrc = "TOMB00000001", title = "Deleted")
        val deletedTrack = Track(
            id = "trk_TOMB00000001", isrc = "TOMB00000001", title = "Deleted", artists = listOf("Artist"),
            album = "Album", path = "Artist/Album/deleted.flac", format = "flac", sizeBytes = Files.size(file),
            sha256 = sha256(file), deleted = true, deletedAt = Hlc.format(fixedNow - 1000),
            updatedAt = Hlc.format(fixedNow - 1000), updatedBy = "phone",
        )
        SqliteSpotikStore(root.resolve("db.sqlite")).use { store ->
            store.saveMaterialized(listOf(deletedTrack), emptyList(), 1L)
            val clock = HlcClock { now }
            val scanner = SpotikScanner(lib, trash, { now })
            val summary = scanner.scanAndApply(store, "dev", clock)
            assertEquals(1, summary.stats.tombstoneFiles)
            assertEquals(1, summary.tombstoneMoved)
            assertEquals(0, store.pendingOutboxCount(), "tombstone must not resurrect via add/restore")
            assertFalse(Files.exists(file))
            val trashed = trash.resolve("trk_TOMB00000001/deleted.flac")
            assertTrue(Files.isRegularFile(trashed))
            assertTrue(store.loadLocalTracks().isEmpty())
            val trashRows = store.loadTrash()
            assertEquals(1, trashRows.size)
            assertEquals("trashed", trashRows[0].state)
            assertEquals(trashed.toString(), trashRows[0].trashPath)
            assertTrue(Hlc.parseMs(trashRows[0].expiresAt)!! - fixedNow == 30L * 24 * 3600 * 1000)
            // Rescan after trash: file outside library remains untouched, no add appears.
            val second = scanner.scanAndApply(store, "dev", clock)
            assertEquals(0, second.stats.adds)
            assertEquals(0, store.pendingOutboxCount())
            assertTrue(Files.isRegularFile(trashed))

            // Server restore -> applyRestores moves the file back and marks restored.
            val restoredTrack = deletedTrack.copy(deleted = false, deletedAt = null, updatedAt = Hlc.format(now), updatedBy = "phone")
            store.saveState(listOf(restoredTrack), emptyList(), 2L)
            val restored = TrashManager(lib, trash, {}).applyRestores(store, now)
            assertEquals(1, restored)
            assertTrue(Files.isRegularFile(file))
            assertFalse(Files.exists(trashed))
            assertEquals("restored", store.loadTrash().single().state)
            val local = store.loadLocalTracks().getValue("Artist/Album/deleted.flac")
            assertEquals("trk_TOMB00000001", local.trackId)
            assertEquals(sha256(file), local.sha256)

            // Expired + orphan cleanup.
            val orphanFile = trash.resolve("orphan/old.flac")
            Files.createDirectories(orphanFile.parent)
            Files.writeString(orphanFile, "orphan")
            val expiredFile = trash.resolve("trk_OLD/file.flac")
            Files.createDirectories(expiredFile.parent)
            Files.writeString(expiredFile, "old")
            store.insertTrash(
                TrashRow("old.flac", "trk_OLD", expiredFile.toString(), "trashed",
                    Hlc.format(now - 31L * 24 * 3600 * 1000), Hlc.format(now - 1000)),
            )
            val cleaned = TrashManager(lib, trash, {}).cleanupExpired(store, now)
            assertTrue(cleaned >= 2)
            assertFalse(Files.exists(orphanFile))
            assertFalse(Files.exists(expiredFile))
            assertTrue(store.loadTrash().none { it.trackId == "trk_OLD" })
        }
    }

    @Test
    fun deterministicUlidAndManifestFallbackForNoIsrcFiles() {
        val root = Files.createTempDirectory("spotik-scan-ulid")
        val lib = root.resolve("lib")
        val trash = root.resolve("trash")
        var now = fixedNow
        val noIsrc = TestAudio.flac(lib.resolve("Artist/Unknown/untagged.flac"), isrc = null, title = "Manifest Song", artist = "Artist", album = "Album", durationMs = 2000)
        SqliteSpotikStore(root.resolve("db1.sqlite")).use { store ->
            val clock = HlcClock { now }
            SpotikScanner(lib, trash, { now }).scanAndApply(store, "dev", clock)
            val row = store.loadLocalTracks().getValue("Artist/Unknown/untagged.flac")
            assertTrue(Regex("^trk_[0-9A-HJKMNP-TV-Z]{26}$").matches(row.trackId), row.trackId)
            assertEquals(AudioMetadataParser.deterministicUlid(sha256(noIsrc)), row.trackId)
            val id = row.trackId
            // Second scan keeps the same deterministic id.
            SpotikScanner(lib, trash, { now }).scanAndApply(store, "dev", clock)
            assertEquals(id, store.loadLocalTracks().getValue("Artist/Unknown/untagged.flac").trackId)
            // New empty DB with the same content yields the same ULID.
            SqliteSpotikStore(root.resolve("db2.sqlite")).use { store2 ->
                SpotikScanner(lib, trash, { now }).scanAndApply(store2, "dev", HlcClock { now })
                assertEquals(id, store2.loadLocalTracks().getValue("Artist/Unknown/untagged.flac").trackId)
            }
        }
        // Manifest fallback: known track without ISRC matched by size + duration + title.
        val lib2 = root.resolve("lib2")
        val file2 = TestAudio.flac(lib2.resolve("Artist/Album/manifest.flac"), isrc = null, title = "Manifest Song", artist = "Artist", album = "Album", durationMs = 2000)
        val known = Track(
            id = "trk_MANIFEST000001", isrc = null, title = "Manifest Song", artists = listOf("Artist"),
            album = "Album", durationMs = 2000, sizeBytes = Files.size(file2), deleted = false,
            updatedAt = Hlc.format(fixedNow), updatedBy = "catalog",
        )
        SqliteSpotikStore(root.resolve("db3.sqlite")).use { store ->
            store.saveMaterialized(listOf(known), emptyList(), 1L)
            val clock = HlcClock { now }
            SpotikScanner(lib2, trash, { now }).scanAndApply(store, "dev", clock)
            val row = store.loadLocalTracks().getValue("Artist/Album/manifest.flac")
            assertEquals("trk_MANIFEST000001", row.trackId)
            val ops = store.pendingOutbox()
            assertEquals(1, ops.size)
            assertTrue("update" in ops[0].payload, "known track should get an update, not add: ${ops[0].payload}")
            assertFalse("add" in ops[0].payload)
        }
    }

    @Test
    fun playlistsAndWantedFollowToolsM3uContract() {
        val root = Files.createTempDirectory("spotik-m3u")
        val lib = root.resolve("lib")
        val playlistDir = lib.resolve(".ponify/playlists")
        val wantedFile = root.resolve("data/ponify/playlists/wanted.json")
        val f1 = TestAudio.flac(lib.resolve("A/one.flac"), isrc = "M3U100000001", title = "One", artist = "Artist A", durationMs = 1250)
        val f2 = TestAudio.flac(lib.resolve("B/two.flac"), isrc = "M3U200000002", title = "Two", artist = "Artist B", durationMs = 2000)
        val f3 = TestAudio.opus(lib.resolve("C/three.opus"), isrc = "M3U300000003", title = "Three", artist = "Artist C", durationMs = 500)
        val f4 = TestAudio.flac(lib.resolve("D/four.flac"), isrc = "M3U700000007", title = "Four", artist = "Artist D", durationMs = 500)
        val f5 = TestAudio.flac(lib.resolve("E/five.flac"), isrc = "M3U800000008", title = "Five", artist = "Artist E", durationMs = 500)
        val tracks = listOf(
            Track(id = "trk_M3U100000001", isrc = "M3U100000001", title = "One", artists = listOf("Artist A"), path = "A/one.flac", durationMs = 1250, contexts = listOf("liked"), addedAt = "2026-01-01T00:00:00Z", topRank = 5, deleted = false, updatedAt = Hlc.format(fixedNow), updatedBy = "x"),
            Track(id = "trk_M3U200000002", isrc = "M3U200000002", title = "Two", artists = listOf("Artist B"), path = "B/two.flac", durationMs = 2000, contexts = listOf("liked", "top2026"), addedAt = "2026-03-01T00:00:00Z", topRank = 1, source = buildJsonObject { put("type", "http") }, deleted = false, updatedAt = Hlc.format(fixedNow), updatedBy = "x"),
            Track(id = "trk_M3U300000003", isrc = "M3U300000003", title = "Three", artists = listOf("Artist C"), path = "C/three.opus", durationMs = 500, contexts = listOf("top2026"), addedAt = "2026-02-01T00:00:00Z", topRank = 2, altSources = listOf(buildJsonObject { put("type", "soulseek") }), deleted = false, updatedAt = Hlc.format(fixedNow), updatedBy = "x"),
            Track(id = "trk_MISSING00004", isrc = "M3U400000004", title = "Missing", artists = listOf("Ghost"), path = "Ghost/missing.flac", durationMs = 1000, contexts = listOf("liked"), addedAt = "2026-04-01T00:00:00Z", source = buildJsonObject { put("type", "http"); put("url", "https://example.invalid/missing.flac") }, deleted = false, updatedAt = Hlc.format(fixedNow), updatedBy = "x"),
            Track(id = "trk_MISSING20006", isrc = "M3U600000006", title = "Missing Manual", artists = listOf("Ghost"), path = "Ghost/manual.flac", durationMs = 1000, contexts = listOf("liked"), addedAt = "2026-02-01T00:00:00Z", altSources = listOf(buildJsonObject { put("type", "soulseek"); put("query", "Ghost Missing Manual") }), deleted = false, updatedAt = Hlc.format(fixedNow), updatedBy = "x"),
            Track(id = "trk_DELETED00005", isrc = "M3U500000005", title = "Deleted", artists = listOf("Dead"), path = "Dead/deleted.flac", contexts = listOf("liked"), deleted = true, updatedAt = Hlc.format(fixedNow), updatedBy = "x"),
            Track(id = "trk_TOPNULL00007", isrc = "M3U700000007", title = "Four", artists = listOf("Artist D"), path = "D/four.flac", durationMs = 500, contexts = listOf("top2026"), addedAt = "2026-01-01T00:00:00Z", topRank = null, deleted = false, updatedAt = Hlc.format(fixedNow), updatedBy = "x"),
            Track(id = "trk_TOP10000008", isrc = "M3U800000008", title = "Five", artists = listOf("Artist E"), path = "E/five.flac", durationMs = 500, contexts = listOf("top2026"), addedAt = "2026-01-01T00:00:00Z", topRank = 100, deleted = false, updatedAt = Hlc.format(fixedNow), updatedBy = "x"),
        )
        val result = SpotikPlaylistWriter.generate(tracks, lib, playlistDir, wantedFile, emptyMap())
        assertEquals(2, result.stats.likedNewest)
        assertEquals(2, result.stats.likedOldest)
        assertEquals(3, result.stats.top2026)
        assertEquals(2, result.stats.wanted)

        val newest = Files.readString(playlistDir.resolve("liked_newest.m3u8"))
        val oldest = Files.readString(playlistDir.resolve("liked_oldest.m3u8"))
        val top = Files.readString(playlistDir.resolve("top_2026.m3u8"))
        assertTrue(newest.startsWith("#EXTM3U\n"))
        assertTrue(newest.endsWith("\n"))
        assertFalse(newest.contains("\r"))
        assertFalse(newest.toByteArray().take(3).toByteArray().contentEquals(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())))
        // newest: Two (2026-03), One (2026-01); oldest reversed.
        assertTrue(newest.indexOf("Artist B - Two") < newest.indexOf("Artist A - One"))
        assertTrue(oldest.indexOf("Artist A - One") < oldest.indexOf("Artist B - Two"))
        assertTrue("#EXTINF:1,Artist A - One" in newest, newest)
        assertTrue("#EXTINF:2,Artist B - Two" in newest, newest)
        assertTrue(f1.toAbsolutePath().normalize().toString() in newest)
        assertTrue(f2.toAbsolutePath().normalize().toString() in newest)
        assertTrue("Three" in top && top.indexOf("Two") < top.indexOf("Three"), top)
        assertTrue("Deleted" !in newest && "Missing" !in newest)
        assertTrue("Three" !in newest, "top2026-only track must not be in liked")
        assertTrue("missing.flac" !in top)
        assertTrue("Four" !in top && "Five" !in top, "top_2026 only includes top_rank 1..99: $top")

        val wantedJson = SpotikJson.parseToJsonElement(Files.readString(wantedFile)).jsonObject
        assertEquals(1, wantedJson["version"]!!.jsonPrimitive.content.toInt())
        assertEquals(2, wantedJson["count"]!!.jsonPrimitive.content.toInt())
        val wts = wantedJson["tracks"]!!.jsonArray.map { it.jsonObject }.associateBy { it["id"]!!.jsonPrimitive.content }
        assertEquals("missing_file", wts.getValue("trk_MISSING00004")["reason"]!!.jsonPrimitive.content)
        assertEquals("Ghost/missing.flac", wts.getValue("trk_MISSING00004")["path"]!!.jsonPrimitive.content)
        val rows = result.wantedRows.associateBy { it.trackId }
        assertEquals("pending", rows.getValue("trk_MISSING00004").state)
        assertTrue("\"http\"" in rows.getValue("trk_MISSING00004").recipeJson)
        assertEquals("needs_manual", rows.getValue("trk_MISSING20006").state)
        assertTrue("\"soulseek\"" in rows.getValue("trk_MISSING20006").recipeJson)
        // No leftover tmp files.
        assertTrue(Files.list(playlistDir).use { s -> s.noneMatch { it.fileName.toString().endsWith(".tmp") } })
    }
    @Test
    fun manifestFallbackNoSizeUses3000msToleranceAndUniqueMatch() {
        val root = Files.createTempDirectory("spotik-scan-fallback")
        val now = fixedNow
        // No size_bytes in manifest, duration difference exactly +3000ms -> matches.
        val lib1 = root.resolve("lib1")
        TestAudio.flac(lib1.resolve("Artist/Album/tol.flac"), isrc = null, title = "Tolerance", artist = "Artist", album = "Album", durationMs = 5000)
        val known1 = Track(
            id = "trk_MANIFEST000001", isrc = null, title = "Tolerance", artists = listOf("Artist"),
            album = "Album", durationMs = 2000, sizeBytes = null, deleted = false,
            updatedAt = Hlc.format(now), updatedBy = "catalog",
        )
        SqliteSpotikStore(root.resolve("db1.sqlite")).use { store ->
            store.saveMaterialized(listOf(known1), emptyList(), 1L)
            SpotikScanner(lib1, root.resolve("trash1"), { now }).scanAndApply(store, "dev", HlcClock { now })
            val row = store.loadLocalTracks().getValue("Artist/Album/tol.flac")
            assertEquals("trk_MANIFEST000001", row.trackId)
            assertTrue(store.pendingOutbox().single().payload.containsKey("update"))
        }
        // +3001ms -> outside tolerance -> deterministic ULID.
        val lib2 = root.resolve("lib2")
        TestAudio.flac(lib2.resolve("Artist/Album/tol.flac"), isrc = null, title = "Tolerance", artist = "Artist", album = "Album", durationMs = 5001)
        val known2 = known1.copy(id = "trk_MANIFEST000002")
        SqliteSpotikStore(root.resolve("db2.sqlite")).use { store ->
            store.saveMaterialized(listOf(known2), emptyList(), 1L)
            SpotikScanner(lib2, root.resolve("trash2"), { now }).scanAndApply(store, "dev", HlcClock { now })
            val row = store.loadLocalTracks().getValue("Artist/Album/tol.flac")
            assertEquals(AudioMetadataParser.deterministicUlid(row.sha256!!), row.trackId)
            assertTrue(row.trackId != "trk_MANIFEST000002")
        }
        // Known size mismatch rejects the candidate.
        val lib3 = root.resolve("lib3")
        val f3 = TestAudio.flac(lib3.resolve("Artist/Album/tol.flac"), isrc = null, title = "Tolerance", artist = "Artist", album = "Album", durationMs = 2000)
        val known3 = Track(
            id = "trk_MANIFEST000003", isrc = null, title = "Tolerance", artists = listOf("Artist"),
            album = "Album", durationMs = 2000, sizeBytes = Files.size(f3) + 1, deleted = false,
            updatedAt = Hlc.format(now), updatedBy = "catalog",
        )
        SqliteSpotikStore(root.resolve("db3.sqlite")).use { store ->
            store.saveMaterialized(listOf(known3), emptyList(), 1L)
            SpotikScanner(lib3, root.resolve("trash3"), { now }).scanAndApply(store, "dev", HlcClock { now })
            val row = store.loadLocalTracks().getValue("Artist/Album/tol.flac")
            assertTrue(row.trackId != "trk_MANIFEST000003")
            assertTrue(row.trackId.startsWith("trk_"))
        }
        // Ambiguous: two identical manifest candidates -> unique match required -> ULID.
        val lib4 = root.resolve("lib4")
        TestAudio.flac(lib4.resolve("Artist/Album/tol.flac"), isrc = null, title = "Tolerance", artist = "Artist", album = "Album", durationMs = 2000)
        val known4 = known2.copy(id = "trk_MANIFEST000004", durationMs = 2000)
        val known5 = known2.copy(id = "trk_MANIFEST000005", durationMs = 2000)
        SqliteSpotikStore(root.resolve("db4.sqlite")).use { store ->
            store.saveMaterialized(listOf(known4, known5), emptyList(), 1L)
            SpotikScanner(lib4, root.resolve("trash4"), { now }).scanAndApply(store, "dev", HlcClock { now })
            val row = store.loadLocalTracks().getValue("Artist/Album/tol.flac")
            assertFalse(row.trackId == "trk_MANIFEST000004" || row.trackId == "trk_MANIFEST000005")
            assertTrue(Regex("^trk_[0-9A-HJKMNP-TV-Z]{26}$").matches(row.trackId), row.trackId)
        }
    }

    @Test
    fun repeatedOfflineScanRefreshesPendingAddAndUpdateWithSameOpIdAndNewHlc() {
        val root = Files.createTempDirectory("spotik-scan-offline-refresh")
        val lib = root.resolve("lib")
        var now = fixedNow
        val file = TestAudio.flac(lib.resolve("A/offline.flac"), isrc = "OFF123456789", title = "Offline One", durationMs = 2000)
        SqliteSpotikStore(root.resolve("add.sqlite")).use { store ->
            val clock = HlcClock { now }
            val scanner = SpotikScanner(lib, root.resolve("trash"), { now })
            scanner.scanAndApply(store, "dev", clock)
            val first = store.pendingOutbox().single()
            assertEquals("add", SpotikScanner.actionOf(first.payload))
            assertEquals("Offline One", first.payload["add"]!!.jsonObject["title"]!!.jsonPrimitive.content)

            now += 2000
            TestAudio.flac(file, isrc = "OFF123456789", title = "Offline Updated", durationMs = 3500)
            Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(now))
            scanner.scanAndApply(store, "dev", clock)
            val second = store.pendingOutbox().single()
            assertEquals(first.opId, second.opId, "pending add must keep its op_id")
            assertTrue(second.ts > first.ts, "pending add must get a newer HLC")
            assertEquals("Offline Updated", second.payload["add"]!!.jsonObject["title"]!!.jsonPrimitive.content)
            assertEquals(3500L, second.payload["add"]!!.jsonObject["duration_ms"]!!.jsonPrimitive.content.toLong())
            assertEquals(sha256(file), second.payload["add"]!!.jsonObject["sha256"]!!.jsonPrimitive.content)
            assertEquals("local", second.payload["add"]!!.jsonObject["source"]!!.jsonObject["type"]!!.jsonPrimitive.content)
            assertEquals(1, store.pendingOutboxCount())

            // Unchanged rescan is a cache hit: same single pending add, no new op/HLC.
            now += 1000
            val rescan = scanner.scanAndApply(store, "dev", clock)
            assertEquals(1, rescan.stats.cacheHits)
            val third = store.pendingOutbox().single()
            assertEquals(second.opId, third.opId)
            assertEquals(second.ts, third.ts)
            assertEquals(1, store.pendingOutboxCount())
        }
        val lib2 = root.resolve("lib2")
        val file2 = TestAudio.flac(
            lib2.resolve("A/upd.flac"), isrc = "UPD123456789", title = "Update Song",
            artist = "Artist", album = "Album", durationMs = 1000,
        )
        val originalSize = Files.size(file2)
        val originalSha = sha256(file2)
        val originalMtime = Files.getLastModifiedTime(file2)
        val known = Track(
            id = "trk_UPD123456789", isrc = "UPD123456789", title = "Update Song", artists = listOf("Artist"),
            album = "Album", path = "A/upd.flac", format = "flac", sizeBytes = originalSize,
            sha256 = originalSha, durationMs = 1000, deleted = false,
            updatedAt = Hlc.format(fixedNow), updatedBy = "catalog",
        )
        SqliteSpotikStore(root.resolve("upd.sqlite")).use { store ->
            store.saveMaterialized(listOf(known), emptyList(), 1L)
            var now2 = fixedNow
            var fileMtime = originalMtime.toMillis()
            val clock = HlcClock { now2 }
            val scanner = SpotikScanner(lib2, root.resolve("trash2"), { now2 })
            // Baseline: file matches server metadata -> no update.
            scanner.scanAndApply(store, "dev", clock)
            assertEquals(0, store.pendingOutboxCount())

            // Local file diverges (tags/size/mtime/duration) -> pending update.
            now2 += 1000
            fileMtime += 5000
            TestAudio.flac(
                file2, isrc = "UPD123456789", title = "Changed Update Song",
                artist = "Artist", album = "Album", durationMs = 4200,
            )
            Files.setLastModifiedTime(file2, java.nio.file.attribute.FileTime.fromMillis(fileMtime))
            scanner.scanAndApply(store, "dev", clock)
            val first = store.pendingOutbox().single()
            assertEquals("update", SpotikScanner.actionOf(first.payload))
            assertEquals(4200L, first.payload["update"]!!.jsonObject["duration_ms"]!!.jsonPrimitive.content.toLong())

            // Another content change while the update is still unsent coalesces into the same op_id.
            now2 += 1000
            fileMtime += 5000
            TestAudio.flac(
                file2, isrc = "UPD123456789", title = "Changed Update Song",
                artist = "Artist", album = "Album", durationMs = 3500,
            )
            Files.setLastModifiedTime(file2, java.nio.file.attribute.FileTime.fromMillis(fileMtime))
            scanner.scanAndApply(store, "dev", clock)
            val second = store.pendingOutbox().single()
            assertEquals(first.opId, second.opId, "unsent pending update may keep its op_id")
            assertTrue(second.ts > first.ts)
            assertEquals(3500L, second.payload["update"]!!.jsonObject["duration_ms"]!!.jsonPrimitive.content.toLong())
            assertEquals(sha256(file2), second.payload["update"]!!.jsonObject["sha256"]!!.jsonPrimitive.content)
            assertEquals(1, store.pendingOutboxCount())

            // Cache-hit rescan with identical payload must not advance the HLC or rewrite the op.
            now2 += 1000
            val cacheScan = scanner.scanAndApply(store, "dev", clock)
            assertEquals(1, cacheScan.stats.cacheHits)
            val third = store.pendingOutbox().single()
            assertEquals(second.opId, third.opId)
            assertEquals(second.ts, third.ts, "unchanged payload must not advance the HLC")
            assertEquals(second.payload, third.payload)
            assertEquals(1, store.pendingOutboxCount())

            // Real return to the known server state (original tags/size/hash/mtime/duration):
            // the stale pending update is canceled, not refreshed.
            now2 += 1000
            TestAudio.flac(
                file2, isrc = "UPD123456789", title = "Update Song",
                artist = "Artist", album = "Album", durationMs = 1000,
            )
            assertEquals(originalSize, Files.size(file2))
            assertEquals(originalSha, sha256(file2))
            Files.setLastModifiedTime(file2, originalMtime)
            val restoredScan = scanner.scanAndApply(store, "dev", clock)
            assertEquals(0, restoredScan.stats.cacheHits)
            assertEquals(0, store.pendingOutboxCount(), "stale pending update must be removed after returning to known metadata")
            assertEquals(1000L, store.loadLocalTracks().getValue("A/upd.flac").durationMs)
        }
    }

    @Test
    fun trashRejectsTraversalAndDropsLocalRowsForMissingTombstoneFiles() {
        val root = Files.createTempDirectory("spotik-trash-fixes")
        val lib = root.resolve("lib")
        val trash = root.resolve("data/trash")
        val file = TestAudio.flac(lib.resolve("A/song.flac"), isrc = "TRS123456789", title = "Track")
        val manager = TrashManager(lib, trash, {})
        assertNull(manager.moveToTrash("../escape", "A/song.flac", fixedNow))
        assertNull(manager.moveToTrash("trk_BAD/../../escape", "A/song.flac", fixedNow))
        assertTrue(Files.isRegularFile(file), "invalid track id must not move the file")
        assertFalse(Files.exists(root.resolve("data/escape")))
        assertFalse(Files.exists(trash.resolveSibling("escape")))

        // Tombstone whose local file is already gone: stale local_tracks row is removed.
        SqliteSpotikStore(root.resolve("db.sqlite")).use { store ->
            val deleted = Track(
                id = "trk_TRS123456789", isrc = "TRS123456789", title = "Track", path = "A/missing.flac",
                deleted = true, deletedAt = Hlc.format(fixedNow), updatedAt = Hlc.format(fixedNow), updatedBy = "phone",
            )
            store.saveMaterialized(listOf(deleted), emptyList(), 1L)
            store.upsertLocalTrack(LocalTrackRow("A/missing.flac", deleted.id, lib.resolve("A/missing.flac").toString(), 10, 1, "aa", "flac", 1000, null, Hlc.format(fixedNow)))
            manager.applyTombstones(store, fixedNow)
            assertTrue(store.loadLocalTracks().isEmpty(), "missing tombstone file must drop local row")
            assertTrue(store.loadTrash().isEmpty())
            assertNull(store.getMeta("last_error"))
        }

        // Existing file that cannot be moved (read-only directory): keep local row + last_error.
        val lockedDir = lib.resolve("locked")
        Files.createDirectories(lockedDir)
        val lockedFile = TestAudio.flac(lockedDir.resolve("locked.flac"), isrc = "LCK123456789", title = "Locked")
        Files.setPosixFilePermissions(lockedDir, java.nio.file.attribute.PosixFilePermissions.fromString("r-xr-xr-x"))
        try {
            SqliteSpotikStore(root.resolve("db2.sqlite")).use { store ->
                val deleted = Track(
                    id = "trk_LCK123456789", isrc = "LCK123456789", title = "Locked", path = "locked/locked.flac",
                    deleted = true, deletedAt = Hlc.format(fixedNow), updatedAt = Hlc.format(fixedNow), updatedBy = "phone",
                )
                store.saveMaterialized(listOf(deleted), emptyList(), 1L)
                store.upsertLocalTrack(LocalTrackRow("locked/locked.flac", deleted.id, lockedFile.toString(), Files.size(lockedFile), 1, "aa", "flac", 1000, null, Hlc.format(fixedNow)))
                manager.applyTombstones(store, fixedNow)
                if (Files.exists(lockedFile)) {
                    assertEquals(1, store.loadLocalTracks().size, "failed move must keep local row")
                    assertNotNull(store.getMeta("last_error"))
                    assertTrue("trash_move_failed" in store.getMeta("last_error")!!)
                    assertTrue(store.loadTrash().isEmpty())
                } else {
                    // Running as root can bypass directory permissions; accept the successful move.
                    assertTrue(store.loadLocalTracks().isEmpty())
                    assertEquals(1, store.loadTrash().size)
                }
            }
        } finally {
            Files.setPosixFilePermissions(lockedDir, java.nio.file.attribute.PosixFilePermissions.fromString("rwxr-xr-x"))
        }
    }

    @Test
    fun playlistWritesAreSkippedWhenBytesUnchanged() {
        val root = Files.createTempDirectory("spotik-m3u-mtime")
        val lib = root.resolve("lib")
        val playlistDir = lib.resolve(".ponify/playlists")
        val wantedFile = root.resolve("data/ponify/playlists/wanted.json")
        val f1 = TestAudio.flac(lib.resolve("A/one.flac"), isrc = "MTM100000001", title = "One", artist = "Artist A")
        val tracks = listOf(
            Track(id = "trk_MTM100000001", isrc = "MTM100000001", title = "One", artists = listOf("Artist A"), path = "A/one.flac", durationMs = 1000, contexts = listOf("liked"), addedAt = "2026-01-01T00:00:00Z", deleted = false, updatedAt = Hlc.format(fixedNow), updatedBy = "x"),
        )
        val first = SpotikPlaylistWriter.generate(tracks, lib, playlistDir, wantedFile)
        val old = java.nio.file.attribute.FileTime.fromMillis(1_700_000_000_000L)
        for (f in first.files + listOf(wantedFile)) Files.setLastModifiedTime(f, old)
        SpotikPlaylistWriter.generate(tracks, lib, playlistDir, wantedFile)
        for (f in first.files + listOf(wantedFile)) assertEquals(old.toMillis(), Files.getLastModifiedTime(f).toMillis(), "unchanged $f must not be rewritten")

        val changed = tracks.map { it.copy(title = "One Changed") }
        SpotikPlaylistWriter.generate(changed, lib, playlistDir, wantedFile)
        val newest = playlistDir.resolve("liked_newest.m3u8")
        assertTrue("One Changed" in Files.readString(newest))
        assertTrue(Files.getLastModifiedTime(newest).toMillis() != old.toMillis(), "changed playlist must be rewritten")
        assertEquals(old.toMillis(), Files.getLastModifiedTime(wantedFile).toMillis(), "unchanged wanted.json stays untouched")
        assertTrue(Files.isRegularFile(f1))
    }

}
