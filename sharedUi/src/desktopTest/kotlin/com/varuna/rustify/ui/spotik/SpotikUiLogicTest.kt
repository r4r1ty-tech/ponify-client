package com.varuna.rustify.ui.spotik

import com.varuna.rustify.Screen
import com.varuna.rustify.platform.MemoryStore
import com.varuna.rustify.bridge.LyricLine
import com.varuna.rustify.bridge.LyricsResult
import com.varuna.rustify.bridge.TrackRef
import com.varuna.rustify.player.RepeatMode
import com.varuna.rustify.player.toggledShuffle
import com.varuna.rustify.ui.SpotikUiPolicy
import com.varuna.rustify.ui.theme.Look
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpotikUiLogicTest {
    private fun track(
        id: String,
        title: String,
        liked: Boolean = true,
        added: String? = null,
        top: Long? = null,
        album: String? = null,
        artworkUrl: String? = null,
        artists: List<String> = listOf("Artist $id"),
        albumKey: String? = album,
    ) = PonifyTrackInfo(
        id = id, title = title, artists = artists, album = album, albumKey = albumKey,
        addedAt = added, topRank = top, contexts = if (liked) listOf("liked") else emptyList(),
        relPath = null, localPath = null, durationMs = 1000, onDevice = true, isLiked = liked,
        artworkUrl = artworkUrl,
    )

    @Test
    fun likedFiltersOnlyLikedAndSortsAllModes() {
        val items = listOf(
            track("1", "Beta", added = "2026-01-02T00:00:00Z", top = 5),
            track("2", "Alpha", added = "2026-01-01T00:00:00Z", top = null),
            track("3", "Gamma", liked = false),
            track("4", "Delta", added = "2026-01-03T00:00:00Z", top = 1, album = "Recap"),
        )
        assertEquals(listOf("Delta", "Beta", "Alpha"), filterAndSortLiked(items, "", PonifyLikedSort.NEWEST).map { it.title })
        assertEquals(listOf("Alpha", "Beta", "Delta"), filterAndSortLiked(items, "", PonifyLikedSort.OLDEST).map { it.title })
        assertEquals(listOf("Delta", "Beta", "Alpha"), filterAndSortLiked(items, "", PonifyLikedSort.TOP).map { it.title })
        assertEquals(listOf("Alpha", "Beta", "Delta"), filterAndSortLiked(items, "", PonifyLikedSort.TITLE).map { it.title })
        assertEquals(listOf("Delta"), filterAndSortLiked(items, "recap", PonifyLikedSort.NEWEST).map { it.title })
        assertEquals(listOf("Alpha"), filterAndSortLiked(items, "artist 2", PonifyLikedSort.NEWEST).map { it.title })
        assertTrue(filterAndSortLiked(items, "nothing", PonifyLikedSort.NEWEST).isEmpty())
    }

    @Test
    fun wantedActionsFollowWantedState() {
        assertEquals(setOf("retry", "manual", "cancel"), wantedActions("pending"))
        assertEquals(setOf("retry", "manual", "cancel"), wantedActions("failed"))
        assertEquals(setOf("retry"), wantedActions("needs_manual"))
        assertEquals(setOf("manual"), wantedActions("done"))
    }

    @Test
    fun tokenMaskNeverShowsValue() {
        assertEquals("", maskToken(false))
        val masked = maskToken(true, "abcd1234")
        assertTrue("abcd1234" !in masked && "••••" in masked)
        assertEquals("••••", maskToken(true))
    }

    @Test
    fun ponifyNavigationMapsLegacyScreensAndSettingsCategories() {
        PonifyNavigation.consume()
        PonifyNavigation.requestLegacyScreen(Screen.Search)
        assertEquals(PonifyTarget("search"), PonifyNavigation.pending)
        assertEquals(PonifyTarget("search"), PonifyNavigation.consume())
        assertTrue(PonifyNavigation.pending == null)
        PonifyNavigation.requestLegacyScreen(Screen.Settings)
        assertEquals(PonifyTarget("settings"), PonifyNavigation.consume())
        PonifyNavigation.requestLegacyScreen(Screen.Settings, category = "SOUND", setting = "Equalizer")
        assertEquals(PonifyTarget("settings", "SOUND", "Equalizer"), PonifyNavigation.consume())
        PonifyNavigation.requestSettings("PLAYBACK", "Crossfade")
        assertEquals(PonifyTarget("settings", "PLAYBACK", "Crossfade"), PonifyNavigation.consume())
        PonifyNavigation.requestLegacyScreen(Screen.Home)
        assertEquals(PonifyTarget("home"), PonifyNavigation.consume())
        PonifyNavigation.requestLegacyScreen(Screen.Dj)
        assertTrue(PonifyNavigation.pending == null)
        PonifyNavigation.requestLegacyScreen(Screen.LogViewer)
        assertTrue(PonifyNavigation.pending == null)
        PonifyNavigation.request("liked")
        assertEquals(PonifyTarget("liked"), PonifyNavigation.consume())
    }

    @Test
    fun filterIdsAreStableLocaleIndependentEnums() {
        assertEquals(
            listOf("ALL", "TRACKS", "ALBUMS", "ARTISTS", "PLAYLISTS", "FAVORITES"),
            PonifyFilter.entries.map { it.name },
        )
    }

    @Test
    fun lookDefaultsToPixelSeedAndFollowSystem() {
        val prefs = MemoryStore()
        Look.load(prefs, null, null, systemDark = false)
        assertEquals("#ff6c4ff5", Look.named(Look.DEFAULT))
        assertEquals(Look.ThemeMode.SYSTEM, Look.mode)
        assertFalse(Look.dark)
        Look.setMode(prefs, Look.ThemeMode.DARK)
        assertTrue(Look.dark)
        Look.setBlack(prefs, true)
        assertTrue(prefs.getBoolean("look_black", false))
        Look.setBlack(prefs, false)
        Look.setMode(prefs, Look.ThemeMode.LIGHT)
        assertFalse(Look.dark)
    }

    @Test
    fun playbackModeButtonsCycleIndependentlyAndNeverEnableShuffleFromRepeat() {
        // Repeat button: OFF -> ALL -> ONE -> OFF, and the cycle never yields shuffle.
        assertEquals(RepeatMode.ALL, RepeatMode.OFF.next())
        assertEquals(RepeatMode.ONE, RepeatMode.ALL.next())
        assertEquals(RepeatMode.OFF, RepeatMode.ONE.next())
        assertEquals("off", RepeatMode.OFF.wire())
        assertEquals("all", RepeatMode.ALL.wire())
        assertEquals("one", RepeatMode.ONE.wire())
        assertEquals(RepeatMode.ALL, RepeatMode.fromWire("all"))
        assertEquals(RepeatMode.ONE, RepeatMode.fromWire("one"))
        assertEquals(RepeatMode.OFF, RepeatMode.fromWire("off"))
        // Shuffle button: pure on/off toggle independent of repeat.
        assertTrue(toggledShuffle(false))
        assertFalse(toggledShuffle(true))
    }

    @Test
    fun layoutBreakpointsSwitchRailAndNowPlayingTwoPane() {
        // Half-width window on 1440–1472 logical output uses the bottom bar.
        assertTrue(ponifyIsCompactPhone(360f))
        assertTrue(ponifyIsCompactPhone(412f))
        assertTrue(ponifyIsCompactPhone(599f))
        assertFalse(ponifyIsCompactPhone(600f))
        assertFalse(ponifyIsCompactPhone(860f))
        assertFalse(ponifyShellUsesRail(640f))
        assertFalse(ponifyShellUsesRail(720f))
        assertFalse(ponifyShellUsesRail(820f))
        assertFalse(ponifyShellUsesRail(859f))
        // Normal/full windows use the rail.
        assertTrue(ponifyShellUsesRail(860f))
        assertTrue(ponifyShellUsesRail(1100f))
        assertTrue(ponifyShellUsesRail(1472f))
        assertTrue(ponifyShellUsesRail(1645f))
        // Now Playing stacks below 820 content width or 520 height; two-pane above.
        assertFalse(ponifyNowPlayingWide(672f, 760f))
        assertFalse(ponifyNowPlayingWide(720f, 840f))
        assertFalse(ponifyNowPlayingWide(819f, 600f))
        assertFalse(ponifyNowPlayingWide(900f, 500f))
        assertTrue(ponifyNowPlayingWide(820f, 520f))
        assertTrue(ponifyNowPlayingWide(820f, 600f))
        assertTrue(ponifyNowPlayingWide(1100f, 760f))
        assertTrue(ponifyNowPlayingWide(1413f, 980f))
    }

    @Test
    fun legacySettingsViewLogsOpensLogViewerInsteadOfBack() {
        assertEquals(PonifyLegacyNav.LOG_VIEWER, ponifyLegacyNavigation(Screen.LogViewer))
        assertEquals(PonifyLegacyNav.BACK, ponifyLegacyNavigation(Screen.Home))
        assertEquals(PonifyLegacyNav.BACK, ponifyLegacyNavigation(Screen.Settings))
    }

    @Test
    fun coverFallbackPrefersLocalThenManifestArtwork() {
        assertEquals("file:///local.jpg", ponifyCoverUrl("file:///local.jpg", "https://cdn.example/remote.jpg"))
        assertEquals("https://cdn.example/remote.jpg", ponifyCoverUrl(null, "https://cdn.example/remote.jpg"))
        assertEquals("https://cdn.example/remote.jpg", ponifyCoverUrl("   ", "https://cdn.example/remote.jpg"))
        assertEquals(null, ponifyCoverUrl(null, null))
        assertEquals(null, ponifyCoverUrl(" ", " "))

        val tracks = listOf(
            track("1", "One", artworkUrl = null, artists = listOf("Artist A"), album = "Album A", albumKey = "Artist A|Album A"),
            track("2", "Two", artworkUrl = "https://cdn.example/two.jpg", artists = listOf("Artist A"), album = "Album A", albumKey = "Artist A|Album A"),
            track("3", "One", artworkUrl = "https://cdn.example/one-b.jpg", artists = listOf("Artist B"), album = "Album B", albumKey = "Artist B|Album B"),
        )
        // Album fallback: first non-null artworkUrl among tracks of the album.
        assertEquals("https://cdn.example/two.jpg", ponifyAlbumArtworkUrl("Artist A|Album A", tracks))
        assertEquals("https://cdn.example/one-b.jpg", ponifyAlbumArtworkUrl("Artist B|Album B", tracks))
        assertEquals(null, ponifyAlbumArtworkUrl("Artist C|Album C", tracks))
        assertEquals("https://cdn.example/two.jpg", ponifyAlbumArtworkUrl(null, tracks))
        // Local/queue track fallback: title + artist match, then title alone when artist is unknown.
        assertEquals("https://cdn.example/two.jpg", ponifyArtworkForLocalTrack("Two", listOf("Artist A"), tracks))
        assertEquals("https://cdn.example/two.jpg", ponifyArtworkForLocalTrack(" two ", emptyList(), tracks))
        assertEquals("https://cdn.example/one-b.jpg", ponifyArtworkForLocalTrack("ONE", listOf("Artist B"), tracks))
        assertEquals("https://cdn.example/one-b.jpg", ponifyArtworkForLocalTrack("One", emptyList(), tracks))
        // Same title by Artist A has no artwork: do not borrow another artist's cover.
        assertEquals(null, ponifyArtworkForLocalTrack("One", listOf("Artist A"), tracks))
        // With a known artist, a missing title+artist match must NOT fall back to a same-title
        // track by another artist.
        val onlyB = tracks.filter { it.artists == listOf("Artist B") }
        assertEquals(null, ponifyArtworkForLocalTrack("One", listOf("Artist A"), onlyB))
        assertEquals("https://cdn.example/one-b.jpg", ponifyArtworkForLocalTrack("One", listOf("Artist B"), onlyB))
        assertEquals(null, ponifyArtworkForLocalTrack("Missing", listOf("Artist A"), tracks))
        assertEquals(null, ponifyArtworkForLocalTrack("  ", listOf("Artist A"), tracks))
    }

    @Test
    fun lyricsDialogPrefersLocalSyncedThenManifestSyncedAndPlainFallback() {
        val embedded = LyricsResult(plain = "Встроенный текст")
        val d1 = ponifyLyricsFor(embedded, PonifyLyrics(plain = "Из БД", synced = "[00:01.00]Sync DB"))
        assertEquals("Встроенный текст", d1.plain)
        assertTrue(d1.synced.isNotEmpty())
        val localSynced = LyricsResult(synced = listOf(LyricLine(1000, "Строка 1"), LyricLine(2000, "Строка 2")))
        val d2 = ponifyLyricsFor(localSynced, PonifyLyrics(plain = "Из БД", synced = "[00:05.00]DB"))
        assertEquals(listOf("Строка 1", "Строка 2"), d2.synced.map { it.text })
        assertEquals(1000L, d2.synced.first().timeMs)
        val manifest = PonifyLyrics(plain = "Из БД", synced = "[00:02.00]Первая\n[00:04.00]Вторая")
        val d3 = ponifyLyricsFor(null, manifest)
        assertEquals(listOf("Первая", "Вторая"), d3.synced.map { it.text })
        assertEquals("Из БД", d3.plain)
        val d4 = ponifyLyricsFor(LyricsResult(), PonifyLyrics(plain = "Только обычный"))
        assertTrue(d4.synced.isEmpty())
        assertEquals("Только обычный", d4.plain)
        val d5 = ponifyLyricsFor(null, null)
        assertTrue(d5.isEmpty)
        assertTrue(ponifyLyricsFor(null, PonifyLyrics(plain = "   ")).isEmpty)
    }

    @Test
    fun lrcParserHandlesFormatsMultipleStampsOffsetAndEmptyLines() {
        val lrc = """
            [ar:Artist]
            [offset:500]
            [00:01.00]First
            [00:02.5]Second
            [00:03.25][00:04.250]Chorus
            [00:05]Fifth
            [00:06.000]
            no timestamp line
        """.trimIndent()
        val lines = parsePonifyLrc(lrc)
        assertEquals(5, lines.size)
        assertEquals(listOf(500L, 2000L, 2750L, 3750L, 4500L), lines.map { it.timeMs })
        assertEquals(listOf("First", "Second", "Chorus", "Chorus", "Fifth"), lines.map { it.text })

        assertEquals(-1, ponifyCurrentLrcLine(lines, 0))
        assertEquals(-1, ponifyCurrentLrcLine(lines, 499))
        assertEquals(0, ponifyCurrentLrcLine(lines, 500))
        assertEquals(0, ponifyCurrentLrcLine(lines, 1999))
        assertEquals(1, ponifyCurrentLrcLine(lines, 2000))
        assertEquals(3, ponifyCurrentLrcLine(lines, 4499))
        assertEquals(4, ponifyCurrentLrcLine(lines, 999_999))

        // Без offset и с границей до первого/после последнего.
        val noOffset = parsePonifyLrc("[00:00.00]Start")
        assertEquals(0L, noOffset.single().timeMs)
        assertEquals(0, ponifyCurrentLrcLine(noOffset, 0))
        assertEquals(-1, ponifyCurrentLrcLine(emptyList(), 100))
        assertTrue(parsePonifyLrc(null).isEmpty())
        assertTrue(parsePonifyLrc("no tags at all").isEmpty())
    }

    @Test
    fun fetcherProgressParserAndReducerReportFinalStateAndErrors() {
        val track = PonifyTrackInfo(
            id = "trk_A", title = "Track A", artists = listOf("Artist A"), album = "Album A", albumKey = "Artist A|Album A",
            addedAt = null, topRank = null, contexts = emptyList(), relPath = null, localPath = null,
            durationMs = 1000, onDevice = false, isLiked = true, isrc = "AEA2L2275478",
        )
        val lookup = ponifyTrackLookup(listOf(track))
        val start = parsePonifyFetcherLine("""{"time":"t","level":"INFO","msg":"ponify-fetcher запуск","only":""}""")
        assertEquals(PonifyFetcherEventKind.RUN_START, start?.kind)
        val trackStart = parsePonifyFetcherLine("""{"level":"INFO","msg":"старт загрузки","isrc":"AEA2L2275478","recipe_type":"youtube"}""")
        assertEquals(PonifyFetcherEventKind.TRACK_START, trackStart?.kind)
        val failed = parsePonifyFetcherLine("""{"level":"WARN","msg":"ошибка попытки, возврат в очередь с backoff","isrc":"AEA2L2275478","error":"ERROR: Sign in to confirm you’re not a bot. cookies"}""")
        assertEquals(PonifyFetcherEventKind.ATTEMPT_FAILED, failed?.kind)

        var p = PonifyDownloadProgress(running = true, total = 1, startedAt = 10L)
        p = reducePonifyDownloadProgress(p, trackStart!!, lookup, 100L)
        assertEquals("trk_A", p.currentTrackId)
        assertEquals("Track A", p.currentTitle)
        assertEquals("Artist A", p.currentArtist)
        p = reducePonifyDownloadProgress(p, failed!!, lookup, 200L)
        assertEquals(1, p.failed)
        assertEquals(PonifyDownloadErrorKind.YOUTUBE_BOT.name, p.lastErrorCode)
        assertTrue(p.lastErrorHint!!.contains("bot", ignoreCase = true))
        val summary = parsePonifyFetcherLine("""{"level":"INFO","msg":"проход завершён","processed":1,"done":0,"needs_manual":0,"failed":0,"retry_scheduled":1}""")
        assertEquals(PonifyFetcherEventKind.SUMMARY, summary?.kind)
        p = reducePonifyDownloadProgress(p, summary!!, lookup, 300L)
        assertEquals(1, p.failed)
        assertEquals(0, p.done)
        val exit = parsePonifyFetcherLine("fetcher_exit code=0")
        assertEquals(PonifyFetcherEventKind.EXIT, exit?.kind)
        p = reducePonifyDownloadProgress(p, exit!!, lookup, 400L)
        assertFalse(p.running)
        assertEquals(400L, p.finishedAt)
        assertEquals(1f, p.progress)

        // Успешное завершение: done=1, progress=1, running=false.
        var ok = PonifyDownloadProgress(running = true, total = 1, startedAt = 1L)
        ok = reducePonifyDownloadProgress(ok, trackStart, lookup, 2L)
        val imported = parsePonifyFetcherLine("""{"msg":"трек импортирован","isrc":"AEA2L2275478"}""")!!
        ok = reducePonifyDownloadProgress(ok, imported, lookup, 3L)
        ok = reducePonifyDownloadProgress(
            ok,
            parsePonifyFetcherLine("""{"msg":"проход завершён","processed":1,"done":1,"needs_manual":0,"failed":0,"retry_scheduled":0}""")!!,
            lookup, 4L,
        )
        ok = reducePonifyDownloadProgress(ok, exit, lookup, 5L)
        assertEquals(1, ok.done)
        assertEquals(0, ok.failed)
        assertEquals(1f, ok.progress)
        assertFalse(ok.running)
    }

    @Test
    fun downloadErrorMappingAndRedaction() {
        assertEquals(PonifyDownloadErrorKind.YOUTUBE_BOT, classifyPonifyDownloadError("Sign in to confirm you're not a bot"))
        assertEquals(PonifyDownloadErrorKind.QBIT_NOT_CONFIGURED, classifyPonifyDownloadError("qBittorrent не настроен (qbt.url)"))
        assertEquals(PonifyDownloadErrorKind.SOULSEEK_NOT_CONFIGURED, classifyPonifyDownloadError("soulseek: slskd не настроен"))
        assertEquals(PonifyDownloadErrorKind.MANUAL_REQUIRED, classifyPonifyDownloadError("unsupported recipe"))
        assertEquals(PonifyDownloadErrorKind.MANUAL_REQUIRED, classifyPonifyDownloadError("manual_required"))
        assertEquals(PonifyDownloadErrorKind.TORRENT_NO_PEERS, classifyPonifyDownloadError("torrent_no_peers"))
        assertEquals(PonifyDownloadErrorKind.TORRENT_METADATA_TIMEOUT, classifyPonifyDownloadError("torrent_metadata_timeout"))
        assertEquals(PonifyDownloadErrorKind.TORRENT_DOWNLOAD_TIMEOUT, classifyPonifyDownloadError("torrent_download_timeout"))
        assertEquals(PonifyDownloadErrorKind.YOUTUBE_RATE_LIMITED, classifyPonifyDownloadError("youtube_rate_limited"))
        assertEquals(PonifyDownloadErrorKind.YOUTUBE_NOT_FOUND, classifyPonifyDownloadError("youtube_not_found"))
        assertEquals(PonifyDownloadErrorKind.YOUTUBE_UNAVAILABLE, classifyPonifyDownloadError("youtube_unavailable"))
        assertEquals(PonifyDownloadErrorKind.HTTP_403, classifyPonifyDownloadError("http_403"))
        assertEquals(PonifyDownloadErrorKind.NETWORK_ERROR, classifyPonifyDownloadError("network_error"))
        assertEquals(PonifyDownloadErrorKind.TIMEOUT, classifyPonifyDownloadError("timeout"))
        assertEquals(PonifyDownloadErrorKind.NO_SPACE, classifyPonifyDownloadError("no_space"))
        assertEquals(PonifyDownloadErrorKind.LOSSLESS_UNAVAILABLE, classifyPonifyDownloadError("lossless_unavailable"))
        assertEquals(PonifyDownloadErrorKind.UNKNOWN, classifyPonifyDownloadError("something odd"))
        assertEquals(PonifyDownloadErrorKind.UNKNOWN, classifyPonifyDownloadError(null))

        assertEquals(PonifyProxyMode.AUTO, PonifyProxyMode.fromPref(null))
        assertEquals(PonifyProxyMode.AUTO, PonifyProxyMode.fromPref("unexpected"))
        assertEquals(PonifyProxyMode.ALWAYS, PonifyProxyMode.fromPref("always"))
        assertEquals(PonifyProxyMode.DIRECT, PonifyProxyMode.fromPref("direct"))

        val raw = "GET https://cdn.example/a?token=SECRET123&x=1 failed; Authorization: Bearer TOPSECRET"
        val clean = sanitizePonifyDownloadError(raw)!!
        assertFalse("SECRET123" in clean)
        assertFalse("TOPSECRET" in clean)
        assertTrue("?<скрыто>" in clean)
        assertTrue(clean.length <= 320)
        assertEquals(null, sanitizePonifyDownloadError("  "))
    }

    @Test
    fun parsePonifyPairUriExtractsChallengeAndCode() {
        assertEquals(
            "chl_abc123" to "ABCD1234",
            parsePonifyPairUri("ponify://pair?c=chl_abc123&code=abcd1234"),
        )
        assertEquals(
            "chl_xyz" to "99887766",
            parsePonifyPairUri("https://player.r4r1ty.fun/pair?challenge_id=chl_xyz&pair_code=99887766"),
        )
        assertEquals(null, parsePonifyPairUri("ABCD1234"))
        assertEquals(null, parsePonifyPairUri("ponify://pair?c=only_challenge"))
    }

    @Test
    fun allowExternalSourcesPersistsAndGatesPolicyDynamically() {
        val prefs = MemoryStore()
        try {
            SpotikUiPolicy.loadExternalSources(prefs)
            assertFalse(SpotikUiPolicy.allowExternalSources)
            assertFalse(SpotikUiPolicy.showUpstreamSources())
            assertFalse(SpotikUiPolicy.showYoutubeMusic())
            assertFalse(ponifyShowExternalSourcesRow())

            SpotikUiPolicy.setAllowExternalSources(prefs, true)
            assertTrue(prefs.getBoolean(SpotikUiPolicy.PREF_ALLOW_EXTERNAL_SOURCES, false))
            assertTrue(SpotikUiPolicy.allowExternalSources)
            assertTrue(SpotikUiPolicy.showUpstreamSources())
            assertTrue(SpotikUiPolicy.showYoutubeMusic())
            assertTrue(ponifyShowExternalSourcesRow())

            SpotikUiPolicy.setAllowExternalSources(prefs, false)
            assertFalse(prefs.getBoolean(SpotikUiPolicy.PREF_ALLOW_EXTERNAL_SOURCES, true))
            assertFalse(SpotikUiPolicy.allowExternalSources)
            assertFalse(SpotikUiPolicy.showUpstreamSources())
            assertFalse(SpotikUiPolicy.showYoutubeMusic())
            assertFalse(ponifyShowExternalSourcesRow())
        } finally {
            SpotikUiPolicy.setAllowExternalSources(prefs, false)
        }
    }

    @Test
    fun syncOnDeviceCountPrefersManifestFlagWithLocalFallback() {
        val emptyManifest = PonifySyncStatus(tracks = emptyList())
        assertEquals(7, ponifySyncOnDeviceCount(emptyManifest, localTracksCount = 7))

        val withManifest = PonifySyncStatus(
            tracks = listOf(
                track("1", "A").copy(onDevice = true),
                track("2", "B").copy(onDevice = false),
                track("3", "C").copy(onDevice = true),
            ),
        )
        assertEquals(2, ponifySyncOnDeviceCount(withManifest, localTracksCount = 99))
    }

    @Test
    fun pendingWantedCountExcludesDoneItems() {
        val status = PonifySyncStatus(
            wanted = listOf(
                PonifyWantedInfo("1", "a.flac", "pending", "{}", 0, null),
                PonifyWantedInfo("2", "b.flac", "done", "{}", 1, null),
                PonifyWantedInfo("3", "c.flac", "needs_manual", "{}", 2, "err"),
            ),
        )
        assertEquals(2, ponifyPendingWantedCount(status))
    }

    @Test
    fun formatSyncTimestampFormatsIsoUtcAndHandlesBlankOrCustom() {
        assertEquals("—", formatPonifySyncTimestamp(null))
        assertEquals("—", formatPonifySyncTimestamp("   "))
        assertEquals("30.12.2026, 23:31 UTC", formatPonifySyncTimestamp("2026-12-30T23:31:18.762Z"))
        assertEquals("30.12.2026, 23:31 UTC", formatPonifySyncTimestamp("2026-12-30T23:31:18Z"))
        assertEquals("custom-ts", formatPonifySyncTimestamp("custom-ts"))
    }

    @Test
    fun ponifyRouteIndexOrdersTopLevelAndDetailRoutes() {
        assertEquals(0, ponifyRouteIndex(PonifyRoute.Home))
        assertEquals(1, ponifyRouteIndex(PonifyRoute.Discover))
        assertEquals(1, ponifyRouteIndex(PonifyRoute.DiscoverAlbum("deezer", "42")))
        assertEquals(1, ponifyRouteIndex(PonifyRoute.DiscoverArtist("deezer", "27")))
        assertEquals(1, ponifyRouteIndex(PonifyRoute.Search))
        assertEquals(2, ponifyRouteIndex(PonifyRoute.Library))
        assertEquals(2, ponifyRouteIndex(PonifyRoute.LocalAlbumDetail("alb")))
        assertEquals(2, ponifyRouteIndex(PonifyRoute.PlaylistDetail("pl1")))
        assertEquals(2, ponifyRouteIndex(PonifyRoute.ImportPlaylist))
        assertEquals(3, ponifyRouteIndex(PonifyRoute.Liked))
        assertEquals(4, ponifyRouteIndex(PonifyRoute.Albums))
        assertEquals(4, ponifyRouteIndex(PonifyRoute.AlbumDetail("alb")))
        assertEquals(5, ponifyRouteIndex(PonifyRoute.Sync))
        assertEquals(6, ponifyRouteIndex(PonifyRoute.Settings))
        assertEquals(7, ponifyRouteIndex(PonifyRoute.Appearance))
        assertEquals(7, ponifyRouteIndex(PonifyRoute.LegacySettings("AUDIO")))
        assertEquals(8, ponifyRouteIndex(PonifyRoute.LogViewer))
        assertEquals(9, ponifyRouteIndex(PonifyRoute.NowPlaying))
        assertTrue(ponifyRouteIndex(PonifyRoute.Home) < ponifyRouteIndex(PonifyRoute.Search))
        assertTrue(ponifyRouteIndex(PonifyRoute.Sync) < ponifyRouteIndex(PonifyRoute.Settings))
        assertTrue(ponifyRouteIndex(PonifyRoute.Settings) < ponifyRouteIndex(PonifyRoute.NowPlaying))
    }

    @Test
    fun filterAndSortLikedSupportsOnlyOnDeviceFlag() {
        val items = listOf(
            track("1", "Alpha", liked = true, added = "2024-01-01").copy(onDevice = true),
            track("2", "Beta", liked = true, added = "2024-01-02").copy(onDevice = false),
            track("3", "Gamma", liked = false, added = "2024-01-03").copy(onDevice = true),
        )
        assertEquals(listOf("Beta", "Alpha"), filterAndSortLiked(items, "", PonifyLikedSort.NEWEST).map { it.title })
        assertEquals(listOf("Alpha"), filterAndSortLiked(items, "", PonifyLikedSort.NEWEST, onlyOnDevice = true).map { it.title })
        // Custom isOnDevice predicate can include tracks matched locally even when manifest flag is false.
        assertEquals(
            listOf("Beta", "Alpha"),
            filterAndSortLiked(items, "", PonifyLikedSort.NEWEST, onlyOnDevice = true) { it.onDevice || it.id == "2" }.map { it.title },
        )
    }

    @Test
    fun filterAndSortLikedPutsNullAddedAtLastAndAppliesTieBreakers() {
        val items = listOf(
            track("b", "No Date B", added = null),
            track("blank", "No Date A", added = "   "),
            track("2", "Zebra", added = "2026-01-01T00:00:00Z"),
            track("1", "Alpha", added = "2026-01-01T00:00:00Z"),
            track("3", "Middle", added = "2026-01-02T00:00:00Z"),
            track("a", "No Date A", added = null),
        )
        assertEquals(
            listOf("3", "1", "2", "a", "blank", "b"),
            filterAndSortLiked(items, "", PonifyLikedSort.NEWEST).map { it.id },
        )
        assertEquals(
            listOf("1", "2", "3", "a", "blank", "b"),
            filterAndSortLiked(items, "", PonifyLikedSort.OLDEST).map { it.id },
        )
    }

    @Test
    fun filterAndSortLikedTopIgnoresNonPositiveAndBreaksTiesByAddedAtTitleId() {
        val items = listOf(
            track("n1", "Null Older", added = "2025-01-01T00:00:00Z", top = null),
            track("z1", "Zero Newer", added = "2026-05-01T00:00:00Z", top = 0L),
            track("neg", "Negative NoDate", added = null, top = -3L),
            track("t2_old", "Same Rank Old", added = "2026-01-01T00:00:00Z", top = 2L),
            track("t2_new_b", "Bravo", added = "2026-03-01T00:00:00Z", top = 2L),
            track("t2_new_a2", "Alpha", added = "2026-03-01T00:00:00Z", top = 2L),
            track("t2_new_a1", " alpha ", added = "2026-03-01T00:00:00Z", top = 2L),
            track("t1", "Top One", added = "2025-01-01T00:00:00Z", top = 1L),
        )
        assertEquals(
            listOf("t1", "t2_new_a1", "t2_new_a2", "t2_new_b", "t2_old", "z1", "n1", "neg"),
            filterAndSortLiked(items, "", PonifyLikedSort.TOP).map { it.id },
        )
    }

    @Test
    fun filterAndSortLikedTitleBreaksTiesByFirstArtistThenId() {
        val items = listOf(
            track("3", "  echo ", artists = listOf("Zed")),
            track("2", "Echo", artists = listOf("  amy ")),
            track("1", "echo", artists = listOf("Amy")),
            track("4", "Echo", artists = emptyList()),
            track("0", "Alpha", artists = listOf("Zed")),
        )
        assertEquals(
            listOf("0", "4", "1", "2", "3"),
            filterAndSortLiked(items, "", PonifyLikedSort.TITLE).map { it.id },
        )
    }

    @Test
    fun ponifyPlayableTrackBuildsFullTrackFromPlaybackUriWhenOnDevice() {
        val t = PonifyTrackInfo(
            id = "trk_1",
            title = "Instant Song",
            artists = listOf("Artist 1"),
            album = "Album 1",
            albumKey = "Artist 1|Album 1",
            addedAt = null,
            topRank = null,
            contexts = listOf("liked"),
            relPath = "Artist 1/Album 1/Instant Song.flac",
            localPath = "/music/Instant Song.flac",
            durationMs = 123_000L,
            onDevice = true,
            isLiked = true,
            artworkUrl = "https://cdn.example/cover.jpg",
            playbackUri = "content://media/external/audio/media/42",
        )
        val playable = ponifyPlayableTrack(t, emptyList())
        assertTrue(playable != null)
        assertEquals(TrackRef.Local("content://media/external/audio/media/42").raw, playable.id)
        assertEquals("Instant Song", playable.name)
        assertEquals("https://cdn.example/cover.jpg", playable.externalUri)
        assertEquals("https://cdn.example/cover.jpg", playable.album?.images?.firstOrNull()?.url)

        val offline = t.copy(onDevice = false)
        assertEquals(null, ponifyPlayableTrack(offline, emptyList()))
    }

    @Test
    fun reducePonifyDownloadProgressUpdatesItemsWithSourceAndPhase() {
        val t = PonifyTrackInfo(
            id = "trk_A", title = "Track A", artists = listOf("Artist A"), album = "Album A", albumKey = "Artist A|Album A",
            addedAt = null, topRank = null, contexts = emptyList(), relPath = null, localPath = null,
            durationMs = 1000, onDevice = false, isLiked = true, isrc = "AEA2L2275478",
        )
        val lookup = ponifyTrackLookup(listOf(t))
        var p = PonifyDownloadProgress(running = true, total = 1, startedAt = 1L)
        p = reducePonifyDownloadProgress(
            p,
            parsePonifyFetcherLine("""{"msg":"старт загрузки","isrc":"AEA2L2275478","recipe_type":"http"}""")!!,
            lookup,
            2L,
        )
        assertEquals(1, p.items.size)
        assertEquals(PonifyDownloadItemPhase.DOWNLOADING, p.items.first().phase)
        assertEquals("HTTP", p.items.first().source)

        p = reducePonifyDownloadProgress(
            p,
            parsePonifyFetcherLine("""{"msg":"http файл скачан","isrc":"AEA2L2275478"}""")!!,
            lookup,
            3L,
        )
        assertEquals(PonifyDownloadItemPhase.TAGGING, p.items.first().phase)
        assertEquals(0.75f, p.items.first().progress)

        p = reducePonifyDownloadProgress(
            p,
            parsePonifyFetcherLine("""{"msg":"теги записаны","isrc":"AEA2L2275478"}""")!!,
            lookup,
            4L,
        )
        assertEquals(PonifyDownloadItemPhase.IMPORTING, p.items.first().phase)
        assertEquals(0.9f, p.items.first().progress)

        p = reducePonifyDownloadProgress(
            p,
            parsePonifyFetcherLine("""{"msg":"трек импортирован","isrc":"AEA2L2275478"}""")!!,
            lookup,
            5L,
        )
        assertEquals(PonifyDownloadItemPhase.DONE, p.items.first().phase)
        assertEquals(1f, p.items.first().progress)
    }

    @Test
    fun formatPonifyEtaAndSpeedHandleBounds() {
        assertEquals(null, formatPonifyEta(null))
        assertEquals(null, formatPonifyEta(0L))
        assertEquals(null, formatPonifyEta(-10L))
        assertEquals("~14s", formatPonifyEta(14L))
        assertEquals("~1m 15s", formatPonifyEta(75L))
        assertEquals("~1h 1m", formatPonifyEta(3665L))

        assertEquals(null, formatDownloadSpeed(null))
        assertEquals(null, formatDownloadSpeed(0L))
        assertEquals("512 KB/s", formatDownloadSpeed(512L * 1024L))
        assertEquals("2.5 MB/s", formatDownloadSpeed((2.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun parseAndReducePonifyProgressEventComputesEtaAndUpdatesItem() {
        val t = PonifyTrackInfo(
            id = "trk_P",
            title = "Progress Song",
            artists = listOf("Artist P"),
            album = "Album P",
            albumKey = "Artist P|Album P",
            addedAt = null,
            topRank = null,
            contexts = emptyList(),
            relPath = null,
            localPath = null,
            durationMs = 1000,
            onDevice = false,
            isLiked = true,
            isrc = "USPRG1234567",
        )
        val lookup = ponifyTrackLookup(listOf(t))
        val ev1 = parsePonifyFetcherLine(
            """{"msg":"прогресс загрузки","isrc":"USPRG1234567","recipe_type":"youtube","downloaded_bytes":500000,"total_bytes":1000000,"percent":50,"speed_bps":125000,"eta_sec":4}""",
        )!!
        assertEquals(PonifyFetcherEventKind.PROGRESS, ev1.kind)
        assertEquals(500000L, ev1.downloadedBytes)
        assertEquals(1000000L, ev1.totalBytes)
        assertEquals(50, ev1.percent)
        assertEquals(125000L, ev1.speedBytesPerSec)
        assertEquals(4L, ev1.etaSeconds)

        var p = PonifyDownloadProgress(running = true, total = 1, startedAt = 1L)
        p = reducePonifyDownloadProgress(p, ev1, lookup, 2L)
        val item1 = p.items.single()
        assertEquals(PonifyDownloadItemPhase.DOWNLOADING, item1.phase)
        assertEquals("YouTube", item1.source)
        assertEquals(0.5f, item1.progress)
        assertEquals(500000L, item1.downloadedBytes)
        assertEquals(1000000L, item1.totalBytes)
        assertEquals(125000L, item1.speedBytesPerSec)
        assertEquals(4L, item1.etaSeconds)

        // Если eta_sec отсутствует, ETA вычисляется из (totalBytes - downloadedBytes) / speedBytesPerSec.
        val evNoEta = parsePonifyFetcherLine(
            """{"msg":"прогресс загрузки","id":"trk_P","recipe_type":"http","downloaded_bytes":4000,"total_bytes":10000,"speed_bps":2000}""",
        )!!
        p = reducePonifyDownloadProgress(p, evNoEta, lookup, 3L)
        val item2 = p.items.single()
        assertEquals("HTTP", item2.source)
        assertEquals(0.4f, item2.progress)
        assertEquals(3L, item2.etaSeconds)
    }

    @Test
    fun formatDesktopWindowTitleReflectsIdleAndActiveProgress() {
        assertEquals("Ponify", formatDesktopWindowTitle(PonifyDownloadProgress(running = false), baseTitle = "Ponify"))

        val activeWithEta = PonifyDownloadProgress(
            running = true,
            total = 3,
            done = 0,
            currentTrackId = "trk_1",
            items = listOf(
                PonifyDownloadItem(
                    trackId = "trk_1",
                    title = "One",
                    phase = PonifyDownloadItemPhase.DOWNLOADING,
                    progress = 0.47f,
                    etaSeconds = 14L,
                ),
            ),
        )
        assertEquals("Ponify · Загрузка 1/3 (47% · ~14с)", formatDesktopWindowTitle(activeWithEta, baseTitle = "Ponify"))

        val activeMinutesNoEta = PonifyDownloadProgress(
            running = true,
            total = 4,
            done = 1,
            currentTrackId = "trk_2",
            items = listOf(
                PonifyDownloadItem(
                    trackId = "trk_2",
                    title = "Two",
                    phase = PonifyDownloadItemPhase.DOWNLOADING,
                    progress = 0.75f,
                    etaSeconds = null,
                ),
            ),
        )
        assertEquals("Ponify · Загрузка 2/4 (75%)", formatDesktopWindowTitle(activeMinutesNoEta, baseTitle = "Ponify"))
    }

    @Test
    fun ponifyParentRouteMatchesNavigationHierarchy() {
        assertEquals(null, ponifyParentRoute(PonifyRoute.Home))
        assertEquals(PonifyRoute.Albums, ponifyParentRoute(PonifyRoute.AlbumDetail("album-key")))
        assertEquals(PonifyRoute.Library, ponifyParentRoute(PonifyRoute.LocalAlbumDetail("local-key")))
        assertEquals(PonifyRoute.Library, ponifyParentRoute(PonifyRoute.PlaylistDetail("pl-1")))
        assertEquals(PonifyRoute.Home, ponifyParentRoute(PonifyRoute.ImportPlaylist))
        assertEquals(PonifyRoute.LegacySettings("ADVANCED"), ponifyParentRoute(PonifyRoute.LogViewer))
        assertEquals(PonifyRoute.Settings, ponifyParentRoute(PonifyRoute.LegacySettings("SOUND")))
        assertEquals(PonifyRoute.Settings, ponifyParentRoute(PonifyRoute.Appearance))
        assertEquals(PonifyRoute.Home, ponifyParentRoute(PonifyRoute.Search))
        assertEquals(PonifyRoute.Home, ponifyParentRoute(PonifyRoute.Library))
        assertEquals(PonifyRoute.Home, ponifyParentRoute(PonifyRoute.Liked))
        assertEquals(PonifyRoute.Home, ponifyParentRoute(PonifyRoute.Albums))
        assertEquals(PonifyRoute.Home, ponifyParentRoute(PonifyRoute.Discover))
        assertEquals(PonifyRoute.Discover, ponifyParentRoute(PonifyRoute.DiscoverAlbum("deezer", "42")))
        assertEquals(PonifyRoute.Discover, ponifyParentRoute(PonifyRoute.DiscoverArtist("deezer", "27")))
        assertEquals(PonifyRoute.Settings, ponifyParentRoute(PonifyRoute.Sync))
        assertEquals("ac dc", normalizeDiscoverArtistKey("AC/DC"))
        assertEquals("daft punk", normalizeDiscoverArtistKey("  Daft  Punk! "))
        assertEquals("кино в цой", normalizeDiscoverArtistKey("Кино / В. Цой"))
        assertEquals(PonifyRoute.Home, ponifyParentRoute(PonifyRoute.Settings))
        assertEquals(PonifyRoute.Home, ponifyParentRoute(PonifyRoute.NowPlaying))
    }

    @Test
    fun mergePonifyPlaylistsDeduplicatesByNameAndKeepsUniqueLocal() {
        val status = PonifySyncStatus(
            playlists = listOf(
                PonifyPlaylistInfo(
                    id = "pl_1",
                    name = "Favorites",
                    sourceType = "spotify",
                    trackIds = listOf("t1", "t2"),
                    trackCount = 2,
                    presentCount = 1,
                ),
            ),
        )
        val localPlaylists = listOf(
            com.varuna.rustify.bridge.LocalPlaylist(id = "lp_dup", name = " favorites ", trackIds = listOf("x1")),
            com.varuna.rustify.bridge.LocalPlaylist(id = "lp_uni", name = "Road Trip", trackIds = listOf("x2", "x3")),
        )
        val merged = mergePonifyPlaylists(status, localPlaylists, emptyList())
        assertEquals(2, merged.size)
        assertEquals("pl_1", merged[0].id)
        assertEquals("spotify", merged[0].sourceType)
        assertEquals(false, merged[0].isLocalOnly)
        assertEquals("local:lp_uni", merged[1].id)
        assertEquals("Road Trip", merged[1].name)
        assertEquals("local", merged[1].sourceType)
        assertEquals(true, merged[1].isLocalOnly)
    }

    @Test
    fun ponifyPushBackStackDeduplicatesCapsAndClearsOnHome() {
        val stack = mutableListOf<PonifyRoute>()
        ponifyPushBackStack(stack, PonifyRoute.Home, PonifyRoute.Search)
        assertEquals(listOf<PonifyRoute>(PonifyRoute.Home), stack)

        // Same current route pushed again should not duplicate.
        ponifyPushBackStack(stack, PonifyRoute.Home, PonifyRoute.Albums)
        assertEquals(listOf<PonifyRoute>(PonifyRoute.Home), stack)

        // Navigating to the same target is a no-op.
        ponifyPushBackStack(stack, PonifyRoute.Search, PonifyRoute.Search)
        assertEquals(listOf<PonifyRoute>(PonifyRoute.Home), stack)

        ponifyPushBackStack(stack, PonifyRoute.Search, PonifyRoute.AlbumDetail("a1"))
        assertEquals(listOf<PonifyRoute>(PonifyRoute.Home, PonifyRoute.Search), stack)

        // Navigating to Home clears the entire back stack.
        ponifyPushBackStack(stack, PonifyRoute.AlbumDetail("a1"), PonifyRoute.Home)
        assertTrue(stack.isEmpty())

        // Stack respects maxSize limit (evicts oldest entries).
        var current: PonifyRoute = PonifyRoute.Home
        for (i in 1..40) {
            val next = PonifyRoute.AlbumDetail("album-$i")
            ponifyPushBackStack(stack, current, next)
            current = next
        }
        assertEquals(PONIFY_BACK_STACK_LIMIT, stack.size)
        assertEquals(PonifyRoute.AlbumDetail("album-39"), stack.last())
        assertEquals(PonifyRoute.AlbumDetail("album-8"), stack.first())
    }
}
