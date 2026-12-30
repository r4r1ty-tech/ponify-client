package com.varuna.rustify.spotik.core

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AudioLyricsParseTest {
    private fun parse(path: java.nio.file.Path): AudioTags = AudioMetadataParser.read(path)

    @Test
    fun parsesLyricsAndLabelFromFlacAndOpus() {
        val dir = Files.createTempDirectory("spotik-lyrics-vorbis")
        val lyrics = "[00:01.00]Первая строка\n[00:05.00]Second line\n\nТретья строка"
        val flac = TestAudio.flac(dir.resolve("a.flac"), isrc = "USABC1234567", title = "T", artist = "A", label = "Test Label", lyrics = lyrics)
        val ft = parse(flac)
        assertEquals(lyrics, ft.lyrics)
        assertEquals("Test Label", ft.label)
        assertEquals("USABC1234567", ft.isrc)
        assertEquals("T", ft.title)
        assertEquals(listOf("A"), ft.artists)
        assertEquals("Test Album", ft.album)

        val opus = TestAudio.opus(dir.resolve("a.opus"), isrc = "USXYZ1234567", title = "OT", artist = "OA", label = "Opus Label", lyrics = "line1\nline2")
        val ot = parse(opus)
        assertEquals("line1\nline2", ot.lyrics)
        assertEquals("Opus Label", ot.label)
        assertEquals("USXYZ1234567", ot.isrc)
        assertEquals("OT", ot.title)
        assertEquals("OA", ot.artists.first())
        assertEquals("Opus Album", ot.album)
    }

    @Test
    fun parsesId3UsltAndTxxxLyricsAndTpubLabel() {
        val dir = Files.createTempDirectory("spotik-lyrics-id3")
        val lyrics = "[00:01.00]Первая строка\nSecond line"
        val uslt = TestAudio.mp3(dir.resolve("uslt.mp3"), isrc = "TSTMP3000001", title = "MP3", artist = "Artist", label = "MP3 Label", lyrics = lyrics)
        val ut = parse(uslt)
        assertEquals(lyrics, ut.lyrics)
        assertEquals("MP3 Label", ut.label)
        assertEquals("TSTMP3000001", ut.isrc)
        assertEquals("MP3", ut.title)
        assertEquals(listOf("Artist"), ut.artists)

        // ffmpeg для MP3 пишет TXXX с описанием USLT (заглавные) и текстом в UTF-8.
        val txxxUslt = TestAudio.mp3(
            dir.resolve("txxx-uslt.mp3"), isrc = null, lyrics = "ffmpeg line1\nline2",
            lyricsAsTxxx = true, lyricsTxxxDescription = "USLT",
        )
        assertEquals("ffmpeg line1\nline2", parse(txxxUslt).lyrics)

        val txxxLower = TestAudio.mp3(
            dir.resolve("txxx-lower.mp3"), isrc = null, lyrics = "lower line",
            lyricsAsTxxx = true, lyricsTxxxDescription = "lyrics",
        )
        assertEquals("lower line", parse(txxxLower).lyrics)

        val txxxUnsynced = TestAudio.mp3(
            dir.resolve("txxx-unsynced.mp3"), isrc = null, lyrics = "unsynced line",
            lyricsAsTxxx = true, lyricsTxxxDescription = "UNSYNCEDLYRICS",
        )
        assertEquals("unsynced line", parse(txxxUnsynced).lyrics)

        val txxxOther = TestAudio.mp3(
            dir.resolve("txxx-other.mp3"), isrc = null, lyrics = "other line",
            lyricsAsTxxx = true, lyricsTxxxDescription = "OTHER",
        )
        assertNull(parse(txxxOther).lyrics)
    }

    @Test
    fun scannerAddsLyricsAndLabelToOutboxFields() {
        val dir = Files.createTempDirectory("spotik-lyrics-scan")
        val lib = dir.resolve("lib")
        val trash = dir.resolve("trash")
        val db = dir.resolve("ponify.sqlite")
        TestAudio.flac(
            lib.resolve("Artist/Album/01 - Track.flac"), isrc = "TSTLYR123456",
            title = "Track", artist = "Artist", label = "Label X", lyrics = "line1\nline2",
        )
        SqliteSpotikStore(db).use { store ->
            val scanner = SpotikScanner(lib, trash, { 1_800_000_000_000L })
            val result = scanner.scanAndApply(store, "linux-a", HlcClock { 1_800_000_000_000L })
            assertEquals(1, result.stats.adds, "warnings=${result.warnings}")
            val add = store.pendingOutbox().single().payload["add"]!!.jsonObject
            assertEquals("line1\nline2", add["lyrics"]!!.jsonPrimitive.content)
            assertEquals("Label X", add["label"]!!.jsonPrimitive.content)
        }
    }

    @Test
    fun reducerCarriesArtworkUrlAndLyricsThroughAddUpdateAndClear() {
        val ts = "2026-12-30T10:00:00.000Z"
        val add = StoredOp(
            seq = 1, opId = "op-1", deviceId = "dev", trackId = "trk_A", ts = ts,
            set = buildJsonObject {
                put("add", buildJsonObject {
                    put("title", "T")
                    put("artists", kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive("A"))))
                    put("artwork_url", "https://cdn.example/cover.jpg")
                    put("lyrics", "line1\nline2")
                })
            },
        )
        val withFields = Reducer.reduce(listOf(add)).tracks.single()
        assertEquals("https://cdn.example/cover.jpg", withFields.artworkUrl)
        assertEquals("line1\nline2", withFields.lyrics)

        val clear = StoredOp(
            seq = 2, opId = "op-2", deviceId = "dev", trackId = "trk_A", ts = "2026-12-30T10:00:01.000Z",
            set = buildJsonObject {
                put("update", buildJsonObject {
                    put("artwork_url", kotlinx.serialization.json.JsonNull)
                    put("lyrics", kotlinx.serialization.json.JsonNull)
                })
            },
        )
        val cleared = Reducer.reduce(listOf(add, clear)).tracks.single()
        assertNull(cleared.artworkUrl)
        assertNull(cleared.lyrics)

        val update = StoredOp(
            seq = 3, opId = "op-3", deviceId = "dev", trackId = "trk_A", ts = "2026-12-30T10:00:02.000Z",
            set = buildJsonObject {
                put("update", buildJsonObject {
                    put("artwork_url", "https://cdn.example/new.png")
                    put("lyrics", "[00:01.00]new")
                })
            },
        )
        val updated = Reducer.reduce(listOf(add, clear, update)).tracks.single()
        assertEquals("https://cdn.example/new.png", updated.artworkUrl)
        assertEquals("[00:01.00]new", updated.lyrics)
        assertNotNull(updated.id)
        assertTrue(updated.title == "T")
    }

    private fun ffmpegPath(): String? {
        val out = runCatching {
            ProcessBuilder("sh", "-c", "command -v ffmpeg").redirectErrorStream(true).start()
                .inputStream.bufferedReader().readText().trim()
        }.getOrNull()
        return out?.takeIf { it.isNotEmpty() && java.io.File(it).canExecute() }
    }

    private fun escMeta(s: String): String {
        val norm = s.replace("\r\n", "\n").replace("\r", "\n")
        val out = StringBuilder()
        for (c in norm) {
            when (c) {
                '\\', '=', ';', '#' -> out.append('\\').append(c)
                '\n' -> out.append("\\\n")
                else -> out.append(c)
            }
        }
        return out.toString()
    }

    private fun runFfmpeg(ffmpeg: String, args: List<String>, cwd: java.io.File) {
        val p = ProcessBuilder(listOf(ffmpeg) + args).directory(cwd).redirectErrorStream(true).start()
        val text = p.inputStream.bufferedReader().readText()
        val code = p.waitFor()
        if (code != 0) error("ffmpeg $args failed ($code): $text")
    }

    @Test
    fun parsesRealFfmpegTaggedFilesLikeTagwriter() {
        val ffmpeg = ffmpegPath() ?: return
        val dir = Files.createTempDirectory("spotik-real-ffmpeg")
        val lyrics = "[00:01.00]Первая строка\n[00:05.00]Second line\n\nТретья строка"
        data class Case(val ext: String, val encoder: String, val withCover: Boolean, val mp3: Boolean)
        val cases = listOf(
            Case("flac", "flac", true, false),
            Case("opus", "libopus", false, false),
            Case("mp3", "libmp3lame", true, true),
        )
        for (tc in cases) {
            val inFile = dir.resolve("in.${tc.ext}").toFile()
            val genArgs = mutableListOf("-y", "-hide_banner", "-loglevel", "error", "-f", "lavfi", "-i", "sine=frequency=440:duration=0.5", "-c:a", tc.encoder)
            if (tc.mp3) { genArgs += listOf("-b:a", "128k") }
            genArgs += inFile.path
            runFfmpeg(ffmpeg, genArgs, dir.toFile())
            val coverFile = dir.resolve("cover.jpg").toFile()
            if (!coverFile.exists()) {
                runFfmpeg(ffmpeg, listOf("-y", "-hide_banner", "-loglevel", "error", "-f", "lavfi", "-i", "color=c=red:s=32x32:d=1", "-frames:v", "1", coverFile.path), dir.toFile())
            }
            val metaLines = mutableListOf(
                "title=Но уже",
                "artist=LILDRUGHILL, Guest",
                "album=glow",
                "album_artist=LILDRUGHILL",
                "track=3",
                "disc=1",
                "date=2024-05-01",
                "label=Test Label",
                "lyrics=" + escMeta(lyrics),
            )
            if (tc.mp3) {
                metaLines += listOf("publisher=Test Label", "TSRC=RUUM72100689", "ISRC=RUUM72100689")
            } else {
                metaLines += "ISRC=RUUM72100689"
            }
            val metaFile = dir.resolve("meta-${tc.ext}.ffmeta").toFile()
            metaFile.writeText(metaLines.joinToString("\n") + "\n")
            val outFile = dir.resolve("out.${tc.ext}").toFile()
            val tagArgs = mutableListOf("-y", "-hide_banner", "-loglevel", "error", "-i", inFile.path)
            var metaIndex = 1
            if (tc.withCover) {
                tagArgs += listOf("-i", coverFile.path)
                metaIndex = 2
            }
            tagArgs += listOf("-f", "ffmetadata", "-i", metaFile.path, "-map", "0:a")
            if (tc.withCover) tagArgs += listOf("-map", "1:v:0")
            tagArgs += listOf("-map_metadata", metaIndex.toString(), "-map_chapters", "-1", "-c", "copy")
            if (tc.withCover) tagArgs += listOf("-disposition:v:0", "attached_pic")
            tagArgs += outFile.path
            runFfmpeg(ffmpeg, tagArgs, dir.toFile())
            val tags = AudioMetadataParser.read(outFile.toPath())
            assertEquals("Но уже", tags.title, tc.ext)
            assertEquals(listOf("LILDRUGHILL, Guest"), tags.artists, tc.ext)
            assertEquals("glow", tags.album, tc.ext)
            assertEquals("LILDRUGHILL", tags.albumArtist, tc.ext)
            assertEquals("RUUM72100689", tags.isrc, tc.ext)
            assertEquals(3L, tags.trackNo, tc.ext)
            assertEquals(1L, tags.discNo, tc.ext)
            assertEquals("2024-05-01", tags.releaseDate, tc.ext)
            assertEquals("Test Label", tags.label, tc.ext)
            assertEquals(lyrics, tags.lyrics, tc.ext)
            assertEquals(tc.ext, tags.format)
        }
    }

    @Test
    fun parsesRealTagwriterArtifactsWhenProvided() {
        val dir = System.getenv("PONIFY_SMOKE_ARTIFACTS")?.takeIf { it.isNotBlank() } ?: return
        val lyrics = "[00:01.00]Первая строка\n[00:05.00]Second line; = # \\ test\n\nТретья строка"
        for (ext in listOf("flac", "opus", "mp3")) {
            val file = java.nio.file.Path.of(dir, "tagged-$ext.$ext")
            if (!Files.isRegularFile(file)) continue
            val tags = AudioMetadataParser.read(file)
            assertEquals("Но уже", tags.title, ext)
            assertEquals(listOf("LILDRUGHILL, Guest"), tags.artists, ext)
            assertEquals("glow", tags.album, ext)
            assertEquals("LILDRUGHILL", tags.albumArtist, ext)
            assertEquals("RUUM72100689", tags.isrc, ext)
            assertEquals(3L, tags.trackNo, ext)
            assertEquals(1L, tags.discNo, ext)
            assertEquals("2024-05-01", tags.releaseDate, ext)
            assertEquals("Test Label", tags.label, ext)
            assertEquals(lyrics, tags.lyrics, ext)
        }
    }
}

class ScannerLyricsAndLabelTest {
    private fun parse(path: java.nio.file.Path): AudioTags = AudioMetadataParser.read(path)
    private val fixedNow = 1_800_000_000_000L

    private fun promote(store: SqliteSpotikStore, now: Long = fixedNow): Snapshot {
        val pending = store.pendingOutbox()
        if (pending.isEmpty()) return Snapshot(store.cursor, store.loadTracks())
        val state = ReducerState.fromSnapshot(Snapshot(store.cursor, store.loadTracks()), store.fieldClocks())
        var seq = store.cursor
        val stored = pending.map { row ->
            seq += 1
            StoredOp(seq, row.opId, "linux-a", row.trackId, row.ts, row.payload)
        }
        state.applyAll(stored)
        val snap = state.snapshot()
        store.saveState(snap.tracks, state.fieldClocks(), seq)
        store.markOutboxAcked(pending.map { it.opId }, Hlc.format(now))
        return snap
    }

    @Test
    fun cleanLyricsFiltersIsoControlsAndTruncatesUtf8WithoutSplittingSurrogates() {
        assertEquals("abcde\n\r\tf", SpotikScanner.cleanLyrics("a\u0000b\u007fc\u0085d\u009fe\n\r\tf"))
        assertNull(SpotikScanner.cleanLyrics("\u0000\u0085\u007f"))
        assertNull(SpotikScanner.cleanLyrics("   \n\t "))

        val exact = "a".repeat(65532) + "\uD83D\uDE00" // 65536 UTF-8 байт
        assertEquals(exact, SpotikScanner.cleanLyrics(exact))
        val over = "a".repeat(65533) + "\uD83D\uDE00" // 65537 байт
        val truncated = SpotikScanner.cleanLyrics(over)!!
        assertEquals(65533, truncated.encodeToByteArray().size)
        assertTrue(!truncated.endsWith("\uD83D") && !truncated.endsWith("\uDE00"))

        val emojiExact = "\uD83D\uDE00".repeat(16384) // 65536 байт
        assertEquals(emojiExact, SpotikScanner.cleanLyrics(emojiExact))
        assertEquals(emojiExact, SpotikScanner.cleanLyrics(emojiExact + "a"))
        val twoByteExact = "я".repeat(32768) // 65536 байт
        assertEquals(twoByteExact, SpotikScanner.cleanLyrics(twoByteExact))
        val twoByteOver = SpotikScanner.cleanLyrics(twoByteExact + "я")!!
        assertEquals(65536, twoByteOver.encodeToByteArray().size)
        assertEquals(twoByteExact, twoByteOver)
    }

    @Test
    fun cleanLabelFiltersControlsAndTruncatesTo1000Utf8Bytes() {
        assertEquals("ABCD", SpotikScanner.cleanLabel("A\u0085B\u0000C\u007fD"))
        assertNull(SpotikScanner.cleanLabel("\u0000\u0085\u007f"))
        assertNull(SpotikScanner.cleanLabel("  "))
        val exact = "b".repeat(996) + "\uD83D\uDE00" // 1000 байт
        assertEquals(exact, SpotikScanner.cleanLabel(exact))
        val over = "b".repeat(997) + "\uD83D\uDE00" // 1001 байт
        val truncated = SpotikScanner.cleanLabel(over)!!
        assertEquals("b".repeat(997), truncated)
        assertEquals(997, truncated.encodeToByteArray().size)
        val multiline = SpotikScanner.cleanLabel("A\nB")!!
        assertEquals("A B", multiline)
    }

    @Test
    fun scannerCacheHitKeepsLyricsUpdateChangesAndClearsWhenRemoved() {
        val dir = Files.createTempDirectory("spotik-lyrics-update")
        val lib = dir.resolve("lib")
        val trash = dir.resolve("trash")
        val db = dir.resolve("ponify.sqlite")
        val file = lib.resolve("Artist/Album/01 - Track.flac")
        TestAudio.flac(
            file, isrc = "TSTLYR123456", title = "Track", artist = "Artist",
            label = "Label X", lyrics = "line1\nline2",
        )
        var now = fixedNow
        SqliteSpotikStore(db).use { store ->
            val scanner = SpotikScanner(lib, trash, { now })
            val clock = HlcClock { now }
            val first = scanner.scanAndApply(store, "linux-a", clock)
            assertEquals(1, first.stats.adds, "warnings=${first.warnings}")
            promote(store, now)
            val added = store.loadTracks().single()
            assertEquals("line1\nline2", added.lyrics)
            assertEquals("Label X", added.label)

            // Cache-hit (тот же size+mtime): теги не перечитываются и lyrics/label не затираются.
            val second = scanner.scanAndApply(store, "linux-a", clock)
            assertEquals(1, second.stats.cacheHits)
            assertEquals(0, second.stats.updates)
            assertTrue(store.pendingOutbox().isEmpty())
            assertEquals("line1\nline2", store.loadTracks().single().lyrics)
            assertEquals("Label X", store.loadTracks().single().label)

            // Изменённые lyrics/label → update с новыми значениями.
            now += 5000
            TestAudio.flac(
                file, isrc = "TSTLYR123456", title = "Track", artist = "Artist",
                label = "Label Y", lyrics = "new line",
            )
            Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(now))
            val third = scanner.scanAndApply(store, "linux-a", clock)
            assertEquals(1, third.stats.updates, "warnings=${third.warnings}")
            val upd = store.pendingOutbox().single().payload["update"]!!.jsonObject
            assertEquals("new line", upd["lyrics"]!!.jsonPrimitive.content)
            assertEquals("Label Y", upd["label"]!!.jsonPrimitive.content)
            promote(store, now)
            assertEquals("new line", store.loadTracks().single().lyrics)
            assertEquals("Label Y", store.loadTracks().single().label)

            // Удаление lyrics/label из файла НЕ затирает манифест-значения: поля отсутствуют.
            now += 5000
            TestAudio.flac(
                file, isrc = "TSTLYR123456", title = "Track", artist = "Artist",
                label = null, lyrics = null,
            )
            Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(now))
            val fourth = scanner.scanAndApply(store, "linux-a", clock)
            // Размер/хеш файла изменились, поэтому update есть, но без lyrics/label.
            assertEquals(1, fourth.stats.updates, "warnings=${fourth.warnings}")
            val changed = store.pendingOutbox().single().payload["update"]!!.jsonObject
            assertFalse("lyrics" in changed, changed.toString())
            assertFalse("synced_lyrics" in changed, changed.toString())
            assertFalse("label" in changed, changed.toString())
            assertTrue(changed.values.none { it is JsonNull }, changed.toString())
            promote(store, now)
            val kept = store.loadTracks().single()
            assertEquals("new line", kept.lyrics)
            assertEquals("Label Y", kept.label)

            // Повторный скан после cache-hit не шлёт пустых update.
            val fifth = scanner.scanAndApply(store, "linux-a", clock)
            assertEquals(0, fifth.stats.updates)
            assertTrue(store.pendingOutbox().isEmpty())
        }
    }
    @Test
    fun parsesSyncedLyricsFromVorbisId3AndLrcFallback() {
        val dir = Files.createTempDirectory("spotik-synced-lyrics")
        val lrc = "[00:01.00]Первая строка\n[00:05.00]Second line"
        val flac = TestAudio.flac(dir.resolve("s.flac"), isrc = "TSTSYN123456", title = "T", artist = "A", lyrics = "plain", syncedLyrics = lrc)
        val ft = parse(flac)
        assertEquals("plain", ft.lyrics)
        assertEquals(lrc, ft.syncedLyrics)

        // LRC in LYRICS/USLT is copied into syncedLyrics; plain lyrics stays as-is.
        val lrcOnly = TestAudio.flac(dir.resolve("lrc.flac"), isrc = "TSTSYN123457", title = "T2", artist = "A", lyrics = lrc)
        assertEquals(lrc, parse(lrcOnly).lyrics)
        assertEquals(lrc, parse(lrcOnly).syncedLyrics)

        val mp3 = TestAudio.mp3(dir.resolve("s.mp3"), isrc = "TSTSYN123458", lyrics = "plain", syncedLyrics = lrc)
        val mt = parse(mp3)
        assertEquals("plain", mt.lyrics)
        assertEquals(lrc, mt.syncedLyrics)

        val usltLrc = TestAudio.mp3(dir.resolve("u.mp3"), isrc = "TSTSYN123459", lyrics = lrc)
        assertEquals(lrc, parse(usltLrc).lyrics)
        assertEquals(lrc, parse(usltLrc).syncedLyrics)

        val plain = TestAudio.flac(dir.resolve("p.flac"), isrc = "TSTSYN123460", title = "P", artist = "A", lyrics = "just text")
        assertEquals("just text", parse(plain).lyrics)
        assertNull(parse(plain).syncedLyrics)
    }

    @Test
    fun scannerAndReducerCarrySyncedLyrics() {
        val ts = "2026-12-30T10:00:00.000Z"
        val add = StoredOp(
            seq = 1, opId = "op-1", deviceId = "dev", trackId = "trk_S",
            ts = ts,
            set = buildJsonObject {
                put("add", buildJsonObject {
                    put("title", "S")
                    put("artists", kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive("A"))))
                    put("lyrics", "plain")
                    put("synced_lyrics", "[00:01.00]one")
                })
            },
        )
        val added = Reducer.reduce(listOf(add)).tracks.single()
        assertEquals("plain", added.lyrics)
        assertEquals("[00:01.00]one", added.syncedLyrics)

        val clear = StoredOp(
            seq = 2, opId = "op-2", deviceId = "dev", trackId = "trk_S", ts = "2026-12-30T10:00:01.000Z",
            set = buildJsonObject { put("update", buildJsonObject { put("synced_lyrics", JsonNull) }) },
        )
        val cleared = Reducer.reduce(listOf(add, clear)).tracks.single()
        assertNull(cleared.syncedLyrics)
        assertEquals("plain", cleared.lyrics, "clearing synced_lyrics must not touch plain lyrics")

        // Updating another field must not erase synced_lyrics.
        val other = StoredOp(
            seq = 3, opId = "op-3", deviceId = "dev", trackId = "trk_S", ts = "2026-12-30T10:00:02.000Z",
            set = buildJsonObject { put("update", buildJsonObject { put("title", "New title") }) },
        )
        val kept = Reducer.reduce(listOf(add, other)).tracks.single()
        assertEquals("[00:01.00]one", kept.syncedLyrics)
        assertEquals("New title", kept.title)

        val dir = Files.createTempDirectory("spotik-synced-scan")
        val lib = dir.resolve("lib")
        val trash = dir.resolve("trash")
        val db = dir.resolve("ponify.sqlite")
        TestAudio.flac(
            lib.resolve("Artist/Album/01 - Track.flac"), isrc = "TSTLYR123457",
            title = "Track", artist = "Artist", lyrics = "plain", syncedLyrics = "[00:01.00]one\n[00:02.00]two",
        )
        SqliteSpotikStore(db).use { store ->
            val scanner = SpotikScanner(lib, trash, { 1_800_000_000_000L })
            val result = scanner.scanAndApply(store, "linux-a", HlcClock { 1_800_000_000_000L })
            assertEquals(1, result.stats.adds, "warnings=${result.warnings}")
            val addFields = store.pendingOutbox().single().payload["add"]!!.jsonObject
            assertEquals("plain", addFields["lyrics"]!!.jsonPrimitive.content)
            assertEquals("[00:01.00]one\n[00:02.00]two", addFields["synced_lyrics"]!!.jsonPrimitive.content)
            val saved = Track(id = "trk_TSTLYR123457", title = "Track", artists = listOf("Artist"), lyrics = "plain", syncedLyrics = "[00:01.00]one\n[00:02.00]two")
            store.saveMaterialized(listOf(saved), emptyList(), 1L)
            assertEquals("[00:01.00]one\n[00:02.00]two", store.loadTracks().single().syncedLyrics)
        }
    }

    @Test
    fun scannerNeverClearsManifestMetadataAndUpdatesSyncedOnlyWhenLrcPresent() {
        val dir = Files.createTempDirectory("spotik-synced-update-guard")
        val lib = dir.resolve("lib")
        val trash = dir.resolve("trash")
        val db = dir.resolve("ponify.sqlite")
        val rel = "Artist/Album/01 - Track.flac"
        val file = lib.resolve(rel)
        var now = fixedNow
        TestAudio.flac(
            file, isrc = "TSTMAN123456", title = "Track", artist = "Artist",
            label = null, lyrics = "local plain", syncedLyrics = null,
        )
        SqliteSpotikStore(db).use { store ->
            val original = Track(
                id = "trk_TSTMAN123456", isrc = "TSTMAN123456", title = "Track", artists = listOf("Artist"),
                path = rel, format = "flac", lyrics = "server plain",
                syncedLyrics = "[00:01.00]server sync", label = "Server Label",
            )
            store.saveMaterialized(listOf(original), emptyList(), cursor = 1L)
            val scanner = SpotikScanner(lib, trash, { now })
            val clock = HlcClock { now }

            // Файл без synced/label тегов: ключи не попадают в update, значения в БД целы.
            val first = scanner.scanAndApply(store, "linux-a", clock)
            val upd = store.pendingOutbox().single().payload["update"]!!.jsonObject
            assertEquals("local plain", upd["lyrics"]!!.jsonPrimitive.content)
            assertFalse("synced_lyrics" in upd, upd.toString())
            assertFalse("label" in upd, upd.toString())
            assertTrue(upd.values.none { it is JsonNull }, upd.toString())
            promote(store, now)
            var current = store.loadTracks().single()
            assertEquals("[00:01.00]server sync", current.syncedLyrics)
            assertEquals("Server Label", current.label)
            assertEquals("local plain", current.lyrics)

            // Cache-hit сразу после скана: теги не перечитываются, synced_lyrics не трогается.
            val cacheHit = scanner.scanAndApply(store, "linux-a", clock)
            assertEquals(1, cacheHit.stats.cacheHits)
            assertEquals(0, cacheHit.stats.updates)
            assertTrue(store.pendingOutbox().isEmpty())

            // Файл с LRC-тегом: synced_lyrics обновляется непустым значением.
            now += 5000
            val lrc = "[00:02.00]new sync\n[00:04.00]line"
            TestAudio.flac(
                file, isrc = "TSTMAN123456", title = "Track", artist = "Artist",
                label = null, lyrics = lrc, syncedLyrics = null,
            )
            Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(now))
            val second = scanner.scanAndApply(store, "linux-a", clock)
            assertEquals(1, second.stats.updates, "warnings=${second.warnings}")
            val upd2 = store.pendingOutbox().single().payload["update"]!!.jsonObject
            assertEquals(lrc, upd2["synced_lyrics"]!!.jsonPrimitive.content)
            assertEquals(lrc, upd2["lyrics"]!!.jsonPrimitive.content)
            promote(store, now)
            current = store.loadTracks().single()
            assertEquals(lrc, current.syncedLyrics)
            assertEquals("Server Label", current.label)

            // Восстановленный локальный файл (нет local_tracks) без тега не очищает synced_lyrics.
            store.deleteLocalTrack(rel)
            now += 5000
            TestAudio.flac(
                file, isrc = "TSTMAN123456", title = "Track", artist = "Artist",
                label = null, lyrics = "plain only", syncedLyrics = null,
            )
            Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(now))
            val restored = scanner.scanAndApply(store, "linux-a", clock)
            val upd3 = store.pendingOutbox().singleOrNull()?.payload?.get("update")?.jsonObject
            assertTrue(upd3 == null || "synced_lyrics" !in upd3, upd3.toString())
            assertTrue(upd3 == null || "label" !in upd3, upd3.toString())
            if (upd3 != null) promote(store, now)
            current = store.loadTracks().single()
            assertEquals(lrc, current.syncedLyrics)
            assertEquals("Server Label", current.label)

            // Новый локальный файл без тегов: add не содержит null-полей lyrics/synced_lyrics/label.
            val fresh = lib.resolve("Fresh/Album/02 - Fresh.flac")
            TestAudio.flac(fresh, isrc = "TSTNEW123456", title = "Fresh", artist = "Fresh Artist", label = null, lyrics = null)
            val third = scanner.scanAndApply(store, "linux-a", clock)
            assertEquals(1, third.stats.adds, "warnings=${third.warnings}")
            val add = store.pendingOutbox().single().payload["add"]!!.jsonObject
            assertFalse("lyrics" in add, add.toString())
            assertFalse("synced_lyrics" in add, add.toString())
            assertFalse("label" in add, add.toString())
            assertTrue(add.values.none { it is JsonNull }, add.toString())
        }
    }

}
