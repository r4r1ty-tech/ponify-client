package com.varuna.rustify.ui.spotik

import com.varuna.rustify.Screen
import com.varuna.rustify.platform.MemoryStore
import com.varuna.rustify.bridge.LyricLine
import com.varuna.rustify.bridge.LyricsResult
import com.varuna.rustify.player.RepeatMode
import com.varuna.rustify.player.toggledShuffle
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
    fun lyricsDialogPrefersLocalEmbeddedThenManifestFromDatabase() {
        val embedded = LyricsResult(plain = "Встроенный текст")
        assertEquals("Встроенный текст", ponifyLyricsText(embedded, "Из БД"))
        val synced = LyricsResult(synced = listOf(LyricLine(1000, "Строка 1"), LyricLine(2000, "Строка 2")))
        assertEquals("Строка 1\nСтрока 2", ponifyLyricsText(synced, "Из БД"))
        assertEquals("Из БД", ponifyLyricsText(null, "Из БД"))
        assertEquals("Из БД", ponifyLyricsText(LyricsResult(), "Из БД"))
        assertEquals(null, ponifyLyricsText(null, "   "))
        assertEquals(null, ponifyLyricsText(null, null))
    }
}
